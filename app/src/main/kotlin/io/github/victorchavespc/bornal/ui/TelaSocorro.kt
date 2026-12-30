package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Opcao
import io.github.victorchavespc.bornal.nucleo.Situacao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.math.abs

@StringRes
private fun servico(numero: String): Int? = when (numero) {
    "192" -> R.string.servico_192
    "193" -> R.string.servico_193
    "190" -> R.string.servico_190
    "199" -> R.string.servico_199
    "188" -> R.string.servico_188
    else -> null
}

/** "192 SAMU", com o nome do serviço de cada número. */
@Composable
fun ligarPara(numero: String): String = servico(numero)?.let { stringResource(R.string.ligar_servico, numero, stringResource(it)) } ?: stringResource(R.string.ligar_numero, numero)

@Composable
fun TelaSocorro(situacoes: List<Situacao>, aoVoltar: () -> Unit, aoLigar: (String) -> Unit, aoRcp: () -> Unit, aoOutroPais: () -> Unit, aoSinal: (() -> Unit)? = null, aoEscolher: (Int) -> Unit) =
    cabemDuas().let { duas ->
        Tela(titulo = stringResource(R.string.socorro_titulo), aoVoltar = aoVoltar, largura = if (duas) LARGURA_LARGA else LARGURA_MAXIMA) {
            val telefones: @Composable () -> Unit = {
                listOf(listOf("192", "193"), listOf("190", "199")).forEach { par ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { par.forEach { numero -> BotaoDeNumero(numero, Modifier.weight(1f)) { aoLigar(numero) } } }
                }
            }
            val situacao: @Composable () -> Unit = {
                Text(stringResource(R.string.socorro_pergunta), Modifier.padding(start = 2.dp, top = if (duas) 0.dp else 12.dp), style = MaterialTheme.typography.headlineMedium)
                Escolha(stringResource(R.string.socorro_rcp), destaque = true, icone = R.drawable.ic_rcp, aoTocar = aoRcp)
                Grupo { situacoes.forEachIndexed { i, situacao -> Escolha(situacao.titulo) { aoEscolher(i) } } }
            }
            val outros: @Composable () -> Unit = {
                // Só com o celular desbloqueado: o pedido leva a posição.
                if (aoSinal != null) BotaoContorno(stringResource(R.string.socorro_sem_sinal), icone = R.drawable.ic_sinal, aoTocar = aoSinal)
                BotaoContorno(stringResource(R.string.socorro_outro_pais), icone = R.drawable.ic_mundo, aoTocar = aoOutroPais)
            }
            if (duas) EmDuas({ telefones(); outros() }, { situacao() }, parteDaPrimeira = 0.42f) else { telefones(); situacao(); outros() }
        }
    }

/** O número grande, para reconhecer sem ler o resto. */
@Composable
private fun BotaoDeNumero(numero: String, modifier: Modifier, aoTocar: () -> Unit) {
    val cores = LocalCorDeSocorro.current
    Button(aoTocar, FORMA_DO_BOTAO_GRANDE, modifier.heightIn(min = 88.dp), colors = ButtonDefaults.buttonColors(cores.fundo, cores.frente), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(numero, style = MaterialTheme.typography.displaySmall)
            servico(numero)?.let { Text(stringResource(it), style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
fun TelaOpcoes(situacao: Situacao, aoVoltar: () -> Unit, aoEscolher: (Opcao) -> Unit) = Tela(titulo = situacao.titulo, aoVoltar = aoVoltar) {
    Grupo { situacao.opcoes.forEach { opcao -> Escolha(opcao.rotulo) { aoEscolher(opcao) } } }
}

/** Alvo grande, para mão trêmula ou suja. */
@Composable
private fun Escolha(texto: String, destaque: Boolean = false, @DrawableRes icone: Int? = null, aoTocar: () -> Unit) = Surface(
    onClick = aoTocar, shape = if (destaque) MaterialTheme.shapes.large else formaDaLinha, modifier = Modifier.fillMaxWidth(),
    color = if (destaque) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
    contentColor = if (destaque) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
) {
    Row(Modifier.heightIn(min = 68.dp).padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) Icon(painterResource(icone), null, Modifier.padding(end = 14.dp).size(32.dp))
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Icon(painterResource(R.drawable.ic_abrir), null, Modifier.padding(start = 6.dp).size(26.dp))
    }
}

data class EstadoPassos(
    val passo: Int,
    /** Nulo quando o aparelho não tem voz em português sem internet. */
    val voz: Boolean?,
    /** Nulo quando o aparelho não reconhece fala sem internet. */
    val escuta: Boolean?,
    val avisoEscuta: Boolean = false,
)

data class AcoesPassos(
    val voltar: () -> Unit = {}, val irPara: (Int) -> Unit = {}, val ligar: (String) -> Unit = {}, val guia: () -> Unit = {},
    val rcp: (() -> Unit)? = null, val soro: (() -> Unit)? = null, val mudarVoz: () -> Unit = {}, val mudarEscuta: () -> Unit = {},
)

/** Um passo por vez, com letra grande. Avança tocando no lado direito, arrastando, pelo botão ou por voz; no lado esquerdo, volta. O volume continua sendo volume. */
@Composable
fun TelaPassos(guia: Guia, estado: EstadoPassos, acoes: AcoesPassos) = Moldura(
    titulo = guia.titulo, aoVoltar = acoes.voltar,
    acoes = {
        if (estado.escuta != null) BotaoRedondo(R.drawable.ic_microfone, stringResource(if (estado.escuta) R.string.passos_escuta_desligar else R.string.passos_escuta_ligar), ligado = estado.escuta, aoTocar = acoes.mudarEscuta)
        if (estado.voz != null) BotaoRedondo(if (estado.voz) R.drawable.ic_voz else R.drawable.ic_voz_desligada, stringResource(if (estado.voz) R.string.passos_calar else R.string.ler_em_voz_alta), ligado = estado.voz, aoTocar = acoes.mudarVoz)
    },
    rodape = {
        val ultimo = estado.passo == guia.passos.lastIndex
        guia.ligar?.let { numero -> BotaoSocorro(ligarPara(numero)) { acoes.ligar(numero) } }
        val seguir: @Composable (Modifier) -> Unit = {
            if (ultimo) GrandeBotao(stringResource(R.string.passos_guia), it, aoTocar = acoes.guia) else GrandeBotao(stringResource(R.string.passos_proximo), it) { acoes.irPara(estado.passo + 1) }
        }
        val anterior: @Composable (Modifier) -> Unit = { GrandeBotao(stringResource(R.string.passos_anterior), it, estado.passo > 0, cheio = false) { acoes.irPara(estado.passo - 1) } }
        if (LocalNaColuna.current && LocalDensity.current.fontScale > 1.3f) { seguir(Modifier.fillMaxWidth()); anterior(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { anterior(Modifier.weight(1f)); seguir(Modifier.weight(1f)) }
    },
) {
    val paraOLado = { lado: Int -> (estado.passo + lado).takeIf { it in guia.passos.indices }?.let(acoes.irPara); Unit }
    // O contador tem a largura do passo mais largo, para não pular de lugar quando um deles não tem gravura.
    val folgada = cabemDuas() && guia.passos.indices.any { guia.figura(it) != null }
    Column(Modifier.fillMaxSize().arrastarParaOsLados(paraOLado).tocarNosLados(paraOLado), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = if (folgada) LARGURA_LARGA else LARGURA_MAXIMA).fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Pontos(estado.passo + 1, guia.passos.size)
            Text(stringResource(R.string.passos_conta, estado.passo + 1, guia.passos.size), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Folhas(guia.passos.size, estado.passo, acoes.irPara, Modifier.weight(1f)) { i ->
            val rolagem = rememberScrollState()
            Column(Modifier.fillMaxSize().veuNoPe(MaterialTheme.colorScheme.background, rolagem::resta).verticalScroll(rolagem), horizontalAlignment = Alignment.CenterHorizontally) {
                val figura = guia.figura(i)
                val duas = figura != null && folgada
                val dizer: @Composable () -> Unit = {
                    Text(guia.passos[i].comTelefoneInteiro(), Modifier.semantics { if (i == estado.passo) liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.run { if (telaCurta()) headlineMedium else if (telaLarga()) displaySmall else headlineLarge })
                    guia.explicacao(i)?.let { Text(it.comTelefoneInteiro(), style = MaterialTheme.typography.run { if (telaLarga()) headlineSmall else titleMedium }, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    // O ritmo vem antes da gravura: em tela curta, é ela que fica para rolar.
                    acoes.rcp?.let { BotaoCheio(stringResource(R.string.passos_ritmo), icone = R.drawable.ic_rcp, aoTocar = it) }
                }
                Column(Modifier.widthIn(max = if (folgada) LARGURA_LARGA else LARGURA_MAXIMA).fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (duas) EmDuas({ dizer() }, { Quadro(figura, guia.tema.papel, ate = 560.dp) }, entre = 14.dp) else { dizer(); figura?.let { Quadro(it, guia.tema.papel) } }
                    acoes.soro?.let { BotaoContorno(stringResource(R.string.soro_titulo), icone = R.drawable.ic_soro, aoTocar = it) }
                    Miudo(stringResource(if (estado.escuta == true) R.string.passos_dica_voz else R.string.passos_dica), if (estado.escuta == true) R.drawable.ic_microfone else R.drawable.ic_info)
                    if (estado.avisoEscuta) Text(stringResource(R.string.passos_escuta_falhou), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/**
 * Um toque no terço esquerdo da tela volta; no resto, avança. Botão, gravura que se toca e rolagem ficam com o toque deles.
 * O leitor de tela não passa por aqui: usa os botões Anterior e Próximo.
 */
@Composable
internal fun Modifier.tocarNosLados(aoTocar: (Int) -> Unit): Modifier {
    val tocar by rememberUpdatedState(aoTocar)
    return pointerInput(Unit) { detectTapGestures { onde -> tocar(if (onde.x < size.width / 3f) -1 else 1) } }
}

/** O arrasto que a folha não pegou, por ainda estar virando, vale um passo para o lado de sempre. */
@Composable
private fun Modifier.arrastarParaOsLados(aoArrastar: (Int) -> Unit): Modifier {
    val arrastar by rememberUpdatedState(aoArrastar)
    return pointerInput(Unit) {
        var andou = 0f
        detectHorizontalDragGestures(onDragStart = { andou = 0f }, onDragEnd = { if (abs(andou) > 48.dp.toPx()) arrastar(if (andou > 0) -1 else 1) }) { mudou, quanto -> mudou.consume(); andou += quanto }
    }
}

/**
 * Folhas lado a lado. Quem manda é [atual]; o dedo também vira a folha, e o celular confirma com um toque leve.
 * Enquanto a folha vira sozinha, o dedo não a agarra: agarrada, ela engolia o toque seguinte de quem tem pressa. O gesto fica com [tocarNosLados] e [arrastarParaOsLados].
 */
@Composable
private fun Folhas(quantas: Int, atual: Int, aoVirar: (Int) -> Unit, modifier: Modifier, folha: @Composable (Int) -> Unit) {
    val estado = rememberPagerState(atual) { quantas }
    val toque = LocalHapticFeedback.current
    val agora by rememberUpdatedState(atual); val virar by rememberUpdatedState(aoVirar)
    // A folha em que as páginas estão paradas; -1 no meio do caminho, porque quem vai e volta depressa pede de novo a folha de onde saiu.
    var parada by remember { mutableIntStateOf(atual) }
    LaunchedEffect(atual) {
        var chegou = estado.currentPage == atual && estado.currentPageOffsetFraction == 0f
        if (!chegou) { parada = -1; toque.performHapticFeedback(HapticFeedbackType.SegmentTick) }
        // O passo pode mudar pela voz com o dedo ainda na folha, e o dedo tem preferência: tenta de novo, para o texto não ficar num passo e a conta em outro.
        while (!chegou) chegou = try {
            estado.animateScrollToPage(atual, animationSpec = tween(320, easing = DESLIZAR)); true
        } catch (_: CancellationException) { ensureActive(); withFrameNanos {}; false }
        parada = atual
    }
    LaunchedEffect(estado) { snapshotFlow { estado.settledPage }.collect { if (parada == agora && it != agora) { parada = it; virar(it) } } }
    HorizontalPager(estado, modifier, userScrollEnabled = parada == atual, key = { it }) { folha(it) }
}
