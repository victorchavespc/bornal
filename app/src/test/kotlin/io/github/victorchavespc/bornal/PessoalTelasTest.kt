package io.github.victorchavespc.bornal

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.acesso.TelaFichasLiberadas
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.dados.Contato
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mantimento
import io.github.victorchavespc.bornal.dados.Plano
import io.github.victorchavespc.bornal.ferramentas.VigiaDeValidade
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Alimento
import io.github.victorchavespc.bornal.nucleo.Idioma
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PaisDeViagem
import io.github.victorchavespc.bornal.nucleo.TipoDeMantimento
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.som.Ritmo
import io.github.victorchavespc.bornal.som.VozDoAparelho
import io.github.victorchavespc.bornal.ui.AcoesVoz
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.CartaoDeQuemFez
import io.github.victorchavespc.bornal.ui.Credito
import io.github.victorchavespc.bornal.ui.DadosLivro
import io.github.victorchavespc.bornal.ui.DadosVoz
import io.github.victorchavespc.bornal.ui.ENDERECO_DO_PERFIL
import io.github.victorchavespc.bornal.ui.Ferramenta
import io.github.victorchavespc.bornal.ui.LembreteDeRiscos
import io.github.victorchavespc.bornal.ui.LocalAbrirRiscos
import io.github.victorchavespc.bornal.ui.PacoteNaTela
import io.github.victorchavespc.bornal.ui.ParteDaPolitica
import io.github.victorchavespc.bornal.ui.Tela
import io.github.victorchavespc.bornal.ui.TelaAceite
import io.github.victorchavespc.bornal.ui.TelaApito
import io.github.victorchavespc.bornal.ui.TelaApresentacao
import io.github.victorchavespc.bornal.ui.TelaCreditos
import io.github.victorchavespc.bornal.ui.TelaFerramentas
import io.github.victorchavespc.bornal.ui.TelaFraseGrande
import io.github.victorchavespc.bornal.ui.TelaFrases
import io.github.victorchavespc.bornal.ui.TelaLivro
import io.github.victorchavespc.bornal.ui.TelaMantimento
import io.github.victorchavespc.bornal.ui.TelaMantimentos
import io.github.victorchavespc.bornal.ui.TelaMudarFicha
import io.github.victorchavespc.bornal.ui.TelaPlano
import io.github.victorchavespc.bornal.ui.TelaPrivacidade
import io.github.victorchavespc.bornal.ui.TelaRiscos
import io.github.victorchavespc.bornal.ui.TelaTelefones
import io.github.victorchavespc.bornal.ui.TelaVoz
import io.github.victorchavespc.bornal.ui.TemaBornal
import io.github.victorchavespc.bornal.ui.TextoEnorme
import io.github.victorchavespc.bornal.ui.nomeDoPais
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h1300dp-450dpi")
class PessoalTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private fun mostrar(aparencia: Aparencia = Aparencia.ESCURA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/p-$nome.png")
    private fun aparece(texto: String) = regra.onAllNodesWithText(texto, substring = true).onFirst().performScrollTo().assertIsDisplayed()
    private fun asset(nome: String) = ApplicationProvider.getApplicationContext<Context>().assets.open(nome).use { it.readBytes().toString(Charsets.UTF_8) }

    private val ana = Ficha(
        "Ana de Teste", "01/02/1980", "O+", "Dipirona", "Losartana 50 mg, 1 por dia", "Pressão alta", contatos = listOf(Contato("José", "71 90000-0000")), naTelaBloqueada = true,
    )

    @Test fun fichaNaTelaBloqueadaSoMostraALiberada() {
        var numero = ""
        mostrar { TelaFichasLiberadas(listOf(ana, Ficha("Bruno de Teste", alergias = "Segredo")), {}, { numero = it }) }
        fotografar("ficha-bloqueada")
        aparece("Dipirona")
        assertTrue(regra.onAllNodesWithText("Bruno", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(regra.onAllNodesWithText("Segredo", substring = true).fetchSemanticsNodes().isEmpty())
        regra.onNodeWithText("José: 71 90000-0000").performScrollTo().performClick()
        assertEquals("71 90000-0000", numero)
    }

    @Test fun nenhumaFichaLiberada() {
        mostrar { TelaFichasLiberadas(listOf(ana.copy(naTelaBloqueada = false)), {}, {}) }
        aparece("Nenhuma ficha liberada")
        assertTrue(regra.onAllNodesWithText("Ana", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun mudarFicha() {
        var salva: Ficha? = null
        mostrar(Aparencia.AUTOMATICA) { TelaMudarFicha(Ficha(), nova = true, {}, { salva = it }, {}) }
        regra.onNode(hasSetTextAction() and hasText("Nome completo")).performTextInput("Ana")
        regra.onNodeWithText("A−").performClick()
        fotografar("ficha-mudar")
        regra.onNodeWithText("Mais um contato").performScrollTo().performClick()
        regra.onNodeWithText("Mostrar com o celular bloqueado").performScrollTo().performClick()
        regra.onNodeWithText("Salvar").performClick()
        // O contato em branco não é guardado.
        assertEquals(Ficha("Ana", sangue = "A−", naTelaBloqueada = true), salva)
    }

    @Test fun plano() {
        var enviado = ""; var imprimiu = 0
        val plano = Plano(encontroPerto = "Portão da escola", encontroLonge = "Casa da avó", deFora = Contato("Tia Lu", "11 90000-0000"), quemBusca = "José busca as crianças", radio = "Canal 8, a cada hora cheia")
        mostrar { TelaPlano(plano, {}, {}, { enviado = it }, {}, { imprimiu++ }) {} }
        fotografar("plano")
        regra.onNodeWithText("Enviar").performClick()
        assertTrue(enviado.startsWith("Plano de família\n\nEncontro perto de casa\nPortão da escola")); assertTrue("Tia Lu: 11 90000-0000" in enviado && "Rádio: canal e horários\nCanal 8, a cada hora cheia" in enviado)
        regra.onNodeWithText("Imprimir ou salvar em PDF").performScrollTo().performClick(); assertEquals(1, imprimiu)
    }

    /** Sem nada escrito, o plano sai em branco, para preencher à caneta. Sem impressão no aparelho, não há botão. */
    @Test fun planoEmBrancoVaiAoPapel() {
        var comImpressao by mutableStateOf(true)
        mostrar { TelaPlano(Plano(), {}, {}, {}, {}, ({}).takeIf { comImpressao }) {} }
        fotografar("plano-vazio")
        aparece("Sai em branco, com linhas")
        comImpressao = false; regra.waitForIdle()
        regra.onAllNodesWithText("Imprimir ou salvar em PDF").assertCountEquals(0); regra.onAllNodesWithText("Sai em branco", substring = true).assertCountEquals(0)
    }

    private val hoje = 20_811L
    private val estoque = listOf(
        Guardado("1", Mantimento("Água mineral", TipoDeMantimento.AGUA, 40.0, validade = hoje + 200, lugar = "Área de serviço"), 1),
        Guardado("2", Mantimento("Arroz", TipoDeMantimento.COMIDA, 10.0, Alimento.ARROZ, validade = hoje + 25), 2),
        Guardado("3", Mantimento("Pilhas AA", TipoDeMantimento.OUTRO, 8.0), 3),
        Guardado("4", Mantimento("Soro de reidratação", TipoDeMantimento.REMEDIO, 4.0, validade = hoje - 3), 4),
    )

    @Test fun mantimentos() {
        var pessoas = 4
        mostrar { TelaMantimentos(estoque, 4, hoje, {}, { pessoas = it }, {}) }
        fotografar("mantimentos")
        // 40 litros para 4 pessoas: 2 dias. 35.800 kcal: 4 dias.
        aparece("2 dias"); aparece("4 dias"); aparece("vence em 25 dias"); aparece("venceu em")
        regra.onNodeWithText("+").performClick()
        assertEquals(5, pessoas)
    }

    @Test fun novoMantimento() {
        var salvo: Mantimento? = null
        mostrar { TelaMantimento(null, {}, { salvo = it }, {}) }
        regra.onNodeWithText("Escolher da lista (opcional)").performClick()
        regra.onNodeWithText("Feijão").performScrollTo().performClick()
        regra.onNode(hasSetTextAction() and hasText("Quilos")).performTextInput("2,5")
        fotografar("mantimento")
        regra.onNodeWithText("Salvar").performClick()
        assertEquals(Mantimento("Feijão", TipoDeMantimento.COMIDA, 2.5, Alimento.FEIJAO), salvo)
    }

    @Test fun avisoDeValidadeUmaVezPorPrazo() {
        val (novos, avisados) = VigiaDeValidade.novidades(estoque, emptySet(), hoje)
        assertEquals(listOf("Arroz", "Soro de reidratação"), novos.map { it.nome })
        assertTrue(VigiaDeValidade.novidades(estoque, avisados, hoje + 1).first.isEmpty())
        assertEquals(listOf("Arroz"), VigiaDeValidade.novidades(estoque, avisados, hoje + 18).first.map { it.nome })
    }

    @Test fun frases() {
        val idiomas = Idioma.ler(asset("frases.txt"))
        var falada = ""
        mostrar { TelaFrases(idiomas, "ar", {}, {}, { _, texto -> falada = texto; false }, { _, _ -> }) }
        fotografar("frases")
        regra.onAllNodesWithText("Falar").onFirst().performClick()
        assertEquals(idiomas.first { it.codigo == "ar" }.frases.first(), falada)
        aparece("não tem voz de Árabe")
    }

    @Test fun frasesDeUmAssunto() {
        val idiomas = Idioma.ler(asset("frases.txt"))
        var mostrada = ""
        mostrar { TelaFrases(idiomas, "es", {}, {}, { _, _ -> true }, { _, texto -> mostrada = texto }) }
        aparece("Socorro!")
        regra.onNodeWithText("Socorrer alguém").performScrollTo().performClick()
        fotografar("frases-assunto")
        regra.onAllNodesWithText("Socorro!").assertCountEquals(0)
        aparece("Vim ajudar.")
        regra.onAllNodesWithText("Mostrar").onFirst().performClick()
        assertEquals("Vengo a ayudar.", mostrada)
    }

    @Test fun fraseGrande() {
        var pedidos = 0
        var semVoz by mutableStateOf<String?>(null)
        mostrar(Aparencia.SOL_FORTE) { TelaFraseGrande("Onde fica o hospital mais próximo?", "最近的医院在哪里？", "zh", semVoz, {}) { pedidos++; semVoz = "Sem voz" } }
        fotografar("frase-grande")
        assertTrue("a frase ficou pequena", regra.onNodeWithText("最近的医院在哪里？").desenho().layoutInput.style.fontSize.value > 90)
        regra.onNodeWithContentDescription("Falar").performClick()
        assertEquals(1, pedidos); regra.onNodeWithText("Sem voz").assertIsDisplayed()
    }

    /** Toda frase de todo idioma: inteira à vista, sem rolar e sem palavra partida, nem deitado. */
    @Test @Config(sdk = [29, 33, 34, 36]) fun fraseGrandeCabeEmTodoIdioma() {
        val frases = Idioma.ler(asset("frases.txt")).flatMap { idioma -> idioma.frases.map { idioma.codigo to it } }
        var qual by mutableStateOf(frases.first()); var deitado by mutableStateOf(false)
        regra.setContent { TemaBornal(Aparencia.ESCURA) { Box(if (deitado) Modifier.size(780.dp, 300.dp) else Modifier.size(344.dp, 700.dp)) { TextoEnorme(qual.second, qual.first, Modifier.fillMaxSize()) } } }
        val falhas = mutableListOf<String>()
        for (lado in listOf(false, true)) for (frase in frases) {
            regra.runOnUiThread { qual = frase; deitado = lado }; regra.waitForIdle()
            val no = regra.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)); val desenho = no.desenho(); val escrito = desenho.layoutInput.text.text
            assertEquals(frase.second, escrito.replace("\u2060", ""))
            val rola = no.fetchSemanticsNode().config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f
            // Chinês, japonês e tailandês não põem espaço entre as palavras: lá, a linha muda no meio da frase.
            val partida = frase.first !in setOf("zh", "ja", "th") && (0 until desenho.lineCount - 1).any { val fim = desenho.getLineEnd(it); listOf(fim - 1, fim).all { c -> escrito[c].isLetter() || escrito[c] == '\u2060' } }
            if (rola > 0f || partida || desenho.layoutInput.style.fontSize.value < 30) falhas += "${frase.first}, deitado $lado, letra ${desenho.layoutInput.style.fontSize}: ${(0 until desenho.lineCount).joinToString("|") { escrito.substring(desenho.getLineStart(it), desenho.getLineEnd(it)) }}"
        }
        assertEquals("", falhas.joinToString("\n"))
    }

    private fun SemanticsNodeInteraction.desenho() = mutableListOf<TextLayoutResult>().also { fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.first()

    @Test fun telefonesDeOutroPais() {
        var numero = ""
        mostrar { TelaTelefones(PaisDeViagem.ler(asset("telefones.txt")), "AR", {}, { numero = it }) }
        fotografar("telefones")
        aparece("Seu chip está neste país"); aparece("Ambulância 107")
        regra.onNode(hasSetTextAction()).performTextInput("franca")
        regra.onNodeWithText("Emergência 112").performClick()
        assertEquals("112", numero)
    }

    @Test fun todoPaisTemNomeEmPortugues() {
        val nomes = PaisDeViagem.ler(asset("telefones.txt")).map { it.codigo to nomeDoPais(it.codigo, Locale.forLanguageTag("pt-BR")) }
        nomes.forEach { (codigo, nome) -> assertFalse("$codigo sem nome", nome == codigo || nome.isBlank()) }
        assertEquals("Coreia do Sul", nomes.first { it.first == "KR" }.second)
    }

    @Test fun escolherAVozDeOuvido() {
        val vozes = listOf(VozDoAparelho("g", "Speech Services by Google", "a"), VozDoAparelho("g", "Speech Services by Google", "b"), VozDoAparelho("s", "Samsung", "a"))
        var escolhida = ""; var ritmo = Ritmo.NORMAL
        mostrar { TelaVoz(DadosVoz(vozes, "g|a", "g|a"), AcoesVoz(escolher = { escolhida = it.codigo }, mudarRitmo = { ritmo = it })) }
        fotografar("voz")
        regra.onAllNodesWithText("Voz 1")[1].performScrollTo().performClick(); assertEquals("s|a", escolhida)
        regra.onNodeWithText("Devagar").performScrollTo().performClick(); assertEquals(Ritmo.DEVAGAR, ritmo)
    }

    @Test fun vozNaturalBaixaUsaEApaga() {
        val pacote = Pacote("ia/voz-natural", "Voz natural", TipoItem.IA, "1", "https://exemplo/voz", 41_000_000, VozGravada.CAMINHO)
        val vozes = listOf(VozDoAparelho("s", "Samsung", "a"))
        var baixou = false; var usou = false; var apagou = false
        var dados by mutableStateOf(DadosVoz(vozes, "s|a", natural = PacoteNaTela(pacote, false)))
        mostrar { TelaVoz(dados, AcoesVoz(baixar = { baixou = true }, usarNatural = { usou = true }, apagarNatural = { apagou = true })) }
        fotografar("voz-natural")
        regra.onNodeWithText("Baixar (", substring = true).performScrollTo().performClick(); assertTrue(baixou)
        dados = dados.copy(natural = PacoteNaTela(pacote, false, cabe = false)); regra.waitForIdle(); aparece("Falta espaço")
        dados = dados.copy(natural = PacoteNaTela(pacote, true), escolhida = "natural"); regra.waitForIdle()
        fotografar("voz-natural-em-uso")
        regra.onNodeWithText("Companheira").performScrollTo().performClick(); assertTrue(usou)
        regra.onNodeWithText("Apagar (", substring = true).performScrollTo().performClick(); assertFalse(apagou)
        regra.onNodeWithText("Apagar").performClick(); assertTrue(apagou)
    }

    @Test fun semVozNoCelularDizComoBaixar() {
        mostrar(Aparencia.ESCURA) { TelaVoz(DadosVoz(emptyList(), null), AcoesVoz()) }
        fotografar("voz-nenhuma")
        aparece("não tem voz em português"); aparece("Baixar mais vozes")
    }

    @Test fun creditosTrazemTodasAsLicencas() {
        val creditos = Credito.ler(asset("licencas/creditos.txt"))
        assertEquals(33, creditos.size)
        creditos.mapNotNull { it.licenca }.forEach { assertTrue(it, asset("licencas/$it.txt").length > 600) }
        mostrar { TelaCreditos(creditos, {}, {}) }
        fotografar("creditos")
        aparece("Open Government Licence")
    }

    @Test fun privacidadeDizQuemRecebeCadaPedido() {
        val partes = ParteDaPolitica.ler(asset("privacidade.md"))
        assertEquals("", partes.first().titulo); assertTrue(partes.drop(1).all { it.titulo.isNotBlank() && it.linhas.isNotEmpty() })
        mostrar { TelaPrivacidade(partes) {} }
        fotografar("privacidade")
        listOf("GitHub", "Kiwix", "Hugging Face", "Quando o Bornal usa a internet").forEach { aparece(it) }
    }

    @Test fun riscosEAceite() {
        val partes = ParteDaPolitica.ler(asset("riscos.md"))
        var aceitou = false; var socorro = false
        mostrar { TelaAceite(partes, { aceitou = true }, { socorro = true }) }
        fotografar("aceite")
        regra.onNodeWithText("Isto não é atendimento médico").assertDoesNotExist()
        regra.onNodeWithText("É emergência agora").assertIsDisplayed().performClick(); assertTrue(socorro)
        regra.onNodeWithText("Ler tudo").performScrollTo().performClick()
        aparece("Você decide, por sua conta e risco")
        regra.onNodeWithText("Entendi e aceito").assertIsDisplayed().performClick(); assertTrue(aceitou)
    }

    /** Com a letra enorme os dois botões continuam na tela, e o texto rola por trás deles. */
    @Test fun aceiteComLetraEnorme() {
        mostrar(Aparencia.SOL_FORTE, fonte = 2f) { TelaAceite(ParteDaPolitica.ler(asset("riscos.md")), {}, {}) }
        fotografar("aceite-letra-enorme")
        regra.onNodeWithText("Entendi e aceito").assertIsDisplayed(); regra.onNodeWithText("É emergência agora").assertIsDisplayed()
        aparece("por sua conta e risco")
    }

    /** A primeira abertura inteira: acender o lampião, treinar o toque nos lados e chegar ao aceite. */
    @Test fun apresentacao() {
        var fim = 0; var riscos = 0; var socorro = 0
        mostrar { TelaApresentacao({ fim++ }, { riscos++ }, { socorro++ }) }
        fotografar("apresentacao-1-escuro")
        regra.onNodeWithText("Acabou o sinal", substring = true).assertIsDisplayed()
        regra.onNodeWithText("É emergência agora").performClick(); assertEquals(1, socorro)
        regra.onNodeWithText("Acender o lampião").performClick()
        fotografar("apresentacao-1-aceso")
        regra.onNodeWithText("O Bornal continua aceso.").assertIsDisplayed(); regra.onNodeWithText("Acabou o sinal", substring = true).assertDoesNotExist()
        regra.onNodeWithText("Continuar").performClick(); fotografar("apresentacao-2")
        // O cartão responde como a tela de SOCORRO.
        val altura = regra.onNodeWithText("Passo 1 de 3").fetchSemanticsNode().boundsInRoot.center.y
        fun lado(parte: Float) { regra.onRoot().performTouchInput { click(Offset(width * parte, altura)) }; regra.waitForIdle() }
        lado(0.9f); regra.onNodeWithText("No lado esquerdo, você volta", substring = true).assertIsDisplayed()
        lado(0.15f); regra.onNodeWithText("Toque no lado direito deste cartão.").assertIsDisplayed()
        lado(0.9f); lado(0.9f); regra.onNodeWithText("só o volume da voz", substring = true).assertIsDisplayed()
        fotografar("apresentacao-2-treino")
        fun seguir(titulo: String) { regra.onNodeWithText("Continuar").performClick(); regra.waitForIdle(); regra.onNodeWithText(titulo).assertIsDisplayed() }
        seguir("O mapa acha o caminho"); fotografar("apresentacao-3")
        regra.onNodeWithText("Toque no hospital", substring = true).assertIsDisplayed()
        regra.onNodeWithContentDescription("Hospital").performClick(); regra.waitForIdle(); fotografar("apresentacao-3-rota")
        regra.onNodeWithText("Caminho até o hospital", substring = true).assertIsDisplayed()
        seguir("Pergunte qualquer coisa"); fotografar("apresentacao-4")
        regra.onNodeWithText("Quanta água guardar por pessoa?").performClick(); regra.waitForIdle(); fotografar("apresentacao-4-resposta")
        regra.onNodeWithText("Guia: Quanta água guardar").assertIsDisplayed()
        seguir("O que vai dentro"); fotografar("apresentacao-5")
        seguir("Encha antes de precisar"); fotografar("apresentacao-6")
        regra.onNodeWithText("você aceita os Riscos e responsabilidade", substring = true).performClick(); assertEquals(1, riscos)
        assertEquals(0, fim); regra.onNodeWithText("Começar").performClick(); assertEquals(1, fim)
    }

    /** O lembrete curto leva ao texto inteiro com um toque. */
    @Test fun lembreteDeRiscosAbreOTexto() {
        var abriu = 0
        regra.setContent { TemaBornal(Aparencia.ESCURA) { CompositionLocalProvider(LocalAbrirRiscos provides { abriu++ }) { Tela("Sangramento forte") { LembreteDeRiscos(R.string.riscos_guia_de_saude); LembreteDeRiscos(R.string.riscos_guia); LembreteDeRiscos(R.string.riscos_resposta, alerta = true) } } } }
        fotografar("lembrete")
        regra.onNodeWithText("Não é consulta médica", substring = true).performClick(); assertEquals(1, abriu)
        regra.onNodeWithText("A IA inventa", substring = true).performClick(); assertEquals(2, abriu)
    }

    /** Cada item lembra, onde a pessoa vai agir, até onde vai o que ele diz. */
    @Test fun cadaItemTemOSeuLembrete() {
        var tela by mutableStateOf<@Composable () -> Unit>({})
        regra.setContent { TemaBornal(Aparencia.AUTOMATICA) { CompositionLocalProvider(LocalAbrirRiscos provides {}) { tela() } } }
        fun confere(texto: String, qual: @Composable () -> Unit) { tela = qual; regra.waitForIdle(); aparece(texto) }
        confere("deixe uma cópia em papel na carteira") { TelaMudarFicha(Ficha(), true, {}, {}, {}) }
        confere("dê a cada pessoa uma cópia em papel") { TelaPlano(Plano(), {}, {}, {}, {}, null) {} }
        confere("Conta aproximada") { TelaMantimentos(emptyList(), 2, 0, {}, {}, {}) }
        confere("Só ajuda se alguém notar") { TelaApito(null, {}, {}, {}) }
        for ((nome, texto) in listOf("Medicina, da Wikipédia" to "Não é consulta médica", "Guia de viagem, do Wikivoyage" to "Confira também em outro lugar"))
            confere(texto) { TelaLivro(DadosLivro(Livro("biblioteca/a.zim", nome, "2026-05", 9_000_000)), "", {}, {}, {}, {}, null) }
    }

    /** O que a apresentação promete é o que o app tem: as respostas do exemplo estão nos guias citados, e o número de guias é verdadeiro. */
    @Test fun apresentacaoNaoInventa() {
        val recursos = ApplicationProvider.getApplicationContext<Context>().resources
        val guias = GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets)
        val respostas = recursos.getStringArray(R.array.apresentacao_respostas); val fontes = recursos.getStringArray(R.array.apresentacao_fontes)
        assertEquals(recursos.getStringArray(R.array.apresentacao_perguntas).size, respostas.size); assertEquals(respostas.size, fontes.size)
        respostas.zip(fontes).forEach { (resposta, fonte) -> assertTrue(resposta, guias.todos.single { it.titulo == fonte }.textoCorrido().contains(resposta)) }
        assertTrue("${guias.todos.size} guias", guias.todos.size > 150)
    }

    @Test fun apresentacaoSePula() {
        var fim = 0
        mostrar(Aparencia.AUTOMATICA) { TelaApresentacao({ fim++ }, {}) }
        fotografar("apresentacao-escuro-de-dia")
        regra.onNodeWithText("É emergência agora").assertDoesNotExist()
        regra.onNodeWithText("Pular").performClick(); assertEquals(1, fim)
    }

    /** Letra enorme: cada folha rola, e o botão de seguir continua na tela. */
    @Test fun apresentacaoComLetraEnorme() {
        var folha by mutableIntStateOf(0)
        mostrar(Aparencia.AUTOMATICA, fonte = 2f) { key(folha) { TelaApresentacao({}, {}, {}, folha) } }
        repeat(6) { i ->
            folha = i; regra.waitForIdle(); fotografar("apresentacao-letra-enorme-${i + 1}")
            regra.onNodeWithText(when (i) { 0 -> "Acender o lampião"; 5 -> "Começar"; else -> "Continuar" }).assertIsDisplayed()
        }
    }

    @Test fun cartaoDeQuemFez() {
        var seguiu = 0; var fechou = 0
        mostrar { CartaoDeQuemFez({ seguiu++ }, { fechou++ }) }
        fotografar("quem-fez")
        regra.onNodeWithText("Seguir @victorchaves_pc").performClick(); assertEquals(1, seguiu)
        regra.onNodeWithContentDescription("Fechar").performClick(); assertEquals(1, fechou)
        assertEquals("https://x.com/victorchaves_pc", ENDERECO_DO_PERFIL)
    }

    @Test fun riscosInteiros() {
        mostrar { TelaRiscos(ParteDaPolitica.ler(asset("riscos.md"))) {} }
        fotografar("riscos")
        listOf("Em resumo", "Chame socorro primeiro", "Isto não é atendimento médico", "A inteligência artificial erra", "Mapas e ferramentas erram", "Você decide, por sua conta e risco").forEach { aparece(it) }
    }

    @Test fun ferramentas() {
        mostrar { TelaFerramentas({}) }
        fotografar("ferramentas")
        // Lista comprida: o que está fora da tela só passa a existir quando a pessoa rola até lá.
        Ferramenta.entries.map { ApplicationProvider.getApplicationContext<Context>().getString(it.titulo) }.forEach { nome ->
            regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(nome))
            regra.onNodeWithText(nome).assertIsDisplayed()
        }
    }
}
