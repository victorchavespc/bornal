package io.github.victorchavespc.bornal

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.CorDeSocorro
import io.github.victorchavespc.bornal.ui.LocalCorDeSocorro
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.TemaBornal
import io.github.victorchavespc.bornal.ui.papel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Medida da WCAG: 4,5 para texto e 3 para borda de botão e ícone. Na aparência de sol forte, 7 para todo texto. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class ContrasteTest {
    @get:Rule val regra = createComposeRule()

    @Test fun textoSeLeEmTodasAsAparencias() {
        val temas = mutableMapOf<Aparencia, Pair<ColorScheme, CorDeSocorro>>()
        regra.setContent { Aparencia.entries.forEach { a -> TemaBornal(a) { temas[a] = MaterialTheme.colorScheme to LocalCorDeSocorro.current } } }
        regra.waitForIdle()
        val fracos = temas.flatMap { (aparencia, tema) ->
            val (c, socorro) = tema
            val fundos = mapOf("fundo" to c.background, "cartão" to c.surfaceContainer, "cartão alto" to c.surfaceContainerHigh, "cartão mais alto" to c.surfaceContainerHighest)
            val textos = fundos.flatMap { (nome, fundo) ->
                listOf(Triple("texto em $nome", c.onSurface, fundo), Triple("texto fraco em $nome", c.onSurfaceVariant, fundo), Triple("botão de texto em $nome", c.primary, fundo), Triple("erro em $nome", c.error, fundo))
            } + listOf(
                Triple("botão cheio", c.onPrimary, c.primary), Triple("cartão de destaque", c.onPrimaryContainer, c.primaryContainer), Triple("escolhido", c.onSecondaryContainer, c.secondaryContainer),
                Triple("cartão de erro", c.onErrorContainer, c.errorContainer), Triple("socorro", socorro.frente, socorro.fundo),
            )
            val minimo = if (aparencia == Aparencia.SOL_FORTE) 7.0 else 4.5
            textos.mapNotNull { (nome, frente, fundo) -> contraste(frente, fundo).takeIf { it < minimo }?.let { "$aparencia, $nome: %.1f".format(it) } } +
                fundos.mapNotNull { (nome, fundo) -> contraste(c.outline, fundo).takeIf { it < 3 }?.let { "$aparencia, borda em $nome: %.1f".format(it) } }
        }
        assertEquals(Aparencia.entries.size, temas.size)
        assertEquals("", fracos.joinToString("\n"))
    }

    /** As capas dos assuntos: o nome e a contagem de guias, escritos na cor da tinta. */
    @Test fun capaDosAssuntosSeLe() {
        val fracas = Paleta.entries.flatMap { paleta ->
            val minimo = if (paleta == Paleta.SOL) 7.0 else 4.5
            Papel.entries.flatMap { papel ->
                val cores = papel.cores(paleta)
                listOf("nome" to cores.texto, "contagem" to cores.tinta).mapNotNull { (qual, cor) -> contraste(cor, cores.papel).takeIf { it < minimo }?.let { "$paleta, $papel, $qual: %.1f".format(it) } }
            }
        }
        assertEquals("", fracas.joinToString("\n"))
        assertEquals("um papel para cada assunto", Tema.entries.size, Tema.entries.map { it.papel }.toSet().size)
    }

    private fun contraste(a: Color, b: Color): Double {
        val (clara, escura) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (clara + 0.05) / (escura + 0.05)
    }
}
