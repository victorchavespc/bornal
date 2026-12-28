package io.github.victorchavespc.bornal.som

import android.util.Log
import io.github.victorchavespc.bornal.nucleo.BytesDeArquivo
import io.github.victorchavespc.bornal.nucleo.Ouvido
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.pasta.Armazenamento
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Quem transforma som em texto. Trocado nos testes. */
interface Reconhecedor : AutoCloseable { fun escrever(som: ShortArray, idioma: String, seguir: () -> Boolean): String }

/** O reconhecedor de fala do Bornal: entra na memória quando o microfone abre e sai um pouco depois da última fala. */
class OuvidoDoBornal(armazenamento: Armazenamento, private val escopo: CoroutineScope, private val ligar: (File) -> Reconhecedor = ::ligarOuvido) {
    /** O pacote na pasta, nulo se não há. Vazio enquanto se procura. */
    val arquivo: StateFlow<Achado> = armazenamento.estado.filterNotNull().distinctUntilChangedBy { pasta -> pasta.pasta to pasta.indice.itens.firstOrNull { it.caminho == PacoteDeDitado.CAMINHO } }
        .map { Achado(it.pasta.arquivos.resolver(PacoteDeDitado.CAMINHO).takeIf(::serve), true) }.flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Eagerly, Achado(null, false))

    class Achado(val arquivo: File?, val procurou: Boolean)

    private val uso = Mutex()
    private var ligado: Pair<Achado, Reconhecedor>? = null
    private var adeus: Job? = null

    private fun serve(arquivo: File) = arquivo.isFile && runCatching { BytesDeArquivo(FileInputStream(arquivo).channel).use(PacoteDeDitado::ehDitado) }.getOrDefault(false)

    suspend fun escrever(som: ShortArray, idioma: String): String = withContext(Dispatchers.Default) {
        uso.withLock {
            adeus?.cancel()
            val achado = arquivo.first { it.procurou }
            // Um pacote novo pode ter chegado por cima do antigo, com o mesmo nome.
            if (ligado?.first !== achado) { soltar(); ligado = achado to ligar(checkNotNull(achado.arquivo) { "Sem o pacote de ditado" }) }
            val contexto = currentCoroutineContext()
            try { ligado!!.second.escrever(som, idioma) { contexto.isActive } } finally {
                adeus = escopo.launch { delay(DESCANSO); uso.withLock { soltar() } }
            }
        }
    }

    private fun soltar() { ligado?.let { runCatching { it.second.close() }.onFailure { erro -> Log.w("Ditado", "O reconhecedor não fechou direito", erro) } }; ligado = null }

    private companion object {
        /** Ligar de novo custa perto de um segundo; ficar custa uns 600 MB de memória. */
        const val DESCANSO = 45_000L
    }
}

private fun ligarOuvido(arquivo: File): Reconhecedor {
    val ouvido = Ouvido(FileInputStream(arquivo).channel.use(PacoteDeDitado::abrir))
    return object : Reconhecedor {
        override fun escrever(som: ShortArray, idioma: String, seguir: () -> Boolean) = ouvido.escrever(som, idioma, seguir)
        override fun close() = ouvido.close()
    }
}
