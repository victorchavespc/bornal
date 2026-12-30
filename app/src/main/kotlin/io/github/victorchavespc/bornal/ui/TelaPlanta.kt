package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.FotoDePlanta
import io.github.victorchavespc.bornal.nucleo.PacoteDePlantas
import io.github.victorchavespc.bornal.nucleo.Parecida
import io.github.victorchavespc.bornal.nucleo.Planta
import io.github.victorchavespc.bornal.nucleo.PlantaVista
import io.github.victorchavespc.bornal.nucleo.Quadro
import io.github.victorchavespc.bornal.servicos
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [aEnquadrar]: a foto que a pessoa acabou de tirar. [fotos]: as já olhadas, todas da mesma planta. */
class DadosPlanta(
    val pacote: PacoteNaTela, val aceito: Boolean, val aEnquadrar: ImageBitmap? = null, val quadro: Quadro? = null, val fotos: List<ImageBitmap> = emptyList(), val olhando: Boolean = false,
    val vista: PlantaVista? = null, @param:StringRes val erro: Int? = null,
)

class AcoesPlanta(
    val voltar: () -> Unit = {}, val aceitar: () -> Unit = {}, val tirar: () -> Unit = {}, val escolher: () -> Unit = {}, val mudarQuadro: (Quadro) -> Unit = {}, val ver: () -> Unit = {}, val largarFoto: () -> Unit = {},
    val outra: () -> Unit = {}, val ligar: (String) -> Unit = {}, val abrirGuia: (String) -> Unit = {}, val baixar: () -> Unit = {}, val apagar: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca(),
)

@Composable
fun TelaPlanta(dados: DadosPlanta, acoes: AcoesPlanta) {
    val pronto = dados.pacote.guardado && dados.aceito
    var maisUma by remember(dados.fotos.size) { mutableStateOf(false) }
    var apagando by rememberSaveable { mutableStateOf(false) }
    val pegar: @Composable ColumnScope.() -> Unit = {
        LadoALado(
            { BotaoCheio(stringResource(R.string.foto_tirar), icone = R.drawable.ic_camera, aoTocar = acoes.tirar) },
            { BotaoContorno(stringResource(R.string.foto_escolher), aoTocar = acoes.escolher) },
        )
    }
    Tela(
        titulo = stringResource(R.string.planta_titulo), aoVoltar = acoes.voltar,
        rodape = when {
            !pronto || dados.olhando -> null
            dados.aEnquadrar != null -> ({ LadoALado({ BotaoCheio(stringResource(R.string.planta_ver), icone = R.drawable.ic_buscar, aoTocar = acoes.ver) }, { BotaoContorno(stringResource(R.string.planta_trocar), aoTocar = acoes.largarFoto) }) })
            dados.vista == null || maisUma -> pegar
            else -> ({
                LadoALado(
                    if (dados.fotos.size < MAIS_FOTOS) ({ BotaoCheio(stringResource(R.string.planta_mais_uma), icone = R.drawable.ic_camera) { maisUma = true } }) else null,
                    { BotaoContorno(stringResource(R.string.planta_outra), aoTocar = acoes.outra) },
                )
            })
        },
        novidade = dados.vista,
    ) {
        when {
            !dados.pacote.guardado -> Oferta(dados.pacote, acoes)
            !dados.aceito -> Aceite(acoes.aceitar)
            dados.aEnquadrar != null && dados.quadro != null -> Enquadrar(dados.aEnquadrar, dados.quadro, acoes.mudarQuadro)
            else -> {
                LembreteDeRiscos(R.string.riscos_planta, alerta = true)
                if (dados.fotos.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dados.fotos.forEachIndexed { i, foto -> Image(foto, stringResource(R.string.planta_foto, i + 1), Modifier.size(84.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop) }
                }
                if (dados.olhando) Trabalhando(stringResource(R.string.planta_olhando))
                dados.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                val vista = dados.vista
                if (vista != null && !dados.olhando) { if (maisUma) Text(stringResource(R.string.planta_mais_uma_texto)); Resposta(vista, acoes) }
                if (vista == null && !dados.olhando) {
                    Text(stringResource(R.string.planta_explica))
                    BotaoLeve(stringResource(R.string.planta_apagar, LocalContext.current.tamanhoLegivel(dados.pacote.pacote.tamanho)), perigo = true) { apagando = true }
                }
            }
        }
    }
    if (apagando) Confirmar(stringResource(R.string.planta_apagar_pergunta), stringResource(R.string.modelo_apagar), { apagando = false }) { apagando = false; acoes.apagar() }
}

@Composable
private fun Oferta(pacote: PacoteNaTela, acoes: AcoesPlanta) = if (pacote.baixa != null) CartaoDeBaixa(pacote.baixa, false, pacote.soWifi, acoes.baixas) else Cartao(stringResource(R.string.planta_oferta)) {
    Text(stringResource(R.string.planta_oferta_texto))
    val tamanho = LocalContext.current.tamanhoLegivel(pacote.pacote.tamanho)
    if (pacote.cabe) BotaoCheio(stringResource(R.string.modelo_baixar, tamanho), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
    else Text(stringResource(R.string.modelo_sem_espaco, tamanho), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Aceite(aoAceitar: () -> Unit) = Cartao(stringResource(R.string.planta_aceite_titulo), Tom.AVISO) {
    listOf(R.string.planta_aceite_comer, R.string.planta_aceite_erra, R.string.planta_aceite_veneno, R.string.planta_aceite_cogumelo).forEach { Marcado(stringResource(it)) }
    BotaoCheio(stringResource(R.string.planta_aceitar), aoTocar = aoAceitar)
}

/** O quadrado que o reconhecedor vai olhar. Quem usa o leitor de tela move por ações e aproxima pela régua. */
@Composable
private fun ColumnScope.Enquadrar(foto: ImageBitmap, quadro: Quadro, aoMudar: (Quadro) -> Unit) {
    val agora by rememberUpdatedState(quadro); val mudar by rememberUpdatedState(aoMudar)
    val nome = stringResource(R.string.planta_quadro)
    val passos = listOf(R.string.planta_mover_esquerda to (-PASSO to 0f), R.string.planta_mover_direita to (PASSO to 0f), R.string.planta_mover_acima to (0f to -PASSO), R.string.planta_mover_abaixo to (0f to PASSO))
        .map { (texto, para) -> CustomAccessibilityAction(stringResource(texto)) { mudar(agora.mover(para.first, para.second)); true } }
    Text(stringResource(R.string.planta_enquadrar), style = MaterialTheme.typography.titleMedium)
    Canvas(
        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.large).semantics { contentDescription = nome; customActions = passos }
            .pointerInput(foto) { detectTransformGestures { onde, arrasto, aumento, _ -> mudar(agora.aproximar(aumento, onde.x / size.width, onde.y / size.height).mover(-arrasto.x / size.width, -arrasto.y / size.height)) } },
    ) {
        val lado = quadro.lado.roundToInt().coerceIn(1, minOf(foto.width, foto.height))
        drawImage(
            foto, IntOffset(quadro.x.roundToInt().coerceIn(0, foto.width - lado), quadro.y.roundToInt().coerceIn(0, foto.height - lado)), IntSize(lado, lado), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium,
        )
    }
    Regua(quadro.perto, stringResource(R.string.planta_perto)) { aoMudar(quadro.comPerto(it)) }
    Fraco(stringResource(R.string.planta_enquadrar_gestos))
}

@Composable
private fun Resposta(vista: PlantaVista, acoes: AcoesPlanta) {
    when (vista.oQue) {
        PlantaVista.OQue.COGUMELO -> { NaoServe(R.string.planta_cogumelo, R.string.planta_cogumelo_texto, Tom.ERRO); BotaoContorno(stringResource(R.string.planta_ligar), icone = R.drawable.ic_ligar) { acoes.ligar(DISQUE_INTOXICACAO) } }
        PlantaVista.OQue.BICHO -> NaoServe(R.string.planta_bicho, R.string.planta_bicho_texto, Tom.AVISO)
        PlantaVista.OQue.OUTRA_COISA -> NaoServe(R.string.planta_outra_coisa, R.string.planta_outra_coisa_texto, Tom.AVISO)
        PlantaVista.OQue.PLANTA -> {
            val primeira = vista.parecidas.first().planta
            // O veneno vem antes do nome: é o que não pode passar.
            if (vista.venenosas.isNotEmpty()) DoVeneno(vista, acoes)
            Nome(vista, primeira)
            if (vista.venenosas.isEmpty()) {
                val parente = vista.parente
                if (parente != null) Cartao(stringResource(R.string.planta_parente_titulo), Tom.ERRO) { Text(stringResource(R.string.planta_parente, parente.naTela())) }
                // Nunca em verde: pareceria que pode comer.
                else Cartao {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_alerta), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.planta_sem_aviso), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (vista.ate != PlantaVista.Ate.ESPECIE || vista.parecidas.size > 1) Parecidas(vista.parecidas)
            Ligacao(stringResource(R.string.planta_guia_coleta)) { acoes.abrirGuia("coleta") }
            Miudo(stringResource(R.string.planta_fontes, vista.venenosas.mapNotNull { it.planta.veneno?.fonte }.ifEmpty { listOf("cit") }.distinct().map { stringResource(FONTES.getValue(it)) }.joinToString("; ")))
        }
    }
}

@Composable
private fun NaoServe(@StringRes titulo: Int, @StringRes texto: Int, tom: Tom) = Cartao(stringResource(titulo), tom) { Text(stringResource(texto)) }

@Composable
private fun Nome(vista: PlantaVista, primeira: Planta) = Cartao(
    when (vista.ate) {
        PlantaVista.Ate.ESPECIE -> stringResource(if (vista.quaseCerta) R.string.planta_quase_certo else R.string.planta_parece)
        PlantaVista.Ate.GENERO -> stringResource(R.string.planta_do_genero, vista.genero!!.first)
        PlantaVista.Ate.FAMILIA -> stringResource(R.string.planta_da_familia, vista.familia!!.first)
        PlantaVista.Ate.NADA -> stringResource(R.string.planta_nao_sei)
    },
) {
    if (vista.ate == PlantaVista.Ate.ESPECIE) {
        Text(primeira.naTela(), style = MaterialTheme.typography.headlineMedium, fontStyle = if (primeira.populares.isEmpty()) FontStyle.Italic else null)
        Fraco(primeira.ciencia())
        primeira.populares.drop(1).take(4).takeIf { it.isNotEmpty() }?.let { Text(stringResource(R.string.planta_tambem, it.joinToString(", "))) }
    } else Text(stringResource(if (vista.ate == PlantaVista.Ate.NADA) R.string.planta_nao_sei_texto else R.string.planta_qual_nao_sei))
}

@Composable
private fun DoVeneno(vista: PlantaVista, acoes: AcoesPlanta) {
    val certa = vista.ate == PlantaVista.Ate.ESPECIE && vista.parecidas.first().planta.veneno != null
    // Quando a espécie é quase certa, as outras só confundiriam. Na dúvida, aparecem as que mais matam primeiro.
    val quais = if (certa) vista.venenosas.filter { it.planta == vista.parecidas.first().planta } else vista.venenosas.sortedByDescending { it.planta.veneno!!.gravidade }.distinctBy { it.planta.veneno }.take(3)
    Cartao(stringResource(if (certa && vista.quaseCerta) R.string.planta_veneno else R.string.planta_veneno_talvez), Tom.ERRO) {
        quais.forEachIndexed { i, (planta, _) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.3f))
            val veneno = planta.veneno!!
            Text("${planta.naTela()}: ${stringResource(GRAVIDADES[veneno.gravidade - 1]).replaceFirstChar(Char::lowercase)}.", style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.planta_veneno_onde, veneno.partes)); Text(stringResource(R.string.planta_veneno_faz, veneno.efeito))
        }
        Text(stringResource(R.string.planta_veneno_nao_coma), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.planta_veneno_alguem))
        BotaoSocorro(stringResource(R.string.planta_ligar)) { acoes.ligar(DISQUE_INTOXICACAO) }
        BotaoContorno(stringResource(R.string.planta_guia_intoxicacao)) { acoes.abrirGuia("intoxicacao") }
    }
}

@Composable
private fun Parecidas(parecidas: List<Parecida>) {
    Parte(stringResource(R.string.planta_parecidas))
    Cartao {
        parecidas.forEach { (planta, chance) ->
            val quanto = (chance * 100).roundToInt().coerceIn(1, 99); val falado = stringResource(R.string.planta_chance_falada, quanto)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(planta.naTela(), style = MaterialTheme.typography.titleMedium, fontStyle = if (planta.populares.isEmpty()) FontStyle.Italic else null)
                    Fraco(planta.ciencia())
                    if (planta.veneno != null) Text(stringResource(R.string.planta_marca_veneno), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                }
                Text(stringResource(R.string.planta_chance, quanto), Modifier.semantics { contentDescription = falado }, style = MaterialTheme.typography.titleMedium)
            }
        }
        Fraco(stringResource(R.string.planta_chance_texto))
    }
}

/** O nome que o povo usa ou, sem ele, o científico. */
private fun Planta.naTela() = populares.firstOrNull()?.replaceFirstChar(Char::uppercase) ?: nome
/** Sem nome popular, o científico já é o título. */
@Composable
private fun Planta.ciencia() = if (populares.isEmpty()) stringResource(R.string.planta_familia, familia) else stringResource(R.string.planta_ciencia, nome, familia)
private operator fun Parecida.component1() = planta
private operator fun Parecida.component2() = chance

private val GRAVIDADES = listOf(R.string.planta_veneno_1, R.string.planta_veneno_2, R.string.planta_veneno_3)
private val FONTES = mapOf("cit" to R.string.planta_fonte_cit, "unifal" to R.string.planta_fonte_unifal, "ufpe" to R.string.planta_fonte_ufpe)
private const val MAIS_FOTOS = 4
private const val PASSO = 0.2f

@Composable
fun UsarPlanta(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val temporaria = remember { FotoTemporaria(contexto.applicationContext) }
    val escopo = rememberCoroutineScope()
    val avisos = lembrarPedidoDeAvisos()
    var aceito by remember { mutableStateOf(servicos.ajustes.aceitouPlantas) }
    var aLer by remember { mutableStateOf<Uri?>(null) }
    var aEnquadrar by remember { mutableStateOf<Bitmap?>(null) }
    var quadro by remember { mutableStateOf<Quadro?>(null) }
    val fotos = remember { mutableStateListOf<Pair<FotoDePlanta, ImageBitmap>>() }
    var olhando by remember { mutableStateOf(false) }
    var vista by remember { mutableStateOf<PlantaVista?>(null) }
    var erro by remember { mutableStateOf<Int?>(null) }
    if (olhando) TelaAcesa()
    BackHandler(aEnquadrar != null) { aEnquadrar = null }

    LaunchedEffect(aLer) {
        val uri = aLer ?: return@LaunchedEffect
        try { temporaria.reduzir(uri).let { quadro = Quadro.doMeio(it.width, it.height); aEnquadrar = it } } catch (motivo: IOException) { Log.w(MARCA, "Foto não lida", motivo); erro = R.string.planta_falhou } finally { temporaria.apagar(); aLer = null }
    }
    fun ver() {
        val foto = aEnquadrar ?: return; val recorte = quadro ?: return
        olhando = true; erro = null; aEnquadrar = null
        escopo.launch {
            try {
                val nova = withContext(Dispatchers.Default) {
                    val pontos = IntArray(foto.width * foto.height).also { foto.getPixels(it, 0, foto.width, 0, 0, foto.width, foto.height) }
                    val l = recorte.lado.toInt().coerceIn(1, minOf(foto.width, foto.height))
                    recorte.recortar(pontos) to Bitmap.createBitmap(foto, recorte.x.toInt().coerceIn(0, foto.width - l), recorte.y.toInt().coerceIn(0, foto.height - l), l, l).asImageBitmap()
                }
                fotos += nova
                vista = servicos.olho.reconhecer(fotos.map { it.first })
            } catch (motivo: CancellationException) { throw motivo
            } catch (motivo: Exception) { // Pacote apagado no meio, memória que não deu: a tela diz que falhou e a pessoa tenta de novo.
                Log.w(MARCA, "Planta não vista", motivo); erro = R.string.planta_falhou; if (fotos.isNotEmpty()) fotos.removeAt(fotos.lastIndex)
            } finally { olhando = false }
        }
    }
    val pegar = lembrarPegarFoto(temporaria, { erro = it }) { erro = null; aLer = it }
    TelaPlanta(
        DadosPlanta(lembrarOlho(), aceito, aEnquadrar?.let { remember(it) { it.asImageBitmap() } }, quadro, fotos.map { it.second }, olhando || aLer != null, vista, erro),
        AcoesPlanta(
            voltar = { if (aEnquadrar != null) aEnquadrar = null else voltar() }, aceitar = { servicos.ajustes.aceitouPlantas = true; aceito = true }, tirar = pegar.tirar, escolher = pegar.escolher,
            mudarQuadro = { quadro = it }, ver = ::ver, largarFoto = { aEnquadrar = null }, outra = { fotos.clear(); vista = null; erro = null }, ligar = contexto::discar, abrirGuia = { abrir("${Rota.GUIA}/$it") },
            baixar = { avisos(); servicos.downloads.pedir(listOf(PacoteDePlantas.ATUAL)) }, apagar = { servicos.escopo.launch { servicos.armazenamento.apagar(PacoteDePlantas.CAMINHO) } }, baixas = servicos.acoesDeBaixa(),
        ),
    )
}

/** O pacote das plantas: se já está no celular, se está vindo e se cabe. */
@Composable
private fun lembrarOlho(): PacoteNaTela {
    val servicos = LocalContext.current.servicos
    val achado by servicos.olho.arquivo.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val livre by produceState(Long.MAX_VALUE, achado) { value = servicos.armazenamento.livre() }
    val pacote = PacoteDePlantas.ATUAL
    return PacoteNaTela(pacote, achado.arquivo != null || !achado.procurou, fila.firstOrNull { it.pacote.id == pacote.id }, livre > pacote.tamanho * 2, soWifi)
}

private const val MARCA = "BornalPlanta"
