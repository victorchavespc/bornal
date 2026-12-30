package io.github.victorchavespc.bornal

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.biblioteca.AchadosNoLivro
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.RitmoRcp
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.Vitima
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.AcoesPassos
import io.github.victorchavespc.bornal.ui.AcoesRcp
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.EstadoPassos
import io.github.victorchavespc.bornal.ui.EstadoRcp
import io.github.victorchavespc.bornal.ui.Ferramenta
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.Quadro
import io.github.victorchavespc.bornal.ui.TelaGuia
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaOpcoes
import io.github.victorchavespc.bornal.ui.TelaPassos
import io.github.victorchavespc.bornal.ui.TelaRcp
import io.github.victorchavespc.bornal.ui.TelaSocorro
import io.github.victorchavespc.bornal.ui.TelaTema
import io.github.victorchavespc.bornal.ui.TemaBornal
import io.github.victorchavespc.bornal.ui.comTelefoneInteiro
import io.github.victorchavespc.bornal.ui.desenho
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class SocorroTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val guias by lazy { GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets) }
    private val rcp get() = guias.guia("parada-cardiaca")!!

    private fun mostrar(aparencia: Aparencia = Aparencia.ESCURA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/$nome.png")

    @Test fun triagem() {
        var escolhida = -1
        mostrar(Aparencia.AUTOMATICA) { TelaSocorro(guias.triagem, {}, {}, {}, {}) { escolhida = it } }
        fotografar("socorro")
        regra.onNodeWithText("Engasgou").performScrollTo().performClick()
        assertEquals("Engasgou", guias.triagem[escolhida].titulo)
    }

    @Test fun opcoesDePicada() {
        mostrar { TelaOpcoes(guias.triagem.first { it.titulo.startsWith("Picada") }, {}, {}) }
        fotografar("socorro-picada")
    }

    /** Todo atalho citado num guia existe, e nenhum guia oferece mais que dois: a barra é para o que se usa na hora. */
    @Test fun atalhosDosGuiasExistem() {
        val citados = guias.todos.filter { it.ferramentas.isNotEmpty() }
        assertTrue(citados.isNotEmpty())
        citados.forEach { guia -> guia.ferramentas.forEach(Ferramenta::daRota); assertTrue(guia.id, guia.ferramentas.size <= 2) }
    }

    @Test fun guiaComTabela() {
        mostrar(Aparencia.AUTOMATICA) { TelaGuia(guias.guia("insolacao")!!, false, {}, {}, {}, {}, {}) }
        regra.onNodeWithText("confusão, fala enrolada, desmaio ou convulsão", substring = true).performScrollTo()
        fotografar("guia-tabela")
    }

    /** Com letra enorme a tabela vira blocos, com o nome da coluna em cada linha. */
    @Test fun tabelaComLetraEnorme() {
        mostrar(Aparencia.ESCURA, fonte = 2f) { TelaGuia(guias.guia("insolacao")!!, false, {}, {}, {}, {}, {}) }
        regra.onNodeWithText("Insolação: confusão, fala enrolada, desmaio ou convulsão", substring = true).performScrollTo()
        fotografar("guia-tabela-letra-enorme")
    }

    @Test fun guiaLevaAFerramenta() {
        var aberta: Ferramenta? = null
        mostrar { TelaGuia(guias.guia("afogamento")!!, false, {}, {}, {}, {}, {}, aoFerramenta = { aberta = it }) }
        val rotulo = ApplicationProvider.getApplicationContext<Context>().getString(Ferramenta.RCP.titulo)
        regra.onNodeWithText(rotulo).performScrollTo()
        fotografar("guia-ferramenta")
        regra.onNodeWithText(rotulo).performClick()
        assertEquals(Ferramenta.RCP, aberta)
    }

    @Test fun passoAPassoAvancaELiga() {
        var destino = -1; var numero = ""
        mostrar { TelaPassos(rcp, EstadoPassos(1, voz = true, escuta = true), AcoesPassos(irPara = { destino = it }, ligar = { numero = it }, rcp = {})) }
        fotografar("passos")
        regra.onNodeWithText("Próximo").performClick()
        assertEquals(2, destino)
        regra.onNodeWithText("192 SAMU").performClick()
        assertEquals("192", numero)
    }

    /** Como nos stories: o lado direito avança, o esquerdo volta. No último passo e no primeiro, nada muda. */
    @Test fun tocarNoLadoMudaDePasso() {
        val idas = mutableListOf<Int>(); var passo by mutableIntStateOf(0)
        mostrar { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = false), AcoesPassos(irPara = { idas += it; passo = it })) }
        fun tocar(onde: Float) { regra.onRoot().performTouchInput { click(Offset(width * onde, height * 0.4f)) }; regra.waitForIdle() }
        tocar(0.1f); assertEquals(emptyList<Int>(), idas)
        tocar(0.9f); tocar(0.6f); assertEquals(listOf(1, 2), idas)
        tocar(0.1f); assertEquals(listOf(1, 2, 1), idas)
        repeat(rcp.passos.size) { tocar(0.9f) }
        assertEquals(rcp.passos.lastIndex, passo)
        // Arrastar a folha muda um passo só: o fim do gesto não conta também como toque.
        passo = 1; regra.waitForIdle(); idas.clear()
        regra.onRoot().performTouchInput { swipeLeft(startX = width * 0.9f, endX = width * 0.2f) }
        regra.waitForIdle()
        assertEquals(listOf(2), idas)
    }

    /** "Próximo", dito com o dedo segurando a folha: o texto acompanha a conta, em vez de ficar no passo de antes. */
    @Test fun passoPelaVozComODedoNaFolha() {
        var passo by mutableIntStateOf(1); val idas = mutableListOf<Int>()
        mostrar { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = true), AcoesPassos(irPara = { idas += it; passo = it })) }
        regra.onRoot().performTouchInput { down(Offset(width * 0.9f, height * 0.4f)); repeat(5) { moveBy(Offset(-width * 0.04f, 0f)) } }
        regra.mainClock.autoAdvance = false
        passo = 2; regra.waitForIdle()
        regra.mainClock.advanceTimeBy(1_000)
        regra.onRoot().performTouchInput { up() }; regra.waitForIdle()
        regra.mainClock.advanceTimeBy(1_000)
        assertEquals(2, passo); assertEquals(emptyList<Int>(), idas)
        regra.onNodeWithText(rcp.passos[2].comTelefoneInteiro()).assertIsDisplayed()
        // E o dedo volta a virar a folha.
        regra.mainClock.autoAdvance = true
        regra.onRoot().performTouchInput { swipeRight(startX = width * 0.1f, endX = width * 0.8f) }
        regra.waitForIdle()
        assertEquals(1, passo)
    }

    /** Quem tem pressa toca de novo antes de a folha acabar de virar: nenhum toque se perde, e nenhum volta o passo sozinho. */
    @Test fun toqueComAFolhaVirandoConta() {
        var passo by mutableIntStateOf(0)
        mostrar { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = false), AcoesPassos(irPara = { passo = it })) }
        regra.mainClock.autoAdvance = false
        // Com o relógio na mão, a tela só fica sabendo do passo novo depois de waitForIdle.
        fun tocar(onde: Float) { regra.onRoot().performTouchInput { click(Offset(width * onde, height * 0.4f)) }; regra.waitForIdle() }
        for (espera in listOf(0L, 32L, 100L, 250L)) {
            tocar(0.9f); regra.mainClock.advanceTimeBy(espera); regra.mainClock.advanceTimeByFrame()
            tocar(0.9f); regra.mainClock.advanceTimeBy(espera); regra.mainClock.advanceTimeByFrame()
            assertEquals("Avançar, com $espera ms entre os toques", 2, passo)
            tocar(0.1f); regra.mainClock.advanceTimeBy(1_000)
            assertEquals(1, passo)
            regra.onNodeWithText(rcp.passos[1].comTelefoneInteiro()).assertIsDisplayed()
            tocar(0.1f); regra.mainClock.advanceTimeBy(1_000)
            assertEquals(0, passo)
            // Foi e voltou depressa: fica onde estava.
            tocar(0.9f); regra.mainClock.advanceTimeBy(espera); regra.mainClock.advanceTimeByFrame()
            tocar(0.1f); regra.mainClock.advanceTimeBy(1_000)
            assertEquals(0, passo)
            regra.onNodeWithText(rcp.passos[0].comTelefoneInteiro()).assertIsDisplayed()
        }
    }

    /** O dedo que começa a arrastar com a folha ainda virando também vale, para o lado que arrastou. */
    @Test fun arrastarComAFolhaVirandoConta() {
        var passo by mutableIntStateOf(1)
        mostrar { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = false), AcoesPassos(irPara = { passo = it })) }
        regra.mainClock.autoAdvance = false
        regra.onRoot().performTouchInput { click(Offset(width * 0.9f, height * 0.4f)) }; regra.waitForIdle()
        regra.mainClock.advanceTimeBy(100)
        assertEquals(2, passo)
        regra.onRoot().performTouchInput { swipeRight(startX = width * 0.5f, endX = width * 0.95f, durationMillis = 100) }; regra.waitForIdle()
        regra.mainClock.advanceTimeBy(1_500)
        assertEquals("Arrastou para voltar", 1, passo)
        regra.onNodeWithText(rcp.passos[1].comTelefoneInteiro()).assertIsDisplayed()
    }

    /** Cada figura citada num guia abre o desenho de mesmo nome. */
    @Test fun figurasDosGuias() {
        val recursos = ApplicationProvider.getApplicationContext<Context>().resources
        val figuras = guias.todos.flatMap { guia -> guia.secoes.flatMap { it.dosPassos.values + it.dosItens.values } }.distinctBy { it.nome }
        assertTrue("${figuras.size}", figuras.size >= 19)
        assertEquals(figuras.map { "figura_${it.nome}" }, figuras.map { it.desenho()?.let(recursos::getResourceEntryName) })
    }

    /** O passo de RCP mais comprido: texto, gravura e o botão do ritmo aparecem inteiros, sem rolar. */
    @Test fun gravuraNaoEscondeORitmo() {
        val passo = rcp.passos.indices.filter { rcp.figura(it) != null }.maxBy { rcp.passos[it].length }
        mostrar(Aparencia.AUTOMATICA) { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = false), AcoesPassos(rcp = {})) }
        fotografar("passos-gravura")
        regra.onNodeWithContentDescription(rcp.figura(passo)!!.descricao).assertInteiro()
        regra.onNodeWithText("Ritmo da RCP").assertInteiro()
    }

    /** No app a gravura é pintada ao lado, sem segurar a tela, e aparece sozinha quando fica pronta. */
    @Test fun gravuraChegaSozinha() {
        regra.setContent { TemaBornal(Aparencia.ESCURA) { Quadro(R.drawable.figura_rcp, "RCP", Papel.BARRO) } }
        val tinta = Papel.BARRO.cores(Paleta.ESCURA).tinta.toArgb()
        regra.waitUntil(10_000) {
            fotografar("gravura-sozinha")
            BitmapFactory.decodeFile("build/telas/gravura-sozinha.png").run { (0 until height step 9).any { y -> (0 until width step 9).any { x -> getPixel(x, y) == tinta } } }
        }
    }

    private fun SemanticsNodeInteraction.assertInteiro() = fetchSemanticsNode().run { assertTrue("em $boundsInRoot, de $size", boundsInRoot.height >= size.height - 1) }

    /** Letra no máximo da One UI: o passo mais comprido rola, e os botões continuam na tela. */
    @Test fun passoComLetraEnorme() {
        val guia = guias.todos.filter { it.emergencia }.maxBy { g -> g.passos.maxOf { it.length } }
        val maior = guia.passos.indices.maxBy { guia.passos[it].length }
        mostrar(Aparencia.AUTOMATICA, fonte = 2f) { TelaPassos(guia, EstadoPassos(maior, voz = null, escuta = null), AcoesPassos()) }
        fotografar("passos-letra-enorme")
        regra.onNodeWithText("Anterior").assertIsDisplayed()
        regra.onNodeWithText("192 SAMU").assertIsDisplayed()
    }

    @Test fun rcpParada() {
        var comecou = false
        mostrar(Aparencia.AUTOMATICA) { TelaRcp(EstadoRcp(), AcoesRcp(comecar = { comecou = true })) }
        fotografar("rcp")
        regra.onNodeWithText("Começar o ritmo").performClick()
        assertTrue(comecou)
    }

    /** Celular antigo, de 5 polegadas, já sem a altura das barras do Android: a orientação da RCP e o ritmo não podem ficar para rolar. */
    @Test @Config(qualifiers = CURTA) fun rcpEmTelaCurta() {
        var vitima by mutableStateOf(Vitima.ADULTO)
        mostrar { TelaRcp(EstadoRcp(vitima, true, RitmoRcp.Momento.Comprimir(17), 75), AcoesRcp()) }
        for ((qual, texto) in listOf(Vitima.ADULTO to R.string.rcp_como_adulto, Vitima.CRIANCA to R.string.rcp_como_crianca, Vitima.BEBE to R.string.rcp_como_bebe)) {
            vitima = qual; regra.waitForIdle(); fotografar("rcp-curta-${qual.name.lowercase()}")
            regra.onNodeWithText(ApplicationProvider.getApplicationContext<android.content.Context>().getString(texto)).assertInteiro()
        }
        regra.onNodeWithText("192 SAMU").assertInteiro(); regra.onNodeWithText("Parar").assertInteiro()
    }

    @Test @Config(qualifiers = CURTA) fun ritmoNaoFicaParaRolarEmTelaCurta() {
        val passo = rcp.passos.indices.maxBy { rcp.passos[it].length }
        mostrar(Aparencia.AUTOMATICA) { TelaPassos(rcp, EstadoPassos(passo, voz = true, escuta = false), AcoesPassos(rcp = {})) }
        fotografar("passos-curta"); regra.onNodeWithText("Ritmo da RCP").assertInteiro()
    }

    @Test fun rcpAndando() {
        mostrar { TelaRcp(EstadoRcp(Vitima.CRIANCA, true, RitmoRcp.Momento.Comprimir(17), 75), AcoesRcp()) }
        fotografar("rcp-andando")
    }

    /** Celular deitado no chão, ao lado da pessoa: o ritmo, o tempo e os botões aparecem inteiros, sem rolar. */
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun rcpComOCelularDeitado() {
        mostrar { TelaRcp(EstadoRcp(Vitima.ADULTO, false, RitmoRcp.Momento.Comprimir(17), 75), AcoesRcp()) }
        fotografar("rcp-deitada")
        val tela = regra.onRoot().fetchSemanticsNode().boundsInRoot
        for (texto in listOf("Adulto", "Tempo de RCP: 1:15", "192 SAMU", "Parar")) regra.onNodeWithText(texto).fetchSemanticsNode().run { assertTrue("$texto em $boundsInRoot", positionInRoot.y + size.height <= tela.bottom && boundsInRoot.height >= size.height - 1) }
    }

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun passoComOCelularDeitado() {
        var destino = -1
        mostrar { TelaPassos(rcp, EstadoPassos(1, voz = true, escuta = true), AcoesPassos(irPara = { destino = it }, rcp = {})) }
        fotografar("passo-deitado")
        regra.onNodeWithText(rcp.passos[1].comTelefoneInteiro()).fetchSemanticsNode().run { assertTrue("passo em $boundsInRoot, de ${size.height}", boundsInRoot.height >= size.height - 1) }
        regra.onNodeWithText("Próximo").assertIsDisplayed().performClick()
        assertEquals(2, destino)
    }

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun guiaComOCelularDeitado() {
        mostrar { TelaGuia(guias.guia("hemorragia")!!, false, {}, {}, {}, {}, {}) }
        fotografar("guia-deitado")
        regra.onNodeWithText("Seguir passo a passo").assertIsDisplayed()
    }

    @Test fun rcpHoraDeSoprarETrocar() {
        mostrar(Aparencia.SOL_FORTE) { TelaRcp(EstadoRcp(Vitima.BEBE, true, RitmoRcp.Momento.Respirar(2), 124), AcoesRcp()) }
        fotografar("rcp-sopro")
        regra.onNodeWithText("Troque com outra pessoa").performScrollTo().assertIsDisplayed()
    }

    @Test fun guiaInteiro() {
        val hemorragia = guias.guia("hemorragia")!!
        var aberto = ""; var salvou = false; var enviou = false; var imprimiu = false
        mostrar { TelaGuia(hemorragia, false, {}, {}, {}, {}, {}, veja = guias.ligados(hemorragia), aoAbrirGuia = { aberto = it.id }, salvo = false, aoSalvar = { salvou = true }, aoEnviar = { enviou = true }, aoImprimir = { imprimiu = true }) }
        fotografar("guia")
        regra.onNodeWithContentDescription("Salvar no Início").performClick(); assertTrue(salvou)
        val sozinho = hemorragia.secoes.single { it.sozinho }
        regra.onNodeWithText("Se o socorro não vem").performScrollTo()
        regra.onNodeWithText((sozinho.passos + sozinho.itens).last().comTelefoneInteiro()).performScrollTo().assertIsDisplayed()
        fotografar("guia-sozinho")
        regra.onNodeWithText("Veja também").performScrollTo(); regra.onNodeWithText("Ferida infectada", substring = true).performScrollTo().performClick()
        assertEquals("ferida-infectada", aberto)
        regra.onNodeWithText("Enviar este guia").performScrollTo().performClick(); assertTrue(enviou)
        regra.onNodeWithText("Imprimir ou salvar em PDF").performScrollTo().performClick(); assertTrue(imprimiu)
        regra.onNodeWithText("Fontes").performScrollTo()
        fotografar("guia-fontes")
    }

    /** Um guia do tema novo, com o porquê embaixo dos passos, nas quatro aparências. */
    @Test fun guiaSemSocorro() = comExplicacao(Aparencia.AUTOMATICA)
    @Test fun guiaSemSocorroEscuro() = comExplicacao(Aparencia.ESCURA)
    @Test fun guiaSemSocorroNoSol() = comExplicacao(Aparencia.SOL_FORTE)
    @Test fun guiaSemSocorroVermelho() = comExplicacao(Aparencia.VERMELHA)

    /** Os nós só servem com o desenho: cada um dos cinco aparece embaixo do último passo. */
    @Test fun guiaDosNos() {
        val guia = guias.guia("nos-e-cordas")!!
        val desenhos = guia.secoes.flatMap { it.dosPassos.values }
        assertEquals(5, desenhos.size)
        mostrar(Aparencia.ESCURA) { TelaGuia(guia, false, {}, {}, {}, {}, {}) }
        desenhos.forEach { regra.onNodeWithContentDescription(it.descricao).performScrollTo().assertIsDisplayed(); fotografar("guia-nos-${it.nome}") }
    }

    private fun comExplicacao(aparencia: Aparencia) {
        val guia = guias.guia("ferida-infectada")!!
        mostrar(aparencia) { TelaGuia(guia, false, {}, {}, {}, {}, {}) }
        fotografar("guia-sem-socorro-${aparencia.name.lowercase()}")
        regra.onNodeWithText(guia.secoes.flatMap { it.explicaPassos.values }.first().comTelefoneInteiro()).performScrollTo().assertIsDisplayed()
    }

    /** Dois passos seguidos com a mesma gravura: no guia inteiro ela aparece uma vez só. */
    @Test fun guiaComGravuras() {
        val engasgo = guias.guia("engasgo")!!
        mostrar(Aparencia.AUTOMATICA) { TelaGuia(engasgo, false, {}, {}, {}, {}, {}) }
        regra.onNodeWithText(engasgo.passos[1]).performScrollTo()
        fotografar("guia-gravuras")
        assertEquals(engasgo.figura(3), engasgo.figura(4))
        regra.onAllNodesWithContentDescription(engasgo.figura(3)!!.descricao).assertCountEquals(1)
    }

    /** As gravuras de sobrevivência, cada uma na cor do seu assunto e junto do passo que mostra. */
    @Test fun gravurasDaAgua() = comGravura("tornar-potavel", 0)
    @Test fun gravurasDoAbrigo() = comGravura("abrigo", 1)
    @Test fun gravurasDoResgate() = comGravura("sinalizar-resgate", 1)
    @Test fun gravurasDoMapa() = comGravura("ler-mapa-e-terreno", 3)

    private fun comGravura(id: String, secao: Int) {
        val guia = guias.guia(id)!!
        mostrar(Aparencia.AUTOMATICA) { TelaGuia(guia, false, {}, {}, {}, {}, {}) }
        val figura = guia.secoes[secao].run { dosPassos.values + dosItens.values }.first()
        regra.onNodeWithContentDescription(figura.descricao).performScrollTo().assertIsDisplayed()
        fotografar("guia-$id")
    }

    @Test fun guiaNaLuzVermelha() {
        mostrar(Aparencia.VERMELHA) { TelaGuia(guias.guia("sul-pelo-cruzeiro")!!, false, {}, {}, {}, {}, {}) }
        fotografar("guia-vermelha")
    }

    @Test fun temaSemSocorro() {
        mostrar(Aparencia.AUTOMATICA) { TelaTema(Tema.SEM_SOCORRO, guias.doTema(Tema.SEM_SOCORRO), {}, aoImprimir = {}) {} }
        fotografar("tema-sem-socorro")
        assertEquals("primeiro-dia-ao-primeiro-ano", guias.doTema(Tema.SEM_SOCORRO).first().id); assertEquals("primeiras-72-horas", guias.doTema(Tema.DESASTRES).first().id)
    }

    @Test fun tema() {
        mostrar(Aparencia.AUTOMATICA) { TelaTema(Tema.BRASIL, guias.doTema(Tema.BRASIL), {}) {} }
        fotografar("tema")
    }

    @Test fun buscaMostraPrimeirosSocorrosAntes() {
        var aberto = ""
        mostrar { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias), AcoesInicio(abrirGuia = { aberto = it.id })) }
        regra.onNode(hasSetTextAction()).performTextInput("engasgo")
        fotografar("busca")
        regra.onNodeWithText(guias.guia("engasgo")!!.titulo).performClick()
        assertEquals("engasgo", aberto)
    }

    /** Quem digita logo depois de pôr um livro na pasta não precisa digitar de novo. */
    @Test fun livroQueChegaDuranteABuscaAparece() {
        val livro = Livro("biblioteca/prova.zim", "Livro de prova", "", 1)
        var dados by mutableStateOf(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias, oQueHa = 0))
        var naPasta = emptyList<AchadosNoLivro>()
        mostrar { TelaInicio(dados, AcoesInicio(procurarLivros = { naPasta })) }
        regra.onNode(hasSetTextAction()).performTextInput("cascav")
        regra.mainClock.advanceTimeBy(2_000)
        regra.onNodeWithText("cascavel").assertDoesNotExist()
        naPasta = listOf(AchadosNoLivro(livro, listOf(ResultadoDeLivro("C/cascavel", "cascavel"))))
        dados = dados.copy(oQueHa = 1)
        regra.mainClock.advanceTimeBy(2_000)
        regra.onNodeWithText("cascavel").assertExists()
    }
}
