package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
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
}
