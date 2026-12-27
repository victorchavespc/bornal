package io.github.victorchavespc.bornal.som

import android.util.Log
import io.github.victorchavespc.bornal.nucleo.BytesDeArquivo
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.pasta.Armazenamento
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** O pacote de voz gravada que está na pasta, com a lista de frases já lida. */
class VozNatural(armazenamento: Armazenamento, escopo: CoroutineScope) {
    sealed interface Estado {
        data object Procurando : Estado
        data object Ausente : Estado
        class Pronta(val arquivo: File, val lista: VozGravada) : Estado
    }

    val estado: StateFlow<Estado> = armazenamento.estado.filterNotNull().distinctUntilChangedBy { pasta -> pasta.pasta to pasta.indice.itens.firstOrNull { it.caminho == VozGravada.CAMINHO } }
        .map { ler(it.pasta.arquivos.resolver(VozGravada.CAMINHO)) }.flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Eagerly, Estado.Procurando)

    private fun ler(arquivo: File): Estado = if (!arquivo.isFile) Estado.Ausente else try {
        BytesDeArquivo(FileInputStream(arquivo).channel).use { Estado.Pronta(arquivo, VozGravada.abrir(it)) }
    } catch (erro: IOException) {
        Log.w("BornalVoz", "Pacote de voz que não abre", erro)
        Estado.Ausente
    }
}
