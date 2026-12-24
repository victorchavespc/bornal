package io.github.victorchavespc.bornal.farol

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.servicos
import java.io.File
import java.io.FileNotFoundException

/** Empresta um arquivo do índice a outro app, só para leitura e só ao que a pessoa escolheu na lista de envio. */
class Entregador : ContentProvider() {
    override fun onCreate() = true

    private fun arquivo(uri: Uri): File = try {
        context!!.servicos.armazenamento.estado.value?.pasta?.paraEntregar(uri.path.orEmpty().removePrefix("/")) ?: throw FileNotFoundException()
    } catch (_: SecurityException) {
        throw FileNotFoundException()
    }

    override fun openFile(uri: Uri, modo: String): ParcelFileDescriptor {
        if (modo != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(arquivo(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, colunas: Array<out String>?, onde: String?, valores: Array<out String>?, ordem: String?): Cursor {
        val pedidas = colunas?.filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE } ?: listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val arquivo = arquivo(uri)
        return MatrixCursor(pedidas.toTypedArray()).apply { addRow(pedidas.map { if (it == OpenableColumns.SIZE) arquivo.length() else nome(arquivo) }) }
    }

    private fun nome(arquivo: File) = if (arquivo.name == PastaBornal.INSTALADOR) "Bornal.apk" else arquivo.name

    override fun getType(uri: Uri): String = if (uri.path == "/${PastaBornal.INSTALADOR}") APK else "application/octet-stream"
    override fun insert(uri: Uri, valores: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, onde: String?, valores: Array<out String>?) = throw UnsupportedOperationException()
    override fun update(uri: Uri, valores: ContentValues?, onde: String?, argumentos: Array<out String>?) = throw UnsupportedOperationException()

    companion object {
        private const val APK = "application/vnd.android.package-archive"

        fun endereco(contexto: Context, caminho: String): Uri = Uri.Builder().scheme("content").authority("${contexto.packageName}.entregador").path(caminho).build()

        /** Lista do Android com Quick Share, Bluetooth e o que mais souber mandar arquivo. Nulo se o instalador não está na pasta. */
        fun enviarApp(contexto: Context): Intent? {
            val pasta = contexto.servicos.armazenamento.estado.value?.pasta ?: return null
            if (runCatching { pasta.paraEntregar(PastaBornal.INSTALADOR) }.isFailure) return null
            val uri = endereco(contexto, PastaBornal.INSTALADOR)
            val envio = Intent(Intent.ACTION_SEND).setType(APK).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            envio.clipData = android.content.ClipData.newRawUri("Bornal", uri)
            return Intent.createChooser(envio, contexto.getString(R.string.passar_enviando))
        }
    }
}
