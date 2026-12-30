package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class TipoItem { APP, BIBLIOTECA, DOCUMENTO, CODIGO, MAPA, ROTA, IA, OUTRO }

@Serializable
data class ItemIndice(
    val caminho: String,
    /** Tipo que esta versão ainda não conhece é lido como OUTRO. */
    val tipo: TipoItem = TipoItem.OUTRO,
    val versao: String,
    val nome: String,
    val tamanho: Long,
    val sha256: String,
    /** Nome do pacote no catálogo, para saber quando há versão nova. */
    val pacote: String = "",
    /** O cartão de memória em que o arquivo está; vazio é o próprio celular. Sem o cartão, o item não faz falta: só está fora. */
    val cartao: String = "",
)

enum class Defeito { AUSENTE, TAMANHO, CONTEUDO }

data class Problema(val item: ItemIndice, val defeito: Defeito)

/** Conteúdo do indice.json: o que há na pasta, com versão, tamanho e SHA-256. */
@Serializable
data class Indice(val formato: Int = 1, val itens: List<ItemIndice> = emptyList()) {
    fun com(item: ItemIndice) = copy(itens = (itens.filterNot { it.caminho == item.caminho } + item).sortedBy { it.caminho })

    fun sem(caminho: String) = copy(itens = itens.filterNot { it.caminho == caminho })

    fun tamanhoPorTipo(): Map<TipoItem, Long> = itens.groupBy { it.tipo }.mapValues { (_, lista) -> lista.sumOf { it.tamanho } }

    internal fun limpo() = copy(itens = itens.filter { it.tamanho >= 0 && it.sha256.ehSha256() && !PastaBornal.ehPessoal(it.caminho) && caminhoLimpo(it.caminho) })

    fun paraTexto(): String = FORMATO.encodeToString(serializer(), this)

    companion object {
        private val FORMATO = Json { ignoreUnknownKeys = true; coerceInputValues = true; prettyPrint = true; encodeDefaults = true }

        /** A pasta pode ter vindo de outro aparelho: item com caminho pessoal ou número inválido é descartado. */
        fun ler(texto: String): Indice {
            return FORMATO.decodeFromString(serializer(), texto).limpo()
        }

        private fun caminhoLimpo(caminho: String) = caminho.isNotEmpty() && !caminho.startsWith("/") &&
            caminho.none { it == '\\' || it.isISOControl() } && caminho.split("/").none { it.isEmpty() || it == "." || it == ".." }
    }
}
