package io.github.victorchavespc.bornal.nucleo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI

/** Endereço que não é HTTPS, nem aparelho vizinho quando isso é permitido. */
class EnderecoInseguro : IOException("Conexão sem proteção")

/**
 * Toda ida à rede passa por aqui: só HTTPS, desvios conferidos um a um e nenhum dado do aparelho no pedido.
 * [deAparelhoVizinho] libera HTTP simples, e só para endereço numérico da rede local.
 */
class Conexao(private val deAparelhoVizinho: Boolean = false) {

    fun <T> pedir(endereco: String, desde: Long = 0, usar: (HttpURLConnection) -> T): T {
        var atual = endereco
        repeat(MAXIMO_DE_DESVIOS) {
            val uri = conferir(atual)
            val conexao = uri.toURL().openConnection() as HttpURLConnection
            try {
                conexao.connectTimeout = 20_000
                conexao.readTimeout = 40_000
                conexao.instanceFollowRedirects = false
                conexao.setRequestProperty("User-Agent", "Bornal")
                // Sem isto o sistema pede compactado, e aí não dá para continuar de onde parou.
                conexao.setRequestProperty("Accept-Encoding", "identity")
                if (desde > 0) conexao.setRequestProperty("Range", "bytes=$desde-")
                if (conexao.responseCode !in DESVIOS) return usar(conexao)
                atual = uri.resolve(conexao.getHeaderField("Location") ?: throw IOException("Desvio sem destino")).toString()
            } finally {
                conexao.disconnect()
            }
        }
        throw IOException("Desvios demais")
    }

    /** Resposta pequena, inteira na memória. */
    fun baixar(endereco: String, limite: Int): ByteArray = pedir(endereco) { conexao ->
        if (conexao.responseCode != 200) throw IOException("Resposta ${conexao.responseCode}")
        conexao.inputStream.use { it.lerAte(limite) }
    }

    private fun conferir(endereco: String): URI {
        val uri = runCatching { URI(endereco) }.getOrNull() ?: throw EnderecoInseguro()
        if (uri.scheme == "https" && !uri.host.isNullOrEmpty()) return uri
        val vizinho = deAparelhoVizinho && uri.scheme == "http" && NUMERICO.matches(uri.host.orEmpty()) &&
            InetAddress.getByName(uri.host).let { it.isSiteLocalAddress || it.isLinkLocalAddress || it.isLoopbackAddress }
        if (!vizinho) throw EnderecoInseguro()
        return uri
    }

    private companion object {
        const val MAXIMO_DE_DESVIOS = 8
        val DESVIOS = setOf(301, 302, 303, 307, 308)
        val NUMERICO = Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")
    }
}
