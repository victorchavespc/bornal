package io.github.victorchavespc.bornal.ui

import android.util.Log
import android.util.Size
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CancellationException

/** Câmera que só procura códigos QR. Nenhuma imagem é guardada. Peça a permissão antes. */
@Composable
fun LeitorDeQr(modifier: Modifier = Modifier, aoFalhar: () -> Unit = {}, aoLer: (String) -> Unit) {
    val contexto = LocalContext.current
    val dono = LocalLifecycleOwner.current
    var pedido by remember { mutableStateOf<SurfaceRequest?>(null) }
    val leu by rememberUpdatedState(aoLer)
    val falhou by rememberUpdatedState(aoFalhar)
    LaunchedEffect(dono) {
        val fila = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val vista = Preview.Builder().build().apply { setSurfaceProvider { pedido = it } }
        val tamanho = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        val analise = ImageAnalysis.Builder().setResolutionSelector(tamanho).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().apply {
            setAnalyzer(fila.executor) { imagem ->
                imagem.use {
                    val plano = it.planes[0]
                    val bytes = ByteArray(plano.buffer.remaining()).also(plano.buffer::get)
                    acharQr(bytes, plano.rowStride, it.width, it.height)?.let { texto -> contexto.mainExecutor.execute { leu(texto) } }
                }
            }
        }
        var camera: ProcessCameraProvider? = null
        try {
            camera = ProcessCameraProvider.awaitInstance(contexto)
            camera.bindToLifecycle(dono, CameraSelector.DEFAULT_BACK_CAMERA, vista, analise)
            awaitCancellation()
        } catch (erro: CancellationException) {
            throw erro
        } catch (erro: Exception) {
            // Câmera ausente, em uso por outro app ou travada: sobra colar o código.
            Log.w("BornalQr", "Câmera não abriu", erro)
            falhou()
        } finally {
            camera?.unbind(vista, analise)
            fila.close()
        }
    }
    pedido?.let { CameraXViewfinder(it, modifier) }
}

/** [brilho]: um byte por ponto, com [passo] bytes por linha. Nulo se não houver código legível. */
internal fun acharQr(brilho: ByteArray, passo: Int, largura: Int, altura: Int): String? = try {
    // A última linha pode vir sem a sobra do fim.
    val inteiro = if (brilho.size >= passo * altura) brilho else brilho.copyOf(passo * altura)
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(inteiro, passo, altura, 0, 0, largura, altura, false))), mapOf(DecodeHintType.TRY_HARDER to true)).text
} catch (_: ReaderException) {
    null
}
