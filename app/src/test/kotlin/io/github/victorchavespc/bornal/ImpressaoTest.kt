package io.github.victorchavespc.bornal

import android.content.pm.PackageManager
import android.print.PrintAttributes
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.impressao.Impressora
import io.github.victorchavespc.bornal.impressao.Impressos
import io.github.victorchavespc.bornal.impressao.comMargem
import io.github.victorchavespc.bornal.nucleo.Tema
import java.io.File
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** O que vai para o papel. A tela de impressão do Android só existe no aparelho: lá, quem prova é o robô (`Imprime`). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppDeTeste::class)
class ImpressaoTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val impressos get() = Impressos(app)
    private val guias get() = app.servicos.guias.value!!

    @Before fun abrir() { runBlocking { app.servicos.guias.filterNotNull().first() } }

    /** As páginas ficam em build/telas/papel, para olhar num navegador. */
    private fun guardar(nome: String, pagina: String) = File("build/telas/papel/$nome.html").run { parentFile!!.mkdirs(); writeText(pagina) }

    @Test fun todoGuiaVaiInteiroEComAsFontes() = Tema.entries.flatMap(guias::doTema).forEach { guia ->
        val pagina = impressos.guia(guia).pagina
        guia.secoes.flatMap { listOf(it.titulo) + it.texto + it.passos + it.itens }.forEach { assertTrue("${guia.id}: $it", it.semSinais() in pagina) }
        guia.fontes.forEach { assertTrue("${guia.id}: ${it.endereco}", it.endereco.semSinais() in pagina) }
        guia.ligar?.let { assertTrue(guia.id, "Ligar $it" in pagina) }
        // Nada de fora, nem código, nem o que só serve na tela.
        assertFalse(guia.id, Regex("<script|<a |<img|src='|Toque para abrir").containsMatchIn(pagina))
    }

    private fun String.semSinais() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    @Test fun assuntoInteiroComecaPelaLista() {
        val doTema = guias.doTema(Tema.SEM_SOCORRO)
        val pagina = impressos.guias("Sem socorro", doTema).pagina
        assertEquals(doTema.size, Regex("<article>").findAll(pagina).count())
        doTema.forEach { assertTrue(pagina.indexOf("<li>${it.titulo.semSinais()}</li>") in 1 until pagina.indexOf("<article>")) }
        guardar("guia", impressos.guia(guias.guia("hemorragia")!!).pagina); guardar("tabela", impressos.guia(guias.guia("radio")!!).pagina); guardar("assunto", pagina)
    }

    @Test fun formularioDeixaLinhasNoQueFalta() {
        val pagina = impressos.formulario("Plano de família", listOf("Encontro perto de casa" to "Portão da <escola>\nou a praça", "Rádio" to " ", "Quem busca" to ""), "Mantenha em dia.").pagina
        assertTrue("Portão da &lt;escola&gt;<br>ou a praça" in pagina)
        assertEquals(4, Regex("<div class='linha'>").findAll(pagina).count())
        guardar("plano", pagina)
        guardar("caminho", impressos.passos("Até o hospital", "Saindo de casa. 12 min, 3 km", listOf("Depois de 200 m, vire à direita", "Depois de 1 km, siga em frente")).pagina)
    }

    @Test fun aFolhaTemMargemEAImpressoraPodePedirMais() {
        fun folha(margem: PrintAttributes.Margins) = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setResolution(PrintAttributes.Resolution("r", "r", 300, 300)).setMinMargins(margem).setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME).build()
        val semMargem = comMargem(folha(PrintAttributes.Margins.NO_MARGINS))
        assertEquals(PrintAttributes.Margins(630, 630, 630, 630), semMargem.minMargins)
        assertEquals(PrintAttributes.MediaSize.ISO_A4, semMargem.mediaSize); assertEquals(PrintAttributes.COLOR_MODE_MONOCHROME, semMargem.colorMode)
        assertEquals(PrintAttributes.Margins(630, 900, 630, 630), comMargem(folha(PrintAttributes.Margins(100, 900, 0, 0))).minMargins)
    }

    @Test fun soImprimeOndeHaImpressao() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_PRINTING, false); assertFalse(Impressora.existe(app))
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_PRINTING, true); assertTrue(Impressora.existe(app))
    }
}
