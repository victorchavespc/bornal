package io.github.victorchavespc.bornal.nucleo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViagemEMantimentosTest {
    private fun asset(nome: String) = File("../app/src/main/assets/$nome").readText()

    @Test fun telefonesDoArquivo() {
        val paises = PaisDeViagem.ler(asset("telefones.txt"))
        assertTrue(paises.size > 200)
        assertEquals(paises.size, paises.distinctBy { it.codigo }.size)
        paises.forEach { pais ->
            val numeros = pais.geral + pais.ambulancia + pais.bombeiros + pais.policia
            assertTrue("${pais.codigo} sem número e sem aviso", numeros.isNotEmpty() || pais.aviso != null)
            numeros.forEach { assertTrue("${pais.codigo}: $it", Regex("\\+?\\d{2,14}").matches(it)) }
        }
        val franca = paises.first { it.codigo == "FR" }
        assertEquals(listOf("112", "15", "18", "17"), franca.geral + franca.ambulancia + franca.bombeiros + franca.policia)
        assertEquals(listOf("911", "101"), paises.first { it.codigo == "AR" }.policia)
        // O Brasil tem tela própria, com as fontes brasileiras.
        assertTrue(paises.none { it.codigo == "BR" })
    }

    @Test fun frasesEm22IdiomasAlemDoPortugues() {
        val idiomas = Idioma.ler(asset("frases.txt"))
        assertEquals(Idioma.PORTUGUES, idiomas.first().codigo)
        assertEquals(22, idiomas.drop(1).distinctBy { it.codigo }.size)
        val escrita = mapOf(
            "uk" to 'Ѐ'..'ӿ', "ru" to 'А'..'ӿ', "el" to 'Ͱ'..'Ͽ', "ar" to '؀'..'ۿ', "he" to '֐'..'׿',
            "hi" to 'ऀ'..'ॿ', "bn" to 'ঀ'..'৿', "ko" to '가'..'힯', "th" to '฀'..'๿',
        )
        idiomas.forEach { idioma ->
            assertEquals("${idioma.nome}: frase repetida", idioma.frases.size, idioma.frases.distinct().size)
            escrita[idioma.codigo]?.let { faixa ->
                idioma.frases.forEach { frase -> assertTrue("${idioma.nome}: $frase", frase.filter(Char::isLetter).all { it in faixa }) }
            }
        }
        // Pergunta continua pergunta em todos (o tailandês não usa o sinal).
        val perguntas = idiomas.first().frases.indices.filter { idiomas.first().frases[it].endsWith('?') }
        assertEquals(20, perguntas.size)
        idiomas.filter { it.codigo != "th" }.forEach { idioma ->
            idioma.frases.forEachIndexed { i, frase -> assertEquals("${idioma.nome}, pergunta: $frase", i in perguntas, frase.trim().last() in "?？؟;") }
        }
    }

    @Test fun frasesPorAssunto() {
        val idiomas = Idioma.ler(asset("frases.txt"))
        val portugues = idiomas.first()
        assertEquals(82, portugues.frases.size)
        // Os assuntos cobrem todas as frases, em ordem e sem buraco; os outros idiomas não os repetem.
        assertEquals(portugues.frases.indices.toList(), portugues.assuntos.flatMap { it.frases })
        assertTrue(portugues.assuntos.all { !it.frases.isEmpty() })
        assertEquals("Socorro!", portugues.frases[portugues.assuntos.first { it.nome == "Urgente" }.frases.first])
        assertTrue(idiomas.drop(1).all { it.assuntos.isEmpty() })
    }

    private val hoje = 20_000L
    private fun item(tipo: TipoDeMantimento, quantidade: Double, kcal: Int? = null, validade: Long? = null) = Estoque.Item(tipo, quantidade, kcal, validade)

    @Test fun diasQueOEstoqueDura() {
        val itens = listOf(
            item(TipoDeMantimento.AGUA, 40.0), item(TipoDeMantimento.AGUA, 8.0, validade = hoje), item(TipoDeMantimento.AGUA, 100.0, validade = hoje - 1),
            item(TipoDeMantimento.COMIDA, 5.0, Alimento.ARROZ.kcal), item(TipoDeMantimento.COMIDA, 1.0, Alimento.FEIJAO.kcal), item(TipoDeMantimento.OUTRO, 9.0),
        )
        // 48 litros para 4 pessoas são os 3 dias do guia; a água vencida não conta.
        assertEquals(3, Estoque.diasDeAgua(itens, 4, hoje))
        // 5 kg de arroz e 1 kg de feijão: 17.900 + 3.290 kcal.
        assertEquals(10, Estoque.diasDeComida(itens, 1, hoje)); assertEquals(2, Estoque.diasDeComida(itens, 4, hoje))
        assertEquals(0, Estoque.diasDeAgua(emptyList(), 0, hoje))
    }

    @Test fun avisosDeValidade() {
        assertNull(Estoque.aviso(hoje + 31, hoje))
        assertEquals(30 as Int?, Estoque.aviso(hoje + 30, hoje)); assertEquals(30 as Int?, Estoque.aviso(hoje + 8, hoje))
        assertEquals(7 as Int?, Estoque.aviso(hoje + 7, hoje)); assertEquals(0 as Int?, Estoque.aviso(hoje, hoje)); assertEquals(0 as Int?, Estoque.aviso(hoje - 90, hoje))
        assertFalse(Estoque.vencido(item(TipoDeMantimento.OUTRO, 1.0, validade = hoje), hoje))
    }
}
