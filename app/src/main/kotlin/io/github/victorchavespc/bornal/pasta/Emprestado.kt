package io.github.victorchavespc.bornal.pasta

import android.util.Log
import io.github.victorchavespc.bornal.nucleo.Bytes
import io.github.victorchavespc.bornal.nucleo.BytesDeArquivo
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Um pacote da pasta Bornal que pesa na memória: entra quando alguém usa e sai um pouco depois do último uso. */
class Emprestado<T : AutoCloseable>(armazenamento: Armazenamento, private val escopo: CoroutineScope, private val caminho: String, private val ehDeste: (Bytes) -> Boolean, private val ligar: (File) -> T) {
    /** O pacote na pasta, nulo se não há. Vazio enquanto se procura. */
    val arquivo: StateFlow<Achado> = armazenamento.estado.filterNotNull().distinctUntilChangedBy { pasta -> pasta.pasta to pasta.indice.itens.firstOrNull { it.caminho == caminho } }
        .map { Achado(it.pasta.arquivos.resolver(caminho).takeIf(::serve), true) }.flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Eagerly, Achado(null, false))

    class Achado(val arquivo: File?, val procurou: Boolean)

    private val uso = Mutex()
    private var ligado: Pair<Achado, T>? = null
    private var adeus: Job? = null

    private fun serve(arquivo: File) = arquivo.isFile && runCatching { BytesDeArquivo(FileInputStream(arquivo).channel).use(ehDeste) }.getOrDefault(false)

    suspend fun <R> usar(tarefa: suspend (T) -> R): R = withContext(Dispatchers.Default) {
        uso.withLock {
            adeus?.cancel()
            val achado = arquivo.first { it.procurou }
            // Um pacote novo pode ter chegado por cima do antigo, com o mesmo nome.
            if (ligado?.first !== achado) { soltar(); ligado = achado to ligar(checkNotNull(achado.arquivo) { "Falta $caminho" }) }
            try { tarefa(ligado!!.second) } finally { adeus = escopo.launch { delay(DESCANSO); uso.withLock { soltar() } } }
        }
    }

    private fun soltar() { ligado?.let { runCatching { it.second.close() }.onFailure { erro -> Log.w("Pasta", "$caminho não fechou direito", erro) } }; ligado = null }

    private companion object {
        /** Ligar de novo custa perto de um segundo; ficar custa uns 600 MB de memória. */
        const val DESCANSO = 45_000L
    }
}
