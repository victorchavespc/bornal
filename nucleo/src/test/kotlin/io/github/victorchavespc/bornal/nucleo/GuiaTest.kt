package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GuiaTest {
    private val modelo = """
        titulo: Título de prova
        resumo: Resumo.
        palavras: corte, sangue
        ligar: 192
        consulta: 2026-12-24
        fonte: Ministério da Saúde | https://www.gov.br/saude
        ---
        # Faça agora
        1. Primeiro.
        2. Segundo.
        # Não faça
        - Item.
        # Saiba mais
        Texto.
    """.trimIndent()

    private fun ler(texto: String, id: String = "prova", tema: Tema = Tema.PRIMEIROS_SOCORROS) = Guia.ler(id, tema, texto)

    @Test fun leTudo() {
        val guia = ler(modelo)
        assertEquals(listOf("Primeiro.", "Segundo."), guia.passos)
        assertEquals(listOf("Item."), guia.secoes[1].itens)
        assertEquals("192", guia.ligar)
        assertTrue(guia.textoCorrido().contains("2. Segundo."))
    }

    @Test fun figuraFicaNoPassoOuNoItemDeCima() {
        val guia = ler(modelo.replace("2. Segundo.", "2. Segundo.\n> rcp_maos: Uma mão sobre a outra.").replace("- Item.", "- Item.\n> de_lado: De lado."))
        assertEquals(listOf(null, Figura("rcp_maos", "Uma mão sobre a outra.")), guia.passos.indices.map(guia::figura))
        assertEquals(mapOf(0 to Figura("de_lado", "De lado.")), guia.secoes[1].dosItens)
        assertEquals("busca, voz e IA leem o mesmo de antes", ler(modelo).textoCorrido(), guia.textoCorrido())
        assertEquals(ler(modelo).secoes.map { it.emTexto() }, guia.secoes.map { it.emTexto() })
    }

    @Test fun explicacaoFicaNoPassoDeCima() {
        val guia = ler(modelo.replace("2. Segundo.", "2. Segundo.\n+ Porque sim.\n> rcp_maos: Mãos.").replace("- Item.", "- Item.\n+ Vinte minutos."))
        assertEquals(listOf(null, "Porque sim."), guia.passos.indices.map(guia::explicacao))
        assertEquals("a figura ainda entra depois da explicação", Figura("rcp_maos", "Mãos."), guia.figura(1))
        assertEquals(mapOf(0 to "Vinte minutos."), guia.secoes[1].explicaItens)
        assertEquals("o passo em destaque continua curto", listOf("Primeiro.", "Segundo."), guia.passos)
        assertTrue("busca, voz e IA leem o porquê junto", guia.textoCorrido().contains("2. Segundo. Porque sim.") && guia.secoes[1].emTexto().contains("Item. Vinte minutos."))
    }

    @Test fun tabelaFechaASecaoEVaiEmPalavras() {
        val guia = ler(modelo.replace("- Item.", "- Item.\n| Idade | Quanto |\n| Adulto | 130 mg |\n| De 3 a 12 anos | 65 mg |").replace("ligar: 192", "ligar: 192\nferramenta: radiacao mapa"))
        assertEquals(Tabela(listOf("Idade", "Quanto"), listOf(listOf("Adulto", "130 mg"), listOf("De 3 a 12 anos", "65 mg"))), guia.secoes[1].tabela)
        assertEquals("- Item.\n- Adulto: 130 mg\n- De 3 a 12 anos: 65 mg", guia.secoes[1].emTexto())
        assertTrue(guia.textoCorrido().contains("\nAdulto: 130 mg.\n") && guia.paraEnviar("Fim").contains("\n- Adulto: 130 mg\n"))
        assertEquals(listOf("1 cm: solta, 2 dias; prensada, 5 dias", "2 cm: prensada, 9 dias"), Tabela(listOf("Camada", "Solta", "Prensada"), listOf(listOf("1 cm", "2 dias", "5 dias"), listOf("2 cm", "–", "9 dias"))).emLinhas())
        assertEquals(listOf("radiacao", "mapa"), guia.ferramentas); assertNull(ler(modelo).secoes[1].tabela)
    }

    @Test fun ligaAOutrosGuiasEDestacaOSocorroQueNaoVem() {
        assertEquals(emptyList<String>(), ler(modelo).veja)
        val guia = ler(modelo.replace("ligar: 192", "ligar: 192\nveja: ferida choque\ncontrario: gas").replace("# Saiba mais", "# Se o socorro não vem"))
        assertEquals(listOf("ferida", "choque"), guia.veja); assertEquals(listOf("gas"), guia.contrario)
        assertEquals(listOf(false, false, true), guia.secoes.map { it.sozinho })
    }

    /** O que nenhum órgão oficial confirma vai dito junto das fontes, e a voz e a busca não leem isso como passo. */
    @Test fun praticaVaiJuntoDasFontes() {
        val guia = ler(modelo.replace("ligar: 192", "ligar: 192\npratica: Prática difundida."))
        assertEquals("Prática difundida.", guia.pratica); assertNull(ler(modelo).pratica)
        assertTrue(guia.paraEnviar("Do Bornal").endsWith("\n\nPrática difundida.\nDo Bornal\nMinistério da Saúde: https://www.gov.br/saude"))
        assertEquals(ler(modelo).textoCorrido(), guia.textoCorrido())
    }

    @Test fun textoParaEnviarLevaTudoEAsFontes() {
        val texto = ler(modelo.replace("- Item.", "- Item.\n+ Vinte minutos.")).paraEnviar("Do Bornal")
        assertEquals("Título de prova\nResumo.\n\nFaça agora\n1. Primeiro.\n2. Segundo.\n\nNão faça\n- Item. Vinte minutos.\n\nSaiba mais\nTexto.\n\nDo Bornal\nMinistério da Saúde: https://www.gov.br/saude", texto)
    }

    @Test fun recusaGuiaMalformado() {
        listOf(
            modelo.lines().filterNot { it.startsWith("fonte") }.joinToString("\n"),
            modelo.replace("https://", "http://"),
            modelo.replace("2026-12-24", "ontem"),
            modelo.replace("2. Segundo", "3. Segundo"),
            modelo.replace("1. Primeiro.", "- Antes do passo.\n1. Primeiro."),
            modelo.replace("---", ""),
            modelo.replace("- Item.", ""),
            modelo.replace("resumo", "sumario"),
            modelo.replace("2. Segundo.", "2. Segundo.\n> rcp"),
            modelo.replace("2. Segundo.", "2. Segundo.\n>rcp: Sem espaço."),
            modelo.replace("1. Primeiro.", "> rcp: Antes do passo.\n1. Primeiro."),
            modelo.replace("2. Segundo.", "2. Segundo.\n> rcp: Uma.\n> rcp: Outra."),
            modelo.replace("Texto.", "Texto.\n> rcp: Num parágrafo."),
            modelo.replace("1. Primeiro.", "+ Antes do passo.\n1. Primeiro."),
            modelo.replace("2. Segundo.", "2. Segundo.\n+ Uma.\n+ Outra."),
            modelo.replace("Texto.", "Texto.\n+ Num parágrafo."),
            modelo.replace("Texto.", "| Só | Cabeçalho |"),
            modelo.replace("Texto.", "| A | B |\n| 1 | 2 | 3 |"),
            modelo.replace("Texto.", "| A | B |\n| 1 |  |"),
            modelo.replace("Texto.", "| A | B |\n| 1 | 2"),
            modelo.replace("Texto.", "| A | B |\n| 1 | 2 |\nTexto depois."),
            modelo.replace("ligar: 192", "ligar: 192\nia: Frase que não está no guia. => Outra."),
        ).forEachIndexed { i, ruim -> assertThrows("caso $i", IllegalArgumentException::class.java) { ler(ruim) } }
    }

    @Test fun buscaSemAcentoComSocorroNoTopo() {
        val agua = ler(modelo.replace("Título de prova", "Convulsão na água").replace("ligar: 192\n", ""), "agua", Tema.AGUA)
        val socorro = ler(modelo.replace("corte, sangue", "corte, sangue, convulsão"), "convulsao")
        val citaDePassagem = ler(modelo.replace("Item.", "Pode dar convulsão."), "febre")
        val outro = ler(modelo, "outro")
        val busca = BuscaDeGuias(listOf(citaDePassagem, agua, socorro, outro))
        assertEquals("socorro no topo, mas não por uma palavra solta", listOf("convulsao", "agua", "febre"), busca.procurar("CONVULSAO").map { it.id })
        assertEquals(4, busca.procurar("sangue de corte").size)
        assertTrue(busca.procurar("de").isEmpty())
        assertTrue("só do começo da palavra", busca.procurar("onvulsao").isEmpty())
    }
}
