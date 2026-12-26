package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.core.graphics.createBitmap
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** O que muda de tamanho em resposta a um toque cresce ou recolhe no lugar, empurrando com calma o que vem embaixo. */
fun Modifier.acomoda(): Modifier = animateContentSize(tween(340, easing = DESLIZAR))

/** O que acabou de chegar à tela sobe um pouco e ganha cor, em vez de surgir de repente. Repete quando [chave] muda. */
@Composable
fun Modifier.chega(chave: Any? = Unit): Modifier {
    val parte = remember(chave) { Animatable(0f) }
    LaunchedEffect(parte) { parte.animateTo(1f, tween(340, easing = DESLIZAR)) }
    return graphicsLayer { alpha = parte.value; translationY = (1f - parte.value) * 18.dp.toPx() }
}

/**
 * Troca de aparência: as cores novas se abrem em roda a partir de onde a pessoa tocou, por baixo de uma foto da tela de antes.
 * Sem isso, do preto para o branco seria um clarão.
 */
@Stable
class RodaDeCores(private val escopo: CoroutineScope, private val fotografar: suspend () -> ImageBitmap?) {
    private var antes by mutableStateOf<ImageBitmap?>(null)
    private var centro = Offset.Zero
    private val parte = Animatable(0f)
    private var andando = false

    fun trocar(onde: Offset, mudar: () -> Unit) {
        // Quem toca depressa em várias quer ver a última, não a fila delas.
        if (andando) { mudar(); return }
        andando = true
        escopo.launch {
            try {
                val foto = withTimeoutOrNull(FOTO_DEMORADA) { fotografar() }
                if (foto != null) { parte.snapTo(0f); centro = onde; antes = foto }
                mudar()
                // As cores novas se montam atrás da foto; a roda só abre com elas prontas.
                if (foto != null) { repeat(QUADROS_DE_FOLGA) { withFrameNanos { } }; parte.animateTo(1f, tween(620, easing = ABRIR_A_RODA)) }
            } finally { antes = null; andando = false }
        }
    }

    /** Vai na raiz da janela, por cima de tudo. */
    val desenho: Modifier = Modifier.drawWithContent {
        drawContent()
        val foto = antes ?: return@drawWithContent
        val raio = parte.value * hypot(maxOf(centro.x, size.width - centro.x), maxOf(centro.y, size.height - centro.y))
        clipPath(Path().apply { addOval(Rect(centro, raio)) }, ClipOp.Difference) { drawImage(foto, dstSize = size.toIntSize()) }
    }

    private companion object {
        /** Milissegundos. Sem a foto a tempo, as cores mudam na hora. */
        const val FOTO_DEMORADA = 200L
        const val QUADROS_DE_FOLGA = 3
        val ABRIR_A_RODA = CubicBezierEasing(0.35f, 0.1f, 0.35f, 1f)
    }
}

/** Nula onde não há janela para fotografar: as cores mudam na hora. */
val LocalRodaDeCores = staticCompositionLocalOf<RodaDeCores?> { null }

/** O que a janela mostra agora, ou nulo se ela ainda não se pintou. */
suspend fun Window.fotografar(): ImageBitmap? = suspendCancellableCoroutine { espera ->
    val (largura, altura) = decorView.width to decorView.height
    if (largura <= 0 || altura <= 0) { espera.resume(null); return@suspendCancellableCoroutine }
    val foto = createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(this, foto, { resposta -> if (espera.isActive) espera.resume(foto.takeIf { resposta == PixelCopy.SUCCESS }?.asImageBitmap()) }, Handler(Looper.getMainLooper()))
    } catch (_: IllegalArgumentException) {
        // A janela perdeu a superfície entre o toque e a foto.
        espera.resume(null)
    }
}
