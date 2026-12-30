package io.github.victorchavespc.bornal.pasta

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import io.github.victorchavespc.bornal.nucleo.CartaoSd
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import java.io.File

/** Um cartão de memória que está no celular agora. */
data class CartaoPresente(val cartao: CartaoSd, val nome: String, val livre: Long)

/** Os cartões de memória. Pendrive e disco USB não entram: o Android só lista aqui o que faz parte do aparelho. */
object Cartoes {
    fun presentes(contexto: Context): List<CartaoPresente> = runCatching {
        contexto.getExternalFilesDirs(null).drop(1).filterNotNull().filter { Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }.mapNotNull { doApp ->
            val raiz = doApp.path.substringBefore("/Android/", "").takeIf(String::isNotEmpty)?.let(::File) ?: return@mapNotNull null
            // No Android 10, o app só grava no cartão dentro da pasta que o sistema reserva para ele.
            val pasta = File(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) raiz else doApp, PastaBornal.NOME)
            val nome = runCatching { contexto.getSystemService(StorageManager::class.java).getStorageVolume(raiz)?.getDescription(contexto) }.getOrNull()
            CartaoPresente(CartaoSd(raiz.name, pasta), nome ?: raiz.name, raiz.usableSpace)
        }
    }.getOrDefault(emptyList())
}
