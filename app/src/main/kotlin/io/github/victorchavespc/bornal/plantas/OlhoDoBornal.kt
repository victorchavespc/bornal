package io.github.victorchavespc.bornal.plantas

import io.github.victorchavespc.bornal.nucleo.FotoDePlanta
import io.github.victorchavespc.bornal.nucleo.OlhoDePlantas
import io.github.victorchavespc.bornal.nucleo.PacoteDePlantas
import io.github.victorchavespc.bornal.nucleo.PlantaVista
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.Emprestado
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive

/** Quem diz o nome da planta. Trocado nos testes. */
interface Botanico : AutoCloseable { fun reconhecer(fotos: List<FotoDePlanta>, seguir: () -> Boolean): PlantaVista? }

/** O reconhecedor de plantas do Bornal: entra na memória com a primeira foto e sai um pouco depois da última. */
class OlhoDoBornal(armazenamento: Armazenamento, escopo: CoroutineScope, ligar: (File) -> Botanico = ::ligarOlho) {
    private val pacote = Emprestado(armazenamento, escopo, PacoteDePlantas.CAMINHO, PacoteDePlantas::ehPlantas, ligar)
    val arquivo: StateFlow<Emprestado.Achado> get() = pacote.arquivo

    /** [fotos]: todas da mesma planta. */
    suspend fun reconhecer(fotos: List<FotoDePlanta>): PlantaVista = pacote.usar { botanico ->
        val contexto = currentCoroutineContext()
        botanico.reconhecer(fotos) { contexto.isActive } ?: run { contexto.ensureActive(); error("Parou sem motivo") }
    }
}

private fun ligarOlho(arquivo: File): Botanico {
    val olho = OlhoDePlantas(FileInputStream(arquivo).channel.use(PacoteDePlantas::abrir))
    return object : Botanico {
        override fun reconhecer(fotos: List<FotoDePlanta>, seguir: () -> Boolean) = olho.reconhecer(fotos, seguir)
        override fun close() = olho.close()
    }
}
