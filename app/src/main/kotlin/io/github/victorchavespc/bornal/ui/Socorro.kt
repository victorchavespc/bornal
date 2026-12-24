package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.LocalBotoesDeVolume
import io.github.victorchavespc.bornal.nucleo.Comando
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Triagem
import io.github.victorchavespc.bornal.nucleo.Vitima
import io.github.victorchavespc.bornal.mapa.TipoDeSoro
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.som.Escuta
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.som.podeEscutarSemInternet

/** Abre o telefone com o número pronto. Quem completa a ligação é a pessoa: o Android não deixa um app ligar para emergência. */
fun Context.discar(numero: String) {
    val telefone = "tel:$numero".toUri()
    // Com o celular bloqueado, só o discador de emergência do sistema abre sem senha.
    if (numero in EMERGENCIA && getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
        if (runCatching { startActivity(Intent("com.android.phone.EmergencyDialer.DIAL", telefone)) }.isSuccess) return
    }
    abrir(Intent(Intent.ACTION_DIAL, telefone))
}

private val EMERGENCIA = setOf("190", "192", "193", "199", "112", "911")

/** [parte]: a seção que deve aparecer primeiro, contando de zero. */
fun rotaDoGuia(id: String, parte: Int? = null) = "${Rota.GUIA}/$id" + parte?.let { "?parte=$it" }.orEmpty()

/** Triagem, passos, RCP e guias: as telas que funcionam também sem desbloquear o celular. */
fun NavGraphBuilder.telasDeSocorro(guias: () -> GuiasDoApp?, voltar: () -> Unit, abrir: (String) -> Unit, sinal: Boolean = false, verSoro: ((TipoDeSoro) -> Unit)? = null) {
    composable(Rota.SOCORRO) {
        val triagem = guias()?.triagem.orEmpty()
        TelaSocorro(triagem, voltar, LocalContext.current::discar, aoRcp = { abrir(Ferramenta.RCP.rota) }, aoOutroPais = { abrir(Ferramenta.TELEFONES.rota) }, aoSinal = { abrir(Ferramenta.SINAL_RADIO.rota) }.takeIf { sinal }) { i ->
            val unica = triagem[i].opcoes.singleOrNull()
            abrir(if (unica == null) "${Rota.SOCORRO}/$i" else "${Rota.PASSOS}/${unica.guia}")
        }
    }
    composable("${Rota.SOCORRO}/{situacao}") { entrada ->
        val situacao = guias()?.triagem?.getOrNull(entrada.arguments?.getString("situacao")?.toIntOrNull() ?: -1) ?: return@composable
        TelaOpcoes(situacao, voltar) { abrir(if (it.guia == Triagem.RCP) Ferramenta.RCP.rota else "${Rota.PASSOS}/${it.guia}") }
    }
    composable("${Rota.PASSOS}/{guia}") { entrada ->
        val guia = guias()?.guia(entrada.arguments?.getString("guia")) ?: return@composable
        Passos(guia, voltar, abrirGuia = { abrir("${Rota.GUIA}/${guia.id}") }, abrirRcp = { abrir(Ferramenta.RCP.rota) }, verSoro = guia.soro(verSoro))
    }
    composable(Ferramenta.RCP.rota) { Rcp(voltar) { abrir("${Rota.PASSOS}/${Triagem.RCP}") } }
    composable(Ferramenta.TELEFONES.rota) { UsarTelefones(voltar) }
    composable("${Rota.GUIA}/{guia}?parte={parte}") { entrada ->
        val guia = guias()?.guia(entrada.arguments?.getString("guia")) ?: return@composable
        LerGuia(guia, voltar, guia.soro(verSoro), entrada.arguments?.getString("parte")?.toIntOrNull()) { abrir("${Rota.PASSOS}/${guia.id}") }
    }
}

/** O botão dos hospitais com soro, só nos guias de picada que têm soro. */
private fun Guia.soro(abrir: ((TipoDeSoro) -> Unit)?): (() -> Unit)? {
    val tipo = TipoDeSoro.de(if (id == "lonomia") "lagarta" else id) ?: return null
    return abrir?.let { { it(tipo) } }
}

/** A tela não apaga enquanto isto estiver em uso. */
@Composable
fun TelaAcesa() {
    val tela = LocalView.current
    DisposableEffect(tela) {
        tela.keepScreenOn = true
        onDispose { tela.keepScreenOn = false }
    }
}

@Composable
fun Passos(guia: Guia, voltar: () -> Unit, abrirGuia: () -> Unit, abrirRcp: () -> Unit, verSoro: (() -> Unit)? = null) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val fala = servicos.fala
    val estadoDaFala by fala.estado.collectAsStateWithLifecycle()
    val falando by fala.falando.collectAsStateWithLifecycle()
    var passo by rememberSaveable(guia.id) { mutableIntStateOf(0) }
    // Com leitor de tela ligado, duas vozes falariam ao mesmo tempo.
    var voz by rememberSaveable { mutableStateOf(!servicos.ajustes.semVoz && !contexto.leitorDeTelaLigado()) }
    var escutando by rememberSaveable { mutableStateOf(false) }
    var avisoEscuta by remember { mutableStateOf(false) }
    val podeEscutar = remember { podeEscutarSemInternet(contexto) }
    val texto by rememberUpdatedState(guia.passos[passo])
    fun irPara(novo: Int) { passo = novo.coerceIn(guia.passos.indices) }

    TelaAcesa()
    DisposableEffect(Unit) {
        fala.preparar()
        servicos.presenca.ocupar(Ocupacao.SOCORRO)
        onDispose { servicos.presenca.liberar(Ocupacao.SOCORRO) }
    }
    LifecycleStartEffect(passo, voz) {
        if (voz) fala.falar("${passo + 1}. $texto") else fala.calar()
        onStopOrDispose { fala.calar() }
    }

    val botoes = LocalBotoesDeVolume.current
    DisposableEffect(botoes) {
        botoes.aoApertar = { aumentar -> irPara(if (aumentar) passo + 1 else passo - 1) }
        onDispose { botoes.aoApertar = null }
    }

    if (podeEscutar) {
        @SuppressLint("NewApi") // [podeEscutar] só é verdadeiro a partir do Android 12.
        val escuta = remember {
            Escuta(
                contexto,
                aoOuvir = { comando ->
                    when (comando) {
                        Comando.PROXIMO -> irPara(passo + 1)
                        Comando.ANTERIOR -> irPara(passo - 1)
                        Comando.REPETIR -> fala.falar("${passo + 1}. $texto")
                    }
                },
                aoFalhar = { escutando = false; avisoEscuta = true },
            )
        }
        // Não ouve enquanto fala, para não obedecer à própria voz.
        @SuppressLint("NewApi")
        LifecycleStartEffect(escutando, falando) {
            if (escutando && !falando) escuta.ligar() else escuta.desligar()
            onStopOrDispose { escuta.desligar() }
        }
    }
    val pedirMicrofone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { escutando = it }

    TelaPassos(
        guia,
        EstadoPassos(
            passo, voz = voz.takeIf { estadoDaFala != Fala.Estado.SEM_VOZ }, escuta = escutando.takeIf { podeEscutar }, avisoEscuta = avisoEscuta,
        ),
        AcoesPassos(
            voltar = voltar, irPara = ::irPara, ligar = contexto::discar, guia = abrirGuia,
            rcp = abrirRcp.takeIf { guia.id == Triagem.RCP }, soro = verSoro,
            mudarVoz = { voz = !voz; servicos.ajustes.semVoz = !voz },
            mudarEscuta = {
                avisoEscuta = false
                when {
                    escutando -> escutando = false
                    contexto.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> escutando = true
                    else -> pedirMicrofone.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        ),
    )
}

private fun Context.leitorDeTelaLigado() = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

@Composable
fun Rcp(voltar: () -> Unit, abrirPassos: () -> Unit) {
    val contexto = LocalContext.current
    val sessao = contexto.servicos.rcp
    val ritmo by sessao.ritmo.collectAsStateWithLifecycle()
    var vitima by rememberSaveable { mutableStateOf(Vitima.ADULTO) }
    var comSopros by rememberSaveable { mutableStateOf(false) }
    var tempo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(ritmo) { while (ritmo != null) withFrameMillis { tempo = sessao.tempo() } }
    if (ritmo != null) TelaAcesa()
    DisposableEffect(Unit) { onDispose { sessao.parar() } }

    fun mudar(novaVitima: Vitima, sopros: Boolean) {
        vitima = novaVitima
        if (sopros != comSopros) {
            comSopros = sopros
            if (ritmo != null) sessao.comecar(sopros)
        }
    }
    val atual = ritmo
    TelaRcp(
        // Só recompõe quando o número ou o segundo muda, não a cada quadro.
        EstadoRcp(vitima, comSopros, atual?.em(tempo), (tempo / 1000).toInt()),
        AcoesRcp(
            voltar = voltar,
            // Em criança e bebê os sopros importam mais: já vêm ligados, e a pessoa pode desligar.
            escolherVitima = { mudar(it, it != Vitima.ADULTO) },
            mudarSopros = { mudar(vitima, it) },
            comecar = { tempo = 0; sessao.comecar(comSopros) },
            parar = sessao::parar,
            ligar = { contexto.discar("192") },
            passos = abrirPassos,
        ),
    )
}

@Composable
fun LerGuia(guia: Guia, voltar: () -> Unit, verSoro: (() -> Unit)?, parte: Int? = null, seguirPassos: () -> Unit) {
    val contexto = LocalContext.current
    val fala = contexto.servicos.fala
    val estado by fala.estado.collectAsStateWithLifecycle()
    val falando by fala.falando.collectAsStateWithLifecycle()
    DisposableEffect(guia.id) {
        fala.preparar()
        onDispose { fala.calar() }
    }
    TelaGuia(
        guia, lendo = falando.takeIf { estado != Fala.Estado.SEM_VOZ }, aoVoltar = voltar,
        aoLer = { if (falando) fala.calar() else fala.falar(guia.textoCorrido()) },
        aoLigar = contexto::discar, aoSeguirPassos = seguirPassos, aoVerSoro = verSoro,
        aoAbrirFonte = { contexto.abrir(Intent(Intent.ACTION_VIEW, it.toUri())) }, parte = parte,
    )
}
