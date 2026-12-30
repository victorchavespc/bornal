package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A foto passa pela área temporária só enquanto é lida pela IA ou guardada no cofre. */
internal class FotoTemporaria(private val contexto: Context) {
    private val arquivo: File get() = RaizSegura(File(contexto.cacheDir, "fotos").apply { mkdirs() }).resolver("foto.jpg")

    fun endereco(): Uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", arquivo)
    fun apagar() { arquivo.delete() }

    /** Reduzida: a IA não enxerga mais que isso, e a foto inteira não cabe na memória junto com o modelo. */
    suspend fun reduzir(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contexto.contentResolver, uri)) { decodificador, info, _ ->
            decodificador.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maior = maxOf(info.size.width, info.size.height)
            if (maior > LADO_DA_FOTO) decodificador.setTargetSize((info.size.width * LADO_DA_FOTO / maior).coerceAtLeast(1), (info.size.height * LADO_DA_FOTO / maior).coerceAtLeast(1))
        }
    }
}

class PegarFoto(val tirar: () -> Unit, val escolher: () -> Unit)

/** Tirar com o app de câmera do celular ou escolher uma já tirada. [aoErro] recebe o que dizer, ou nulo quando a pessoa tenta de novo. */
@Composable
internal fun lembrarPegarFoto(temporaria: FotoTemporaria, aoErro: (Int?) -> Unit, aoTer: (Uri) -> Unit): PegarFoto {
    val contexto = LocalContext.current
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tirou -> if (tirou) aoTer(temporaria.endereco()) else temporaria.apagar() }
    fun tirar() { aoErro(null); if (runCatching { camera.launch(temporaria.endereco()) }.isFailure) aoErro(R.string.foto_sem_camera) }
    // O Android exige a permissão até para abrir o app de câmera, porque o Bornal também lê códigos QR.
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sim -> if (sim) tirar() else aoErro(R.string.foto_sem_permissao) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) aoTer(uri) }
    return PegarFoto(
        tirar = { if (contexto.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) tirar() else pedirCamera.launch(Manifest.permission.CAMERA) },
        escolher = { aoErro(null); galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

private const val LADO_DA_FOTO = 1_536
