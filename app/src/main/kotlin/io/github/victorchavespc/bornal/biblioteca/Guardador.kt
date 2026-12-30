package io.github.victorchavespc.bornal.biblioteca

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.DiscoNaoAceita
import io.github.victorchavespc.bornal.nucleo.FaltaEspaco
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mudanca
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** [chave] diz de que arquivo se trata. [parte] nula quando não está copiando. */
data class Guardando(val chave: String, val parte: Float? = null, val pronto: Boolean = false, @param:StringRes val erro: Int? = null)

/** Cópias que a pessoa pediu e que não param se ela sair da tela: guardar na pasta, levar a um disco, trazer de volta. */
class Guardador(
    private val contexto: Context, private val escopo: CoroutineScope, private val arquivos: Arquivos, private val armazenamento: Armazenamento, private val presenca: Presenca,
) {
    private val _estado = MutableStateFlow<Guardando?>(null)
    val estado: StateFlow<Guardando?> = _estado
    private var trabalho: Job? = null

    fun guardar(arquivo: String) = executar(arquivo, R.string.arquivo_guardando) { _, andar -> arquivos.guardar(arquivo, andar) }

    /** Arquivo .litertlm que a pessoa já tem, para a pasta ia/. */
    fun trazerModelo(arquivo: String) = executar(arquivo, R.string.arquivo_guardando) { _, andar -> arquivos.trazerModelo(arquivo, andar) }

    /** Copia para o disco e, só depois de conferir, apaga do celular. */
    fun levar(caminho: String, disco: Disco) = executar(caminho, R.string.espaco_levando) { cancelar, andar ->
        Mudanca(armazenamento.pasta(), pastaDoDisco(disco)).copiar(caminho, cancelar, andar)
        armazenamento.apagar(caminho)
    }

    /** Copia do disco para o celular; no disco, tudo fica como está. */
    fun trazer(caminho: String, disco: Disco) = executar(caminho, R.string.espaco_trazendo) { cancelar, andar ->
        armazenamento.incluir(Mudanca(pastaDoDisco(disco), armazenamento.pasta()).copiar(caminho, cancelar, andar))
    }

    /** Passa os arquivos, um de cada vez, do celular para o cartão de memória, ou de volta. */
    fun mudarDeLugar(itens: List<ItemIndice>, paraOCartao: Boolean) {
        val total = itens.sumOf { it.tamanho }.coerceAtLeast(1)
        executar(itens.singleOrNull()?.caminho ?: TODOS, if (paraOCartao) R.string.cartao_levando else R.string.cartao_trazendo) { cancelar, andar ->
            var feito = 0L
            itens.forEach { item ->
                armazenamento.mudarDeLugar(item.caminho, paraOCartao, cancelar) { parte -> andar(((feito + item.tamanho * parte) / total).coerceAtMost(1f)) }
                feito += item.tamanho
            }
        }
    }

    /** O que há na pasta Bornal do disco, sem criar nada nele. */
    suspend fun noDisco(disco: Disco): List<ItemIndice> = withContext(Dispatchers.IO) {
        runCatching { RaizSegura(File(disco.raiz)).takeIf { it.existe(PastaBornal.NOME) }?.let { PastaBornal(it.resolver(PastaBornal.NOME)).run { lerIndice().itens.filter { item -> arquivos.existe(item.caminho) } } } }.getOrNull().orEmpty()
    }

    private fun pastaDoDisco(disco: Disco) = PastaBornal(RaizSegura(File(disco.raiz)).criarPasta(PastaBornal.NOME)).also { it.preparar(contexto.getString(R.string.leia_me)) }

    fun parar() { trabalho?.cancel() }

    private fun executar(chave: String, @StringRes titulo: Int, tarefa: suspend (cancelar: () -> Boolean, andar: (Float) -> Unit) -> Unit) {
        // O trabalho ainda conta como ativo por um instante depois de dizer que acabou, e o pedido feito aí não pode se perder.
        if (trabalho?.isActive == true && _estado.value?.parte != null) return
        _estado.value = Guardando(chave, 0f)
        presenca.ocupar(Ocupacao.COPIA)
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(titulo, comSom = false) { trabalho?.cancel() })
        trabalho = escopo.launch(Dispatchers.IO) {
            val eu = coroutineContext[Job]
            val cancelado = { eu?.isActive == false }
            var fim: Guardando? = null
            try {
                tarefa(cancelado) { parte ->
                    if (cancelado()) throw IOException("Interrompido")
                    _estado.value = Guardando(chave, parte)
                }
                fim = Guardando(chave, pronto = true)
            } catch (erro: IOException) {
                Log.w("BornalGuarda", "Cópia não terminou", erro)
                fim = if (cancelado()) null else Guardando(
                    chave,
                    erro = when (erro) {
                        is Arquivos.SemEspaco, is FaltaEspaco -> R.string.arquivo_sem_espaco
                        is DiscoNaoAceita -> R.string.espaco_fat32
                        is Arquivos.NaoEhModelo -> R.string.modelos_nao_serve
                        else -> R.string.arquivo_nao_guardou
                    },
                )
            } finally {
                presenca.liberar(Ocupacao.COPIA)
                ServicoAtivo.desligar(contexto, NOME)
                // Por último: quem vê o fim já pode pedir outra cópia.
                _estado.value = fim
            }
        }
    }

    companion object {
        private const val NOME = "guardar"
        /** A chave de quando são vários arquivos de uma vez. */
        const val TODOS = "*"
    }
}
