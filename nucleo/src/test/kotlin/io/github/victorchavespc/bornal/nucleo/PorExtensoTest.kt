package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PorExtensoTest {
    @Test fun numeros() {
        mapOf(
            0 to "zero", 1 to "um", 14 to "quatorze", 21 to "vinte e um", 100 to "cem", 101 to "cento e um", 192 to "cento e noventa e dois", 250 to "duzentos e cinquenta", 500 to "quinhentos",
            1000 to "mil", 1100 to "mil e cem", 1250 to "mil duzentos e cinquenta", 2100 to "dois mil e cem", 8840 to "oito mil oitocentos e quarenta", 10_000 to "dez mil", 250_000 to "duzentos e cinquenta mil",
        ).forEach { (n, texto) -> assertEquals(texto, PorExtenso.inteiro(n)) }
        assertEquals("duas mil e duzentas", PorExtenso.inteiro(2200, true)); assertEquals("trinta e uma", PorExtenso.inteiro(31, true))
    }

    @Test fun oGeneroVemDoQueSeConta() {
        mapOf(
            "Passo 2. Beba 2 litros de 2 em 2 horas." to "Passo dois. Beba dois litros de duas em duas horas.",
            "Dê 1 ou 2 colheres, 200 gramas para 200 pessoas." to "Dê uma ou duas colheres, duzentos gramas para duzentas pessoas.",
            "Use 1 a 3 semanas." to "Use uma a três semanas.", "Dê 1. Horas depois, 2." to "Dê um. Horas depois, dois.",
        ).forEach { (de, para) -> assertEquals(para, PorExtenso.de(de)) }
    }

    @Test fun decimaisSinaisESiglas() {
        mapOf(
            "Hipoclorito a 2,5% para 1.000 litros" to "Hipoclorito a dois vírgula cinco por cento para mil litros", "0,15 mililitro" to "zero vírgula quinze mililitro", "2,05 litros" to "dois vírgula zero cinco litros",
            "entre o 3º e o 7º dia" to "entre o terceiro e o sétimo dia", "1:50.000 quer dizer" to "um para cinquenta mil quer dizer", "máscara PFF2" to "máscara pê éfe éfe dois", "vitamina B1, tiamina" to "vitamina bê um, tiamina",
            "1 por 1 x 3 por 0,8 = 2,4 mil litros" to "um por um vezes três por zero vírgula oito dá dois vírgula quatro mil litros", "clavulanato 500/125 miligramas" to "clavulanato quinhentos mais cento e vinte e cinco miligramas",
            "875 + 125 miligramas" to "oitocentos e setenta e cinco mais cento e vinte e cinco miligramas", "K: longo, curto, longo." to "Cá: longo, curto, longo.", "I: curto, curto." to "Letra i: curto, curto.", "Letras de A a M" to "Letras de á a ême", "A casa" to "A casa", "Mande SMS e ouça FM" to "Mande ésse ême ésse e ouça éfe ême", "garrafa PET" to "garrafa PET",
            "é a distância em km." to "é a distância em quilômetros.", "em cada gota ou ml." to "em cada gota ou mililitro.",
        ).forEach { (de, para) -> assertEquals(para.replaceFirstChar(Char::uppercase), PorExtenso.de(de)) }
    }

    /** Nenhum algarismo ou sinal chega ao modelo que grava, e nenhum gênero é adivinhado. */
    @Test fun todasAsFrasesDosGuias() {
        val frases = VozGravada.frasesDe(Caso.guias())
        val sobra = frases.map(PorExtenso::de).filter { Regex("[\\d%=+/ºª]| x |\\b(?:km|cm|mm|ml|mg|kg|mcg)\\b").containsMatchIn(it) }
        assertEquals(emptyList<String>(), sobra)
        // "500 por 125" soaria como "500 por cento". Medida por medida não pode cair nisso.
        assertEquals(emptyList<String>(), frases.filter { Regex("""\d por 1\d\d\b""").containsMatchIn(it) && "%" !in it })
        // "1", "2" e as centenas mudam com o nome: todo nome que vem logo depois tem de estar numa das listas.
        val nome = Regex("""(?<![\d.,:/])(?:\d*[02-9]?[12]|[2-9]\d\d)(?: (?:em|ou|a|e|por|para|até) \d+)* ([a-zà-ú]{3,})""")
        val livres = setOf("por", "fora", "não", "para", "mil", "até", "que", "com", "são", "dos", "das", "longos", "curtos", "longo", "curto")
        val novos = frases.map { it.replace(Regex("^Passo \\d+\\. "), "") }.flatMap { nome.findAll(it).map { m -> m.groupValues[1] } }.toSet() - PorExtenso.FEMININAS - PorExtenso.MASCULINAS - livres
        assertEquals(emptySet<String>(), novos)
        assertFalse(PorExtenso.FEMININAS.any { it in PorExtenso.MASCULINAS })
    }
}
