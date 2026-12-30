package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** O que um Bornal oferece a outro na mesma rede: a própria versão e os pacotes do índice. Nunca dados pessoais. */
@Serializable
data class Vitrine(val formato: Int = 1, val versao: String, val codigo: Long, val instalador: ItemIndice? = null, val itens: List<ItemIndice> = emptyList()) {

    fun paraTexto(): String = FORMATO.encodeToString(serializer(), this)

    companion object {
        private val FORMATO = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

        /** Um vizinho só pode oferecer arquivo para as pastas de pacotes: índice, avisos e dados pessoais ficam de fora. */
        private val PASTAS = setOf("biblioteca", "mapas", "rotas", "ia")
        const val MAIOR = 4 shl 20

        fun de(indice: Indice, versao: String, codigo: Long, mostrar: (ItemIndice) -> Boolean = { true }) =
            Vitrine(versao = versao, codigo = codigo, instalador = indice.itens.firstOrNull { it.caminho == PastaBornal.INSTALADOR }, itens = indice.limpo().itens.filter { it.ehPacote() && mostrar(it) }.map { it.copy(cartao = "") })

        fun ler(texto: String): Vitrine = FORMATO.decodeFromString(serializer(), texto).let { lida ->
            lida.copy(
                versao = lida.versao.take(40), itens = Indice(itens = lida.itens).limpo().itens.filter { it.ehPacote() },
                instalador = lida.instalador?.takeIf { it.caminho == PastaBornal.INSTALADOR && it.tamanho in 1..MAIOR_INSTALADOR && it.sha256.ehSha256() },
            )
        }

        private fun ItemIndice.ehPacote() = '/' in caminho && caminho.substringBefore('/') in PASTAS && !caminho.endsWith(".parcial")
        private const val MAIOR_INSTALADOR = 500L shl 20
    }
}
