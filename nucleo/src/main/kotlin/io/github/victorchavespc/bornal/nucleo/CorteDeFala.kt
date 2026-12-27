package io.github.victorchavespc.bornal.nucleo

import kotlin.math.sqrt

/**
 * Separa a fala do silêncio no som do microfone (16 mil amostras por segundo, um canal).
 * A IA que escreve a fala inventa frases quando recebe silêncio: aqui o silêncio longo sai, e sem fala não há pedido.
 */
class CorteDeFala {
    enum class Fato {
        NADA,
        /** A pessoa parou para respirar ou pensar: dá para escrever o que já foi dito. */
        PAUSA,
        /** O bloco já está do tamanho que a IA aguenta: escreve este e começa outro. */
        CHEIO,
    }

    private val bloco = ArrayList<ShortArray>()
    /** O que veio logo antes da voz: a primeira letra costuma ser mais baixa que o resto. */
    private val vespera = ArrayDeque<ShortArray>()
    private var piso = PISO_INICIAL
    private var seguidos = 0
    private var falando = false
    private var avisou = true

    /** Força do som, de 0 a 1, para a tela. */
    var forca = 0f; private set
    /** Há quanto tempo a pessoa está calada, em milésimos. Conta do começo, se ela ainda não falou. */
    var calada = 0; private set
    /** Já houve fala desde que o microfone abriu. */
    var falou = false; private set
    /** Milésimos de voz no bloco, sem contar as pausas. */
    var comVoz = 0; private set
    val duracao: Int get() = bloco.size * QUADRO_MS

    /** [quadro]: [QUADRO] amostras. */
    fun ouvir(quadro: ShortArray): Fato {
        val nivel = sqrt(quadro.sumOf { it.toDouble() * it } / quadro.size) / Short.MAX_VALUE
        // O ruído do lugar: desce depressa quando fica quieto e sobe devagar, para a própria fala não virar ruído.
        piso = if (nivel < piso) piso + (nivel - piso) * 0.3 else (piso + (nivel - piso) * 0.004).coerceAtMost(PISO_MAXIMO)
        val voz = nivel > maxOf(piso * SOBRE_O_PISO, MINIMO)
        forca = ((nivel - piso) * 9).coerceIn(0.0, 1.0).toFloat()
        seguidos = if (voz) seguidos + 1 else 0

        if (!falando) {
            vespera += quadro
            if (vespera.size > VESPERA) vespera.removeFirst()
            if (seguidos >= PARA_COMECAR) {
                falando = true; falou = true; avisou = false; calada = 0
                bloco += vespera; vespera.clear()
                comVoz += seguidos * QUADRO_MS
                return Fato.NADA
            }
        } else {
            bloco += quadro
            if (voz) { comVoz += QUADRO_MS; calada = 0; return if (duracao >= LIMITE_MS) fechar() else Fato.NADA }
        }
        calada += QUADRO_MS
        if (falando && calada >= RESPIRO_MS) falando = false
        if (avisou || falando) return Fato.NADA
        if (duracao >= CHEIO_MS) return fechar()
        if (calada < PAUSA_MS) return Fato.NADA
        avisou = true
        return Fato.PAUSA
    }

    private fun fechar(): Fato { avisou = true; return Fato.CHEIO }

    /** Tudo o que foi dito neste bloco, com as pausas encurtadas. Vazio se não houve fala. */
    fun som(): ShortArray {
        if (comVoz < VOZ_MINIMA_MS) return ShortArray(0)
        // Meio segundo de silêncio antes: sem ele, a IA troca a primeira palavra ("Teste" virava "Beste").
        var onde = TAXA / 1000 * FOLGA_MS
        val tudo = ShortArray(onde + bloco.sumOf { it.size })
        bloco.forEach { it.copyInto(tudo, onde); onde += it.size }
        return tudo
    }

    fun novoBloco() { bloco.clear(); comVoz = 0; avisou = !falando }

    companion object {
        const val TAXA = 16_000
        const val QUADRO_MS = 20
        const val QUADRO = TAXA / 1000 * QUADRO_MS
        /** Pausa a partir da qual vale escrever. Menor que isso, cortaria a frase no meio. */
        const val PAUSA_MS = 700
        /** Quanto de uma pausa fica no som. */
        private const val RESPIRO_MS = 400
        /** A IA aceita 30 segundos por vez. */
        private const val CHEIO_MS = 18_000
        private const val LIMITE_MS = 27_000
        private const val VOZ_MINIMA_MS = 160
        const val FOLGA_MS = 500
        private const val VESPERA = 15
        private const val PARA_COMECAR = 3
        private const val PISO_INICIAL = 0.004
        private const val PISO_MAXIMO = 0.05
        private const val SOBRE_O_PISO = 2.2
        private const val MINIMO = 0.004

        /** O arquivo de som mais simples que existe, que é como a IA recebe. */
        fun wav(som: ShortArray): ByteArray {
            val dados = som.size * 2
            val saida = java.nio.ByteBuffer.allocate(44 + dados).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            saida.put("RIFF".toByteArray()).putInt(36 + dados).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                .putInt(TAXA).putInt(TAXA * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(dados)
            saida.asShortBuffer().put(som)
            return saida.array()
        }
    }
}
