package io.github.victorchavespc.bornal.nucleo

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import javax.net.SocketFactory

/** Endereço que não é HTTPS, nem aparelho vizinho quando isso é permitido. */
class EnderecoInseguro : IOException("Conexão sem proteção")

interface RespostaDaRede {
    val codigo: Int
    /** -1 quando o servidor não disse. */
    val tamanho: Long
    val entrada: InputStream
    fun cabecalho(nome: String): String?
}

/**
 * Toda ida à rede passa por aqui: só HTTPS, desvios conferidos um a um e nenhum dado do aparelho no pedido.
 * [vizinho] libera HTTP simples, e só para endereço numérico da rede local. Quem o cria escolhe a rede: sem internet
 * no Wi-Fi, o Android mandaria o pedido pela rede do celular.
 */
class Conexao(private val vizinho: SocketFactory? = null) {

    fun <T> pedir(endereco: String, desde: Long = 0, usar: (RespostaDaRede) -> T): T {
        if (vizinho == null) conferirTranca()
        var atual = endereco
        repeat(MAXIMO_DE_DESVIOS) {
            val uri = conferir(atual)
            if (uri.scheme == "http") {
                var desvio: String? = null
                val lido = pedirAoVizinho(uri, desde) { resposta -> if (resposta.codigo in DESVIOS) { desvio = resposta.cabecalho("Location").orEmpty(); null } else Lido(usar(resposta)) }
                if (lido != null) return lido.valor
                atual = uri.resolve(desvio.orEmpty()).toString()
                return@repeat
            }
            val conexao = uri.toURL().openConnection() as HttpURLConnection
            try {
                conexao.connectTimeout = ESPERA_PARA_LIGAR
                conexao.readTimeout = ESPERA_PARA_LER
                conexao.instanceFollowRedirects = false
                conexao.setRequestProperty("User-Agent", "Bornal")
                // Sem isto o sistema pede compactado, e aí não dá para continuar de onde parou.
                conexao.setRequestProperty("Accept-Encoding", "identity")
                if (desde > 0) conexao.setRequestProperty("Range", "bytes=$desde-")
                if (conexao.responseCode !in DESVIOS) return usar(object : RespostaDaRede {
                    override val codigo = conexao.responseCode
                    override val tamanho get() = conexao.contentLengthLong
                    override val entrada: InputStream get() = ComTranca(conexao.inputStream)
                    override fun cabecalho(nome: String): String? = conexao.getHeaderField(nome)
                })
                atual = uri.resolve(conexao.getHeaderField("Location") ?: throw IOException("Desvio sem destino")).toString()
            } finally {
                conexao.disconnect()
            }
        }
        throw IOException("Desvios demais")
    }

    /** Resposta pequena, inteira na memória. */
    fun baixar(endereco: String, limite: Int): ByteArray = pedir(endereco) { resposta ->
        if (resposta.codigo != 200) throw IOException("Resposta ${resposta.codigo}")
        resposta.entrada.use { it.lerAte(limite) }
    }

    /** Conversa direta com outro Bornal: HTTP mínimo, sem desvios nem cookies. */
    private fun <T> pedirAoVizinho(uri: URI, desde: Long, usar: (RespostaDaRede) -> T): T = vizinho!!.createSocket().use { tomada ->
        tomada.soTimeout = ESPERA_PARA_LER
        tomada.connect(InetSocketAddress(InetAddress.getByName(uri.host), if (uri.port > 0) uri.port else 80), ESPERA_PARA_LIGAR)
        val caminho = uri.rawPath.ifEmpty { "/" } + uri.rawQuery?.let { "?$it" }.orEmpty()
        val faixa = if (desde > 0) "Range: bytes=$desde-\r\n" else ""
        tomada.getOutputStream().run { write("GET $caminho HTTP/1.1\r\nHost: ${uri.rawAuthority}\r\nUser-Agent: Bornal\r\nConnection: close\r\n$faixa\r\n".toByteArray()); flush() }
        val entrada = BufferedInputStream(tomada.getInputStream(), 1 shl 16)
        val primeira = entrada.lerLinha() ?: throw IOException("O aparelho não respondeu")
        val recebido = Regex("HTTP/1\\.[01] (\\d{3}).*").matchEntire(primeira)?.groupValues?.get(1)?.toInt() ?: throw IOException("Resposta estranha")
        val cabecalhos = entrada.lerCabecalhos()
        if (cabecalhos["transfer-encoding"] != null) throw IOException("Resposta estranha")
        usar(object : RespostaDaRede {
            override val codigo = recebido
            override val tamanho = cabecalhos["content-length"]?.toLongOrNull() ?: -1
            override val entrada: InputStream = if (tamanho >= 0) entrada.limitada(tamanho) else entrada
            override fun cabecalho(nome: String) = cabecalhos[nome.lowercase()]
        })
    }

    private fun conferir(endereco: String): URI {
        val uri = runCatching { URI(endereco) }.getOrNull() ?: throw EnderecoInseguro()
        if (uri.scheme == "https" && !uri.host.isNullOrEmpty()) return uri
        val permitido = vizinho != null && uri.scheme == "http" && uri.userInfo == null && NUMERICO.matches(uri.host.orEmpty()) && InetAddress.getByName(uri.host).ehVizinho()
        if (!permitido) throw EnderecoInseguro()
        return uri
    }

    /** Um download que já corria também para quando o ensaio começa. */
    private class ComTranca(dentro: InputStream) : java.io.FilterInputStream(dentro) {
        override fun read(): Int { conferirTranca(); return super.read() }
        override fun read(destino: ByteArray, inicio: Int, quantos: Int): Int { conferirTranca(); return super.read(destino, inicio, quantos) }
    }

    private class Lido<T>(val valor: T)

    companion object {
        /** O ensaio de pane fecha a internet para o app inteiro: o que funcionar assim funciona sem ela. */
        @Volatile var trancada = false
        private fun conferirTranca() { if (trancada) throw IOException("Internet trancada pelo ensaio de pane") }

        private const val MAXIMO_DE_DESVIOS = 8
        private const val ESPERA_PARA_LIGAR = 20_000
        private const val ESPERA_PARA_LER = 40_000
        private val DESVIOS = setOf(301, 302, 303, 307, 308)
        private val NUMERICO = Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")
    }
}

/** Endereço que só existe dentro de uma rede local. */
fun InetAddress.ehVizinho() = isSiteLocalAddress || isLinkLocalAddress || isLoopbackAddress

private const val MAIOR_LINHA = 8 shl 10
private const val MAIS_CABECALHOS = 100

/** Uma linha terminada em CRLF, ou nulo se a conexão fechou antes. Linha enorme é recusada, para não encher a memória. */
internal fun InputStream.lerLinha(): String? {
    val lida = java.io.ByteArrayOutputStream()
    while (true) {
        val byte = read()
        if (byte < 0) return if (lida.size() == 0) null else throw IOException("Linha cortada")
        if (byte == '\n'.code) return lida.toString("ISO-8859-1").removeSuffix("\r")
        if (lida.size() >= MAIOR_LINHA) throw IOException("Linha grande demais")
        lida.write(byte)
    }
}

/** Nomes em minúsculas. Nome repetido é recusado: dois tamanhos diferentes no mesmo pedido enganariam quem lê. */
internal fun InputStream.lerCabecalhos(): Map<String, String> {
    val lidos = HashMap<String, String>()
    repeat(MAIS_CABECALHOS) {
        val linha = lerLinha() ?: throw IOException("Cabeçalho cortado")
        if (linha.isEmpty()) return lidos
        val nome = linha.substringBefore(':').lowercase()
        if (':' !in linha || nome.isEmpty() || nome.trim() != nome) throw IOException("Cabeçalho estranho")
        if (lidos.put(nome, linha.substringAfter(':').trim()) != null && nome in setOf("content-length", "host", "range")) throw IOException("Cabeçalho repetido")
    }
    throw IOException("Cabeçalhos demais")
}

/** Só os próximos [tamanho] bytes. */
internal fun InputStream.limitada(tamanho: Long): InputStream = object : java.io.FilterInputStream(this) {
    private var falta = tamanho
    override fun read(): Int = if (falta <= 0) -1 else super.read().also { if (it >= 0) falta-- }
    override fun read(destino: ByteArray, inicio: Int, quantos: Int): Int {
        if (falta <= 0) return -1
        return super.read(destino, inicio, minOf(quantos.toLong(), falta).toInt()).also { if (it > 0) falta -= it }
    }
}
