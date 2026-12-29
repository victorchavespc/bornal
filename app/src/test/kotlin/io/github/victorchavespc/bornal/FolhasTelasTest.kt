package io.github.victorchavespc.bornal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Paint
import android.view.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.center
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.Folhas
import io.github.victorchavespc.bornal.ui.Lupa
import io.github.victorchavespc.bornal.ui.TelaImagem
import io.github.victorchavespc.bornal.ui.TelaPdf
import io.github.victorchavespc.bornal.ui.abrirImagem
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** As folhas de um PDF e as figuras: do tamanho da tela, com o aumento que segue os dedos. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class FolhasTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)
    private val manual = Manual(40)

    /** Um manual inventado, com o assunto "soro" em três folhas. */
    private class Manual(override val paginas: Int, private val formato: Float = 1.414f) : Folhas {
        val pedidos = mutableListOf<Triple<Int, Float, Rect>>()
        override fun formatoProvavel(numero: Int) = formato
        override suspend fun formato(numero: Int) = formato
        override suspend fun texto(numero: Int) = "Texto da folha ${numero + 1}"
        override suspend fun procurar(numero: Int, texto: String) = if (texto == "soro" && numero in setOf(2, 11, paginas - 1)) listOf(Rect(0.1f, 0.2555f, 0.185f, 0.2855f)) else emptyList()
        override suspend fun desenhar(numero: Int, largura: Float, pedaco: Rect): Bitmap {
            pedidos += Triple(numero, largura, pedaco)
            val l = largura; val folha = Bitmap.createBitmap((pedaco.width * l).roundToInt(), (pedaco.height * l * formato).roundToInt(), Bitmap.Config.ARGB_8888); val tela = Canvas(folha)
            tela.drawColor(Color.WHITE); tela.translate(-pedaco.left * l, -pedaco.top * l * formato)
            tela.drawText("Folha ${numero + 1}", l * 0.1f, l * 0.2f, Paint().apply { textSize = l * 0.08f; isFakeBoldText = true; isAntiAlias = true })
            val letra = Paint().apply { textSize = l * 0.04f; isAntiAlias = true }
            for (linha in 0 until 14) tela.drawText(if (linha == 1) "soro na sombra e bem fresco, até a hora do uso" else "Guarde o remédio na sombra e bem fresco.", l * 0.1f, l * (0.34f + linha * 0.0565f), letra)
            return folha
        }
    }

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) { vitrine.mostrar(aparencia, tela = tela); fotografar(nome) }
    private fun fotografar(nome: String) { regra.waitForIdle(); regra.onRoot().captureRoboImage("build/telas/f-$nome.png") }

    private fun folha(numero: Int, de: Int = 40): LayoutCoordinates = regra.onNodeWithContentDescription("Página $numero de $de").fetchSemanticsNode().layoutInfo.coordinates
    private fun LayoutCoordinates.naTela(x: Float, y: Float) = localToWindow(Offset(x * size.width, y * size.height))
    private fun LayoutCoordinates.debaixoDe(ponto: Offset) = windowToLocal(ponto)
    private val telaInteira get() = regra.onRoot().fetchSemanticsNode().size
    /** Os toques vão na tela inteira: com a folha aumentada, a lista deixa de se anunciar como lista. */
    private fun lista() = regra.onRoot()
    private val paginaAtual get() = regra.onNodeWithText("Página", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].first().text.split(' ')[1].toInt()
    /** Espera o que o app só faz depois de os dedos pararem. */
    private fun parar() { regra.waitForIdle(); regra.mainClock.advanceTimeBy(400); regra.waitForIdle() }
    private fun parecido(esperado: Offset, veio: Offset, folga: Float = 3f) = assertTrue("$esperado e $veio", (esperado - veio).getDistance() < folga)

    /** Dois dedos, um de cada lado de [meio], que se afastam [vezes] vezes. */
    private fun TouchInjectionScope.abrirOsDedos(meio: Offset, vezes: Float) = pinch(meio - Offset(90f, 40f), meio - Offset(90f, 40f) * vezes, meio + Offset(90f, 40f), meio + Offset(90f, 40f) * vezes, 300)

    @Test fun pdf() {
        mostrar("pdf") { TelaPdf("Manual do posto.pdf", manual, 0, {}) }
        folha(1).run { parecido(Offset(0f, naTela(0f, 0f).y), naTela(0f, 0f), 1f); assertEquals(telaInteira.width.toFloat(), naTela(1f, 0f).x, 1f) }
    }

    /** O papel segue por trás da barra de gestos, sem uma faixa vazia embaixo, e nada do que se lê ou se toca fica atrás dela. */
    @Test fun oPapelVaiAteOFimDaTela() {
        val gestos = 68
        vitrine.mostrar(Aparencia.AUTOMATICA) { TelaPdf("Manual do posto.pdf", manual, 0, {}) }
        val vista = (regra.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        regra.runOnUiThread { vista.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, gestos)).build()) }
        fotografar("pdf-ate-o-fim")
        val pe = telaInteira.height
        val foto = ImageIO.read(File("build/telas/f-pdf-ate-o-fim.png"))
        assertEquals("papel no último ponto da tela", 0xFFFFFFFF.toInt(), foto.getRGB(foto.width / 20, foto.height - 2))
        fun placa() = regra.onNodeWithText("Página", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue("${placa()}", placa().bottom < pe - gestos)
        repeat(60) { lista().performTouchInput { swipeUp(durationMillis = 60) } }
        fotografar("pdf-ultima-folha")
        assertEquals((pe - gestos).toFloat(), folha(40).naTela(0f, 1f).y, 1f)
        // Com a busca aberta, quem dá a folga é ela.
        regra.onNodeWithContentDescription("Procurar no PDF").performClick(); regra.waitForIdle()
        assertEquals(regra.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.top, placa().bottom, 90f)
    }

    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi")
    fun pdfDeitado() {
        mostrar("pdf-deitado") { TelaPdf("Manual do posto.pdf", manual, 0, {}) }
        folha(1).run { assertEquals(0f, naTela(0f, 0f).x, 1f); assertEquals(telaInteira.width.toFloat(), naTela(1f, 0f).x, 1f) }
    }

    @Test fun oAumentoSegueOsDedosESoDesenhaDeNovoNoFim() {
        mostrar("pdf-antes") { TelaPdf("Manual do posto.pdf", manual, 3, {}) }
        val meio = Offset(telaInteira.width * 0.62f, telaInteira.height * 0.45f)
        val debaixo = folha(4).debaixoDe(meio)
        val antes = manual.pedidos.size
        lista().performTouchInput { abrirOsDedos(meio, 2.5f) }
        parar(); fotografar("pdf-aumentado")
        parecido(meio, folha(4).localToWindow(debaixo))
        val largura = folha(4).run { naTela(1f, 0f).x - naTela(0f, 0f).x }
        assertTrue("a folha não cresceu: $largura", largura > telaInteira.width * 2)
        // Nítida no tamanho novo, só no pedaço à vista, e uma vez só: o gesto tem dezenas de passos.
        val (numero, pontos, pedaco) = manual.pedidos.drop(antes).single(); assertEquals(3, numero); assertEquals(largura, pontos, 2f)
        val canto = folha(4).naTela(0f, 0f); val alto = folha(4).debaixoDe(Offset(0f, 0f)).y
        assertEquals(-canto.x, pedaco.left * pontos, 2f); assertEquals(telaInteira.width.toFloat(), pedaco.width * pontos, 1f)
        assertTrue("$pedaco", pedaco.top > 0f && pedaco.bottom < 1f && pedaco.top * folha(4).size.height > alto)
        // Fechar os dedos além do começo devolve a folha do tamanho da tela, sem vão.
        lista().performTouchInput { abrirOsDedos(meio, 0.1f) }
        lista().performTouchInput { abrirOsDedos(meio, 0.1f) }
        parar(); folha(4).run { assertEquals(0f, naTela(0f, 0f).x, 1f); assertEquals(telaInteira.width.toFloat(), naTela(1f, 0f).x, 1f) }
    }

    @Test fun doisToquesAumentamEOArrastoVaiParaQualquerLado() {
        mostrar("pdf-toques-antes") { TelaPdf("Manual do posto.pdf", manual, 3, {}) }
        lista().performTouchInput { doubleClick(center) }
        fotografar("pdf-dois-toques")
        val antes = folha(4).naTela(0.5f, 0.5f)
        lista().performTouchInput { swipe(center, center - Offset(200f, 260f), 1_200) }
        regra.waitForIdle()
        val andou = folha(4).naTela(0.5f, 0.5f) - antes
        // O dedo gasta um pouco do caminho até o Android entender que é arrasto.
        assertTrue("$andou", andou.x in -230f..-150f && andou.y in -300f..-200f)
        // Arrastar além da beira não mostra vão.
        lista().performTouchInput { swipe(center, center + Offset(500f, 0f), 200) }
        lista().performTouchInput { swipe(center, center + Offset(500f, 0f), 200) }
        lista().performTouchInput { swipe(center, center + Offset(500f, 0f), 200) }
        regra.waitForIdle(); assertEquals(0f, folha(4).naTela(0f, 0f).x, 1f)
        // Mais dois toques, e volta a caber na tela; daí em diante, um dedo rola como antes.
        lista().performTouchInput { doubleClick(center) }
        regra.waitForIdle(); folha(4).run { assertEquals(0f, naTela(0f, 0f).x, 1f); assertEquals(telaInteira.width.toFloat(), naTela(1f, 0f).x, 1f) }
        lista().performTouchInput { swipeUp() }
        regra.waitForIdle(); assertTrue("parou na $paginaAtual", paginaAtual > 4)
    }

    @Test fun comUmaMaoSo() {
        mostrar("pdf-uma-mao-antes") { TelaPdf("Manual do posto.pdf", manual, 3, {}) }
        val onde = Offset(telaInteira.width * 0.7f, telaInteira.height * 0.5f); val debaixo = folha(4).debaixoDe(onde)
        // Dois toques sem soltar o segundo, e o polegar desce 100 dp: dobra, em volta de onde ele tocou.
        val cemDp = 100 * 450f / 160
        lista().performTouchInput { click(onde); advanceEventTime(100); down(onde); repeat(20) { moveBy(Offset(0f, cemDp / 20)) }; up() }
        parar(); folha(4).run { assertEquals(telaInteira.width * 2f, naTela(1f, 0f).x - naTela(0f, 0f).x, 3f); parecido(onde, localToWindow(debaixo)) }
        // Subindo além do começo, a folha volta a caber na tela, e a lista não rolou com nada disso.
        lista().performTouchInput { click(onde); advanceEventTime(100); down(onde); repeat(20) { moveBy(Offset(0f, -cemDp / 5)) }; up() }
        parar(); folha(4).run { assertEquals(0f, naTela(0f, 0f).x, 1f); assertEquals(telaInteira.width.toFloat(), naTela(1f, 0f).x, 1f) }
        assertEquals(4, paginaAtual)
    }

    /** A plaquinha do número da página fica bem onde o polegar cai. */
    @Test fun arrastarPelaPlaquinhaTambemRola() {
        mostrar("pdf-plaquinha") { TelaPdf("Manual do posto.pdf", manual, 3, {}) }
        regra.onNodeWithText("Página 4 de 40").performTouchInput { swipe(center, center - Offset(0f, 1_200f), 400) }
        regra.waitForIdle(); assertTrue("parou na $paginaAtual", paginaAtual > 4)
    }

    /** Antes do Android 15, o sistema só desenha a folha, não lê o texto dela: sem lupa, e o resto igual. */
    @Test fun semTextoNaoOfereceProcura() {
        val soDesenha = object : Folhas by manual { override val leTexto = false }
        mostrar("pdf-sem-procura") { TelaPdf("Manual do posto.pdf", soDesenha, 3, {}) }
        regra.onNodeWithText("Página 4 de 40").assertExists(); regra.onNodeWithContentDescription("Procurar no PDF").assertDoesNotExist()
    }

    @Test fun procurarNoPdf() {
        mostrar("pdf-procura-antes") { TelaPdf("Manual do posto.pdf", manual, 5, {}) }
        regra.onNodeWithContentDescription("Procurar no PDF").performClick()
        regra.onNode(hasSetTextAction()).performTextInput("soro")
        // Da folha à vista em diante: a 12 vem antes da 3.
        regra.waitUntil(5_000) { runCatching { regra.onNodeWithText("3 páginas com este texto").assertExists() }.isSuccess }
        fotografar("pdf-achado"); regra.onNodeWithText("Página 12 de 40").assertExists()
        regra.onNodeWithContentDescription("Próximo").performClick(); regra.waitForIdle(); regra.onNodeWithText("Página 40 de 40").assertExists()
        // Da última folha, que nunca chega ao alto da tela, o próximo é o primeiro.
        regra.onNodeWithContentDescription("Próximo").performClick(); regra.waitForIdle(); regra.onNodeWithText("Página 3 de 40").assertExists()
        regra.onNodeWithContentDescription("Anterior").performClick(); regra.waitForIdle(); regra.onNodeWithText("Página 40 de 40").assertExists()
    }

    @Test fun pdfANoite() {
        mostrar("pdf-noite", Aparencia.ESCURA) { TelaPdf("Manual do posto.pdf", manual, 5, {}) }
        regra.onNodeWithContentDescription("Procurar no PDF").performClick()
        regra.onNode(hasSetTextAction()).performTextInput("soro")
        regra.waitUntil(5_000) { runCatching { regra.onNodeWithText("3 páginas com este texto").assertExists() }.isSuccess }
        fotografar("pdf-achado-noite")
    }

    @Test fun reguaDasPaginas() {
        mostrar("pdf-regua-antes") { TelaPdf("Manual do posto.pdf", manual, 0, {}) }
        regra.mainClock.autoAdvance = false
        regra.onNodeWithText("Página 1 de 40").performClick()
        regra.mainClock.advanceTimeBy(600)
        regra.onNodeWithContentDescription("Ir para outra página").performSemanticsAction(SemanticsActions.SetProgress) { it(31f) }
        regra.mainClock.advanceTimeBy(600)
        regra.onRoot().captureRoboImage("build/telas/f-pdf-regua.png")
        regra.onNodeWithText("Página 31 de 40").assertExists()
        // Parada, ela se recolhe sozinha.
        regra.mainClock.advanceTimeBy(4_000); regra.onNodeWithContentDescription("Ir para outra página").assertDoesNotExist()
        regra.mainClock.autoAdvance = true
    }

    @Test fun lembraAPaginaEmQueParou() {
        val paradas = mutableListOf<Int>()
        vitrine.mostrar { TelaPdf("Manual do posto.pdf", manual, 7, {}, paradas::add) }
        parar(); assertEquals(emptyList<Int>(), paradas) // Passar por uma página não é parar nela.
        regra.mainClock.advanceTimeBy(1_000); regra.waitForIdle(); assertEquals(listOf(8), paradas)
    }

    @Test fun slidesDeitados() {
        val slides = Manual(30, 0.5625f)
        mostrar("pdf-slides") { TelaPdf("Aula.pdf", slides, 9, {}) }
        // Várias inteiras na tela: vale a primeira.
        regra.onNodeWithText("Página 10 de 30").assertExists()
    }

    private fun foto(largura: Int, altura: Int): Bitmap = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also { figura ->
        val tela = Canvas(figura); val l = largura.toFloat()
        tela.drawColor(0xFF8FB9CF.toInt()); tela.drawRect(0f, altura * 0.6f, l, altura.toFloat(), Paint().apply { color = 0xFF3F6B3A.toInt() })
        tela.drawText("ALTO", l * 0.1f, l * 0.2f, Paint().apply { textSize = l * 0.14f; color = Color.WHITE; isAntiAlias = true })
    }
    private fun Bitmap.png() = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** A figura abre fora da linha que desenha a tela. */
    private fun mostrarFigura(nome: String, arquivo: String, conteudo: ByteArray) {
        vitrine.mostrar { TelaImagem(arquivo, conteudo, {}) }
        regra.waitUntil(5_000) { regra.onAllNodesWithContentDescription("Imagem $arquivo").fetchSemanticsNodes().isNotEmpty() }
        fotografar(nome)
    }

    @Test fun imagem() {
        mostrarFigura("imagem", "Foto do rótulo.jpg", foto(900, 1200).png())
        fun figura() = regra.onNodeWithContentDescription("Imagem Foto do rótulo.jpg")
        figura().performTouchInput { doubleClick(center + Offset(200f, -300f)) }
        fotografar("imagem-de-perto")
        figura().fetchSemanticsNode().layoutInfo.coordinates.run { assertTrue("não aumentou", localToWindow(Offset(size.width.toFloat(), 0f)).x - localToWindow(Offset.Zero).x > size.width * 2) }
    }

    @Test fun figuraCompridaAbreNaLargura() {
        mostrarFigura("imagem-comprida", "Infográfico.png", foto(600, 4200).png())
        // No começo dela, e sem vão nos lados.
        regra.onNodeWithContentDescription("Imagem Infográfico.png").fetchSemanticsNode().layoutInfo.coordinates.run {
            val largura = size.height * 600f / 4200f; val escala = localToWindow(Offset(1f, 0f)).x - localToWindow(Offset.Zero).x
            assertEquals(size.width.toFloat(), largura * escala, 2f); assertEquals(0f, localToWindow(Offset((size.width - largura) / 2, 0f)).x, 1f)
        }
    }

    @Test fun imagemQueNaoAbre() {
        vitrine.mostrar { TelaImagem("Rasgada.png", byteArrayOf(1, 2, 3), {}) }
        regra.waitUntil(5_000) { regra.onAllNodesWithText("Não consegui abrir este arquivo.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        fotografar("imagem-falhou")
    }

    /** A câmera grava a foto deitada e anota para que lado virar. */
    @Test fun fotoTiradaEmPeAbreEmPe() {
        val deitada = ByteArrayOutputStream().also { foto(400, 300).compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        fun comNota(lado: Int): ByteArray {
            val nota = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0, 'M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, lado.toByte(), 0, 0, 0, 0, 0, 0)
            return deitada.copyOfRange(0, 2) + byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, (nota.size + 2).toByte()) + nota + deitada.copyOfRange(2, deitada.size)
        }
        assertEquals(400 to 300, abrirImagem(comNota(1)).run { width to height })
        assertEquals(300 to 400, abrirImagem(comNota(6)).run { width to height })
        assertEquals(300 to 400, abrirImagem(comNota(8)).run { width to height })
    }

    @Test fun aLupaNuncaDeixaVaoNemPerdeOPonto() {
        val sorte = Random(7)
        for (proporcao in listOf(0.2f, 0.75f, 1.6f, 5f)) {
            val tela = Size(1080f, 2000f); val lupa = Lupa(proporcao = proporcao).apply { coube(tela) }
            val figura = if (tela.width > tela.height * proporcao) Size(tela.height * proporcao, tela.height) else Size(tela.width, tela.width / proporcao)
            repeat(400) {
                val centro = Offset(sorte.nextFloat() * tela.width, sorte.nextFloat() * tela.height); val arrasto = Offset(sorte.nextFloat() - 0.5f, sorte.nextFloat() - 0.5f) * 300f
                val antes = (centro - lupa.canto) / lupa.escala
                lupa.mexer(lupa.escala * (0.6f + sorte.nextFloat()), centro, arrasto)
                val depois = (centro + arrasto - lupa.canto) / lupa.escala
                fun confere(comeco: Float, tamanho: Float, tudo: Float, desvio: Float) {
                    val fim = comeco + tamanho
                    if (tamanho <= tudo) assertEquals("no meio", tudo / 2, (comeco + fim) / 2, 1f)
                    else { assertTrue("vão: $comeco..$fim em $tudo", comeco < 1f && fim > tudo - 1f); if (comeco < -2f && fim > tudo + 2f) assertEquals("o ponto fugiu", 0f, desvio, 0.5f) }
                }
                confere(lupa.canto.x + lupa.escala * (tela.width - figura.width) / 2, figura.width * lupa.escala, tela.width, depois.x - antes.x)
                confere(lupa.canto.y + lupa.escala * (tela.height - figura.height) / 2, figura.height * lupa.escala, tela.height, depois.y - antes.y)
            }
        }
    }
}
