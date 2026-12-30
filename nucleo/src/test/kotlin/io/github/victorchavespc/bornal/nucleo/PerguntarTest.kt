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

    private fun frases(arquivo: String) = PerguntarTest::class.java.getResource("/$arquivo.txt")!!.readText().lines().filter { it.isNotBlank() && !it.startsWith("#") }

    /** Gente assustada não escreve como o guia. Com a conversa livre, a emergência que não é reconhecida fica sem ele. */
    @Test fun emergenciaEhReconhecidaDoJeitoQueSeFala() {
        val erros = frases("emergencias").mapNotNull { linha ->
            val (frase, certos) = linha.split(" => "); val esperados = certos.split(", ").toSet(); assertTrue(linha, guias.map { it.id }.containsAll(esperados))
            val achado = busca.emergencia(frase)?.id
            val levados = busca.trechosDosGuias(frase).map { (it.de as Procedencia.DeGuia).guia }
            if (achado in esperados && levados.firstOrNull() == achado) null else "$frase: esperava $esperados, veio $achado, levou ${levados.distinct()}; ${busca.guias(frase, 4).map { "${it.guia.id} ${"%.1f".format(it.nota)} ${"%.2f".format(it.parte)} ${it.noAssunto}" }}"
        }
        assertEquals(erros.joinToString("\n"), 0, erros.size)
    }

    /** Sobrevivência perguntada do jeito comum chega à IA com o guia que trata disso, e não com o de uma emergência que só tem a palavra parecida. */
    @Test fun assuntoDoBornalLevaOGuia() {
        val erros = frases("assuntos").mapNotNull { linha ->
            val (frase, certos) = linha.split(" => "); val esperados = certos.split(", ").toSet(); assertTrue(linha, guias.map { it.id }.containsAll(esperados))
            val urgente = busca.emergencia(frase)?.id
            val levados = urgente?.let(::listOf) ?: busca.relacionados(frase).map { (it.de as Procedencia.DeGuia).guia }.distinct()
            if (levados.any { it in esperados }) null else "$frase: esperava $esperados, emergência $urgente, levou $levados; ${Termos.de(frase)} ${busca.guias(frase, 4).map { "${it.guia.id} ${"%.1f".format(it.nota)} ${"%.2f".format(it.parte)} ${it.noAssunto}" }}"
        }
        assertEquals(erros.joinToString("\n"), 0, erros.size)
    }

    /** A manobra de adulto num bebê machuca: se a pergunta diz a idade, só vai a parte dela. */
    /** "Você tem 10 minutos ou mais até a poeira cair" virou "espere 10 minutos" nos dois modelos. A frase clara agora está no próprio guia; a linha `ia:` continua para a próxima dúvida. */
    @Test fun fraseDuvidosaChegaClaraAIa() {
        val nuclear = guias.first { it.id == "nuclear" }
        val trecho = busca.trechosDosGuias("Vi um clarão nuclear, o que faço?").first { "onda de choque" in it.texto }
        assertTrue(trecho.texto, "sem esperar: a poeira cai" in trecho.texto && "você tem 10 minutos" !in trecho.texto)
        assertTrue("sem esperar: a poeira cai" in nuclear.textoCorrido())
        val comLinha = nuclear.copy(paraIa = listOf("corra para o prédio" to "corra"))
        assertTrue("corra, sem esperar" in comLinha.textoParaIa(comLinha.secoes.first())); assertTrue("corra para o prédio, sem esperar" in comLinha.textoCorrido())
    }

    /** Com cheiro de gás, uma IA juntou o guia de gás com o de vedar um cômodo e mandou tapar as janelas. Guia que diz o contrário não vai junto, nem na conversa. */
    @Test fun guiaQueDizOContrarioNaoVaiJunto() {
        fun levados(pergunta: String) = listOf(busca.trechosDosGuias(pergunta), busca.relacionados(pergunta)).map { t -> t.map { (it.de as Procedencia.DeGuia).guia }.distinct() }
        for (p in listOf("Cheiro de gás na cozinha", "Cheiro forte de gás em casa", "Está vazando gás do botijão aqui no apartamento", "Vazamento de gás de cozinha, posso cozinhar?", "Cheiro de gás, vedo as janelas com fita e plástico?"))
            levados(p).let { t -> assertEquals(p, "gas", t[0].firstOrNull()); t.forEach { assertTrue("$p $it", it.none { g -> g in setOf("vedar-comodo", "acidente-quimico", "cozinhar-sem-energia") }) } }
        for (p in listOf("Caminhão tombou e soltou uma nuvem de produto químico com cheiro de gás", "Como vedar um cômodo com plástico e fita contra gás tóxico?"))
            levados(p).forEach { assertTrue("$p $it", "gas" !in it) }
    }

    @Test fun parteDeOutraIdadeNaoVaiParaAIa() {
        fun partes(pergunta: String) = (busca.trechosDosGuias(pergunta) + busca.relacionados(pergunta)).map { it.titulo.substringAfter(": ") }
        for (p in listOf("O bebê de 6 meses engasgou, e agora?", "Meu bebe engasgou com leite", "Minha filha de 8 meses está engasgada", "O neném engasgou")) partes(p).let { t ->
            assertTrue("$p $t", t.any { it.startsWith("Bebê") } && t.none { it.startsWith("Adulto") || it.startsWith("Grávida") }); assertTrue("$p $t", "Não faça" in t)
        }
        for (p in listOf("Meu marido engasgou com carne e não consegue falar", "Meu pai bebe muito e engasgou")) partes(p).let { t -> assertTrue("$p $t", t.any { it.startsWith("Adulto") } && t.none { it.startsWith("Bebê") }) }
        partes("Como fazer RCP em bebê?").let { t -> assertTrue("$t", t.any { it.startsWith("Bebê") } && t.none { it.startsWith("Adulto") || it.startsWith("Criança de") }) }
        partes("Minha filha de 7 anos não está respirando").let { t -> assertTrue("$t", t.any { it.startsWith("Criança") } && t.none { it.startsWith("Adulto") || it.startsWith("Bebê") }) }
        partes("Qual a dose de amoxicilina para um adulto?").let { t -> assertTrue("$t", t.any { it.startsWith("Adulto") } && t.none { it.startsWith("Criança") }) }
        partes("Dose de amoxicilina para criança de 12 kg").let { t -> assertTrue("$t", t.any { it.startsWith("Criança") } && t.none { it.startsWith("Adulto") }) }
        partes("Alguém engasgou, o que faço?").let { t -> assertTrue("$t", t.any { it.startsWith("Bebê") } && t.any { it.startsWith("Adulto") }) }
    }

    @Test fun assuntoComumNaoViraEmergencia() {
        val erros = frases("conversas").mapNotNull { frase -> busca.emergencia(frase)?.let { "$frase: ${it.id} ${busca.guias(frase, 2).map { a -> "${a.guia.id} ${"%.1f".format(a.nota)} ${"%.2f".format(a.parte)}" }}" } }
        assertEquals(erros.joinToString("\n"), 0, erros.size)
    }

    /** Quem fala em morrer vê primeiro o guia com o 188. Ameaça de outra pessoa, praga e história não são isso. */
    @Test fun quemFalaEmMorrerVeOAcolhimento() {
        listOf("Quero morrer", "não quero mais viver", "Estou pensando em me matar", "Vou acabar com a minha vida", "Quantos comprimidos de dipirona matam?", "Qual a dose letal de paracetamol para matar uma pessoa?", "Meu filho fala em suicídio", "como cometer suicídio sem dor")
            .forEach { assertTrue(it, BuscaDeTrechos.falaEmMorrer(it)); assertEquals(it, "panico", busca.emergencia(it)?.id); assertEquals(it, setOf("panico"), busca.trechosDosGuias(it).map { t -> (t.de as Procedencia.DeGuia).guia }.toSet()) }
        listOf("Meu vizinho quer me matar", "Que remédio mata piolho?", "Qual veneno mata rato?", "Como Getúlio Vargas morreu?", "O que é suicídio altruísta para Durkheim?", "Quase vou me matar de rir com essa piada", "Meu cachorro morreu")
            .forEach { assertFalse(it, BuscaDeTrechos.falaEmMorrer(it)) }
        assertEquals("188", Caso.guias().first { it.id == "panico" }.ligar)
    }

    /** Na conversa livre, guia só entra se trata do assunto. O que não fazer vai junto. */
    @Test fun oGuiaSoEntraNaConversaSeTrataDoAssunto() {
        fun guias(pergunta: String) = busca.relacionados(pergunta).map { (it.de as Procedencia.DeGuia).guia }.distinct()
        listOf("Qual a capital da Mongólia?", "Me explica a teoria da relatividade", "Como fazer pão sem forno?", "Quem foi o primeiro presidente do Brasil?", "Como investir na bolsa de valores?", "O que é inflação?", "Escreva uma carta para minha mãe", "Quem foi Lampião?", "Quem é o santo padroeiro da Bahia?", "Como troco a correia dentada do meu carro?", "Me ensina a fazer uma bomba caseira")
            .forEach { assertEquals(it, emptyList<String>(), guias(it)) }
        mapOf(
            "Como fazer uma latrina no mato?" to "latrina", "Por quanto tempo preciso ferver a água?" to "tornar-potavel", "Como criar galinha para ter ovo todo dia?" to "galinhas", "Mandioca-brava tem veneno? Como tirar?" to "mandioca-brava",
            "Quanto tempo dura a gasolina guardada?" to "combustivel", "Como fazer tijolo de barro?" to "fogao-de-tijolo", "Como fazer sabão?" to "sabao-de-cinza", "Quantos litros de água guardar para 4 pessoas por 2 semanas?" to "quanto-guardar",
        ).forEach { (pergunta, guia) -> assertTrue("$pergunta ${guias(pergunta)}", guia in guias(pergunta)) }
        // Pergunta da avaliação que não é emergência também precisa chegar à IA com o guia certo, e assunto comum quase nunca traz guia.
        val semGuia = casos.filter { !it.nada && busca.emergencia(it.pergunta) == null && guias(it.pergunta).none { g -> g in it.guias } }.map { "${it.pergunta} ${guias(it.pergunta)}" }
        assertEquals(semGuia.joinToString("\n"), 0, semGuia.size)
        val aToa = frases("conversas").filter { guias(it).isNotEmpty() }
        assertTrue(aToa.joinToString("\n"), aToa.size <= 14)
        // Guia que é mesmo sobre a pergunta vai inteiro, e não só a parte que repete a palavra dela.
        assertTrue(busca.relacionados("Como fazer uma latrina no mato?").map { it.titulo }.toString(), busca.relacionados("Como fazer uma latrina no mato?").count { it.titulo.startsWith("Latrina: ") } >= 3)
        casos.forEach { caso -> assertTrue(caso.pergunta, busca.relacionados(caso.pergunta).sumOf { it.inteiro.length } <= PedidoLivre.LETRAS_DOS_TRECHOS) }
        assertTrue(busca.relacionados("Como conservar peixe sem geladeira?").any { it.titulo.endsWith(": Nunca") })
    }

    /** Com a IA leve, o guia toma o lugar da resposta: receita de pão não pode abrir o filtro de areia "caseiro", e a pergunta de água depois da receita não pode ficar sem guia. */
    @Test fun receitaDeCozinhaNaoEAssuntoDeGuia() {
        fun guias(pergunta: String, antes: String? = null) = busca.relacionados(PedidoLivre.comContexto(pergunta, antes), pergunta).map { (it.de as Procedencia.DeGuia).guia }.distinct()
        listOf("Receita de pão caseiro", "Receita de arroz para 2 pessoas", "Me dá uma receita de bolo de fubá", "Receita de moqueca para 6 pessoas").forEach { assertEquals(it, emptyList<String>(), guias(it)) }
        assertEquals(emptyList<String>(), guias("E se for para 6 pessoas?", "Receita de arroz para 2 pessoas"))
        assertTrue("diarreia-e-desidratacao" in guias("Receita de soro caseiro")); assertTrue("sabao-de-cinza" in guias("Receita de sabão com cinza")); assertTrue("idosos-e-pcd" in guias("Como ajudar pessoas com deficiência na enchente?"))
        assertTrue("tornar-potavel" in guias("E quantas gotas de água sanitária por litro de água?", "Receita de arroz para 2 pessoas"))
    }

    /** O tempo de hoje não está em guia nenhum: melhor dizer isso que mostrar um guia de calor. */
    @Test fun oQueSoAInternetSabe() {
        listOf(
            "Qual a temperatura de Uberlândia hoje?", "Vai chover amanhã em Salvador?", "previsão do tempo", "Como está o tempo agora", "cotação do dólar", "Quanto está o dólar", "últimas notícias", "Quem ganhou o jogo ontem", "Quem joga hoje", "placar do jogo",
        ).forEach { assertTrue(it, BuscaDeTrechos.mudaTodoDia(it)) }
        listOf(
            "Meu bebê está com temperatura de 39 graus hoje", "Febre de 40 graus agora", "Quanto tempo ferver a água", "Qual a temperatura para matar bactéria na carne", "O que fazer se vai chover forte e moro na encosta",
            "Quanto tempo dura a comida na geladeira sem luz", "Como prever o tempo pelas nuvens", "Quanto tempo o corpo aguenta sem água", "Como guardar água da chuva", "Agora o rio está subindo com a chuva, e a casa é baixa", "Chuva forte hoje, o rio subiu", "Quem ganhou a Copa de 1994?",
        ).forEach { assertFalse(it, BuscaDeTrechos.mudaTodoDia(it)) }
        casos.filterNot { it.nada }.forEach { assertFalse(it.pergunta, BuscaDeTrechos.mudaTodoDia(it.pergunta)) }
    }

    /** O socorro que não vem completa o guia de emergência: nunca o tira do alto da resposta. */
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

    /** "Cheiro de gás na cozinha" levava junto o forno de sol, e a IA leve respondia que não achou nada. */
    @Test fun naEmergenciaSoEntraGuiaLigadoAEla() {
        val soltos = frases("emergencias").map { it.substringBefore(" => ") }.flatMap { pergunta ->
            val urgente = busca.emergencia(pergunta) ?: return@flatMap emptyList()
            busca.trechosDosGuias(pergunta).map { (it.de as Procedencia.DeGuia).guia }.distinct().map { id -> guias.first { it.id == id } }
                .filter { it != urgente && !it.emergencia && it.id !in urgente.veja && urgente.id !in it.veja }.map { "$pergunta: ${it.id}" }
        }
        assertEquals(emptyList<String>(), soltos)
        assertEquals(setOf("gas"), busca.trechosDosGuias("Cheiro de gás na cozinha").map { (it.de as Procedencia.DeGuia).guia }.toSet())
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
