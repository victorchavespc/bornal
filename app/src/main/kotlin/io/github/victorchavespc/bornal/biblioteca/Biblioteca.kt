package io.github.victorchavespc.bornal.biblioteca

import android.util.Log
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.LivroAberto
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Zim
import io.github.victorchavespc.bornal.nucleo.semAcento
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.EstadoPasta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Algo da biblioteca: livro, documento ou código. [pacote] vazio quando a pessoa pôs o arquivo na pasta por conta própria. */
data class Livro(val caminho: String, val nome: String, val versao: String, val tamanho: Long, val pacote: String = "", val tipo: TipoItem = TipoItem.BIBLIOTECA) {
    /** Livro só de medicina e saúde. Na Wikipédia inteira também há, mas ela não se apresenta assim. */
    val deSaude get() = listOf("medic", "saude", "health", "socorro", "first aid", "first-aid", "medline", "doctor").let { palavras -> (pacote + " " + nome).semAcento().lowercase().let { onde -> palavras.any { it in onde } } }
}

data class AchadosNoLivro(val livro: Livro, val resultados: List<ResultadoDeLivro>)

/** O que há em biblioteca/, com os livros abertos na primeira leitura e mantidos abertos. */
class Biblioteca(private val armazenamento: Armazenamento, private val arquivos: Arquivos, escopo: CoroutineScope) {
    private val abertos = HashMap<String, LivroAberto>()

    /** Nulo enquanto a pasta ainda não foi lida. */
    val acervo: StateFlow<List<Livro>?> = armazenamento.estado.filterNotNull().map(::listar).flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Eagerly, null)

    /** Livros que falharam na conferência, com o tamanho que tinham: talvez ainda estivessem sendo copiados. */
    private val recusados = HashMap<String, Long>()

    init { escopo.launch(Dispatchers.IO) { armazenamento.estado.filterNotNull().collect(::adotar) } }

    /** Livro posto na pasta por fora do app entra no índice depois de conferido: só o que está no índice vai para o Farol e para outros aparelhos. */
    private suspend fun adotar(estado: EstadoPasta) {
        val pasta = estado.pasta.arquivos
        val conhecidos = estado.indice.itens.map { it.caminho }.toSet()
        for (caminho in pasta.listar(PASTA)) {
            if (caminho in conhecidos || tipo(caminho) != TipoItem.BIBLIOTECA) continue
            try {
                val tamanho = pasta.tamanho(caminho)
                if (recusados[caminho] == tamanho) continue
                if (!Zim(arquivos.bytes(caminho)).use { it.integro() }) { recusados[caminho] = tamanho; continue }
                val livro = abrir(caminho)
                armazenamento.incluir(ItemIndice(caminho, TipoItem.BIBLIOTECA, livro.data, livro.titulo.ifEmpty { caminho.substringAfterLast('/') }, tamanho, pasta.sha256(caminho)))
            } catch (erro: IOException) {
                Log.w("BornalLivros", "Livro da pasta fora do índice", erro)
            }
        }
    }

    private fun listar(estado: EstadoPasta): List<Livro> {
        val pasta = estado.pasta
        val noIndice = estado.indice.itens.filter { it.caminho.startsWith("$PASTA/") && pasta.arquivos.existe(it.caminho) }
            .map { Livro(it.caminho, it.nome, it.versao, it.tamanho, it.pacote, tipo(it.caminho)) }
        val conhecidos = noIndice.map { it.caminho }.toSet()
        val avulsos = pasta.arquivos.listar(PASTA).filter { it !in conhecidos && !it.endsWith(".parcial") && !it.substringAfterLast('/').startsWith(".") }.map { caminho ->
            val tipo = tipo(caminho)
            val titulo = if (tipo == TipoItem.BIBLIOTECA) runCatching { abrir(caminho).titulo }.getOrDefault("") else ""
            Livro(caminho, titulo.ifEmpty { caminho.substringAfterLast('/') }, "", pasta.arquivos.tamanho(caminho), "", tipo)
        }
        val presentes = conhecidos + avulsos.map { it.caminho }
        synchronized(abertos) { abertos.keys.filter { it !in presentes && !Arquivos.ehDeFora(it) }.forEach { abertos.remove(it)?.close() } }
        // Medicina primeiro: é o que se procura com pressa.
        return (noIndice + avulsos).sortedWith(compareBy({ !it.pacote.startsWith(MEDICINA) }, { it.nome.lowercase() }))
    }

    /** Lança IOException se o arquivo sumiu ou não é um livro. [caminho] é da pasta ou de um arquivo que a pessoa escolheu. */
    fun abrir(caminho: String): LivroAberto = synchronized(abertos) {
        abertos.getOrPut(caminho) {
            val bytes = arquivos.bytes(caminho)
            try {
                LivroAberto(bytes)
            } catch (erro: IOException) {
                bytes.close()
                throw erro
            }
        }
    }

    /** O livro da lista ou, se for de fora da pasta, montado na hora. Nulo se não existe. */
    suspend fun achar(caminho: String): Livro? = if (!Arquivos.ehDeFora(caminho)) acervo.filterNotNull().first().firstOrNull { it.caminho == caminho } else withContext(Dispatchers.IO) {
        runCatching { Livro(caminho, abrir(caminho).titulo.ifEmpty { arquivos.nome(caminho) }, abrir(caminho).data, arquivos.bytes(caminho).use { it.tamanho }) }.getOrNull()
    }

    suspend fun procurarNo(caminho: String, consulta: String, maximo: Int = 40): List<ResultadoDeLivro> =
        withContext(Dispatchers.IO) { runCatching { abrir(caminho).procurar(consulta, maximo) }.getOrDefault(emptyList()) }

    /** Procura em todos os livros ao mesmo tempo. Livro estragado não atrapalha os outros. */
    suspend fun procurar(consulta: String, porLivro: Int = 3): List<AchadosNoLivro> = coroutineScope {
        acervo.filterNotNull().first().filter { it.tipo == TipoItem.BIBLIOTECA }.map { livro -> async { AchadosNoLivro(livro, procurarNo(livro.caminho, consulta, porLivro)) } }.awaitAll().filter { it.resultados.isNotEmpty() }
    }

    /** Arquivos de código pelo nome. O texto deles se procura dentro de cada projeto. */
    suspend fun procurarCodigo(consulta: String, porProjeto: Int = 3): List<AchadosNoLivro> = withContext(Dispatchers.IO) {
        acervo.filterNotNull().first().filter { it.tipo == TipoItem.CODIGO }.map { projeto ->
            val achados = runCatching { arquivos.zip(projeto.caminho).let { zip -> val raiz = zip.raiz(); zip.porNome(consulta, porProjeto).map { ResultadoDeLivro(it.nome, it.nome.removePrefix(raiz)) } } }.getOrDefault(emptyList())
            AchadosNoLivro(projeto, achados)
        }.filter { it.resultados.isNotEmpty() }
    }

    companion object {
        const val PASTA = "biblioteca"
        const val DOCUMENTOS = "$PASTA/documentos"
        private const val CODIGO = "$PASTA/codigo/"
        private const val MEDICINA = "wikipedia_pt_medicine"

        private fun tipo(caminho: String) = when {
            caminho.endsWith(".zim", ignoreCase = true) -> TipoItem.BIBLIOTECA
            caminho.startsWith(CODIGO) && caminho.endsWith(".zip", ignoreCase = true) -> TipoItem.CODIGO
            else -> TipoItem.DOCUMENTO
        }
    }
}
