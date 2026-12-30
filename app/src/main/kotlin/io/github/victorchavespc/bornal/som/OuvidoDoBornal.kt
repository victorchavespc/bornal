package io.github.victorchavespc.bornal.som

import io.github.victorchavespc.bornal.nucleo.Ouvido
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.Emprestado
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive

/** Quem transforma som em texto. Trocado nos testes. */
interface Reconhecedor : AutoCloseable { fun escrever(som: ShortArray, idioma: String, seguir: () -> Boolean): String }

/** O reconhecedor de fala do Bornal: entra na memória quando o microfone abre e sai um pouco depois da última fala. */
class OuvidoDoBornal(armazenamento: Armazenamento, escopo: CoroutineScope, ligar: (File) -> Reconhecedor = ::ligarOuvido) {
    private val pacote = Emprestado(armazenamento, escopo, PacoteDeDitado.CAMINHO, PacoteDeDitado::ehDitado, ligar)
    val arquivo: StateFlow<Emprestado.Achado> get() = pacote.arquivo

    suspend fun escrever(som: ShortArray, idioma: String): String = pacote.usar { val contexto = currentCoroutineContext(); it.escrever(som, idioma) { contexto.isActive } }
}

private fun ligarOuvido(arquivo: File): Reconhecedor {
    val ouvido = Ouvido(FileInputStream(arquivo).channel.use(PacoteDeDitado::abrir))
    return object : Reconhecedor {
        override fun escrever(som: ShortArray, idioma: String, seguir: () -> Boolean) = ouvido.escrever(som, idioma, seguir)
        override fun close() = ouvido.close()
    }
}
