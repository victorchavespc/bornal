package io.github.victorchavespc.bornal

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.dados.Cofre
import io.github.victorchavespc.bornal.farol.Entregador
import io.github.victorchavespc.bornal.farol.Farol
import io.github.victorchavespc.bornal.farol.RedePropria
import io.github.victorchavespc.bornal.farol.Visita
import io.github.victorchavespc.bornal.farol.Vizinho
import io.github.victorchavespc.bornal.farol.html
import io.github.victorchavespc.bornal.farol.paraQr
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** O Farol inteiro, com pasta e guias de verdade, visitado pela rede do próprio computador. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 31, 33, 34, 36], application = AppDeTeste::class)
class FarolTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos
    /** O Keystore não existe fora do aparelho. */
    private val cofre = object : Cofre {
        override fun cifrar(aberto: ByteArray) = aberto.map { (it.toInt() xor 90).toByte() }.toByteArray()
        override fun decifrar(cifrado: ByteArray) = cifrar(cifrado)
    }
    private fun novoFarol() = Farol(app, servicos.escopo, servicos.ajustes, servicos.presenca, servicos.armazenamento, { servicos.guias.value }, servicos.biblioteca, cofre, listOf(0))
    private lateinit var farol: Farol
    private lateinit var pasta: PastaBornal
    private val raiz get() = "http://127.0.0.1:${farol.estado.value.porta}"

    @Before fun ligar() = runBlocking {
        servicos.guias.filterNotNull().first()
        servicos.armazenamento.reavaliar()
        pasta = servicos.armazenamento.pasta()
        pasta.arquivos.gravarTexto("biblioteca/documentos/recibo.txt", "PARTICULAR")
        pasta.registrar("biblioteca/documentos/recibo.txt", TipoItem.DOCUMENTO, "", "recibo.txt")
        pasta.arquivos.gravar("biblioteca/codigo/p.zip") { it.write(ByteArray(700_000) { b -> b.toByte() }) }
        pasta.registrar("biblioteca/codigo/p.zip", TipoItem.CODIGO, "1", "dono/<projeto>")
        pasta.arquivos.gravarTexto("pessoal/copia-pessoal.bornal", "SEGREDO")
        farol = novoFarol(); farol.ligar()
        assertTrue(farol.estado.value.ligado)
    }

    @After fun desligar() = farol.desligar()

    private fun pegar(caminho: String, corpo: String? = null): Pair<Int, String> = (URI("$raiz$caminho").toURL().openConnection() as HttpURLConnection).run {
        instanceFollowRedirects = false
        if (corpo != null) { doOutput = true; outputStream.use { it.write(corpo.toByteArray()) } }
        val codigo = responseCode
        codigo to (if (codigo < 400) inputStream else errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
    }

    @Test fun mostraGuiasEBusca() {
        val (codigo, inicio) = pegar("/")
        assertEquals(200, codigo); assertTrue("Primeiros socorros" in inicio && "Mural de recados" in inicio && "dono/&lt;projeto&gt;" in inicio)
        // Todo link da página inicial e dos temas abre.
        val links = Regex("href='(/[^']*)'").findAll(inicio).map { it.groupValues[1] }.toSet()
        assertTrue(links.size > 10)
        links.forEach { assertEquals(it, 200, pegar(it).first) }
        servicos.guias.value!!.todos.forEach { guia -> pegar("/guia/${guia.id}").let { (c, texto) -> assertEquals(200, c); assertTrue(guia.id, guia.veja.all { "href='/guia/$it'" in texto } && guia.fontes.first().endereco.substringBefore('&') in texto) } }
        val (_, busca) = pegar("/busca?q=" + URLEncoder.encode("picada de cobra", "UTF-8"))
        assertTrue(busca.indexOf("/guia/") > 0)
        assertTrue("&lt;script&gt;alert(1)" in pegar("/busca?q=" + URLEncoder.encode("<script>alert(1)", "UTF-8")).second)
        assertEquals(404, pegar("/nada").first); assertEquals(404, pegar("/guia/../../pessoal").first)
    }

    /** As páginas ficam em build/telas/farol, para olhar num navegador. */
    @Test fun paginasVestemORoupaDoApp() {
        pegar("/mural", "quem=Ana&texto=" + URLEncoder.encode("Água na praça às 17h.\nTragam galão.", "UTF-8")); pegar("/mural", "texto=" + URLEncoder.encode("A ponte do rio está fechada.", "UTF-8"))
        val paginas = listOf("/", "/mural", "/escrever", "/instalar", "/nada", "/busca?q=cobra", "/busca?q=xyzw", "/guia/hemorragia", "/guia/parada-cardiaca", "/guia/insulina", "/riscos") + Tema.entries.map { "/tema/${it.pasta}" }
        val destino = File("build/telas/farol").apply { deleteRecursively(); mkdirs() }
        for (caminho in paginas) {
            val (codigo, texto) = pegar(caminho)
            assertEquals(caminho, if (caminho == "/nada") 404 else 200, codigo)
            assertFalse(caminho, "<script" in texto || "javascript:" in texto || Regex(" on[a-z]+=").containsMatchIn(texto))
            // Todo desenho tem traço, e nenhum fica sem nome na folha de estilo nem com número quebrado.
            assertFalse(caminho, "<path d='null'" in texto || "viewBox=''" in texto || "--papel:var(--)" in texto)
            assertTrue(caminho, "<svg" in texto && "<title>" in texto && Regex("<h1>[^<]+</h1>").findAll(texto).count() == 1)
            File(destino, caminho.replace(Regex("[^a-z0-9-]"), "_") + ".html").writeText(texto)
        }
        // O que fazer sem socorro vem à parte, e o porquê de cada passo, em letra menor.
        assertTrue(Regex("<section class='sozinho'><h2>Se o socorro não vem</h2>.+</section>").containsMatchIn(pegar("/guia/hemorragia").second)); assertTrue("<small class='porque'>" in pegar("/guia/insulina").second)
        assertTrue("href='/riscos'" in pegar("/").second)
        pegar("/guia/hemorragia").second.let { assertTrue("Não é consulta médica nem substitui o socorro" in it && "href='/riscos'" in it) }
        // As mesmas gravuras do app, com a descrição para quem não vê a tela.
        val rcp = servicos.guias.value!!.guia("parada-cardiaca")!!
        val figuras = rcp.secoes.flatMap { it.dosPassos.values + it.dosItens.values }
        assertEquals(5, figuras.size)
        pegar("/guia/${rcp.id}").second.let { pagina -> figuras.forEach { assertTrue(it.nome, "<div class='quadro barro' role='img' aria-label='${it.descricao.html()}'><svg" in pagina) } }
        // O cartão do início e a capa do assunto têm o mesmo nome: é o que faz um crescer até virar o outro.
        val inicio = pegar("/").second
        // Num navegador de 2019, medida desconhecida anula só a linha dela: antes vem uma que ele entende. E "gap" ali só vale nas grades.
        for (regra in Regex("\\{[^{}]*\\}").findAll(inicio.substringAfter("<style>").substringBefore("</style>")).map { it.value }) {
            if ("gap:" in regra) assertTrue(regra, "display:grid" in regra)
            for (medida in Regex("[{;]([a-z-]+):[^;}]*(?<![a-z])(?:min|max|clamp)\\(").findAll(regra).map { it.groupValues[1] }) assertEquals(regra, 2, Regex("[{;](?:$medida|${medida.substringBefore('-')}):").findAll(regra).count())
        }
        Tema.entries.forEach { tema -> "view-transition-name:${tema.pasta}'".let { nome -> assertEquals(1, inicio.split(nome).size - 1); assertTrue(nome in pegar("/tema/${tema.pasta}").second) } }
        for (letra in Regex("url\\((/letras/[^)]+)\\)").findAll(inicio).map { it.groupValues[1] }.toList().also { assertEquals(3, it.size) }) (URI("$raiz$letra").toURL().openConnection() as HttpURLConnection).run {
            assertEquals("font/ttf", contentType); assertTrue("immutable" in getHeaderField("Cache-Control"))
            val dados = inputStream.use { it.readBytes() }
            assertEquals(0x00010000, java.nio.ByteBuffer.wrap(dados).int); File(destino, letra.substringAfterLast('/').substringBefore('?')).writeBytes(dados)
        }
        assertEquals(404, pegar("/letras/../indice.json").first); assertTrue("<path" in pegar("/marca.svg").second)
        File(destino, "marca.svg").writeText(pegar("/marca.svg").second)
    }

    @Test fun nadaPessoalSai() {
        assertFalse("recibo" in pegar("/").second); assertFalse("recibo" in pegar("/bornal.json").second); assertFalse("copia-pessoal" in pegar("/bornal.json").second)
        for (caminho in listOf("biblioteca/documentos/recibo.txt", "pessoal/copia-pessoal.bornal", "biblioteca/../pessoal/copia-pessoal.bornal", "biblioteca%2F..%2Fpessoal%2Fcopia-pessoal.bornal", "PESSOAL/copia-pessoal.bornal", "indice.json", "%2e%2e/%2e%2e/etc/passwd")) {
            val (codigo, texto) = pegar("/pacote/$caminho")
            assertEquals(caminho, 404, codigo); assertFalse("SEGREDO" in texto || "PARTICULAR" in texto)
        }
        servicos.ajustes.mudarFarolDocumentos(true)
        assertEquals(200 to "PARTICULAR", pegar("/pacote/biblioteca/documentos/recibo.txt")); assertEquals(404, pegar("/pacote/pessoal/copia-pessoal.bornal").first)
        servicos.ajustes.mudarFarolDocumentos(false)
    }

    @Test fun muralPeloNavegador() {
        assertEquals(303, pegar("/mural", "quem=Ana&texto=" + URLEncoder.encode("<b>Água</b> na praça", "UTF-8")).first)
        val texto = pegar("/mural").second
        assertTrue("&lt;b&gt;Água&lt;/b&gt; na praça" in texto && "Ana" in texto && "<b>Água" !in texto)
        repeat(Mural.POR_JANELA) { pegar("/mural", "texto=n$it") }
        assertEquals(429, pegar("/mural", "texto=mais").first)
        // Continua lá depois de reabrir o app, e no disco não há texto aberto.
        assertEquals(farol.mural.todos(), novoFarol().mural.todos()); assertTrue(farol.mural.todos().isNotEmpty())
        val guardado = File(app.noBackupFilesDir, "farol/mural").readBytes().toString(Charsets.UTF_8)
        assertFalse("Ana" in guardado || "praça" in guardado)
    }

    @Test fun ocupaEnquantoLigadoELiberaAoDesligar() {
        assertTrue(Ocupacao.FAROL in servicos.presenca.ocupacoes.value)
        val antes = raiz
        farol.desligar()
        assertFalse(Ocupacao.FAROL in servicos.presenca.ocupacoes.value); assertFalse(farol.estado.value.ligado)
        assertTrue(runCatching { URI("$antes/").toURL().openConnection().getInputStream() }.isFailure)
        farol.ligar(); assertEquals(200, pegar("/").first)
    }

    @Test fun outroBornalCopiaTudoEConfere() = runBlocking<Unit> {
        val visita = Visita(app, servicos.escopo, servicos.armazenamento, servicos.presenca, servicos.atualizador, espera = 100)
        val vizinho = visita.visitar(raiz)!!
        assertEquals(BuildConfig.VERSION_NAME, vizinho.vitrine.versao); assertEquals(listOf("dono/<projeto>"), vizinho.vitrine.itens.map { it.nome })
        assertNull(visita.visitar("http://127.0.0.1:1")); assertNull(visita.visitar("http://192.0.2.1:8080")); assertNull(visita.visitar("$raiz/guia"))
        // Este celular perde o pacote e o recebe de volta do vizinho, que aqui é ele mesmo com outro nome de arquivo.
        val item = vizinho.vitrine.itens.single()
        val outro = item.copy(caminho = "biblioteca/codigo/recebido.zip")
        val falso = Vizinho(raiz, vizinho.vitrine)
        visita.copiar(falso, listOf(outro, item))
        val fim = withTimeout(20_000) { visita.copia.filterNotNull().first { it.terminou } }
        assertEquals(setOf(item.caminho), fim.prontos); assertEquals(setOf(outro.caminho), fim.falhas.keys)
        assertTrue(pasta.lerIndice().itens.none { it.caminho == outro.caminho }); assertFalse(pasta.arquivos.existe(outro.caminho))
        withTimeout(5_000) { servicos.presenca.ocupacoes.first { Ocupacao.COPIA !in it } }
        visita.fechar(); assertNull(visita.copia.value)
    }

    @Test fun enderecoDigitado() {
        mapOf(
            "192.168.0.5" to "http://192.168.0.5:8080", " http://192.168.0.5:8081/ " to "http://192.168.0.5:8081", "192.168.0.5:8080/instalar" to "http://192.168.0.5:8080",
            "192.168.0.500" to null, "exemplo.com" to null, "192.168.0.5:99999" to null, "https://192.168.0.5" to null, "" to null,
        ).forEach { (digitado, certo) -> assertEquals(digitado, certo, Visita.ler(digitado)) }
        assertEquals("""WIFI:T:WPA;S:Casa\; 2;P:a\\b\:c;;""", RedePropria("Casa; 2", """a\b:c""").paraQr())
    }

    @Test fun enviaOInstaladorENadaMais() {
        val envio = Entregador.enviarApp(app)!!
        @Suppress("DEPRECATION") val dentro = envio.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        @Suppress("DEPRECATION") val uri = dentro.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        val entregador = Robolectric.setupContentProvider(Entregador::class.java, "io.github.victorchavespc.bornal.entregador")
        assertEquals("application/vnd.android.package-archive", entregador.getType(uri))
        entregador.openFile(uri, "r").use { assertEquals(pasta.arquivos.tamanho(PastaBornal.INSTALADOR), it.statSize) }
        entregador.query(uri, null, null, null, null).use { it.moveToFirst(); assertEquals("Bornal.apk", it.getString(0)) }
        for (ruim in listOf("pessoal/copia-pessoal.bornal", "../pessoal/copia-pessoal.bornal", "indice.json", "")) assertTrue(ruim, runCatching { entregador.openFile(Entregador.endereco(app, ruim), "r") }.exceptionOrNull() is FileNotFoundException)
        assertTrue(runCatching { entregador.openFile(uri, "rw") }.exceptionOrNull() is FileNotFoundException)
    }
}
