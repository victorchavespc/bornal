package io.github.victorchavespc.bornal

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.victorchavespc.bornal.biblioteca.Arquivos
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.biblioteca.Origem
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.LivroDeProva
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.TipoDeArquivo
import io.github.victorchavespc.bornal.nucleo.TipoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A biblioteca com a pasta de verdade e um servidor local no lugar da internet. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35, 36], application = AppDeTeste::class)
class BibliotecaTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private lateinit var servidor: HttpServer
    private val zip = ByteArrayOutputStream().also { saida -> ZipOutputStream(saida).use { it.putNextEntry(ZipEntry("p-1/leia.md")); it.write("olá bornal".toByteArray()); it.closeEntry() } }.toByteArray()

    @Before fun ligar() {
        servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/a.zip") { it.entregar(zip) }
        servidor.createContext("/ruim.zip") { it.entregar("isto não é um zip".toByteArray()) }
        servidor.start()
    }

    @After fun desligar() = servidor.stop(0)

    private fun HttpExchange.entregar(corpo: ByteArray) { sendResponseHeaders(200, corpo.size.toLong()); responseBody.use { it.write(corpo) } }

    private fun pacote(nome: String, versao: String, sha256: String?) = Pacote("teste", "Teste", TipoItem.CODIGO, versao, "http://127.0.0.1:${servidor.address.port}/$nome", 0, "biblioteca/codigo/$versao.zip", sha256 = sha256)

    private fun downloads() = Downloads(app, app.servicos.ajustes, app.servicos.armazenamento) { Baixador(it, Conexao(javax.net.SocketFactory.getDefault())) }

    @Test fun baixaPoeNoIndiceETrocaAVersaoAntiga() = runBlocking<Unit> {
        val armazenamento = app.servicos.armazenamento
        armazenamento.reavaliar()
        val downloads = downloads()
        val sha = MessageDigest.getInstance("SHA-256").digest(zip).joinToString("") { "%02x".format(it) }
        downloads.pedir(listOf(pacote("a.zip", "2026-01", sha)))
        assertTrue(downloads.trabalhar({ false })); assertTrue(downloads.fila.value.isEmpty())
        val pasta = armazenamento.pasta()
        assertEquals(listOf("biblioteca/codigo/2026-01.zip"), pasta.lerIndice().itens.filter { it.tipo == TipoItem.CODIGO }.map { it.caminho })
        downloads.pedir(listOf(pacote("a.zip", "2026-02", null)))
        assertTrue(downloads.trabalhar({ false }))
        assertEquals(listOf("biblioteca/codigo/2026-02.zip"), pasta.lerIndice().itens.filter { it.tipo == TipoItem.CODIGO }.map { it.caminho })
        assertFalse(pasta.arquivos.existe("biblioteca/codigo/2026-01.zip")); assertTrue(pasta.conferir(completo = true).isEmpty())
        // A busca única acha o arquivo dentro do projeto.
        app.servicos.biblioteca.acervo.first { lista -> lista.orEmpty().any { it.versao == "2026-02" } }
        assertEquals(listOf("leia.md"), app.servicos.biblioteca.procurarCodigo("LEIA").single().resultados.map { it.titulo })
    }

    @Test fun livroPostoNaPastaEntraNoIndiceDepoisDeConferido() = runBlocking<Unit> {
        val armazenamento = app.servicos.armazenamento
        armazenamento.reavaliar()
        app.servicos.biblioteca
        val livro = LivroDeProva.montar(linkedMapOf("Abrigo" to "Folhas secas."), zstd = false)
        val pasta = armazenamento.pasta()
        pasta.arquivos.gravar("biblioteca/bom.zim") { it.write(livro) }
        // Cópia que parou no meio, documento solto e lixo em outra pasta não entram.
        pasta.arquivos.gravar("biblioteca/ruim.zim") { it.write(livro.copyOf().also { b -> b[b.size - 1] = (b[b.size - 1] + 1).toByte() }) }
        pasta.arquivos.gravar("biblioteca/documentos/meu.txt") { it.write("x".toByteArray()) }
        pasta.arquivos.gravar("mapas/solto.zim") { it.write(livro) }
        armazenamento.medir()
        val estado = kotlinx.coroutines.withTimeout(20_000) { armazenamento.estado.first { e -> e!!.indice.itens.any { it.caminho == "biblioteca/bom.zim" } }!! }
        assertEquals(listOf("biblioteca/bom.zim"), estado.indice.itens.filter { it.tipo != TipoItem.APP }.map { it.caminho })
        assertTrue(pasta.conferir(completo = true).isEmpty())
    }

    /** O Guardião e a volta das permissões reconferem a pasta a qualquer hora: baixar gigabytes de novo por isso seria um desperdício. */
    @Test fun reconferirAPastaNaoJogaForaOQueBaixou() = runBlocking<Unit> {
        val armazenamento = app.servicos.armazenamento
        armazenamento.reavaliar()
        var pedidos = 0
        servidor.createContext("/lento.zip") { pedidos++; runBlocking { armazenamento.reavaliar() }; it.entregar(zip) }
        val downloads = downloads()
        downloads.pedir(listOf(pacote("lento.zip", "2026-01", null)))
        assertTrue(downloads.trabalhar({ false })); assertEquals(1, pedidos); assertTrue(downloads.fila.value.isEmpty())
        assertEquals(listOf("biblioteca/codigo/2026-01.zip"), armazenamento.pasta().lerIndice().itens.filter { it.tipo == TipoItem.CODIGO }.map { it.caminho })
    }

    @Test fun pedidoFeitoDuranteUmDownloadEntraNaMesmaRodada() = runBlocking<Unit> {
        app.servicos.armazenamento.reavaliar()
        val downloads = downloads()
        servidor.createContext("/primeiro.zip") { downloads.pedir(listOf(pacote("a.zip", "2026-02", null).copy(id = "segundo"))); it.entregar(zip) }
        downloads.pedir(listOf(pacote("primeiro.zip", "2026-01", null)))
        assertTrue(downloads.trabalhar({ false })); assertTrue(downloads.fila.value.isEmpty())
        assertEquals(setOf("teste", "segundo"), app.servicos.armazenamento.pasta().lerIndice().itens.filter { it.tipo == TipoItem.CODIGO }.map { it.pacote }.toSet())
    }

    @Test fun falhaFicaNaTelaENadaEntraNoIndice() = runBlocking<Unit> {
        app.servicos.armazenamento.reavaliar()
        val downloads = downloads()
        downloads.pedir(listOf(pacote("ruim.zip", "2026-01", null)))
        assertTrue(downloads.trabalhar({ false }))
        // O arquivo reprovado foi apagado: a barra volta ao zero.
        assertEquals(Triple(Situacao.FALHOU, FalhaDeDownload.NAO_CONFERE, 0L), downloads.fila.value.single().let { Triple(it.situacao, it.falha, it.feito) })
        assertTrue(app.servicos.armazenamento.pasta().lerIndice().itens.none { it.tipo == TipoItem.CODIGO })
        servidor.stop(0)
        downloads.continuar("teste")
        // Sem rede: fica na fila para tentar depois, e a fila sobrevive ao fechamento do app.
        assertFalse(downloads.trabalhar({ false })); assertEquals(Situacao.NA_FILA, downloads.fila.value.single().situacao)
        assertEquals(1, downloads().fila.value.size)
        downloads.pausar("teste"); assertTrue(downloads.trabalhar({ false })); assertEquals(Situacao.PAUSADO, downloads.fila.value.single().situacao)
        downloads.cancelar("teste"); assertTrue(downloads().fila.value.isEmpty())
    }

    /** Posto por cabo, por outro app ou pelo Quick Share, com o Bornal já aberto. */
    @Test fun arquivoPostoNaPastaApareceAoVoltarParaATela() = runBlocking<Unit> {
        val servicos = app.servicos
        servicos.armazenamento.reavaliar()
        servicos.biblioteca.acervo.first { it != null }
        java.io.File(servicos.armazenamento.pasta().arquivos.raiz, "biblioteca/mapa.txt").writeText("chegou agora")
        org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).use { it.create().start() }
        kotlinx.coroutines.withTimeout(10_000) { servicos.biblioteca.acervo.first { lista -> lista.orEmpty().any { it.caminho == "biblioteca/mapa.txt" } } }
    }

    @Test fun guardaArquivoDeForaEAchaPeloTexto() = runBlocking<Unit> {
        val servicos = app.servicos
        servicos.armazenamento.reavaliar()
        val texto = "Manual do poço.\nA bomba de água precisa de graxa."
        val uri = Uri.parse("content://fora/doc/../../manual.txt")
        val original = java.io.File(app.cacheDir, "fora.txt").apply { writeText(texto) }
        // Quem entrega o arquivo escolhido é outro app: aqui, um provedor de mentira.
        ProvedorDeTeste.arquivo = original
        org.robolectric.Robolectric.setupContentProvider(ProvedorDeTeste::class.java, "fora")
        assertEquals(TipoDeArquivo.TEXTO, servicos.arquivos.tipo(Origem(uri.toString())))
        val caminho = servicos.arquivos.guardar(uri.toString()) {}
        assertEquals("biblioteca/documentos/_.._manual.txt", caminho)
        servicos.documentos.atualizar(servicos.biblioteca.acervo.first { lista -> lista.orEmpty().any { it.caminho == caminho } }!!.filter { it.tipo == TipoItem.DOCUMENTO })
        val achado = servicos.documentos.procurar("agua graxa").single()
        assertEquals(caminho, achado.caminho); assertTrue(achado.trecho, "graxa" in achado.trecho)
        assertTrue(servicos.documentos.procurar("\" OR 1").isEmpty())
        servicos.documentos.atualizar(emptyList()); assertTrue(servicos.documentos.procurar("graxa").isEmpty())
        assertTrue(Arquivos.ehDeFora(uri.toString()))
    }
}

class ProvedorDeTeste : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, modo: String): android.os.ParcelFileDescriptor = android.os.ParcelFileDescriptor.open(arquivo, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    override fun query(uri: Uri, colunas: Array<out String>?, onde: String?, valores: Array<out String>?, ordem: String?): android.database.Cursor = android.database.MatrixCursor(arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf("../../manual.txt")) }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, valores: android.content.ContentValues?): Uri? = null
    override fun delete(uri: Uri, onde: String?, valores: Array<out String>?) = 0
    override fun update(uri: Uri, valores: android.content.ContentValues?, onde: String?, argumentos: Array<out String>?) = 0
    companion object { lateinit var arquivo: java.io.File }
}
