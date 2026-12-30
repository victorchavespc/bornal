package io.github.victorchavespc.bornal

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Marcador
import io.github.victorchavespc.bornal.dados.TrilhaGuardada
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.mapa.DadosDosLugares
import io.github.victorchavespc.bornal.mapa.EstadoDaLista
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.Precisao
import io.github.victorchavespc.bornal.mapa.Soro
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.TipoDeSoro
import io.github.victorchavespc.bornal.mapa.TrilhaEmCurso
import io.github.victorchavespc.bornal.mapa.Viagem
import io.github.victorchavespc.bornal.nucleo.Andamento
import io.github.victorchavespc.bornal.nucleo.EstadoNoMapa
import io.github.victorchavespc.bornal.nucleo.FalhaDeRota
import io.github.victorchavespc.bornal.nucleo.Instrucao
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ListaDeMapas
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Manobra
import io.github.victorchavespc.bornal.nucleo.Navegacao
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PontoDeTrilha
import io.github.victorchavespc.bornal.nucleo.RotaImpossivel
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import io.github.victorchavespc.bornal.nucleo.SituacaoNaRota
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.Trilha
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.nucleo.rumoAte
import io.github.victorchavespc.bornal.ui.AcoesBiblioteca
import io.github.victorchavespc.bornal.ui.AcoesMapa
import io.github.victorchavespc.bornal.ui.AcoesMeusLugares
import io.github.victorchavespc.bornal.ui.AcoesPerto
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.Coberto
import io.github.victorchavespc.bornal.ui.DadosBaixarMapas
import io.github.victorchavespc.bornal.ui.DadosMapa
import io.github.victorchavespc.bornal.ui.DadosPerto
import io.github.victorchavespc.bornal.ui.Desenho
import io.github.victorchavespc.bornal.ui.Partida
import io.github.victorchavespc.bornal.ui.PessoaParada
import io.github.victorchavespc.bornal.ui.TelaBaixarMapas
import io.github.victorchavespc.bornal.ui.TelaCaminhoEscrito
import io.github.victorchavespc.bornal.ui.TelaMapa
import io.github.victorchavespc.bornal.ui.TelaMeusLugares
import io.github.victorchavespc.bornal.ui.TelaPerto
import io.github.victorchavespc.bornal.ui.daquiA
import io.github.victorchavespc.bornal.ui.folgaPara
import io.github.victorchavespc.bornal.ui.folgas
import io.github.victorchavespc.bornal.ui.lembrarFiguras
import io.github.victorchavespc.bornal.ui.pontoDaPessoa
import io.github.victorchavespc.bornal.ui.zoomAndando
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** As telas do mapa. O mapa em si, que precisa de placa de vídeo, é conferido no emulador; aqui fica um fundo liso no lugar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class MapaTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val aqui = Lugar(-12.5276, -40.3070)
    private val hospital = LugarNoMapa(
        "Hospital Regional de Exemplo", TipoDeLugar.HOSPITAL, Lugar(-12.5350, -40.2990), "Itaberaba", "Rua do Exemplo, 100, Centro", "(75) 0000-0000",
        soro = Soro(setOf(TipoDeSoro.JARARACA, TipoDeSoro.CASCAVEL, TipoDeSoro.ESCORPIAO), Precisao.ENDERECO, "", ""),
    )
    private val farmacia = LugarNoMapa("Farmácia de Exemplo", TipoDeLugar.FARMACIA, Lugar(-12.5290, -40.3050), "Itaberaba", horario = "Seg a sáb, 7h às 20h")
    private val pontos = listOf(aqui, Lugar(-12.5300, -40.3030), hospital.lugar)
    private val rota = RotaPronta(Transporte.CARRO, pontos, listOf(Instrucao(1, Manobra.DIREITA, rua = "Avenida do Exemplo"), Instrucao(2, Manobra.CHEGADA)), floatArrayOf(0f, 90f, 260f), 42)
    private val viagem = Viagem(hospital.lugar, hospital.nome, Transporte.CARRO, rota, saida = aqui)

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, fonte: Float = 1f, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia, fonte, tela)
        regra.onRoot().captureRoboImage("build/telas/m-$nome.png")
    }

    private fun mapa(nome: String, dados: DadosMapa, acoes: AcoesMapa = AcoesMapa(), aparencia: Aparencia = Aparencia.AUTOMATICA, fonte: Float = 1f) =
        mostrar(nome, aparencia, fonte) { TelaMapa(dados, acoes) { Box(it.background(if (aparencia == Aparencia.AUTOMATICA) Color(0xFFE3EAD2) else Color(0xFF1B211B))) } }

    /** A tela diz ao mapa o que os cartões cobrem, para o caminho caber inteiro no que sobra. */
    @Test fun dizOQueOsCartoesCobrem() {
        var coberto: Coberto? = null
        vitrine.mostrar(Aparencia.AUTOMATICA, 1f) { TelaMapa(DadosMapa(viagem = viagem), AcoesMapa(aoCobrir = { coberto = it })) { Box(it.testTag("mapa")) } }
        regra.waitForIdle()
        val mapa = regra.onNodeWithTag("mapa").fetchSemanticsNode().boundsInRoot
        val titulo = regra.onNodeWithText(hospital.nome).fetchSemanticsNode().boundsInRoot
        val filtro = regra.onNodeWithText("Soro antiveneno").fetchSemanticsNode().boundsInRoot
        assertTrue("$coberto, título em ${titulo.top}, mapa até ${mapa.bottom}", mapa.bottom - coberto!!.baixo in titulo.top - 80..titulo.top)
        assertTrue("$coberto, filtros até ${filtro.bottom}", coberto!!.alto.toFloat() in filtro.bottom..filtro.bottom + 60)
    }

    /** O caminho acaba na rua, e o hospital pode ficar um pouco além dela. */
    @Test fun oDestinoTambemFicaAVista() {
        val dentroDoTerreno = Lugar(-12.5312, -40.3101)
        assertEquals(pontos + dentroDoTerreno, viagem.copy(destino = dentroDoTerreno).aVista)
        assertEquals(emptyList<Lugar>(), viagem.copy(rota = null).aVista)
    }

    private val deLonge = viagem.copy(saida = Lugar(-12.9700, -38.5000), deOnde = "Rodoviária de Salvador")

    /** Sai de onde a pessoa está, e um toque troca a partida ou inverte a ida e a volta. */
    @Test fun aPartidaTrocaEInverte() {
        val pedidos = mutableListOf<String>()
        mapa("caminho-daqui", DadosMapa(viagem = viagem, posicao = aqui), AcoesMapa(mudarSaida = { pedidos += "saida" }, inverter = { pedidos += "inverter" }, lerCaminho = { pedidos += "ler" }, comecar = { pedidos += "comecar" }))
        regra.onNodeWithText("Saindo de onde estou").performClick()
        regra.onNodeWithContentDescription("Inverter a ida e a volta").performClick()
        regra.onNodeWithText("Passo a passo").performClick()
        regra.onNodeWithText("Começar").performClick()
        assertEquals(listOf("saida", "inverter", "ler", "comecar"), pedidos)
    }

    /** De outro lugar dá para ver e ler o caminho, mas não para ser guiado. */
    @Test fun deLongeNaoComecaAGuiar() {
        mapa("caminho-de-longe", DadosMapa(viagem = deLonge, posicao = aqui))
        regra.onNodeWithText("Saindo de Rodoviária de Salvador").assertIsDisplayed()
        regra.onNodeWithText("Passo a passo").assertIsDisplayed()
        regra.onNodeWithText("Começar").assertDoesNotExist()
        assertTrue(deLonge.naSaida(deLonge.saida)); assertTrue(!deLonge.naSaida(null)); assertTrue(viagem.naSaida(null))
    }

    @Test fun escolheDeOndeSai() {
        val pedidos = mutableListOf<String>()
        mapa("caminho-escolhendo", DadosMapa(viagem = deLonge, posicao = aqui, escolhendoSaida = true), AcoesMapa(sairDaqui = { pedidos += "daqui" }, irDoCentro = { pedidos += "centro" }, fechar = { pedidos += "fechar" }))
        regra.onNodeWithText("De onde estou").performClick(); regra.onNodeWithText("Sair do meio do mapa").performClick(); regra.onNodeWithContentDescription("Cancelar").performClick()
        assertEquals(listOf("daqui", "centro", "fechar"), pedidos)
    }

    @Test fun caminhoEscrito() {
        var mandado = ""; var noPapel = emptyList<String>()
        mostrar("caminho-escrito") { TelaCaminhoEscrito(deLonge, {}, { titulo, resumo, passos -> noPapel = listOf(titulo, resumo) + passos }) { mandado = it } }
        regra.onNodeWithText("Vire à direita, Avenida do Exemplo", useUnmergedTree = true).assertIsDisplayed()
        regra.onNodeWithText("Enviar este caminho").performScrollTo().performClick()
        assertTrue(mandado, mandado.startsWith("Até Hospital Regional de Exemplo\nSaindo de Rodoviária de Salvador. ") && "\n1. Depois de " in mandado && "vire à direita, Avenida do Exemplo" in mandado)
        regra.onNodeWithText("Imprimir ou salvar em PDF").performScrollTo().performClick()
        assertEquals("Até Hospital Regional de Exemplo", noPapel.first()); assertTrue(noPapel.toString(), noPapel.any { it.startsWith("Depois de ") && it.endsWith("vire à direita, Avenida do Exemplo") })
    }

    @Test fun caminhoCabeEntreOsCartoes() {
        // Tela do tamanho da do S26 Ultra, com os cartões que cobriam o caminho.
        assertArrayEquals(intArrayOf(182, 500 + 126, 266, 1000 + 182), folgas(2800, Coberto(500, 1000), 3.5f))
        // O cartão da volta é mais alto: sobram 143 dp, e as margens encolhem para o caminho não ir parar atrás dele.
        assertArrayEquals(intArrayOf(182, 700 + 84, 266, 1600 + 84), folgas(2800, Coberto(700, 1600), 3.5f))
        assertArrayEquals(intArrayOf(182, 126, 266, 182), folgas(2800, Coberto(900, 1500), 3.5f))
    }

    @Test fun quemTemUmEstadoAchaComoBaixarOutro() {
        var pediu = 0
        mapa("com-um-estado", DadosMapa(), AcoesMapa(baixar = { pediu++ }))
        regra.onNodeWithContentDescription("Baixar mapas").performClick()
        assertEquals(1, pediu)
    }

    /** Celular deitado: pouca altura, e todos os botões continuam inteiros. */
    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi") fun osBotoesCabemComOCelularDeitado() {
        mapa("deitado", DadosMapa(satelite = false))
        listOf("Baixar mapas", "Desenhar no mapa", "Marcadores e trilhas", "Minha posição").forEach {
            regra.onNodeWithContentDescription(it).assertIsDisplayed().assertHeightIsAtLeast(24.dp)
        }
    }

    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi") fun lugarComOCelularDeitado() = mapa("deitado-lugar", DadosMapa(escolhido = hospital, posicao = aqui))

    /** Guiando: a pessoa parada na tela, a manobra e o painel. Devolve onde a pessoa ficou e o que os cartões cobrem. */
    private fun guiando(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA): Pair<Rect, Coberto> {
        var coberto by mutableStateOf<Coberto?>(null)
        val passo = Navegacao(rota).andar(pontos[0], 5.0)
        mostrar(nome, aparencia) {
            BoxWithConstraints {
                TelaMapa(DadosMapa(viagem = viagem.copy(andando = true, andamento = passo), satelite = false), AcoesMapa(aoCobrir = { coberto = it })) { modifier ->
                    Box(modifier.background(if (aparencia == Aparencia.AUTOMATICA) Color(0xFFE3EAD2) else Color(0xFF1B211B)))
                    coberto?.let { PessoaParada(lembrarFiguras().getValue("pessoa-seta"), pontoDaPessoa(constraints.maxWidth, constraints.maxHeight, it, LocalDensity.current.density, true), inclinacao = 45.0) }
                }
            }
        }
        return regra.onNodeWithContentDescription("Você está aqui").fetchSemanticsNode().boundsInRoot to coberto!!
    }

    /** A seta fica perto do pé da tela, com o caminho pela frente, e nenhum cartão a tapa. */
    @Test fun aPessoaFicaPertoDoPeComOCaminhoPelaFrente() {
        val (pessoa, coberto) = guiando("guiando")
        val tela = regra.onRoot().fetchSemanticsNode().boundsInRoot
        val painel = regra.onNodeWithText("Parar").fetchSemanticsNode().boundsInRoot
        assertTrue("pessoa em $pessoa, painel em $painel, $coberto", pessoa.center.y > tela.height * 0.6f && pessoa.bottom < tela.height - coberto.baixo && pessoa.top > coberto.alto)
        assertEquals(tela.center.x, pessoa.center.x, 2f)
    }

    /** No suporte do carro: a manobra e a chegada à esquerda, e o mapa livre do alto ao pé à direita, com a pessoa no meio dele. */
    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi") fun navegandoComOCelularDeitado() {
        val (pessoa, coberto) = guiando("deitado-navegando")
        val tela = regra.onRoot().fetchSemanticsNode().boundsInRoot
        val painel = regra.onNodeWithText("Parar").fetchSemanticsNode().boundsInRoot
        assertTrue("$coberto, painel até ${painel.right}", coberto.alto == 0 && coberto.baixo == 0 && coberto.esquerda in painel.right.toInt()..painel.right.toInt() + 120)
        assertEquals((coberto.esquerda + tela.width) / 2, pessoa.center.x, 2f)
        assertTrue("pessoa em $pessoa", pessoa.center.y > tela.height * 0.6f && pessoa.bottom < tela.height)
    }

    /** A folga pedida à câmera põe o alvo dela exatamente no ponto em que a tela desenha a pessoa: um desencontro faria a seta andar fora da rua. */
    @Test fun aCameraMiraNoMesmoPontoEmQueAPessoaEDesenhada() {
        for (tamanho in listOf(IntSize(1080, 2340), IntSize(2340, 1080))) for (coberto in listOf(Coberto(0, 0), Coberto(420, 380), Coberto(900, 1100), Coberto(0, 0, 1100))) for (andando in listOf(false, true)) {
            val ponto = pontoDaPessoa(tamanho.width, tamanho.height, coberto, 2.8125f, andando)
            val (esquerda, alto, direita, baixo) = folgaPara(ponto, tamanho.width, tamanho.height).toList()
            assertEquals("$tamanho $coberto", ponto.x.toDouble(), (esquerda + tamanho.width - direita) / 2, 0.01)
            assertEquals("$tamanho $coberto", ponto.y.toDouble(), (alto + tamanho.height - baixo) / 2, 0.01)
            assertTrue("$tamanho $coberto", listOf(esquerda, alto, direita, baixo).all { it >= 0 })
        }
        // A faixa do alto muda de altura a cada manobra, e a pessoa não balança com ela.
        assertEquals(pontoDaPessoa(1080, 2340, Coberto(300, 380), 2.8f, true), pontoDaPessoa(1080, 2340, Coberto(520, 380), 2.8f, true))
        // Deitado, o caminho inteiro cabe à direita dos cartões.
        assertArrayEquals(intArrayOf(1100 + 182, 126, 266, 182), folgas(1080, Coberto(0, 0, 1100), 3.5f))
    }

    /** O mapa se afasta aos poucos com a velocidade, sem degraus que o fariam ir e voltar. */
    @Test fun oMapaSeAfastaAosPoucosComAVelocidade() {
        fun zoom(velocidade: Float) = zoomAndando(viagem, Localizacao.Posicao(aqui, null, 5f, 0, velocidade))
        val zooms = (0..40).map { zoom(it.toFloat()) }
        zooms.zipWithNext { a, b -> assertTrue("$a e $b", b <= a && a - b < 0.1) }
        assertTrue("${zooms.first()} a ${zooms.last()}", zooms.first() > 16.5 && zooms.last() in 14.0..15.0)
        assertEquals(17.0, zoomAndando(viagem.copy(transporte = Transporte.PE), null), 0.0)
    }

    /** Sem rota, o mapa mira em frente no rumo do GPS, mas só com velocidade para o rumo valer e com leitura de agora. */
    @Test fun semRotaOMapaMiraEmFrente() {
        fun leitura(velocidade: Float, rumo: Float?, segundosAtras: Int = 0) = Localizacao.Posicao(aqui, null, 5f, 0, velocidade, rumo, SystemClock.elapsedRealtimeNanos() - segundosAtras * 1_000_000_000L)
        SystemClock.setCurrentTimeMillis(600_000)
        val adiante = leitura(20f, 90f).daquiA(1.0)
        assertEquals(20.0, aqui.metrosAte(adiante), 0.5); assertEquals(90.0, aqui.rumoAte(adiante), 0.5)
        assertEquals(60.0, aqui.metrosAte(leitura(20f, 90f, segundosAtras = 2).daquiA(1.0)), 0.5)
        for (parado in listOf(leitura(1.4f, 90f), leitura(20f, null), leitura(20f, 90f, segundosAtras = 60))) assertEquals(aqui, parado.daquiA(1.0))
    }

    @Test fun buscaSemResultadoOfereceOutrosMapas() {
        var pediu = 0
        mapa("busca-sem-resultado", DadosMapa(consulta = "Ouro Preto", achados = emptyList()), AcoesMapa(baixar = { pediu++ }))
        regra.onNodeWithText("Baixar mapas").performClick()
        assertEquals(1, pediu)
    }

    @Test fun semMapa() {
        var pediu = false
        mapa("vazio", DadosMapa(semMapa = true), AcoesMapa(baixar = { pediu = true }))
        regra.onNodeWithText("Baixar mapas").performClick()
        assertEquals(true, pediu)
        regra.onNodeWithText("© OpenStreetMap").assertIsDisplayed()
    }

    @Test fun comFiltros() {
        var aberta = false
        mapa("filtros", DadosMapa(filtros = setOf(TipoDeLugar.FARMACIA), satelite = false, posicao = aqui, seguindo = true, aproximar = true, rumoDoMapa = 40.0), AcoesMapa(verLista = { aberta = true }))
        regra.onNodeWithText("Lista dos mais perto").performClick()
        assertEquals(true, aberta)
        regra.onNodeWithContentDescription("Voltar o norte para cima").assertIsDisplayed()
    }

    @Test fun lugarEscolhido() {
        val feito = mutableListOf<String>()
        mapa("lugar", DadosMapa(escolhido = hospital, posicao = aqui, soro = true), AcoesMapa(ir = { feito += "ir" }, ligar = { feito += it }))
        regra.onNodeWithText("Ligue antes: o estoque muda.").assertIsDisplayed()
        regra.onNodeWithText("Ir até lá").performClick()
        regra.onNodeWithText("Ligar").performClick()
        assertEquals(listOf("ir", "(75) 0000-0000"), feito)
    }

    /** Celular antigo, já sem a altura das barras do Android: o cartão rola por dentro, e os botões e o crédito do mapa continuam inteiros. */
    @Test @Config(qualifiers = CURTA) fun lugarEmTelaCurta() {
        mapa("lugar-curta", DadosMapa(escolhido = hospital, posicao = aqui, soro = true))
        val densidade = regra.density.density
        regra.onNodeWithContentDescription("Minha posição").fetchSemanticsNode().boundsInRoot.let { assertTrue("$it", it.height >= 47 * densidade && it.width >= 47 * densidade) }
        regra.onNodeWithText("© OpenStreetMap").fetchSemanticsNode().run { assertTrue("$boundsInRoot, de $size", boundsInRoot.height >= size.height - 1) }
        regra.onNodeWithText("Ir até lá").assertIsDisplayed()
    }

    @Test @Config(qualifiers = CURTA) fun caminhoEmTelaCurta() = mapa("caminho-curta", DadosMapa(viagem = viagem, posicao = aqui))

    @Test fun lugarComLetraGrande() = mapa("lugar-grande", DadosMapa(escolhido = hospital, posicao = aqui), aparencia = Aparencia.VERMELHA, fonte = 1.6f)

    @Test fun busca() {
        var escolhido: LugarNoMapa? = null
        mapa("busca", DadosMapa(consulta = "exemplo", achados = listOf(hospital, farmacia), posicao = aqui), AcoesMapa(escolher = { escolhido = it }), Aparencia.ESCURA)
        regra.onNodeWithText("Farmácia de Exemplo").performClick()
        assertEquals(farmacia, escolhido)
    }

    @Test fun caminho() {
        val trocas = mutableListOf<Transporte>()
        mapa("caminho", DadosMapa(viagem = viagem, posicao = aqui), AcoesMapa(transporte = { trocas += it }))
        regra.onNodeWithContentDescription("A pé").performClick()
        assertEquals(listOf(Transporte.PE), trocas)
        regra.onNodeWithText("Começar").assertIsDisplayed()
    }

    /** Quem toca no meio de transporte bem na hora em que o caminho fica pronto não pode acertar outro botão. */
    @Test fun osMeiosDeTransporteNaoSaemDoLugarQuandoOCaminhoFicaPronto() {
        val calculando = DadosMapa(viagem = viagem.copy(rota = null, calculando = true))
        var dados by mutableStateOf(calculando)
        mostrar("calculando") { TelaMapa(dados, AcoesMapa()) { Box(it) } }
        fun lugar() = regra.onNodeWithContentDescription("De bicicleta", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val antes = lugar()
        regra.onNodeWithText("Calculando o caminho").assertIsDisplayed()
        regra.onNodeWithText("Começar").assertDoesNotExist()
        for (pronta in listOf(viagem, viagem.copy(transporte = Transporte.PE, rota = RotaPronta(Transporte.PE, pontos, rota.instrucoes, rota.segundos, 40)))) {
            dados = DadosMapa(viagem = pronta)
            regra.onNodeWithText("Começar").assertIsDisplayed()
            assertEquals(antes, lugar())
        }
    }

    @Test fun caminhoSemMapa() {
        mapa("caminho-sem-mapa", DadosMapa(viagem = viagem.copy(rota = null, falha = RotaImpossivel(FalhaDeRota.FALTA_MAPA, listOf("W40_S15")))))
        regra.onNodeWithText("Faltam os mapas de caminhos desta região.").assertIsDisplayed()
    }

    @Test fun navegando() {
        val andamento = Andamento(SituacaoNaRota.NO_CAMINHO, aqui, 120.0, rota.instrucoes[0], 240.0, 1_150.0, 230f, null)
        mapa("navegando", DadosMapa(viagem = viagem.copy(andando = true, andamento = andamento), posicao = aqui, seguindo = true, satelite = true))
        regra.onNodeWithText("Vire à direita, Avenida do Exemplo").assertIsDisplayed()
        regra.onNodeWithContentDescription("Calar a voz").assertIsDisplayed()
        regra.onNodeWithText("© OpenStreetMap, INPE").assertIsDisplayed()
    }

    @Test fun chegou() = mapa("chegou", DadosMapa(viagem = viagem.copy(chegou = true)), aparencia = Aparencia.ESCURA)

    @Test fun esperandoOGps() = mapa("esperando", DadosMapa(esperandoGps = true))

    @Test fun gravandoTrilha() = mapa("gravando", DadosMapa(gravando = TrilhaEmCurso("a", "Trilha", 0, Trilha(listOf(pontos.mapIndexed { i, p -> PontoDeTrilha(p, 300.0, 1_000L + i * 600_000L) })), false), posicao = aqui))

    @Test fun desenhando() {
        var cor = ""
        mapa("desenhando", DadosMapa(desenho = Desenho("#d81b8c", false, true)), AcoesMapa(mudarCor = { cor = it }))
        regra.onNodeWithText("Azul").performClick()
        assertEquals("#1769c9", cor)
    }

    @Test fun hospitaisComSoro() {
        var tipo: TipoDeSoro? = null
        val dados = DadosPerto(true, null, lugares = listOf(hospital, hospital.copy(nome = "Hospital da Serra", telefone = "", soro = hospital.soro!!.copy(precisao = Precisao.CIDADE, suprido = "Recebe de Seabra"))), partida = Partida(aqui, null), dados = DadosDosLugares("2026-12", "2026-08-31", "https://www.gov.br/saude/lista"))
        mostrar("soro") { TelaPerto(dados, AcoesPerto(escolherSoro = { tipo = it })) }
        regra.onNodeWithText("Coral").performScrollTo().performClick()
        assertEquals(TipoDeSoro.CORAL, tipo)
        val fonte = "Lista do Ministério da Saúde com data de 31/08/2026. Posições pelo CNES, pelo OpenStreetMap ou pelo endereço."
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(fonte)); regra.onNodeWithText(fonte).assertIsDisplayed()
    }

    @Test fun maisPertoSemPosicao() {
        val cidade = LugarNoMapa("Itaberaba", TipoDeLugar.CIDADE, aqui)
        var escolhida: LugarNoMapa? = null
        mostrar("perto-cidade", Aparencia.ESCURA) { TelaPerto(DadosPerto(false, tipos = setOf(TipoDeLugar.FARMACIA), cidades = listOf(cidade)), AcoesPerto(escolherCidade = { escolhida = it })) }
        assertNull(escolhida)
        regra.onNode(hasSetTextAction()).performTextInput("itab")
        regra.onNodeWithText("Itaberaba").performClick()
        assertEquals(cidade, escolhida)
    }

    private fun pacote(id: String, nome: String, parte: String, tamanho: Long) = Pacote(id, nome, if (parte == "rotas") TipoItem.ROTA else TipoItem.MAPA, "2026-12", "https://exemplo.invalid/$id", tamanho, "mapas/$id", parte = parte)

    @Test fun baixarMapas() {
        val ruas = pacote("ruas-ba", "Ruas da Bahia", "base", 242_000_000); val lugares = pacote("lugares-ba", "Lugares da Bahia", "base", 31_000_000)
        val caminhos = pacote("W40_S15", "Caminhos", "rotas", 14_000_000); val foto = pacote("satelite-itaberaba", "Satélite de Itaberaba", "satelite", 60_000_000)
        val lista = ListaDeMapas(1, listOf(EstadoNoMapa("BA", "Bahia", listOf(-46.7, -18.4, -37.3, -8.5), listOf(ruas, lugares, caminhos, foto).map { it.id })), listOf(ruas, lugares, caminhos, foto))
        val pedidos = mutableListOf<List<String>>()
        mostrar("baixar") { TelaBaixarMapas(DadosBaixarMapas(EstadoDaLista.Pronta(lista), emptyList(), emptyList(), true), {}, {}, { p -> pedidos += p.map { it.id } }, AcoesBiblioteca()) }
        regra.onNodeWithText("Baixar ruas, lugares e caminhos", substring = true).performClick()
        assertEquals(listOf("ruas-ba", "lugares-ba", "W40_S15"), pedidos.single())
    }

    @Test fun muitosEstados() {
        val nomes = listOf("AL" to "Alagoas", "BA" to "Bahia", "PE" to "Pernambuco", "SE" to "Sergipe")
        val caixas = mapOf("BA" to listOf(-46.7, -18.5, -37.2, -8.4), "SE" to listOf(-38.4, -11.7, -36.2, -9.4))
        val ruas = nomes.map { (sigla, nome) -> pacote("ruas-$sigla", "Ruas: $nome", "base", 50_000_000) }
        val lista = ListaDeMapas(1, nomes.mapIndexed { i, (sigla, nome) -> EstadoNoMapa(sigla, nome, caixas[sigla] ?: listOf(0.0, 0.0, 1.0, 1.0), listOf(ruas[i].id)) }, ruas)
        val tem = ItemIndice(ruas[3].caminho, TipoItem.MAPA, "2026-12", ruas[3].nome, 10, "0".repeat(64), ruas[3].id)
        val pedidos = mutableListOf<String>()
        mostrar("baixar-estados") { TelaBaixarMapas(DadosBaixarMapas(EstadoDaLista.Pronta(lista), listOf(tem), emptyList(), true, aqui), {}, {}, { p -> pedidos += p.map { it.id } }, AcoesBiblioteca()) }
        // O que já está no celular vem aberto, o de perto vem antes, e os outros abrem com um toque.
        regra.onNodeWithText("No celular, de 12/2026").assertIsDisplayed()
        regra.onNodeWithText("Perto de você").assertExists()
        regra.onNodeWithText("Outros estados").assertExists()
        regra.onNodeWithText("Pernambuco").performScrollTo().performClick()
        regra.onNodeWithText("Baixar ruas, lugares e caminhos", substring = true).performScrollTo().performClick()
        assertEquals(listOf("ruas-PE"), pedidos)
    }

    @Test fun baixandoMapas() {
        val ruas = pacote("ruas-ba", "Ruas da Bahia", "base", 242_000_000); val caminhos = pacote("W40_S15", "Caminhos", "rotas", 14_000_000)
        val lista = ListaDeMapas(1, listOf(EstadoNoMapa("BA", "Bahia", listOf(-46.7, -18.4, -37.3, -8.5), listOf(ruas.id, caminhos.id))), listOf(ruas, caminhos))
        val tem = ItemIndice(caminhos.caminho, TipoItem.ROTA, "2026-11", caminhos.nome, 10, "0".repeat(64), caminhos.id)
        mostrar("baixando", Aparencia.ESCURA) { TelaBaixarMapas(DadosBaixarMapas(EstadoDaLista.Pronta(lista), listOf(tem), listOf(Baixa(ruas, Situacao.BAIXANDO, 90_000_000)), false), {}, {}, {}, AcoesBiblioteca()) }
        regra.onNodeWithText("Pode sair do app ou apagar a tela: o download continua.").performScrollTo().assertIsDisplayed()
        regra.onNodeWithText("Atualizar", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun meusLugares() {
        val trilha = Guardado("t", TrilhaGuardada("Trilha de exemplo", 1_000, 5_400.0, 5_400_000, 180.0, ""), 1)
        var volta = false
        mostrar("meus") { TelaMeusLugares(listOf(Guardado("m", Marcador("Nascente", -12.5, -40.3, "Água boa"), 1)), listOf(trilha), 3, false, null, AcoesMeusLugares(voltarPelaTrilha = { volta = true })) }
        regra.onNodeWithText("Voltar por este caminho").performScrollTo().performClick()
        assertEquals(true, volta)
        regra.onNodeWithText("Exportar em GPX").performScrollTo().assertIsDisplayed()
    }
}
