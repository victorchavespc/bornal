package io.github.victorchavespc.bornal

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.LocalPintor
import io.github.victorchavespc.bornal.ui.TemaBornal
import java.lang.Character.isIdeographic
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Celular de 5 polegadas, comum até 2019, descontadas as barras do Android. */
const val CURTA = "pt-rBR-w360dp-h576dp-320dpi"

/**
 * Mostra uma tela sem o app por trás e, quando o teste termina bem, refaz a mesma tela com a maior letra do Android e confere:
 * nada cortado, nada fora da tela, nenhuma palavra quebrada no meio e nenhum botão sem nome para o leitor de tela.
 */
class Vitrine(private val regra: ComposeContentTestRule) : TestRule {
    private var fonte by mutableStateOf(1f)
    private var mostrou = false

    fun mostrar(aparencia: Aparencia = Aparencia.AUTOMATICA, fonte: Float = 1f, tela: @Composable () -> Unit) {
        this.fonte = fonte; mostrou = true
        regra.setContent { CompositionLocalProvider(LocalDensity provides densidade(this.fonte), LocalPintor provides EmptyCoroutineContext) { TemaBornal(aparencia, tela) } }
    }

    /** A do Android, que desde a versão 14 aumenta menos o que já é grande. */
    @Composable
    private fun densidade(fonte: Float): Density {
        val configuracao = Configuration(LocalConfiguration.current).apply { fontScale = fonte }
        return Density(LocalContext.current.createConfigurationContext(configuracao))
    }

    override fun apply(base: Statement, descricao: Description): Statement = RuleChain.outerRule(regra).around(object : TestWatcher() {
        override fun succeeded(description: Description) = conferir("${description.testClass.simpleName}-${description.methodName}")
    }).apply(base, descricao)

    private fun conferir(nome: String) {
        if (!mostrou) return
        fonte = MAIOR; regra.waitForIdle()
        val falhas = linkedSetOf<String>()
        // Lista comprida só desenha o que está à vista: confere uma altura de tela por vez, do começo ao fim.
        lista()?.let { inicio -> regra.runOnUiThread { inicio.config[SemanticsActions.ScrollToIndex].action!!.invoke(0) }; regra.waitForIdle() }
        falhas += daTela()
        if (regra.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().size == 1) regra.onAllNodes(isRoot())[0].captureRoboImage("build/telas/grande/$nome.png")
        while (avancar()) falhas += daTela()
        assertEquals("$nome com a maior letra", "", falhas.joinToString("\n"))
    }

    private fun daTela(): List<String> = regra.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { raiz -> raiz.todos().flatMap { textos(it, raiz) } } +
        regra.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap { raiz -> raiz.todos().mapNotNull(::semNome) }

    private fun lista(): SemanticsNode? = regra.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().firstOrNull { SemanticsProperties.VerticalScrollAxisRange in it.config }

    /** Rola a lista quase uma tela. Falso quando não há lista ou ela chegou ao fim. */
    private fun avancar(): Boolean {
        val lista = lista() ?: return false
        fun lugar() = lista()!!.config[SemanticsProperties.VerticalScrollAxisRange].value()
        val antes = lugar()
        regra.runOnUiThread { lista.config[SemanticsActions.ScrollBy].action!!.invoke(0f, lista.size.height * 0.8f) }
        regra.waitForIdle()
        return lugar() != antes
    }

    /** Só o que está desenhado: a lista guarda, sem mostrar, linhas que saíram da tela para reaproveitar. */
    private fun SemanticsNode.todos(): List<SemanticsNode> = if (!layoutInfo.isPlaced) emptyList() else listOf(this) + children.flatMap { it.todos() }

    private fun textos(no: SemanticsNode, raiz: SemanticsNode): List<String> {
        val desenhos = mutableListOf<TextLayoutResult>()
        no.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(desenhos)
        val desenho = desenhos.firstOrNull() ?: return emptyList()
        val texto = desenho.layoutInput.text.text
        if (texto in RESUMIDOS) return emptyList()
        val resumo = "\"${texto.take(60)}\""
        val esquerda = no.positionInRoot.x; val direita = esquerda + no.size.width
        return listOfNotNull(
            // A largura da caixa não serve: em texto de uma linha só, o Compose devolve a do espaço que havia.
            "$resumo: cortado".takeIf { desenho.multiParagraph.height > desenho.size.height + desenho.multiParagraph.getLineHeight(0) / 4 || (0 until desenho.lineCount).any { desenho.isLineEllipsized(it) || desenho.getLineRight(it) - desenho.getLineLeft(it) > desenho.size.width + 1 } },
            "$resumo: fora da tela".takeIf { (esquerda < -1 || direita > raiz.size.width + 1) && !no.correDeLado() },
            "$resumo: palavra quebrada".takeIf {
                (0 until desenho.lineCount - 1).any { linha -> desenho.getLineEnd(linha).let { fim -> fim in 1 until texto.length && texto[fim - 1].separavel() && texto[fim].separavel() } }
            },
        )
    }

    /** Dentro de uma fileira que a pessoa arrasta para o lado, sobrar para fora é o normal. */
    private fun SemanticsNode.correDeLado(): Boolean = generateSequence(this) { it.parent }.any { SemanticsProperties.HorizontalScrollAxisRange in it.config }

    /** Letra de escrita com espaço entre as palavras: chinês e japonês mudam de linha em qualquer ponto. */
    private fun Char.separavel() = isLetter() && !isIdeographic(code) && Character.UnicodeBlock.of(this).let { it != Character.UnicodeBlock.HIRAGANA && it != Character.UnicodeBlock.KATAKANA }

    private fun semNome(no: SemanticsNode): String? {
        val c = no.config
        if (SemanticsActions.OnClick !in c && SemanticsProperties.ToggleableState !in c) return null
        val nome = c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(c.getOrNull(SemanticsProperties.EditableText)?.text, c.getOrNull(SemanticsActions.OnClick)?.label)
        return if (nome.any { it.isNotBlank() } || SemanticsActions.SetText in c) null else "botão sem nome em ${no.boundsInRoot}"
    }

    private companion object {
        const val MAIOR = 2f
        /** Dicas dentro de campo de busca: terminam em reticências de propósito, e o leitor de tela lê inteiras. */
        val RESUMIDOS = setOf("Lugar, rua ou coordenada")
    }
}
