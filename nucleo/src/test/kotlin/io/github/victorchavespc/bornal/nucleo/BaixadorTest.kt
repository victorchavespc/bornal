package io.github.victorchavespc.bornal.nucleo

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest

class BaixadorTest {
    @get:Rule val pastas = TemporaryFolder()
    private val conteudo = ByteArray(3_000_000).also { java.util.Random(1).nextBytes(it) }
    private val sha = MessageDigest.getInstance("SHA-256").digest(conteudo).paraHex()
    private lateinit var servidor: HttpServer
    private lateinit var raiz: RaizSegura
    private val pedidos = mutableListOf<String?>()

    /** Quantos bytes o servidor manda antes de derrubar a conexão; negativo manda tudo. */
    private var cairDepoisDe = -1
    private var aceitaContinuar = true

    @Before fun ligar() {
        raiz = RaizSegura(pastas.newFolder("Bornal"))
        servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/livro.zim", ::entregar)
        servidor.createContext("/livro.zim.sha256") { it.responder(200, "$sha  livro.zim\n".toByteArray()) }
        servidor.createContext("/desvio") { it.responseHeaders.add("Location", "/livro.zim"); it.sendResponseHeaders(302, -1); it.close() }
        servidor.createContext("/fora") { it.responseHeaders.add("Location", "http://example.com/livro.zim"); it.sendResponseHeaders(302, -1); it.close() }
        servidor.start()
    }

    @After fun desligar() = servidor.stop(0)

    private fun HttpExchange.responder(codigo: Int, corpo: ByteArray) { sendResponseHeaders(codigo, corpo.size.toLong()); responseBody.use { it.write(corpo) } }

    private fun entregar(troca: HttpExchange) {
        val faixa = troca.requestHeaders.getFirst("Range")
        pedidos += faixa
        val de = if (aceitaContinuar) faixa?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0 else 0
        if (de > 0) troca.responseHeaders.add("Content-Range", "bytes $de-${conteudo.size - 1}/${conteudo.size}")
        troca.sendResponseHeaders(if (de > 0) 206 else 200, (conteudo.size - de).toLong())
        val ate = if (cairDepoisDe < 0) conteudo.size else minOf(conteudo.size, de + cairDepoisDe)
        runCatching { troca.responseBody.write(conteudo, de, ate - de); troca.responseBody.flush() }
        troca.close()
    }

    private fun pacote(caminho: String = "livro.zim", tamanho: Long = conteudo.size.toLong(), sha256: String? = sha) =
        Pacote("livro", "Livro", TipoItem.BIBLIOTECA, "2026-12", "http://127.0.0.1:${servidor.address.port}/$caminho", tamanho, "biblioteca/livro.zim", sha256 = sha256)

    private fun baixador(livre: Long = Long.MAX_VALUE) = Baixador(raiz, Conexao(javax.net.SocketFactory.getDefault())) { livre }
    private fun lido() = raiz.abrir("biblioteca/livro.zim").use { it.readBytes() }

    @Test fun baixaConfereESegueDesvio() {
        val passos = mutableListOf<Long>()
        val gravado = baixador().baixar(pacote("desvio"), { false }) { feito, _ -> passos += feito }
        assertEquals(sha, gravado.sha256); assertArrayEquals(conteudo, lido())
        assertEquals(conteudo.size.toLong(), passos.last()); assertFalse(raiz.existe("biblioteca/livro.zim.parcial"))
        // Já está aqui e confere: não baixa de novo.
        val antes = pedidos.size
        baixador().baixar(pacote(), { false }) { _, _ -> }
        assertEquals(antes, pedidos.size)
    }

    @Test fun continuaDeOndeCaiu() {
        cairDepoisDe = 1_000_000
        repeat(2) { assertThrows(IOException::class.java) { baixador().baixar(pacote(), { false }) { _, _ -> } } }
        assertFalse(raiz.existe("biblioteca/livro.zim")); assertTrue(raiz.tamanhoParcial("biblioteca/livro.zim") > 0)
        cairDepoisDe = -1
        baixador().baixar(pacote(), { false }) { _, _ -> }
        assertArrayEquals(conteudo, lido())
        assertTrue(pedidos.toString(), pedidos.last()!!.startsWith("bytes="))
    }

    @Test fun pausaGuardaOQueVeio() {
        var chegou = 0L
        assertThrows(DownloadParado::class.java) { baixador().baixar(pacote(), { chegou > 500_000 }) { feito, _ -> chegou = feito } }
        assertTrue(raiz.tamanhoParcial("biblioteca/livro.zim") >= 500_000)
        // Servidor que não sabe continuar: recomeça e termina certo do mesmo jeito.
        aceitaContinuar = false
        baixador().baixar(pacote(), { false }) { _, _ -> }
        assertArrayEquals(conteudo, lido())
    }

    @Test fun recusaConteudoTrocado() {
        val erro = assertThrows(DownloadRecusado::class.java) { baixador().baixar(pacote(sha256 = "0".repeat(64)), { false }) { _, _ -> } }
        assertEquals(FalhaDeDownload.NAO_CONFERE, erro.falha)
        assertFalse(raiz.existe("biblioteca/livro.zim")); assertEquals(0, raiz.tamanhoParcial("biblioteca/livro.zim"))
        assertEquals(FalhaDeDownload.NAO_CONFERE, assertThrows(DownloadRecusado::class.java) { baixador().baixar(pacote(tamanho = 10), { false }) { _, _ -> } }.falha)
        // Pedaço guardado que se estragou: descobre no fim, e a próxima tentativa parte do zero.
        raiz.acrescentar("biblioteca/livro.zim", true).use { it.write(ByteArray(1000)) }
        assertThrows(DownloadRecusado::class.java) { baixador().baixar(pacote(), { false }) { _, _ -> } }
        baixador().baixar(pacote(), { false }) { _, _ -> }
        assertArrayEquals(conteudo, lido())
    }

    @Test fun usaSha256PublicadoAoLado() {
        val p = pacote(sha256 = null).copy(urlDoSha256 = pacote().url + ".sha256")
        assertEquals(sha, baixador().baixar(p, { false }) { _, _ -> }.sha256)
    }

    @Test fun aceitaTamanhoDesconhecido() = assertEquals(sha, baixador().baixar(pacote(tamanho = 0, sha256 = null), { false }) { _, _ -> }.sha256)

    @Test fun recusaSemEspacoSemProtecaoEForaDaPasta() {
        fun falha(bloco: () -> Unit) = assertThrows(DownloadRecusado::class.java) { bloco() }.falha
        assertEquals(FalhaDeDownload.SEM_ESPACO, falha { baixador(livre = 1000).baixar(pacote(), { false }) { _, _ -> } })
        assertEquals(FalhaDeDownload.INSEGURO, falha { Baixador(raiz).baixar(pacote(), { false }) { _, _ -> } })
        assertEquals(FalhaDeDownload.INSEGURO, falha { baixador().baixar(pacote("fora"), { false }) { _, _ -> } })
        assertEquals(FalhaDeDownload.INSEGURO, falha { baixador().baixar(pacote().copy(url = "file:///etc/passwd"), { false }) { _, _ -> } })
        assertEquals(FalhaDeDownload.NAO_EXISTE, falha { baixador().baixar(pacote("nada"), { false }) { _, _ -> } })
        assertThrows(CaminhoRecusado::class.java) { baixador().baixar(pacote().copy(caminho = "../fora.zim"), { false }) { _, _ -> } }
    }
}
