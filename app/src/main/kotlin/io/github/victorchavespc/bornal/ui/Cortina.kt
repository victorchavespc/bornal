package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.toIntSize
import androidx.core.graphics.createBitmap
import io.github.victorchavespc.bornal.mapa.MesaDoMapa
import io.github.victorchavespc.bornal.mapa.RetratoDoMapa
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition

/**
 * Cobre o mapa vivo com o retrato dele. O mapa é pintado numa folha atrás da janela, que não acompanha as passagens entre telas e demora a nascer:
 * sem isto, ele sumia de repente ao sair da aba e voltava vazio, para se pintar de novo.
 * [aberto] é o retrato com que a tela abriu, [camera] diz para onde o mapa vivo olha, [coberto] se o MapLibre ainda o esconde atrás da cor lisa com que abre, e [fotografar] entrega, um instante depois, o que ele mostra.
 */
internal class CortinaDoMapa(
    private val mesa: MesaDoMapa, aberto: RetratoDoMapa?, private val camera: () -> CameraPosition?, private val coberto: () -> Boolean, private val fotografar: ((ImageBitmap) -> Unit) -> Unit,
) {
    /** O que o mapa vivo mostra: o retrato de outro desenho, ou sem o marcador que a pessoa acabou de pôr, não serve. */
    var estilo = 0
    var conteudo = 0
    private var retrato by mutableStateOf(aberto)
    private var forca by mutableFloatStateOf(if (aberto == null) 0f else 1f)
    /** A tela está parada na frente da pessoa: já chegou e ainda não começou a sair. */
    private var emUso by mutableStateOf(false)
    /** O último quadro do mapa vivo saiu com tudo o que ele tinha a mostrar. */
    private var inteiro by mutableStateOf(false)
    private var escondido = false
    private var quieto = false
    private val descansos = Channel<Unit>(Channel.CONFLATED)

    fun pintou(completo: Boolean) { inteiro = completo }
    fun andou() { quieto = false }
    fun descansou() { quieto = true; descansos.trySend(Unit) }

    /** Quem arrasta quer o mapa vivo, pronto ou não. */
    fun arrastou() { forca = 0f }

    fun chegou() { escondido = false; emUso = true }

    /** Diz se o mapa saiu andando: nesse caso ninguém ficou sabendo onde ele parou. */
    fun saiu(): Boolean {
        emUso = false
        when {
            // Tirado agora, chegaria um ou dois quadros atrasado, e o mapa piscaria: o retrato novo fica só para a volta.
            serve() -> forca = 1f
            inteiro -> { mesa.retrato = null; retratar() }
            else -> mesa.retrato = null
        }
        return !quieto
    }

    /** O app foi para trás de outro. A folha some, e na volta o mapa se pinta de novo. */
    fun sumiu() { escondido = true; inteiro = false; if (serve()) forca = 1f }

    /** Montar o mapa vivo trava a passagem entre telas. Com o retrato à vista, ele pode esperar ela acabar. */
    suspend fun esperarChegada() { if (forca > 0f) snapshotFlow { emUso }.first { it } }

    /** Abre a cortina quando o mapa vivo está pronto e tira um retrato novo sempre que ele para. */
    suspend fun cuidar() = coroutineScope {
        launch {
            var ultimo = -ENTRE_RETRATOS
            for (parada in descansos) {
                delay(ANTES_DO_RETRATO)
                snapshotFlow { emUso && forca == 0f }.first { it }
                val agora = SystemClock.elapsedRealtime()
                // Com o GPS ligado o mapa "descansa" a cada segundo: parado no mesmo lugar, o retrato de há pouco serve.
                if (!quieto || serve() && agora - ultimo < ENTRE_RETRATOS) continue
                ultimo = agora
                retratar()
            }
        }
        snapshotFlow { emUso }.collectLatest { if (it && forca > 0f) abrir() }
    }

    private suspend fun abrir() {
        withTimeoutOrNull(MAPA_DEMORADO) { do { snapshotFlow { inteiro }.first { it }; delay(NOMES_APARECENDO) } while (!inteiro) }
        // A cor lisa só sai no terceiro quadro inteiro: num celular lento, abrir antes trocaria o mapa por nada.
        while (forca > 0f && coberto()) delay(DESCOBRINDO)
        // Uma vez aberta, ou de saída, ela não volta por causa de um quadro atrasado.
        animate(forca, 0f, animationSpec = tween(140)) { valor, _ -> if (emUso && forca > 0f) forca = valor }
    }

    private fun serve() = retrato?.let { it.estilo == estilo && it.conteudo == conteudo && it.camera.igual(camera()) } == true

    private fun retratar() {
        val onde = camera() ?: return
        val (desenho, dentro) = estilo to conteudo
        fotografar { figura -> RetratoDoMapa(figura, onde, desenho, dentro).let { mesa.retrato = it; retrato = it }; if (escondido) forca = 1f }
    }

    /** De outro tamanho, como depois de virar o celular, o retrato sairia esticado. */
    fun DrawScope.pintar() { retrato?.figura?.takeIf { forca > 0f && it.width == size.toIntSize().width && it.height == size.toIntSize().height }?.let { drawImage(it, alpha = forca) } }

    private companion object {
        /** Milissegundos: até o retrato, depois que o mapa para; entre dois do mesmo lugar; até os nomes acabarem de aparecer; e o mais que se espera o mapa vivo; e entre uma olhada e outra na cor lisa. */
        const val ANTES_DO_RETRATO = 800L
        const val ENTRE_RETRATOS = 15_000L
        const val NOMES_APARECENDO = 350L
        const val MAPA_DEMORADO = 2_500L
        const val DESCOBRINDO = 50L
    }
}

/** A câmera refeita pelo mapa vem com os números arredondados. */
private fun CameraPosition.igual(outra: CameraPosition?): Boolean {
    val a = target ?: return false; val b = outra?.target ?: return false
    return abs(a.latitude - b.latitude) < 1e-6 && abs(a.longitude - b.longitude) < 1e-6 && abs(zoom - outra.zoom) < 1e-3 && abs(tilt - outra.tilt) < 0.1 && abs(bearing - outra.bearing) < 0.1 &&
        (0..3).all { abs((padding?.getOrNull(it) ?: 0.0) - (outra.padding?.getOrNull(it) ?: 0.0)) < 1 }
}

/** Fica por cima do mapa vivo sem receber toques: eles passam para ele. */
@Composable
internal fun Cortina(cortina: CortinaDoMapa, modifier: Modifier = Modifier) {
    LaunchedEffect(cortina) { cortina.cuidar() }
    Spacer(modifier.drawBehind { with(cortina) { pintar() } })
}

/** Copia o que a folha do mapa mostra. Só a entrega é na linha da tela. */
internal fun SurfaceView.fotografar(entregar: (ImageBitmap) -> Unit) {
    if (width <= 0 || height <= 0 || !holder.surface.isValid) return
    val pedido = PixelCopy.Request.Builder.ofSurface(this).setDestinationBitmap(createBitmap(width, height, Bitmap.Config.RGB_565)).build()
    PixelCopy.request(pedido, Dispatchers.Default.asExecutor()) { resposta ->
        if (resposta.status != PixelCopy.SUCCESS) return@request
        val copia = resposta.bitmap
        // Já na memória da placa de vídeo, o primeiro quadro da volta não espera a figura subir.
        val figura = copia.copy(Bitmap.Config.HARDWARE, false)?.also { copia.recycle() } ?: copia
        context.mainExecutor.execute { entregar(figura.asImageBitmap()) }
    }
}
