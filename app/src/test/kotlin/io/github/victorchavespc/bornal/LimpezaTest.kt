package io.github.victorchavespc.bornal

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.ia.RascunhosDaIa
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.Indice
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.Limpeza
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** O que versões antigas deixaram sai sozinho; o que é da pessoa fica. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppDeTeste::class)
class LimpezaTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos

    /** O app também limpa sozinho ao abrir: os restos do teste só entram depois. */
    @Before fun preparar() = runBlocking<Unit> { Conexao.trancada = true; servicos.abertura.join(); servicos.armazenamento.reavaliar() }
    @After fun fechar() { Conexao.trancada = false }

    private suspend fun arquivos() = servicos.armazenamento.pasta().arquivos

    @Test fun tiraOQueSobrouEGuardaOQueEDaPessoa() = runBlocking<Unit> {
        val pasta = servicos.armazenamento.pasta()
        fun por(caminho: String, pacote: String, versao: String): ItemIndice {
            val gravado = pasta.arquivos.gravarTexto(caminho, caminho.repeat(50))
            return ItemIndice(caminho, TipoItem.IA, versao, caminho, gravado.tamanho, gravado.sha256, pacote)
        }
        // Como se o celular tivesse desligado entre a chegada da versão nova e a saída da antiga.
        pasta.gravarIndice(listOf(por("ia/velho.litertlm", "ia/x", "1"), por("ia/novo.litertlm", "ia/x", "2"), por("ia/meu.litertlm", "", "1")).fold(pasta.lerIndice(), Indice::com))
        listOf("mapas/largado.pmtiles", "mapas/na-fila.pmtiles").forEach { pasta.arquivos.gravarTexto("$it.parcial", "x".repeat(1_000)); pasta.arquivos.resolver("$it.parcial").setLastModified(1_000_000_000_000) }
        pasta.arquivos.gravarTexto("biblioteca/documentos/meu.txt", "meu"); pasta.arquivos.gravarTexto("exportados/rota.gpx", "rota"); pasta.arquivos.gravarTexto("pessoal/copia.bin", "copia")
        servicos.armazenamento.medir()
        // Preparos da IA: um solto, da 0.2.2; um de modelo que já saiu; e o do modelo que está em uso.
        val rascunhos = RascunhosDaIa.pasta(app).apply { mkdirs() }
        File(rascunhos, "velho.litertlm_mldrift_program_cache.bin").writeText("x".repeat(500))
        val doVelho = File(rascunhos, RascunhosDaIa.nome(pasta.arquivos.resolver("ia/velho.litertlm"))).apply { mkdirs(); resolve("a.bin").writeText("a") }
        val doNovo = File(rascunhos, RascunhosDaIa.nome(pasta.arquivos.resolver("ia/novo.litertlm"))).apply { mkdirs(); resolve("a.bin").writeText("a") }
        val aposentado = File(app.cacheDir, "velharia").apply { mkdirs(); resolve("a").writeText("a") }

        val limpeza = Limpeza(app, servicos.armazenamento, { emptyList() }, { setOf("mapas/na-fila.pmtiles") }, listOf("cache/velharia")) { 1_800_000_000_000 }
        assertNull(limpeza.ultima.value)
        limpeza.fazer()

        listOf("ia/velho.litertlm", "mapas/largado.pmtiles.parcial").forEach { assertFalse(it, arquivos().existe(it)) }
        listOf("ia/novo.litertlm", "ia/meu.litertlm", "mapas/na-fila.pmtiles.parcial", "biblioteca/documentos/meu.txt", "exportados/rota.gpx", "pessoal/copia.bin", "Instalar-Bornal.apk", "LEIA-ME.txt").forEach { assertTrue(it, arquivos().existe(it)) }
        assertEquals(listOf("Instalar-Bornal.apk", "ia/meu.litertlm", "ia/novo.litertlm"), pasta.lerIndice().itens.map { it.caminho })
        assertEquals("O app inteiro já sabe", pasta.lerIndice(), servicos.armazenamento.estado.value?.indice)
        assertEquals(listOf(doNovo.name), rascunhos.list()!!.toList()); assertFalse(doVelho.exists()); assertFalse(aposentado.exists())
        val ultima = limpeza.ultima.value!!
        assertEquals(1_800_000_000_000, ultima.em)
        assertTrue("${ultima.liberado}", ultima.liberado in 2_300..2_700)

        // Sem nada a tirar, fica a lembrança da última que tirou, inclusive com o app reaberto.
        val depois = Limpeza(app, servicos.armazenamento, { emptyList() }, { setOf("mapas/na-fila.pmtiles") })
        depois.fazer()
        assertEquals(ultima, depois.ultima.value)
    }

    @Test fun modeloTrocadoNaFilaPassaASerONovo() = runBlocking<Unit> {
        val antigo = ModelosDeIa.E4B.copy(versao = "antiga", sha256 = "0".repeat(64), url = "https://example.com/antigo")
        val formato = Json { encodeDefaults = true }
        servicos.ajustes.filaDeDownloads = formato.encodeToString(ListSerializer(Baixa.serializer()), listOf(Baixa(antigo, Situacao.PAUSADO, 700), Baixa(ModelosDeIa.E2B, Situacao.PAUSADO, 900)))
        listOf(antigo, ModelosDeIa.E2B).forEach { arquivos().gravarTexto("${it.caminho}.parcial", "pedaço") }
        val downloads = Downloads(app, servicos.ajustes, servicos.armazenamento)
        downloads.aoAbrir()
        assertEquals(listOf(Baixa(ModelosDeIa.E4B, Situacao.PAUSADO, 0), Baixa(ModelosDeIa.E2B, Situacao.PAUSADO, 900)), downloads.fila.value)
        assertFalse(arquivos().existe("${antigo.caminho}.parcial")); assertTrue(arquivos().existe("${ModelosDeIa.E2B.caminho}.parcial"))
    }

    /**
     * Tudo o que alguma versão já gravou na área interna. Um nome que sai do código precisa entrar em [Limpeza.APOSENTADOS]:
     * sem isso, o que ele guardava ficaria para sempre no celular de quem atualiza.
     */
    @Test fun nadaNaAreaInternaFicaEsquecido() {
        val jaUsados = setOf(
            "cache/aberto", "cache/atualizacao", "cache/cofre", "cache/fotos", "cache/ia", "cache/prova", "files/catalogo", "files/perfis-de-rota", "no_backup/conversa", "no_backup/farol",
            "databases/bornal.db", "databases/busca.db", "shared_prefs/ajustes.xml", "shared_prefs/barometro.xml", "shared_prefs/cofre.xml", "shared_prefs/cronometros.xml", "shared_prefs/ensaio.xml",
            "shared_prefs/guardiao.xml", "shared_prefs/limpeza.xml", "shared_prefs/pane.xml", "shared_prefs/validade.xml",
        )
        val pastas = mapOf("cacheDir" to "cache", "filesDir" to "files", "noBackupFilesDir" to "no_backup")
        val noCodigo = File("src/main/kotlin").walk().filter { it.extension == "kt" }.map { it.readText() }.flatMap { texto ->
            Regex("(cacheDir|filesDir|noBackupFilesDir), \"([^\"]+)\"").findAll(texto).map { "${pastas[it.groupValues[1]]}/${it.groupValues[2]}" } +
                Regex("getSharedPreferences\\(\"([^\"]+)\"").findAll(texto).map { "shared_prefs/${it.groupValues[1]}.xml" } +
                Regex("\"([a-z]+\\.db)\"").findAll(texto).map { "databases/${it.groupValues[1]}" }
        }.toSet()
        assertEquals("Nome novo: inclua-o em jaUsados", emptySet<String>(), noCodigo - jaUsados)
        assertEquals("Nome que saiu do código: inclua-o em Limpeza.APOSENTADOS", emptySet<String>(), jaUsados - noCodigo - Limpeza.APOSENTADOS.toSet())
        assertEquals("Aposentado que voltou a ser usado seria apagado a cada abertura", emptySet<String>(), noCodigo intersect Limpeza.APOSENTADOS.toSet())
    }
}
