package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerguntarTest {
    private val guias = Caso.guias()
    private val busca = BuscaDeTrechos(guias)
    private val casos = Caso.ler()

    @Test fun haPerguntasSuficientesECitamGuiasQueExistem() {
        assertTrue(casos.size >= 60)
        val ids = guias.map { it.id }.toSet()
        assertEquals(emptyList<String>(), casos.flatMap { it.guias }.filter { it !in ids })
        assertTrue(casos.all { it.nada || (it.guias.isNotEmpty() && it.deve.isNotEmpty()) })
    }

    @Test fun oGuiaCertoVaiParaAIaEmTodasAsPerguntas() {
        val erros = casos.filter { !it.nada }.mapNotNull { caso ->
            val levados = busca.trechosDosGuias(caso.pergunta).map { (it.de as Procedencia.DeGuia).guia }.distinct()
            if (levados.any { it in caso.guias }) null else "${caso.pergunta} -> $levados; ${busca.guias(caso.pergunta, 4).map { "${it.guia.id} ${"%.1f".format(it.nota)} ${"%.2f".format(it.parte)}" }}"
        }
        assertEquals(erros.joinToString("\n"), 0, erros.size)
    }

    /** O socorro que não vem completa o guia de emergência: nunca o tira do alto da resposta. */
    /** O tempo de hoje não está em guia nenhum: melhor dizer isso que mostrar um guia de calor. */
    @Test fun oQueSoAInternetSabe() {
        listOf(
            "Qual a temperatura de Uberlândia hoje?", "Vai chover amanhã em Salvador?", "previsão do tempo", "Como está o tempo agora", "cotação do dólar", "Quanto está o dólar", "últimas notícias", "Quem ganhou o jogo ontem", "placar do jogo",
        ).forEach { assertTrue(it, BuscaDeTrechos.mudaTodoDia(it)) }
        listOf(
            "Meu bebê está com temperatura de 39 graus hoje", "Febre de 40 graus agora", "Quanto tempo ferver a água", "Qual a temperatura para matar bactéria na carne", "O que fazer se vai chover forte e moro na encosta",
            "Quanto tempo dura a comida na geladeira sem luz", "Como prever o tempo pelas nuvens", "Quanto tempo o corpo aguenta sem água", "Como guardar água da chuva", "Agora o rio está subindo com a chuva, e a casa é baixa", "Chuva forte hoje, o rio subiu",
        ).forEach { assertFalse(it, BuscaDeTrechos.mudaTodoDia(it)) }
        casos.filterNot { it.nada }.forEach { assertFalse(it.pergunta, BuscaDeTrechos.mudaTodoDia(it.pergunta)) }
    }

    @Test fun guiaDeEmergenciaContinuaNoAlto() {
        val soOsDeSempre = BuscaDeTrechos(guias.filter { it.tema != Tema.SEM_SOCORRO })
        val sozinhos = guias.filter { it.tema == Tema.SEM_SOCORRO }.map { it.id }.toSet()
        val sumiram = casos.filter { it.guias.none(sozinhos::contains) && soOsDeSempre.emergencia(it.pergunta)?.id in it.guias && busca.emergencia(it.pergunta) == null }.map { it.pergunta }
        assertEquals(emptyList<String>(), sumiram)
        val perguntas = mapOf(
            "Levei um tiro na perna e está jorrando sangue" to "hemorragia", "Minha mulher está em trabalho de parto" to "parto",
            "Não tem hospital e ele quebrou a perna" to "fratura", "Bateram na cabeça dele com um pau" to "cabeca-e-coluna",
            "cobra me mordeu e não sei qual é" to "jararaca", "picada de cobra" to "jararaca", "Cobra coral picou meu dedo" to "coral", "Acabou a insulina e ele está desmaiando com suor frio" to "hipoglicemia",
        )
        perguntas.forEach { (pergunta, guia) ->
            assertEquals(pergunta, guia, busca.emergencia(pergunta)?.id)
            assertEquals("$pergunta: a IA lê primeiro o de emergência", guia, (busca.trechosDosGuias(pergunta).first().de as Procedencia.DeGuia).guia)
        }
        assertEquals("quem bate na porta não bateu a cabeça", null, busca.emergencia("Estranhos bateram na porta pedindo ajuda, abro?"))
    }

    /** Com socorro, a resposta manda chamar. A parte de quem está só entra quando a pessoa conta que está, com o Modo Pane, ou quando só ela responde. */
    @Test fun oQueFazerSemSocorroSoEntraQuandoNaoHaSocorro() {
        fun leva(pergunta: String, semAjuda: Boolean? = null) =
            (if (semAjuda == null) busca.trechosDosGuias(pergunta) else busca.trechosDosGuias(pergunta, semAjuda)).any { "Se o socorro não vem" in it.titulo }
        assertEquals(false, leva("Dor forte no peito que vai para o braço esquerdo"))
        assertEquals(true, leva("Dor forte no peito que vai para o braço esquerdo", semAjuda = true))
        listOf("Dor forte no peito e não tem hospital", "Infarto sem socorro", "Queimou a perna e a ambulância não vem", "Quebrou a perna, estamos isolados").forEach { assertEquals(it, true, leva(it)) }
        listOf("Não tenho gaze, ele cortou a mão", "Meu pai não tem dor, mas a boca entortou", "Onde fica o hospital com soro para cobra?").forEach { assertEquals(it, false, BuscaDeTrechos.dizQueEstaSo(it)) }
        assertEquals("só ela diz quanto dura o torniquete", true, leva("Quantas horas o torniquete pode ficar apertado?"))
    }
}
