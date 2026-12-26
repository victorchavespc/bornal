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
        assertNull(guia.revisor)
        assertTrue(guia.textoCorrido().contains("2. Segundo."))
    }

    @Test fun figuraFicaNoPassoOuNoItemDeCima() {
        val guia = ler(modelo.replace("2. Segundo.", "2. Segundo.\n> rcp_maos: Uma mão sobre a outra.").replace("- Item.", "- Item.\n> de_lado: De lado."))
        assertEquals(listOf(null, Figura("rcp_maos", "Uma mão sobre a outra.")), guia.passos.indices.map(guia::figura))
        assertEquals(mapOf(0 to Figura("de_lado", "De lado.")), guia.secoes[1].dosItens)
        assertEquals("busca, voz e IA leem o mesmo de antes", ler(modelo).textoCorrido(), guia.textoCorrido())
        assertEquals(ler(modelo).secoes.map { it.emTexto() }, guia.secoes.map { it.emTexto() })
    }

    @Test fun recusaGuiaMalformado() {
        listOf(
            modelo.lines().filterNot { it.startsWith("fonte") }.joinToString("\n"),
            modelo.replace("https://", "http://"),
            modelo.replace("2026-12-24", "ontem"),
            modelo.replace("2. Segundo", "3. Segundo"),
            modelo.replace("---", ""),
            modelo.replace("- Item.", ""),
            modelo.replace("resumo", "sumario"),
            modelo.replace("2. Segundo.", "2. Segundo.\n> rcp"),
            modelo.replace("2. Segundo.", "2. Segundo.\n>rcp: Sem espaço."),
            modelo.replace("1. Primeiro.", "> rcp: Antes do passo.\n1. Primeiro."),
            modelo.replace("2. Segundo.", "2. Segundo.\n> rcp: Uma.\n> rcp: Outra."),
            modelo.replace("Texto.", "Texto.\n> rcp: Num parágrafo."),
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
