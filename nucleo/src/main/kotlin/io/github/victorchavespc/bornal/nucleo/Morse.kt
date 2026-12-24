package io.github.victorchavespc.bornal.nucleo

/** Código Morse internacional (ITU-R M.1677-1). Tempos em unidades de ponto. */
object Morse {
    private val TABELA = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.", 'G' to "--.", 'H' to "....",
        'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.",
        'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....", '6' to "-....",
        '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '/' to "-..-.", '-' to "-....-", '+' to ".-.-.", '=' to "-...-", '@' to ".--.-.",
    )
    private val INVERSA = TABELA.entries.associate { (letra, codigo) -> codigo to letra }

    /** Um trecho da transmissão: luz ou som ligado, ou pausa. */
    data class Pulso(val ligado: Boolean, val unidades: Int)

    /** "SOS agora" vira "... --- ...  / .- --. --- .-. .-". Acento é ignorado e sinal desconhecido é pulado. */
    fun codificar(texto: String): String = palavras(texto).joinToString(" / ") { it.joinToString(" ") }

    fun pulsos(texto: String): List<Pulso> = buildList {
        palavras(texto).forEachIndexed { p, letras ->
            if (p > 0) add(Pulso(false, 7))
            letras.forEachIndexed { l, codigo ->
                if (l > 0) add(Pulso(false, 3))
                codigo.forEachIndexed { s, sinal ->
                    if (s > 0) add(Pulso(false, 1))
                    add(Pulso(true, if (sinal == '-') 3 else 1))
                }
            }
        }
    }

    /** SOS é transmitido como um sinal só, sem pausa entre as letras. */
    val SOS: List<Pulso> = buildList {
        "...---...".forEachIndexed { i, sinal ->
            if (i > 0) add(Pulso(false, 1))
            add(Pulso(true, if (sinal == '-') 3 else 1))
        }
        add(Pulso(false, 7))
    }

    fun decodificar(codigo: String): String = codigo.trim().split(Regex("\\s*/\\s*")).joinToString(" ") { palavra ->
        palavra.split(Regex("\\s+")).filter(String::isNotEmpty).joinToString("") { (INVERSA[it] ?: '□').toString() }
    }

    private fun palavras(texto: String): List<List<String>> = texto.semAcento().uppercase().split(Regex("\\s+"))
        .map { palavra -> palavra.mapNotNull { TABELA[it] } }.filter { it.isNotEmpty() }
}

/** Traduz toques na tela em Morse, ajustando-se à velocidade de quem toca. */
class LeitorDeToques {
    private val codigo = StringBuilder()
    private var ponto = 200.0
    private var ultimoFim = -1L

    /** Informa um toque com início e fim em milissegundos. */
    fun toque(inicio: Long, fim: Long) {
        if (ultimoFim >= 0) {
            val pausa = inicio - ultimoFim
            if (pausa > ponto * 5) codigo.append(" / ") else if (pausa > ponto * 2) codigo.append(' ')
        }
        val duracao = (fim - inicio).coerceAtLeast(1)
        val traco = duracao > ponto * 2
        codigo.append(if (traco) '-' else '.')
        // Média móvel: acompanha quem toca mais devagar ou mais rápido.
        ponto = (ponto * 0.7 + (if (traco) duracao / 3.0 else duracao.toDouble()) * 0.3).coerceIn(60.0, 600.0)
        ultimoFim = fim
    }

    fun sinais(): String = codigo.toString()
    fun texto(): String = if (codigo.isEmpty()) "" else Morse.decodificar(codigo.toString())
    fun limpar() { codigo.clear(); ponto = 200.0; ultimoFim = -1 }
}
