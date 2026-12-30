package io.github.victorchavespc.bornal

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpServer
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.biblioteca.Guardador
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Vitrine
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files

/** O Robolectric só conta um lugar de armazenamento: o segundo, como num celular com cartão, entra aqui. */
class AppComCartao : AppDeTeste() {
    var cartao: File? = null
    override fun getExternalFilesDirs(tipo: String?): Array<File?> = arrayOf(getExternalFilesDir(tipo), cartao)
}

/** O cartão de memória no app inteiro: entra, recebe download, sai do celular e volta. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppComCartao::class)
class CartaoSdAppTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppComCartao>()
    private val servicos get() = app.servicos
    private val pasta get() = servicos.armazenamento
    private val estado get() = pasta.estado.value!!
    private lateinit var servidor: HttpServer
    private lateinit var doApp: File
    private val id get() = doApp.path.substringBefore("/Android/").substringAfterLast('/')
    private val noCartao get() = File(if (Build.VERSION.SDK_INT >= 30) doApp.path.substringBefore("/Android/") else doApp.path, "Bornal")

    @Before fun preparar() = runBlocking<Unit> {
        Conexao.trancada = true
        servicos.abertura.join()
        if (Build.VERSION.SDK_INT >= 30) shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.permissionToOp(Manifest.permission.MANAGE_EXTERNAL_STORAGE)!!, app.applicationInfo.uid, app.packageName, AppOpsManager.MODE_ALLOWED)
        else shadowOf(app).grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        ShadowEnvironment.addExternalDir("celular")
        doApp = File(Files.createTempDirectory("volumes").toFile(), "1A2B-3C4D/Android/data/${app.packageName}/files").apply { mkdirs() }
        app.cartao = doApp
        mudarCartao(Environment.MEDIA_MOUNTED)
        servidor = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        servidor.createContext("/") { troca -> val corpo = "conteúdo de ${troca.requestURI.path}".toByteArray(); troca.sendResponseHeaders(200, corpo.size.toLong()); troca.responseBody.use { it.write(corpo) } }
        servidor.start()
        pasta.reavaliar()
        assertTrue("A pasta única foi liberada: ${runCatching { Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager() }}", estado.pastaUnica)
    }

    @After fun desligar() { servidor.stop(0) }

    private fun mudarCartao(situacao: String) = ShadowEnvironment.setExternalStorageState(doApp, situacao)
    private fun pacote(caminho: String) = Pacote("p/$caminho", caminho, Pacote("", "", TipoItem.OUTRO, "", "", 0, caminho).tipo, "1", "http://127.0.0.1:${servidor.address.port}/$caminho", 0, caminho)
    private suspend fun baixar(vararg caminhos: String) {
        val downloads = Downloads(app, servicos.ajustes, pasta) { Baixador(it, Conexao(javax.net.SocketFactory.getDefault())) }
        downloads.pedir(caminhos.map(::pacote)); assertTrue(downloads.trabalhar({ false })); assertTrue(downloads.fila.value.isEmpty())
    }
    private fun item(caminho: String) = estado.indice.itens.single { it.caminho == caminho }
    private suspend fun esperar(que: (io.github.victorchavespc.bornal.pasta.EstadoPasta) -> Boolean) = withTimeout(20_000) { pasta.estado.first { it != null && que(it) }!! }

    @Test fun oCartaoAparecePorqueExisteENadaMudaSemAPessoaPedir() = runBlocking<Unit> {
        assertEquals(listOf(id), estado.cartoes.map { it.cartao.id }); assertNull(estado.guardarNo); assertNull(estado.pasta.cartao)
        baixar("ia/a.bin")
        assertFalse(noCartao.exists()); assertEquals("", item("ia/a.bin").cartao)
    }

    @Test fun baixaNoCartaoQuandoAPessoaEscolhe() = runBlocking<Unit> {
        baixar("ia/a.bin"); pasta.guardarEm(id)
        assertEquals(id, estado.guardarNo)
        baixar("ia/b.bin", "mapas/m.pmtiles", "rotas/W40_S15.rd5")
        assertTrue(File(noCartao, "ia/b.bin").isFile); assertTrue(File(noCartao, "mapas/m.pmtiles").isFile)
        assertFalse("A rota fica no celular", File(noCartao, "rotas/W40_S15.rd5").exists())
        assertEquals(listOf("", id, id, ""), listOf("ia/a.bin", "ia/b.bin", "mapas/m.pmtiles", "rotas/W40_S15.rd5").map { item(it).cartao })
        assertEquals(0, estado.problemas); assertEquals("conteúdo de /ia/b.bin", estado.pasta.arquivos.abrir("ia/b.bin").use { it.readBytes().toString(Charsets.UTF_8) })
        assertFalse(File(noCartao, "pessoal").exists()); assertFalse(File(noCartao, "exportados").exists())
        // O vizinho recebe o arquivo, e não fica sabendo do cartão.
        assertTrue(Vitrine.de(estado.indice, "1", 1).itens.single { it.caminho == "ia/b.bin" }.cartao.isEmpty())
        // De volta ao celular, o que está no cartão continua valendo.
        pasta.guardarEm(null); baixar("ia/c.bin")
        assertEquals(listOf(id, ""), listOf("ia/b.bin", "ia/c.bin").map { item(it).cartao })
    }

    @Test fun cartaoTiradoEPostoDeVolta() = runBlocking<Unit> {
        pasta.guardarEm(id); baixar("ia/b.bin")
        mudarCartao(Environment.MEDIA_UNMOUNTED); val guardado = File(noCartao.parentFile, "guardado"); assertTrue(noCartao.renameTo(guardado))
        app.sendBroadcast(Intent(Intent.ACTION_MEDIA_EJECT, Uri.parse("file:///storage/$id"))); shadowOf(app.mainLooper).idle()
        val sem = esperar { it.fora.isNotEmpty() }
        assertEquals(listOf("ia/b.bin"), sem.fora.map { it.caminho }); assertEquals("Não falta: só está fora", 0, sem.problemas); assertTrue(sem.indice.itens.none { it.caminho == "ia/b.bin" }); assertEquals(id, sem.guardarNo)
        assertTrue(servicos.guardiao.problemas(sem).isEmpty())
        baixar("ia/c.bin")
        assertEquals("Sem o cartão, o download fica no celular", "", item("ia/c.bin").cartao)
        assertTrue(guardado.renameTo(noCartao)); mudarCartao(Environment.MEDIA_MOUNTED)
        app.sendBroadcast(Intent(Intent.ACTION_MEDIA_MOUNTED, Uri.parse("file:///storage/$id"))); shadowOf(app.mainLooper).idle()
        assertEquals(id, esperar { it.fora.isEmpty() }.indice.itens.single { it.caminho == "ia/b.bin" }.cartao)
    }

    @Test fun cartaoPerdidoSaiDaLista() = runBlocking<Unit> {
        pasta.guardarEm(id); baixar("ia/b.bin")
        mudarCartao(Environment.MEDIA_REMOVED); noCartao.deleteRecursively(); pasta.medir()
        assertEquals(1, estado.fora.size)
        pasta.esquecerCartao()
        assertTrue(estado.fora.isEmpty()); assertNull(estado.guardarNo); assertEquals(0, estado.problemas); assertTrue(estado.indice.itens.none { it.caminho == "ia/b.bin" })
    }

    @Test fun passaTudoDeUmLadoParaOOutro() = runBlocking<Unit> {
        baixar("ia/a.bin", "mapas/m.pmtiles", "rotas/r.rd5"); pasta.guardarEm(id)
        val guardador: Guardador = servicos.guardador
        guardador.mudarDeLugar(listOf("ia/a.bin", "mapas/m.pmtiles").map(::item), paraOCartao = true)
        withTimeout(20_000) { guardador.estado.first { it?.pronto == true } }
        assertEquals(listOf(id, id, ""), listOf("ia/a.bin", "mapas/m.pmtiles", "rotas/r.rd5").map { item(it).cartao })
        assertFalse(estado.pasta.arquivos.raiz.resolve("ia/a.bin").exists()); assertTrue(File(noCartao, "ia/a.bin").isFile)
        // Quem usa o arquivo pelo caminho de verdade recebe o novo.
        assertEquals(File(noCartao, "ia/a.bin").canonicalPath, estado.pasta.arquivos.resolver("ia/a.bin").canonicalPath)
        guardador.mudarDeLugar(listOf(item("ia/a.bin")), paraOCartao = false)
        withTimeout(20_000) { guardador.estado.first { it?.pronto == true && it.chave == "ia/a.bin" } }
        assertEquals("", item("ia/a.bin").cartao); assertFalse(File(noCartao, "ia/a.bin").exists()); assertEquals(0, estado.problemas)
    }

    /** O segundo pedido chega no mesmo instante em que o primeiro diz que acabou, na mesma linha de execução: tem de valer. */
    @Test fun pedidoFeitoAssimQueOOutroAcabaNaoSePerde() = runBlocking<Unit> {
        baixar("ia/a.bin", "mapas/m.pmtiles"); pasta.guardarEm(id)
        val guardador = servicos.guardador
        guardador.mudarDeLugar(listOf(item("ia/a.bin")), paraOCartao = true)
        withContext(Dispatchers.Unconfined) {
            withTimeout(20_000) { guardador.estado.first { it?.pronto == true } }
            guardador.mudarDeLugar(listOf(item("mapas/m.pmtiles")), paraOCartao = true)
        }
        withTimeout(20_000) { guardador.estado.first { it?.pronto == true && it.chave == "mapas/m.pmtiles" } }
        assertEquals(listOf(id, id), listOf("ia/a.bin", "mapas/m.pmtiles").map { item(it).cartao })
        assertTrue(servicos.presenca.ocupacoes.value.isEmpty())
    }

    /** O botão "Passar para o cartão" aparece com "No celular" marcado, que é como o app vem. */
    @Test fun passaParaOCartaoSemMudarOndeSeBaixa() = runBlocking<Unit> {
        baixar("ia/a.bin", "mapas/m.pmtiles")
        File(estado.pasta.arquivos.raiz, "biblioteca/meu.pdf").writeText("da pessoa"); pasta.medir()
        assertNull(estado.guardarNo); assertNull(estado.pasta.cartao)
        suspend fun passar(caminho: String, tipo: TipoItem, paraOCartao: Boolean) {
            servicos.guardador.mudarDeLugar(listOf(ItemIndice(caminho, tipo, "", caminho, 9, "")), paraOCartao)
            withTimeout(20_000) { servicos.guardador.estado.first { it?.chave == caminho && it.parte == null } }
            assertNull(servicos.guardador.estado.value!!.erro)
        }
        passar("biblioteca/meu.pdf", TipoItem.BIBLIOTECA, true)
        // Arquivo da pessoa não está no índice, e mesmo assim continua à vista, também depois de fechar e abrir o app.
        assertTrue(File(noCartao, "biblioteca/meu.pdf").isFile); pasta.reavaliar(); assertTrue(estado.pasta.arquivos.existe("biblioteca/meu.pdf"))
        passar("ia/a.bin", TipoItem.IA, true)
        assertEquals(id, item("ia/a.bin").cartao); assertNull(estado.guardarNo)
        baixar("ia/b.bin"); assertEquals("", item("ia/b.bin").cartao)
        pasta.guardarEm(null); assertEquals(id, estado.pasta.cartao?.id)
        passar("ia/a.bin", TipoItem.IA, false); assertEquals(id, estado.pasta.cartao?.id)
        passar("biblioteca/meu.pdf", TipoItem.BIBLIOTECA, false)
        assertNull(estado.pasta.cartao); assertEquals("da pessoa", File(estado.pasta.arquivos.raiz, "biblioteca/meu.pdf").readText()); assertEquals(0, estado.problemas)
    }

    @Test fun cartaoEmUsoNaoSeOfereceParaACopia() = runBlocking<Unit> {
        val antes = CopiarTudo.discos(app).size
        pasta.guardarEm(id)
        assertTrue(CopiarTudo.discos(app).none { id in it.raiz })
        if (Build.VERSION.SDK_INT < 30) assertEquals(1, antes)
    }

    @Test fun semPermissaoNaoHaCartao() = runBlocking<Unit> {
        if (Build.VERSION.SDK_INT >= 30) shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.permissionToOp(Manifest.permission.MANAGE_EXTERNAL_STORAGE)!!, app.applicationInfo.uid, app.packageName, AppOpsManager.MODE_ERRORED)
        else shadowOf(app).denyPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        pasta.reavaliar()
        assertFalse(estado.pastaUnica); assertTrue(estado.cartoes.isEmpty())
    }

    @Test fun removerTudoLimpaOCartao() = runBlocking<Unit> {
        pasta.guardarEm(id); baixar("ia/b.bin")
        pasta.removerTudo()
        assertFalse(noCartao.exists()); assertFalse(File(Environment.getExternalStorageDirectory(), PastaBornal.NOME).exists())
    }

    @Test fun arquivoDaPessoaNoCartaoTambemConta() = runBlocking<Unit> {
        pasta.guardarEm(id); File(noCartao, "biblioteca/meu.pdf").writeText("pdf"); pasta.medir()
        assertTrue(estado.pasta.arquivos.existe("biblioteca/meu.pdf")); assertTrue(servicos.biblioteca.acervo.first { lista -> lista.orEmpty().any { it.caminho == "biblioteca/meu.pdf" } } != null)
        pasta.apagar("biblioteca/meu.pdf"); assertFalse(File(noCartao, "biblioteca/meu.pdf").exists())
        val soma = ItemIndice("ia/x.bin", TipoItem.IA, "1", "x", 1, "0".repeat(64)); assertEquals("", soma.cartao)
    }
}
