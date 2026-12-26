package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.rememberScrollable2DState
import androidx.compose.foundation.gestures.scrollable2D
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * O aumento de uma folha ou de uma figura: com dois dedos, com dois toques e, já aumentada, arrastando para qualquer lado.
 * Com uma mão só, dois toques sem soltar o segundo: o polegar para baixo aproxima, e para cima afasta.
 * O ponto que está debaixo dos dedos continua debaixo deles. Só o desenho estica: nada é medido nem desenhado de novo a cada passo.
 *
 * Com [lista], são folhas uma embaixo da outra: para o lado a folha anda, e para baixo quem rola é a lista.
 * Sem ela, é uma figura só, de [proporcao] igual à largura dividida pela altura, que começa inteira na tela.
 */
@Stable
class Lupa(private val lista: ScrollableState? = null, private val proporcao: Float? = null) {
    var escala by mutableFloatStateOf(1f)
        private set
    /** Onde está na tela o canto de cima, à esquerda, do que foi aumentado. */
    var canto by mutableStateOf(Offset.Zero)
        private set
    private var tela = Size.Zero
    /** O tamanho da figura na tela sem aumento. */
    private var figura = Size.Zero
    /** Quanto falta para a figura ocupar a largura. Numa figura comprida, é muito. */
    private val ateALargura get() = if (figura.width > 0f) tela.width / figura.width else 1f
    private val maior get() = maxOf(MAIOR, ateALargura * 3)
    internal var andando: Job? = null

    internal fun coube(nova: Size) {
        val primeira = tela == Size.Zero
        tela = nova
        figura = if (proporcao == null) nova else if (nova.width > nova.height * proporcao) Size(nova.height * proporcao, nova.height) else Size(nova.width, nova.width / proporcao)
        // Figura comprida, inteira na tela, seria uma tira sem leitura: já abre na largura, pelo começo.
        if (primeira && ateALargura > COMPRIDA) mexer(ateALargura, Offset(nova.width / 2, 0f)) else mexer(escala, Offset.Zero)
    }

    /** Leva a escala a [desejada] em volta de [centro] e acompanha o [arrasto]. Devolve quanto do arrasto serviu. */
    internal fun mexer(desejada: Float, centro: Offset, arrasto: Offset = Offset.Zero): Offset {
        val antes = canto
        val nova = desejada.coerceIn(1f, maior)
        val alvo = centro + arrasto - (centro - canto) * (nova / escala)
        escala = nova
        canto = Offset(preso(alvo.x, tela.width, figura.width), if (lista == null) preso(alvo.y, tela.height, figura.height) else 0f)
        val rolou = lista?.run { -dispatchRawDelta(-alvo.y / nova) * nova } ?: (canto.y - antes.y)
        return Offset(canto.x - antes.x, rolou)
    }

    /** O que é menor que a tela fica no meio dela; o que é maior nunca deixa um vão. */
    private fun preso(alvo: Float, tela: Float, figura: Float): Float {
        val sobra = escala * figura - tela
        if (sobra <= 0f) return (tela - tela * escala) / 2
        val comeco = -escala * (tela - figura) / 2
        return alvo.coerceIn(comeco - sobra, comeco)
    }

    /** Traz para o meio da tela o que está a esta [parte] da largura. */
    internal fun mirar(parte: Float) { mexer(escala, Offset.Zero, Offset(tela.width * (0.5f - parte * escala) - canto.x, 0f)) }

    /** Dois toques aumentam onde a pessoa tocou. Mais dois, e volta a caber na tela. */
    internal suspend fun alternar(onde: Offset) {
        val alvo = if (escala > 1f) 1f else maxOf(DOIS_TOQUES, ateALargura)
        animate(escala, alvo, animationSpec = tween(300, easing = DESLIZAR)) { valor, _ -> mexer(valor, onde) }
    }

    internal fun GraphicsLayerScope.esticar() {
        transformOrigin = TransformOrigin(0f, 0f); scaleX = escala; scaleY = escala; translationX = canto.x; translationY = canto.y
    }

    private companion object {
        const val MAIOR = 8f
        const val DOIS_TOQUES = 2.4f
        const val COMPRIDA = 1.5f
    }
}

/** Onde os dedos mexem na [lupa]. */
@Composable
fun Modifier.comLupa(lupa: Lupa): Modifier {
    val escopo = rememberCoroutineScope()
    val aumentada by remember(lupa) { derivedStateOf { lupa.escala > 1f } }
    val arrastar = rememberScrollable2DState { lupa.mexer(lupa.escala, Offset.Zero, it) }
    return clipToBounds().onSizeChanged { lupa.coube(it.toSize()) }
        .pointerInput(lupa) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                lupa.andando?.cancel()
                // Vê os dedos antes da lista. Depois que o segundo encosta, o gesto é todo da lupa, mesmo que um deles saia antes.
                var beliscou = false
                do {
                    val evento = awaitPointerEvent(PointerEventPass.Initial)
                    beliscou = beliscou || evento.changes.count { it.pressed } > 1
                    if (beliscou) {
                        val centro = evento.calculateCentroid(useCurrent = false)
                        if (centro.isSpecified) lupa.mexer(lupa.escala * evento.calculateZoom(), centro, evento.calculatePan())
                        evento.changes.forEach { it.consume() }
                    }
                } while (evento.changes.any { it.pressed })
            }
        }
        .pointerInput(lupa) { awaitEachGesture { segundoToque(lupa) { onde -> lupa.andando = escopo.launch { lupa.alternar(onde) } } } }
        .scrollable2D(arrastar, enabled = aumentada)
}

private suspend fun AwaitPointerEventScope.segundoToque(lupa: Lupa, alternar: (Offset) -> Unit) {
    awaitFirstDown()
    val solto = waitForUpOrCancellation() ?: return
    val segundo = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
        var dedo: PointerInputChange
        do dedo = awaitFirstDown(pass = PointerEventPass.Initial) while (dedo.uptimeMillis - solto.uptimeMillis < viewConfiguration.doubleTapMinTimeMillis)
        dedo
    } ?: return
    val antes = lupa.escala
    var andou = false
    while (true) {
        val evento = awaitPointerEvent(PointerEventPass.Initial)
        val dedo = evento.changes.singleOrNull() ?: return
        val desceu = dedo.position.y - segundo.position.y
        andou = andou || abs(desceu) > viewConfiguration.touchSlop
        if (andou) lupa.mexer(antes * 2f.pow(desceu / DOBRAR.toPx()), segundo.position)
        dedo.consume()
        if (!dedo.pressed) { if (!andou) alternar(segundo.position); return }
    }
}

/** Quanto o polegar desce para dobrar o tamanho. */
private val DOBRAR = 100.dp

/** A lista por baixo da [lupa]: aumentada, cabe menos folha de cada vez, e ela mede só a altura que aparece. */
fun Modifier.listaNaLupa(lupa: Lupa): Modifier = layout { lista, limites ->
    val peca = lista.measure(Constraints.fixed(limites.maxWidth, ceil(limites.maxHeight / lupa.escala).toInt()))
    layout(limites.maxWidth, limites.maxHeight) { peca.placeWithLayer(0, 0) { lupa.run { esticar() } } }
}
