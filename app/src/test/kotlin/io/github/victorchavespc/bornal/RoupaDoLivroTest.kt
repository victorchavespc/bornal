package io.github.victorchavespc.bornal

import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.RoupaDoLivro
import io.github.victorchavespc.bornal.ui.css
import io.github.victorchavespc.bornal.ui.trocada
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** As cores que chegam à página do livro, de dia e à noite. Como ela fica desenhada, o robô confere no emulador. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class RoupaDoLivroTest {
    private fun naPagina(estilo: String, nome: String) = Color(0xFF000000 or Regex("--b-$nome:#([0-9a-f]{6})").findAll(estilo).single().groupValues[1].toLong(16))

    private fun parecida(esperada: Color, veio: Color) =
        assertTrue("${esperada.css()} e ${veio.css()}", listOf(esperada.red - veio.red, esperada.green - veio.green, esperada.blue - veio.blue).all { abs(it) < 0.012f })

    @Test fun aPaginaSaiNasCoresDoApp() {
        for ((paleta, escuro) in listOf(Paleta.CLARA to false, Paleta.SOL to false, Paleta.ESCURA to true)) {
            val estilo = RoupaDoLivro.estilo(paleta)
            // À noite a página inteira passa pelo filtro que troca as cores: é depois dele que a cor tem de ser a do app.
            fun vista(nome: String) = naPagina(estilo, nome).let { if (escuro) it.trocada() else it }
            paleta.esquema.run { listOf("papel" to background, "tinta" to onBackground, "fraca" to onSurfaceVariant, "cartao" to surfaceContainer, "campo" to surfaceContainerHigh, "traco" to outlineVariant, "marca" to primary) }
                .forEach { (nome, cor) -> parecida(cor, vista(nome)) }
            assertEquals(escuro, "invert(1)" in estilo)
        }
        // A luz vermelha entra por cima da página escura: ligá-la não pede a página de novo.
        assertEquals(RoupaDoLivro.estilo(Paleta.ESCURA), RoupaDoLivro.estilo(Paleta.LUZ_VERMELHA))
    }

    @Test fun aFolhaDeEstiloEstaInteira() {
        val estilo = RoupaDoLivro.estilo(Paleta.ESCURA)
        assertTrue(estilo.startsWith("<style>") && estilo.endsWith("</style>")); assertEquals(1, Regex("<").findAll(estilo.removeSuffix("</style>")).count())
        assertEquals(estilo.count { it == '{' }, estilo.count { it == '}' }); assertEquals(estilo.count { it == '(' }, estilo.count { it == ')' })
        assertFalse("\n" in estilo); assertFalse("$" in estilo)
    }

    /** O navegador embutido de fábrica do Android 10 é de 2019: palavra que ele não conhece anula a regra inteira. */
    @Test fun oNavegadorAntigoSoRecebeOQueEntende() {
        for (paleta in listOf(Paleta.CLARA, Paleta.SOL, Paleta.ESCURA)) {
            val nova = RoupaDoLivro.estilo(paleta); val antiga = RoupaDoLivro.estilo(paleta, antigo = true)
            for (novidade in listOf(":is(", ":has(")) assertTrue(novidade in nova)
            val escolhas = Regex("([^{}]+)\\{").findAll(antiga).joinToString("\n") { it.groupValues[1] }
            for (novidade in listOf(":is(", ":has(", ":where(")) assertFalse(novidade, novidade in escolhas)
            Regex(":not\\([^)]*\\)").findAll(escolhas).forEach { assertFalse(it.value, it.value.contains(',') || it.value.contains(' ')) }
            assertEquals(antiga.count { it == '{' }, antiga.count { it == '}' }); assertEquals(antiga.count { it == '(' }, antiga.count { it == ')' })
            assertFalse("escolha vazia", Regex(",\\s*[,{]|\\}\\s*[,{]").containsMatchIn(antiga))
            // Cada título ganha a sua regra, e a folga em volta da página não depende do que há dentro dela.
            for (titulo in listOf("h1.firstHeading", "#titleHeading", ".mw-parser-output h2", ".mw-parser-output h6")) assertTrue(titulo, "body.mediawiki $titulo" in escolhas)
            assertTrue("body.mediawiki{padding:4px 16px 72px}" in antiga)
        }
        // À noite, quem troca de cor é o corpo: na raiz, o papel em volta dele ficaria branco.
        val noite = RoupaDoLivro.estilo(Paleta.ESCURA, antigo = true)
        assertTrue("html{background:#000000!important}" in noite && "body,img,video" in noite && "html{filter" !in noite)
        // Sem saber qual é o navegador, vale a roupa que serve em todos.
        assertTrue(RoupaDoLivro.navegadorAntigo(ApplicationProvider.getApplicationContext()))
    }

    @Test fun soAsLetrasDoAppSaemPeloLivro() {
        val contexto = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Toda letra que a folha pede existe, e nada além delas é entregue.
        val pedidas = Regex("src:url\\(/([^)]+)\\)").findAll(RoupaDoLivro.estilo(Paleta.CLARA)).map { it.groupValues[1] }.toList()
        assertEquals(3, pedidas.size)
        for (letra in pedidas) RoupaDoLivro.letra(contexto, letra).let { assertNotNull(letra, it); assertEquals("font/ttf", it!!.mimeType); assertEquals(0x00010000, java.io.DataInputStream(it.data).use { d -> d.readInt() }) }
        for (outro in listOf("cartaz.ttf", ".bornal/", ".bornal/outra.ttf", ".bornal/../cartaz.ttf", "A/.bornal/cartaz.ttf", "")) assertNull(outro, RoupaDoLivro.letra(contexto, outro))
    }
}
