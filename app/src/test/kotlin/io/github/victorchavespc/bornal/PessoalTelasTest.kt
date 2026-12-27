package io.github.victorchavespc.bornal

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.acesso.TelaFichasLiberadas
import io.github.victorchavespc.bornal.dados.Contato
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mantimento
import io.github.victorchavespc.bornal.dados.Plano
import io.github.victorchavespc.bornal.ferramentas.VigiaDeValidade
import io.github.victorchavespc.bornal.nucleo.Alimento
import io.github.victorchavespc.bornal.nucleo.Idioma
import io.github.victorchavespc.bornal.nucleo.PaisDeViagem
import io.github.victorchavespc.bornal.nucleo.TipoDeMantimento
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.Credito
import io.github.victorchavespc.bornal.ui.Ferramenta
import io.github.victorchavespc.bornal.ui.ParteDaPolitica
import io.github.victorchavespc.bornal.ui.TelaCreditos
import io.github.victorchavespc.bornal.ui.TelaFerramentas
import io.github.victorchavespc.bornal.ui.TelaFraseGrande
import io.github.victorchavespc.bornal.ui.TelaFrases
import io.github.victorchavespc.bornal.ui.TelaMantimento
import io.github.victorchavespc.bornal.ui.TelaMantimentos
import io.github.victorchavespc.bornal.ui.TelaMudarFicha
import io.github.victorchavespc.bornal.ui.TelaPlano
import io.github.victorchavespc.bornal.ui.TelaAceite
import io.github.victorchavespc.bornal.ui.TelaPrivacidade
import io.github.victorchavespc.bornal.ui.TelaRiscos
import io.github.victorchavespc.bornal.ui.TelaTelefones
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
        var enviado = ""
        val plano = Plano(encontroPerto = "Portão da escola", encontroLonge = "Casa da avó", deFora = Contato("Tia Lu", "11 90000-0000"), quemBusca = "José busca as crianças")
        mostrar { TelaPlano(plano, {}, {}, { enviado = it }, {}, {}) }
        fotografar("plano")
        regra.onNodeWithText("Enviar").performClick()
        assertTrue(enviado.startsWith("Plano de família\n\nEncontro perto de casa\nPortão da escola")); assertTrue("Tia Lu: 11 90000-0000" in enviado)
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
    @Test fun fraseGrandeCabeEmTodoIdioma() {
        val frases = Idioma.ler(asset("frases.txt")).flatMap { idioma -> idioma.frases.map { idioma.codigo to it } }
        var qual by mutableStateOf(frases.first()); var deitado by mutableStateOf(false)
        regra.setContent { TemaBornal(Aparencia.ESCURA) { Box(if (deitado) Modifier.size(780.dp, 300.dp) else Modifier.size(344.dp, 700.dp)) { TextoEnorme(qual.second, qual.first, Modifier.fillMaxSize()) } } }
        val falhas = mutableListOf<String>()
        for (lado in listOf(false, true)) for (frase in frases) {
            regra.runOnUiThread { qual = frase; deitado = lado }; regra.waitForIdle()
            val no = regra.onNodeWithText(frase.second); val desenho = no.desenho()
            val rola = no.fetchSemanticsNode().config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f
            // Chinês, japonês e tailandês não põem espaço entre as palavras: lá, a linha muda no meio da frase.
            val partida = frase.first !in setOf("zh", "ja", "th") && (0 until desenho.lineCount - 1).any { val fim = desenho.getLineEnd(it); frase.second[fim - 1].isLetter() && frase.second[fim].isLetter() }
            if (rola > 0f || partida || desenho.layoutInput.style.fontSize.value < 30) falhas += "${frase.first}, deitado $lado, letra ${desenho.layoutInput.style.fontSize}: ${(0 until desenho.lineCount).joinToString("|") { frase.second.substring(desenho.getLineStart(it), desenho.getLineEnd(it)) }}"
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

    @Test fun creditosTrazemTodasAsLicencas() {
        val creditos = Credito.ler(asset("licencas/creditos.txt"))
        assertEquals(26, creditos.size)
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
        regra.onNodeWithText("Garantia e responsabilidade").assertDoesNotExist()
        regra.onNodeWithText("É emergência agora").assertIsDisplayed().performClick(); assertTrue(socorro)
        regra.onNodeWithText("Ler tudo").performScrollTo().performClick()
        aparece("Garantia e responsabilidade")
        regra.onNodeWithText("Entendi e aceito").assertIsDisplayed().performClick(); assertTrue(aceitou)
    }

    /** Com a letra enorme os dois botões continuam na tela, e o texto rola por trás deles. */
    @Test fun aceiteComLetraEnorme() {
        mostrar(Aparencia.SOL_FORTE, fonte = 2f) { TelaAceite(ParteDaPolitica.ler(asset("riscos.md")), {}, {}) }
        fotografar("aceite-letra-enorme")
        regra.onNodeWithText("Entendi e aceito").assertIsDisplayed(); regra.onNodeWithText("É emergência agora").assertIsDisplayed()
        aparece("Quem decide o que fazer é você")
    }

    @Test fun riscosInteiros() {
        mostrar { TelaRiscos(ParteDaPolitica.ler(asset("riscos.md"))) {} }
        fotografar("riscos")
        listOf("Em resumo", "Garantia e responsabilidade", "Inteligência artificial").forEach { aparece(it) }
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
