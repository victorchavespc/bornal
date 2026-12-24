package io.github.victorchavespc.bornal.ia

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** [pacote] vazio quando a pessoa trouxe o arquivo de fora: funciona, mas não passou pela avaliação do Bornal. */
data class Modelo(val caminho: String, val nome: String, val tamanho: Long, val pacote: String)

/** [emUso] nulo quando não há nenhum. */
data class ModelosNaPasta(val todos: List<Modelo>, val emUso: Modelo?)

/** Os modelos que estão em ia/ e qual deles responde. */
class Modelos(contexto: Context, armazenamento: Armazenamento, private val ajustes: Ajustes, escopo: CoroutineScope) {
    val memoria: Long = ActivityManager.MemoryInfo().also { contexto.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem
    val recomendado: Pacote = ModelosDeIa.para(memoria)

    /** Nulo enquanto a pasta ainda não foi lida. */
    val naPasta: StateFlow<ModelosNaPasta?> = combine(armazenamento.estado.filterNotNull(), ajustes.modeloDaIa) { estado, preferido ->
        val arquivos = estado.pasta.arquivos
        val todos = arquivos.listar(ModelosDeIa.PASTA).filter { it.endsWith(ModelosDeIa.EXTENSAO) && !it.endsWith(RaizSegura.SUFIXO_PARCIAL) }.map { caminho ->
            val item = estado.indice.itens.firstOrNull { it.caminho == caminho }
            Modelo(caminho, item?.nome ?: caminho.substringAfterLast('/'), arquivos.tamanho(caminho), item?.pacote.orEmpty())
        }.sortedBy { it.nome }
        ModelosNaPasta(todos, todos.firstOrNull { it.caminho == preferido } ?: todos.firstOrNull { it.pacote == recomendado.id } ?: todos.firstOrNull { it.pacote.isNotEmpty() } ?: todos.firstOrNull())
    }.distinctUntilChanged().flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Eagerly, null)

    fun escolher(modelo: Modelo) = ajustes.mudarModeloDaIa(modelo.caminho)

    companion object {
        /** A biblioteca da IA só existe em 64 bits: nos outros aparelhos a aba nem aparece. */
        val possivel: Boolean get() = Process.is64Bit()
    }
}
