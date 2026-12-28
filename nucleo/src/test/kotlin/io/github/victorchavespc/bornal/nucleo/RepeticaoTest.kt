package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeticaoTest {
    /** Os dois jeitos de travar vistos com o modelo de prova nos emuladores. */
    @Test fun voltaViraUmaSo() {
        assertEquals("**Lampião**\n* Para usar lista de negrito:", Repeticao.aparar("**Lampião**\n" + "* Para usar lista de negrito:\n".repeat(150)))
        assertEquals("Use para usar o seu lista de palavras", Repeticao.aparar("Use" + " para usar o seu lista de palavras".repeat(60)))
        assertEquals("a linha de antes termina igual", "Foi um cangaceiro.\n* Use o negrito.", Repeticao.aparar("Foi um cangaceiro.\n" + "* Use o negrito.\n".repeat(40)))
        assertEquals("cortada no meio da volta", "Ferva a água por cinco minutos.", Repeticao.aparar("Ferva a água por cinco minutos. ".repeat(9) + "Ferva a ág"))
    }

    @Test fun textoQueAndaFicaInteiro() {
        listOf(
            "", "Muito, muito, muito, muito, muito obrigado.", "Tosse. Tosse. Tosse. Tosse. Tosse. Tosse.", (1..100).joinToString("\n"), (1..10).joinToString("\n") { "7 x $it = ${7 * it}" },
            (1..12).joinToString("\n") { "Dia $it: beba 2 litros de água e coma 300 g de arroz." }, "Comprima forte e rápido.\n".repeat(4),
        ).forEach { assertNull(it.take(60), Repeticao.primeiraVolta(it)); assertEquals(it, Repeticao.aparar(it)) }
        Caso.guias().forEach { g -> assertNull(g.id, Repeticao.primeiraVolta(g.textoCorrido())) }
    }
}
