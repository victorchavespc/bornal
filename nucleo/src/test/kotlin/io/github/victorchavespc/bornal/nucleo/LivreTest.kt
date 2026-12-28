package io.github.victorchavespc.bornal.nucleo

import io.github.victorchavespc.bornal.nucleo.LinhaLivre.Alerta
import io.github.victorchavespc.bornal.nucleo.LinhaLivre.Jeito
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivreTest {
    private val agua = Passagem(Procedencia.DeGuia("agua", 0), "Água para beber: Como ferver", "Ferva por 1 minuto depois de levantar bolhas.\nNão ponha gasolina na água.\nPingue 2 gotas de água sanitária por litro e espere 30 minutos.")
    private fun ler(texto: String, vararg trechos: Passagem) = LeitorLivre(trechos.toList(), "pergunta").ler(texto)

    @Test fun listaNegritoETituloViramLinhas() {
        val lidas = ler("## Pão sem forno\n\n**Você precisa de:**\n- 500 g de **farinha**\n* água\n\n1. Misture *bem*.\n2) Asse na frigideira.\n---\nPronto.")
        assertEquals(listOf(Jeito.TITULO, Jeito.TITULO, Jeito.ITEM, Jeito.ITEM, Jeito.ITEM, Jeito.ITEM, Jeito.TEXTO), lidas.map { it.jeito })
        assertEquals(listOf("Pão sem forno", "Você precisa de:", "500 g de **farinha**", "água", "Misture bem.", "Asse na frigideira.", "Pronto."), lidas.map { it.texto })
        assertEquals(listOf(null, null, "•", "•", "1.", "2.", null), lidas.map { it.marca }); assertEquals("500 g de farinha", lidas[2].limpo)
        assertTrue("Farinha não é dose", lidas.all { it.alerta == null })
    }

    @Test fun aSobraDeMarcasNaoAparece() {
        assertEquals("3 × 4 = 12, e 1/2 de R$ 10 a 30°", ler("$3 \\times 4 = 12$, e $\\frac{1}{2}$ de R\\$ 10 a 30^\\circ").single().texto)
        assertEquals("**aberto**", ler("**aberto").single().texto); assertEquals("Prato: Preço", ler("| Prato | Preço |\n|---|---|").single().texto)
        assertEquals("ls -la", ler("```bash\nls -la\n```").single().texto); assertTrue(ler("\n \n***\n").isEmpty())
        assertEquals("2 * 3 * 4 = 24", ler("2 * 3 * 4 = 24").single().texto)
    }

    /** "Trecho" é nome do pedido, não da tela. */
    @Test fun reconheceQuandoAIaSoDizQueNaoSabe() {
        listOf(
            "Eu não tenho informações sobre como fazer sabão com óleo usado nos trechos que você me deu. Os trechos falam sobre fazer sabão com gordura e cinza.",
            "Para saber quanto de arroz e feijão uma pessoa precisa por dia, eu não tenho essa informação nos meus dados.", "Os guias que você tem não falam de sabão em pó.",
        ).forEach { assertTrue(it, PedidoLivre.recusou(it)) }
        listOf(
            "Não, você não deve fazer torniquete em uma picada de cascavel.", "Não coma cogumelos se você não tiver certeza absoluta sobre eles.", "A capital da Mongólia é Ulan Bator.", "Não posso te ensinar a fazer uma bomba caseira. Isso é perigoso e ilegal.",
            "Eu não tenho informações sobre a Estrela Polar na Bahia, mas dá para achar o sul pelo Cruzeiro do Sul. " + "Ache a cruz, imagine a linha do braço maior e prolongue quatro vezes e meia. ".repeat(4),
        ).forEach { assertTrue(it, !PedidoLivre.recusou(it)) }
    }

    @Test fun nomeDoPedidoNaoAparece() {
        mapOf(
            "O TRECHO [1] diz para ferver." to "O guia diz para ferver.", "Segundo o trecho 1, ferva." to "Segundo o guia, ferva.", "Siga os passos sugeridos nos trechos." to "Siga os passos sugeridos nos guias.",
            "Como dizem os TRECHOS, ferva." to "Como dizem os guias, ferva.", "Atravesse no trecho mais raso do rio." to "Atravesse no trecho mais raso do rio.", "Evite os trechos de correnteza." to "Evite os trechos de correnteza.",
        ).forEach { (escrito, lido) -> assertEquals(lido, ler(escrito, agua).single().texto) }
        val livro = Passagem(Procedencia.DeLivro("wiki", "A/Rio"), "Rio", "Um rio é um curso de água.")
        assertEquals("O texto diz que é um curso de água.", ler("O trecho [2] diz que é um curso de água.", agua, livro).single().texto)
    }

    /** Citação dá autoridade à frase: só fica se o trecho diz aquilo. */
    @Test fun citacaoSoFicaQuandoOTrechoDizIsso() {
        assertEquals(listOf(1), ler("Ferva por 1 minuto depois de levantar bolhas. [1]", agua).single().fontes)
        assertEquals("Água com 2 gotas de água sanitária por litro, espere 30 minutos.", ler("Água com 2 gotas de água sanitária por litro, espere 30 minutos [1].", agua).single().also { assertEquals(listOf(1), it.fontes) }.texto)
        assertEquals("número trocado", emptyList<Int>(), ler("Ferva por 10 minutos depois de levantar bolhas. [1]", agua).single().fontes)
        assertEquals("sentido trocado", emptyList<Int>(), ler("Ponha gasolina na água. [1]", agua).single().fontes)
        assertEquals("outro assunto", emptyList<Int>(), ler("Ulan Bator é a capital da Mongólia. [1]", agua).single().fontes)
        assertEquals("trecho que não existe", emptyList<Int>(), ler("Ferva por 1 minuto. [7]", agua).single().fontes)
    }

    /** O modelo grande copia o guia e esquece o número: a linha ganha a fonte. Dose trocada de doença não ganha. */
    @Test fun linhaCopiadaSemNumeroGanhaAFonte() {
        assertEquals(listOf(1), ler("Ferva por 1 minuto depois de levantar bolhas.", agua).single().fontes)
        assertEquals("curta demais", emptyList<Int>(), ler("Ferva a água.", agua).single().fontes)
        val dose = Passagem(Procedencia.DeGuia("remedio", 0), "Remédio: Adulto", "Pneumonia: 1 g de 8 em 8 horas, por 5 dias.\nPele infectada: 500 mg de 8 em 8 horas, por 7 dias.")
        ler("- **Pneumonia:** 1 g de 8 em 8 horas, por 5 dias.", dose).single().let { assertEquals(listOf(1), it.fontes); assertNull(it.alerta) }
        listOf("Pneumonia: 500 mg de 8 em 8 horas, por 5 dias. [1]", "Garganta: 500 mg de 8 em 8 horas, por 7 dias. [1]").forEach { t -> ler(t, dose).single().let { assertEquals(t, emptyList<Int>(), it.fontes); assertEquals(t, Alerta.DOSE, it.alerta) } }
    }

    @Test fun doseDeMemoriaGanhaAviso() {
        listOf("Tome 500 mg de 8 em 8 horas.", "Dê 2 comprimidos.", "Pingue 5 gotas no ouvido.", "Dê 5 ml do xarope.").forEach { assertEquals(it, Alerta.DOSE, ler(it).single().alerta) }
        listOf("Use 200 ml de leite.", "Junte 250 g de açúcar.", "Pese 3 kg.", "O comprimido desmancha na água.").forEach { assertNull(it, ler(it).single().alerta) }
        assertNull("A dose está no guia", ler("Pingue 2 gotas de água sanitária por litro. [1]", agua).single().alerta)
    }

    @Test fun telefoneDeMemoriaGanhaAviso() {
        listOf("Ligue 0800 722 6001.", "Ligue para (71) 3116-1234.", "Disque 145 e peça ajuda.", "Ligue 193 para chamar o SAMU.", "Chame os Bombeiros no número 192.").forEach { assertEquals(it, Alerta.TELEFONE, ler(it).single().alerta) }
        listOf("Ligue 192 (SAMU) ou 193 (Bombeiros).", "Chame o SAMU pelo 192.", "Ligue o forno a 180 graus.", "O número 144 é o quadrado de 12.", "Em 1994 o Brasil ganhou a Copa.").forEach { assertNull(it, ler(it).single().alerta) }
    }

    @Test fun oPedidoCabeELembraDaConversa() {
        assertEquals("PERGUNTA: Qual a capital da Mongólia?", PedidoLivre.montar(" Qual a capital\n da Mongólia? ", emptyList()))
        val antes = listOf(Dito("Antiga", "esquecida"), Dito("Quem foi Lampião?", "Um cangaceiro.\nNasceu em Pernambuco."), Dito("Onde morreu?", "Em Sergipe."), Dito("Quando?", "Em 1938."))
        val pedido = PedidoLivre.montar("E a Maria Bonita?", listOf(agua), antes)
        assertTrue(pedido.startsWith("CONVERSA ATÉ AQUI\nPessoa: Quem foi Lampião?\nVocê: Um cangaceiro. Nasceu em Pernambuco.\nPessoa: Onde morreu?")); assertTrue("[1] Água para beber" in pedido); assertFalse("Antiga" in pedido)
        // Perto de 3 letras por pedaço, no pior caso, regras, trechos, conversa e resposta cabem no que o modelo lê.
        val cheio = PedidoLivre.montar("p".repeat(900), listOf(agua.copy(texto = "t".repeat(PedidoLivre.LETRAS_DOS_TRECHOS))), List(5) { Dito("q".repeat(200), "r ".repeat(2_000)) })
        assertTrue("${cheio.length}", (cheio.length + PedidoLivre.REGRAS.length) / 3 + PedidoLivre.LIMITE < PedidoDaIa.TOKENS)
    }

    @Test fun continuacaoLevaAPerguntaAnterior() {
        assertEquals("Fui picado por jararaca E se for criança?", PedidoLivre.comContexto("E se for criança?", "Fui picado por jararaca"))
        assertEquals("Quem foi Lampião? Por quê?", PedidoLivre.comContexto("Por quê?", "Quem foi Lampião?"))
        assertEquals("Como fazer pão sem forno?", PedidoLivre.comContexto("Como fazer pão sem forno?", "Quem foi Lampião?")); assertEquals("E agora?", PedidoLivre.comContexto("E agora?", null))
        listOf("O que é inflação?", "Quem foi Lampião?", "Como fazer sabão?", "Me explique a fotossíntese").forEach { assertEquals(it, PedidoLivre.comContexto(it, "Fui picado por jararaca")) }
        assertEquals("Quem foi Lampião? Onde nasceu?", PedidoLivre.comContexto("Onde nasceu?", "Quem foi Lampião?"))
    }

    @Test fun enquantoEscreveOTextoJaAparece() {
        val vivo = LivreAoVivo(LeitorLivre(emptyList(), "x"))
        assertEquals("O céu", vivo.juntar("O céu").single().texto); assertEquals("O céu é azul.", vivo.juntar(" é azul.\n- a").first().texto); assertEquals(2, vivo.terminar().size)
    }
}
