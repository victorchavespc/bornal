package io.github.victorchavespc.bornal.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.ferramentas.Sirene
import io.github.victorchavespc.bornal.nucleo.Apito
import io.github.victorchavespc.bornal.nucleo.LeitorDeToques
import io.github.victorchavespc.bornal.nucleo.Morse
import io.github.victorchavespc.bornal.servicos

data class EstadoLanterna(val existe: Boolean, val niveis: Int, val modo: Lanterna.Modo?)

@Composable
fun TelaLanterna(estado: EstadoLanterna, aoVoltar: () -> Unit, aoLigar: (Lanterna.Modo) -> Unit, aoDesligar: () -> Unit, aoMudarForca: (Float) -> Unit, aoUsarTela: (Color) -> Unit) =
    Tela(titulo = stringResource(R.string.lanterna_titulo), aoVoltar = aoVoltar) {
        if (estado.existe) {
            @Composable fun nome(modo: Lanterna.Modo, nome: Int) = stringResource(nome).let { if (estado.modo == modo) stringResource(R.string.desligar_nome, it) else it }
            fun mudar(modo: Lanterna.Modo) = if (estado.modo == modo) aoDesligar() else aoLigar(modo)
            Disco(nome(Lanterna.Modo.FIXA, R.string.lanterna_luz), R.drawable.ic_lanterna, estado.modo == Lanterna.Modo.FIXA) { mudar(Lanterna.Modo.FIXA) }
            if (estado.niveis > 1) {
                var forca by rememberSaveable { mutableFloatStateOf(1f) }
                val intensidade = stringResource(R.string.lanterna_forca)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(intensidade, Modifier.padding(end = 14.dp), style = MaterialTheme.typography.titleSmall)
                    Regua(forca, intensidade, Modifier.weight(1f)) { forca = it; aoMudarForca(it) }
                }
            }
            LadoALado(
                { Placa(nome(Lanterna.Modo.SOS, R.string.lanterna_sos), R.drawable.ic_sos, estado.modo == Lanterna.Modo.SOS) { mudar(Lanterna.Modo.SOS) } },
                { Placa(nome(Lanterna.Modo.ESTROBO, R.string.lanterna_estrobo), R.drawable.ic_raio, estado.modo == Lanterna.Modo.ESTROBO) { mudar(Lanterna.Modo.ESTROBO) } },
            )
            Fraco(stringResource(R.string.lanterna_aviso))
        } else {
            Text(stringResource(R.string.lanterna_sem_flash))
        }
        LembreteDeRiscos(R.string.riscos_sinal)
        Parte(stringResource(R.string.lanterna_tela))
        Grupo {
            Linha(stringResource(R.string.lanterna_tela_branca), icone = R.drawable.ic_sol) { aoUsarTela(Color.White) }
            Linha(stringResource(R.string.lanterna_tela_vermelha), icone = R.drawable.ic_noite) { aoUsarTela(Color.Red) }
        }
    }

/** A tela inteira acesa; um toque em qualquer lugar apaga. */
@Composable
fun TelaLampada(cor: Color, aoApagar: () -> Unit) = Box(
    Modifier.fillMaxSize().background(cor).toggleable(value = true, role = Role.Button, onValueChange = { aoApagar() }), contentAlignment = Alignment.BottomCenter,
) { Text(stringResource(R.string.lampada_apagar), Modifier.padding(bottom = 48.dp), color = Color.Black.copy(alpha = 0.6f), textAlign = TextAlign.Center) }

@Composable
fun UsarLanterna(aoVoltar: () -> Unit) {
    val lanterna = LocalContext.current.servicos.lanterna
    val modo by lanterna.modo.collectAsStateWithLifecycle()
    var lampada by remember { mutableStateOf<Color?>(null) }
    val cor = lampada
    if (cor == null) TelaLanterna(EstadoLanterna(lanterna.existe, lanterna.niveis, modo), aoVoltar, { lanterna.ligar(it) }, lanterna::desligar, lanterna::intensidade) { lampada = it }
    else {
        androidx.activity.compose.BackHandler { lampada = null }
        TelaAcesa()
        BrilhoMaximo()
        TelaLampada(cor) { lampada = null }
    }
}

@Composable
private fun BrilhoMaximo() {
    val janela = androidx.activity.compose.LocalActivity.current?.window ?: return
    DisposableEffect(janela) {
        val antes = janela.attributes.screenBrightness
        janela.attributes = janela.attributes.apply { screenBrightness = 1f }
        onDispose { janela.attributes = janela.attributes.apply { screenBrightness = antes } }
    }
}

@Composable
fun TelaApito(tocando: Apito?, aoVoltar: () -> Unit, aoTocar: (Apito) -> Unit, aoParar: () -> Unit) = Tela(titulo = stringResource(R.string.apito_titulo), aoVoltar = aoVoltar) {
    @Composable fun nome(tipo: Apito, nome: Int) = stringResource(nome).let { if (tocando == tipo) stringResource(R.string.desligar_nome, it) else it }
    fun mudar(tipo: Apito) = if (tocando == tipo) aoParar() else aoTocar(tipo)
    Disco(nome(Apito.SOCORRO, R.string.apito_socorro), R.drawable.ic_apito, tocando == Apito.SOCORRO) { mudar(Apito.SOCORRO) }
    Text(stringResource(R.string.apito_socorro_texto), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Grupo(Modifier.padding(top = 8.dp)) {
        listOf(Triple(Apito.MONTANHA, R.string.apito_montanha, R.string.apito_montanha_texto), Triple(Apito.SIRENE, R.string.apito_sirene, null), Triple(Apito.CONTINUO, R.string.apito_continuo, null)).forEach { (tipo, nome, texto) ->
            LinhaDeTocar(nome(tipo, nome), texto?.let { stringResource(it) }, tocando == tipo) { mudar(tipo) }
        }
    }
    Fraco(stringResource(R.string.apito_aviso))
    LembreteDeRiscos(R.string.riscos_sinal)
}

@Composable
fun UsarApito(aoVoltar: () -> Unit) {
    val sirene = LocalContext.current.servicos.sirene
    val toque by sirene.toque.collectAsStateWithLifecycle()
    TelaApito((toque as? Sirene.Toque.DoApito)?.tipo, aoVoltar, sirene::apitar, sirene::parar)
}

data class AcoesMorse(val voltar: () -> Unit = {}, val transmitir: (texto: String, luz: Boolean, som: Boolean, repetir: Boolean) -> Unit = { _, _, _, _ -> }, val parar: () -> Unit = {})

@Composable
fun TelaMorse(transmitindo: Boolean, temLuz: Boolean, acoes: AcoesMorse) {
    var texto by rememberSaveable { mutableStateOf("SOS") }
    var luz by rememberSaveable { mutableStateOf(temLuz) }
    var som by rememberSaveable { mutableStateOf(true) }
    var repetir by rememberSaveable { mutableStateOf(true) }
    val leitor = remember { LeitorDeToques() }
    var lido by remember { mutableStateOf("" to "") }
    val codigo = remember(texto) { Morse.codificar(texto) }
    Tela(titulo = stringResource(R.string.morse_titulo), aoVoltar = acoes.voltar) {
        Parte(stringResource(R.string.morse_enviar))
        Campo(texto, { texto = it }, rotulo = stringResource(R.string.morse_texto), linhas = 1..4, teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Text(codigo.replace('.', '•').replace('-', '—'), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace)
        Grupo {
            if (temLuz) Chave(stringResource(R.string.morse_luz), null, luz) { luz = it }
            Chave(stringResource(R.string.morse_som), null, som) { som = it }
            Chave(stringResource(R.string.morse_repetir), null, repetir) { repetir = it }
        }
        if (transmitindo) GrandeBotao(stringResource(R.string.parar), cheio = false, icone = R.drawable.ic_parar, aoTocar = acoes.parar)
        else GrandeBotao(stringResource(R.string.morse_transmitir), habilitado = codigo.isNotEmpty() && (luz || som), icone = R.drawable.ic_morse) { acoes.transmitir(texto, luz, som, repetir) }

        LembreteDeRiscos(R.string.riscos_sinal)

        Parte(stringResource(R.string.morse_ler))
        Fraco(stringResource(R.string.morse_ler_texto))
        var apertado by remember { mutableStateOf(false) }
        val cores = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxWidth().height(180.dp).background(if (apertado) cores.secondary else cores.secondaryContainer, MaterialTheme.shapes.extraLarge).pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    apertado = true
                    val inicio = SystemClock.elapsedRealtime()
                    waitForUpOrCancellation()
                    apertado = false
                    leitor.toque(inicio, SystemClock.elapsedRealtime())
                    lido = leitor.sinais() to leitor.texto()
                }
            },
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.morse_toque_aqui), color = if (apertado) cores.onSecondary else cores.onSecondaryContainer, style = MaterialTheme.typography.headlineSmall) }
        if (lido.first.isNotEmpty()) Cartao {
            Text(lido.second, style = MaterialTheme.typography.headlineMedium)
            Text(lido.first.replace('.', '•').replace('-', '—'), fontFamily = FontFamily.Monospace)
            PeDoCartao { BotaoLeve(stringResource(R.string.morse_limpar), icone = R.drawable.ic_apagar) { leitor.limpar(); lido = "" to "" } }
        }
    }
}

@Composable
fun UsarMorse(aoVoltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val toque by servicos.sirene.toque.collectAsStateWithLifecycle()
    val modo by servicos.lanterna.modo.collectAsStateWithLifecycle()
    TelaMorse(
        transmitindo = toque == Sirene.Toque.DoMorse || modo == Lanterna.Modo.MORSE, temLuz = servicos.lanterna.existe,
        AcoesMorse(
            voltar = aoVoltar,
            transmitir = { texto, luz, som, repetir ->
                val pausa = listOf(Morse.Pulso(false, 7))
                if (luz) servicos.lanterna.ligar(Lanterna.Modo.MORSE, Morse.pulsos(texto) + pausa, repetir = repetir)
                if (som) servicos.sirene.morse(texto, Lanterna.UNIDADE_SOS, repetir)
            },
            parar = { servicos.sirene.parar(); if (servicos.lanterna.modo.value == Lanterna.Modo.MORSE) servicos.lanterna.desligar() },
        ),
    )
}
