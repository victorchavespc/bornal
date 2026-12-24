package io.github.victorchavespc.bornal.nucleo

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

class ServidorTest {
    @get:Rule val pastas = TemporaryFolder()
    private val conteudo = ByteArray(3_000_000) { (it * 31).toByte() }
    private var daRede = true
    private lateinit var pasta: PastaBornal
    private val servidor = Servidor({ daRede }) { pedido ->
        when {
            pedido.caminho == "/ola" -> Entrega.texto("text/plain", "olá ${pedido.metodo} ${pedido.consulta["q"].orEmpty()}${pedido.formulario["texto"].orEmpty()}")
            pedido.caminho == "/erro" -> throw IOException("sumiu")
            pedido.caminho.startsWith("/pacote/") -> pasta.paraEntregar(Endereco.decodificar(pedido.caminho.removePrefix("/pacote"))).let { arquivo ->
                Entrega(200, "application/octet-stream", arquivo.length(), continua = true) { desde -> arquivo.inputStream().apply { skip(desde) } }
            }
            else -> Entrega.texto("text/plain", "", 404)
        }
    }
    private var porta = 0

    @Before fun ligar() {
        pasta = PastaBornal(pastas.newFolder("Bornal")).apply { preparar("leia") }
        pasta.arquivos.gravar("biblioteca/água 1.zim") { it.write(conteudo) }
        pasta.registrar("biblioteca/água 1.zim", TipoItem.BIBLIOTECA, "1", "Água")
        pasta.arquivos.gravarTexto("pessoal/copia-pessoal.bornal", "SEGREDO")
        pasta.arquivos.gravarTexto("biblioteca/fora-do-indice.txt", "SEGREDO")
        porta = servidor.ligar(listOf(0))
    }

    @After fun desligar() = servidor.desligar()

    /** Pedido escrito à mão, para mandar o que nenhum navegador manda. */
    private fun cru(texto: String): String = Socket("127.0.0.1", porta).use { tomada ->
        tomada.soTimeout = 5_000
        runCatching { tomada.getOutputStream().run { write(texto.toByteArray(Charsets.ISO_8859_1)); flush() } }
        runCatching { tomada.getInputStream().readBytes().toString(Charsets.UTF_8) }.getOrDefault("")
    }

    private fun pegar(caminho: String, mais: String = "", metodo: String = "GET") = cru("$metodo $caminho HTTP/1.1\r\nHost: 127.0.0.1:$porta\r\nConnection: close\r\n$mais\r\n")
    private fun String.codigo() = substringAfter(' ').substringBefore(' ')

    @Test fun respondeEMantemAConexao() {
        assertTrue(pegar("/ola?q=%C3%A9%20isso").endsWith("olá GET é isso"))
        assertTrue(pegar("/ola", metodo = "HEAD").endsWith("\r\n\r\n"))
        assertEquals(2, Regex("olá GET").findAll(cru("GET /ola HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\nGET /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n")).count())
        assertEquals("404", pegar("/nada").codigo()); assertEquals("404", pegar("/erro").codigo())
    }

    @Test fun recusaPedidoMalicioso() {
        val casos = mapOf(
            "GET /ola HTTP/1.1\r\n\r\n" to "403", "GET /ola HTTP/1.1\r\nHost: farol.exemplo.com\r\n\r\n" to "403",
            "DELETE /ola HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n" to "405", "GET http://a/ola HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n" to "400", "lixo\r\n\r\n" to "400",
            "POST /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 99999999\r\n\r\n" to "413", "POST /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: -1\r\n\r\n" to "400",
            "POST /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n" to "411",
            "POST /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nOrigin: http://outro.site\r\nContent-Length: 0\r\n\r\n" to "403",
        )
        casos.forEach { (pedido, codigo) -> assertEquals(pedido, codigo, cru(pedido).codigo()) }
        // Estes fecham a conexão sem resposta e sem derrubar o servidor.
        assertEquals("", cru("GET /${"a".repeat(20_000)} HTTP/1.1\r\n\r\n"))
        assertEquals("", cru("GET /ola HTTP/1.1\r\n" + "A: b\r\n".repeat(200) + "\r\n"))
        assertEquals("", cru("GET /ola HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 1\r\nContent-Length: 2\r\n\r\n"))
        assertTrue(pegar("/ola").endsWith("olá GET "))
    }

    @Test fun formularioChega() {
        val corpo = "texto=dia+bom%21"
        assertTrue(cru("POST /ola HTTP/1.1\r\nHost: 127.0.0.1:$porta\r\nOrigin: http://127.0.0.1:$porta\r\nConnection: close\r\nContent-Length: ${corpo.length}\r\n\r\n$corpo").endsWith("olá POST dia bom!"))
    }

    @Test fun soEntregaOQueEstaNoIndice() {
        val ruins = listOf("pessoal/copia-pessoal.bornal", "../pessoal/copia-pessoal.bornal", "biblioteca/../pessoal/copia-pessoal.bornal", "biblioteca/%2e%2e/pessoal/copia-pessoal.bornal", "%2e%2e%2fpessoal%2fcopia-pessoal.bornal", "PESSOAL/copia-pessoal.bornal", "biblioteca/fora-do-indice.txt", "indice.json", "/etc/passwd", "%2fetc%2fpasswd", "..%5cpessoal%5ccopia-pessoal.bornal", "biblioteca%00", "")
        ruins.forEach { caminho -> val lido = pegar("/pacote/$caminho"); assertEquals(caminho, "404", lido.codigo()); assertTrue(caminho, "SEGREDO" !in lido) }
    }

    @Test fun faixas() {
        val alvo = "/pacote/" + Endereco.codificar("biblioteca/água 1.zim")
        assertEquals("206", pegar(alvo, "Range: bytes=0-9\r\n").codigo()); assertTrue("Content-Range: bytes 0-9/3000000" in pegar(alvo, "Range: bytes=0-9\r\n"))
        assertEquals("416", pegar(alvo, "Range: bytes=3000000-\r\n").codigo()); assertEquals("416", pegar(alvo, "Range: bytes=9-3\r\n").codigo())
        // Formas que não atendemos recebem o arquivo inteiro, como manda a regra.
        assertEquals("200", pegar(alvo, "Range: bytes=-5\r\n").codigo())
        val pedaco = Conexao(SocketFactory.getDefault()).pedir("http://127.0.0.1:$porta$alvo", 2_999_000) { it.entrada.readBytes() }
        assertArrayEquals(conteudo.copyOfRange(2_999_000, 3_000_000), pedaco)
    }

    @Test fun outroBornalBaixaComRetomada() {
        val destino = RaizSegura(pastas.newFolder("outro"))
        val item = pasta.lerIndice().itens.single()
        val pacote = Pacote("x", item.nome, item.tipo, item.versao, "http://127.0.0.1:$porta/pacote/${Endereco.codificar(item.caminho)}", item.tamanho, item.caminho, sha256 = item.sha256)
        val baixador = Baixador(destino, Conexao(SocketFactory.getDefault()))
        var feito = 0L
        assertTrue(runCatching { baixador.baixar(pacote, parar = { feito > 1_000_000 }) { f, _ -> feito = f } }.exceptionOrNull() is DownloadParado)
        assertTrue(destino.tamanhoParcial(item.caminho) in 1_000_000..<3_000_000)
        var primeiro = 0L
        baixador.baixar(pacote, parar = { false }) { f, _ -> if (primeiro == 0L) primeiro = f }
        assertTrue("continuou de onde parou", primeiro > 1_000_000)
        assertEquals(item.sha256, destino.sha256(item.caminho))
    }

    @Test fun redeQueNaoELocalNaoRecebeNada() {
        daRede = false
        assertEquals("", pegar("/ola"))
        daRede = true
        assertTrue(pegar("/ola").endsWith("olá GET "))
    }

    @Test fun muitosAoMesmoTempoEDesligaDeVez() {
        val alvo = "/pacote/" + Endereco.codificar("biblioteca/água 1.zim")
        val pessoas = Executors.newFixedThreadPool(30)
        val lidos = (1..30).map { pessoas.submit<Int> { Conexao(SocketFactory.getDefault()).baixar("http://127.0.0.1:$porta$alvo", 4_000_000).size } }.map { it.get(20, TimeUnit.SECONDS) }
        pessoas.shutdown()
        assertTrue(lidos.all { it == conteudo.size })
        servidor.desligar()
        porta = servidor.ligar(listOf(0)); assertTrue(pegar("/ola").endsWith("olá GET "))
        // Desligou, ninguém mais entra: nem no instante seguinte. Ligação da porta com ela mesma, que o Linux às vezes faz, não conta.
        repeat(300) {
            servidor.desligar()
            val entrou = runCatching { Socket("127.0.0.1", porta).use { it.localPort != porta } }.getOrDefault(false)
            assertFalse("volta $it", entrou)
            porta = servidor.ligar(listOf(0))
        }
    }
}
