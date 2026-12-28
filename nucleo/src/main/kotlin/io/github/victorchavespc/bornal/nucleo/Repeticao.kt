package io.github.victorchavespc.bornal.nucleo

/** A IA às vezes trava e escreve a mesma coisa até o limite: gasta bateria e enche a tela de linhas iguais. */
object Repeticao {
    private const val VEZES = 5
    /** Repetir uma palavra curta não é travar: "muito, muito, muito". */
    private const val LETRAS = 160
    private const val MAIOR_VOLTA = 240

    /** Se o fim do texto dá voltas, até onde vai a primeira volta. Nulo se o texto anda. */
    fun primeiraVolta(texto: CharSequence): Int? {
        for (volta in 1..MAIOR_VOLTA) {
            val precisa = maxOf(volta * (VEZES - 1), LETRAS)
            if (texto.length < precisa + volta) return null
            var iguais = 0; var i = texto.length - 1
            while (i >= volta && texto[i] == texto[i - volta]) { iguais++; i-- }
            if (iguais >= precisa) return texto.length - iguais
        }
        return null
    }

    fun aparar(texto: String): String {
        var fim = primeiraVolta(texto) ?: return texto
        // Quando o que vem antes termina igual à volta, a conta para no meio da última palavra: ela e o ponto dela entram.
        if (texto[fim - 1].isLetterOrDigit()) {
            while (fim < texto.length && texto[fim].isLetterOrDigit()) fim++
            if (fim < texto.length && texto[fim] in ".!?:;") fim++
        }
        return texto.take(fim).trimEnd()
    }
}
