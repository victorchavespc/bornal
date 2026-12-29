package io.github.victorchavespc.bornal.pasta

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import io.github.victorchavespc.bornal.ia.RascunhosDaIa
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PacotesDoApp
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.IOException

/** [liberado] em bytes. */
data class UltimaLimpeza(val em: Long, val liberado: Long)

/**
 * Tira sozinha o que as versões antigas deixaram para trás, na pasta e na área interna. Roda a cada abertura e na ronda do
 * Guardião: assim vale para qualquer atualização, venha ela do próprio app, da pasta ou de outro celular.
 */
class Limpeza(
    private val contexto: Context, private val armazenamento: Armazenamento,
    private val mapas: suspend () -> List<Pacote>, private val naFila: () -> Set<String>,
    private val aposentados: List<String> = APOSENTADOS, private val agora: () -> Long = System::currentTimeMillis,
) {
    private val guardado = contexto.getSharedPreferences("limpeza", Context.MODE_PRIVATE)
    private val _ultima = MutableStateFlow(guardado.getLong(EM, 0).takeIf { it > 0 }?.let { UltimaLimpeza(it, guardado.getLong(LIBERADO, 0)) })
    /** A última que achou alguma coisa; nula enquanto nunca houve o que tirar. */
    val ultima: StateFlow<UltimaLimpeza?> = _ultima

    suspend fun fazer() = withContext(Dispatchers.IO) {
        val liberado = armazenamento.limpar(PacotesDoApp.TODOS + mapas(), naFila, agora()) + limparRascunhos() + limparAreaInterna()
        if (liberado == 0L) return@withContext
        Log.i(MARCA, "Limpeza: $liberado bytes de volta")
        val feita = UltimaLimpeza(agora(), liberado)
        guardado.edit { putLong(EM, feita.em); putLong(LIBERADO, feita.liberado) }
        _ultima.value = feita
    }

    /** O preparo de um modelo para a placa de vídeo pode passar de 1 GB e não serve a nenhum outro. */
    private suspend fun limparRascunhos(): Long {
        val pasta = armazenamento.pasta().arquivos
        val naPasta = pasta.listar(ModelosDeIa.PASTA)
        contexto.servicos.ajustes.esquecerModosDaIa(naPasta.toSet())
        val emUso = naPasta.map { RascunhosDaIa.nome(pasta.resolver(it)) }.toSet()
        val rascunhos = RaizSegura(RascunhosDaIa.pasta(contexto))
        return rascunhos.raiz.list().orEmpty().filter { it !in emUso }.sumOf { apagar(rascunhos, it) }
    }

    private fun limparAreaInterna(): Long { val area = RaizSegura(contexto.dataDir); return aposentados.filter(area::existe).sumOf { apagar(area, it) } }

    private fun apagar(raiz: RaizSegura, caminho: String): Long = try {
        raiz.tamanho(caminho).also { raiz.apagar(caminho) }
    } catch (erro: IOException) {
        Log.w(MARCA, "Não saiu: $caminho", erro)
        0
    }

    companion object {
        private const val MARCA = "BornalLimpeza"
        private const val EM = "em"
        private const val LIBERADO = "liberado"

        /**
         * O que alguma versão já gravou na área interna e esta não usa mais, a partir da pasta de dados do app.
         * Ao trocar um nome no código, o antigo vem para cá: o LimpezaTest cobra.
         */
        val APOSENTADOS = emptyList<String>()
    }
}
