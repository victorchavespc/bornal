package io.github.victorchavespc.bornal.nucleo

import kotlin.math.sqrt

/**
 * O som do ditado, do microfone até o reconhecedor. Guarda tudo o que chega: quem decide se aquilo é fala é o reconhecedor,
 * e não o volume, porque voz baixa ou de longe também conta. Só o que já virou texto firme sai da fita.
 *
 * Um lado grava e o outro lê, cada um na sua linha.
 */
class Fita {
    private var som = ShortArray(CorteDeFala.TAXA * 8)
    /** A força de cada quadro, para achar onde cortar. */
    private var niveis = FloatArray(500)
    private var quadros = 0
    private var piso = 0.004f

    /** Quadros desde que o microfone abriu. */
    @get:Synchronized var total = 0; private set
    /** Força do som, de 0 a 1, para a tela. */
    @Volatile var forca = 0f; private set

    /** [quadro]: [CorteDeFala.QUADRO] amostras. */
    fun gravar(quadro: ShortArray) {
        val nivel = (sqrt(quadro.sumOf { it.toDouble() * it } / quadro.size) / Short.MAX_VALUE).toFloat()
        synchronized(this) {
            if (quadros == niveis.size) { niveis = niveis.copyOf(quadros * 2); som = som.copyOf(maxOf(som.size, niveis.size * CorteDeFala.QUADRO)) }
            if ((quadros + 1) * CorteDeFala.QUADRO > som.size) som = som.copyOf(som.size * 2)
            quadro.copyInto(som, quadros * CorteDeFala.QUADRO)
            niveis[quadros++] = nivel; total++
            piso = if (nivel < piso) piso + (nivel - piso) * 0.3f else (piso + (nivel - piso) * 0.004f).coerceAtMost(0.05f)
            forca = ((nivel - piso) * 9).coerceIn(0f, 1f)
        }
    }

    /** Os primeiros [quantos] quadros que ainda não viraram texto firme, com meio segundo de silêncio antes: sem ele, a primeira palavra sai trocada. */
    @Synchronized fun ler(quantos: Int = quadros): ShortArray =
        ShortArray(FOLGA + minOf(quantos, quadros) * CorteDeFala.QUADRO).also { som.copyInto(it, FOLGA, 0, it.size - FOLGA) }

    /** Quadros à espera de virar texto firme. */
    val guardados: Int @Synchronized get() = quadros

    @Synchronized fun soltar(quantos: Int) {
        val saem = quantos.coerceIn(0, quadros)
        som.copyInto(som, 0, saem * CorteDeFala.QUADRO, quadros * CorteDeFala.QUADRO)
        niveis.copyInto(niveis, 0, saem, quadros)
        quadros -= saem
    }

    /**
     * Onde a fita pode ser cortada sem partir palavra, em quadros, ou nulo se ainda não é hora.
     * Depois de [CEDO], só uma pausa de verdade; perto do limite do reconhecedor, o intervalo mais quieto entre duas palavras.
     */
    @Synchronized fun corte(): Int? {
        if (quadros < CEDO) return null
        val media = (0 until quadros).fold(0f) { a, i -> a + niveis[i] } / quadros
        maisQuieto(PAUSA)?.let { (meio, nivel) -> if (nivel < media * QUIETO) return meio }
        return if (quadros < LIMITE) null else maisQuieto(INTERVALO)?.first
    }

    /** O meio do pedaço mais quieto deste tamanho e a força dele. O fim fica de fora: a palavra pode estar pela metade. */
    private fun maisQuieto(tamanho: Int): Pair<Int, Float>? {
        var melhor = -1; var menor = Float.MAX_VALUE; var soma = 0f
        val comeco = CEDO - PAUSA
        for (i in comeco until quadros - PAUSA) {
            soma += niveis[i]
            if (i >= comeco + tamanho) soma -= niveis[i - tamanho]
            // Entre dois iguais, o de depois: sobra menos para o bloco seguinte.
            if (i >= comeco + tamanho - 1 && soma <= menor + FOLGA_DA_CONTA) { menor = soma; melhor = i + 1 - tamanho / 2 }
        }
        return if (melhor < 0) null else melhor to menor / tamanho
    }

    companion object {
        private const val FOLGA = CorteDeFala.TAXA / 1000 * CorteDeFala.FOLGA_MS
        private const val PAUSA = 400 / CorteDeFala.QUADRO_MS
        private const val INTERVALO = 120 / CorteDeFala.QUADRO_MS
        /** Somar e subtrair de volta deixa um resto. */
        private const val FOLGA_DA_CONTA = 1e-5f
        /** 12 segundos: menos que isso, o reconhecedor perde o fio da frase. */
        const val CEDO = 12_000 / CorteDeFala.QUADRO_MS
        /** 26 segundos: ele aguenta 30. */
        const val LIMITE = 26_000 / CorteDeFala.QUADRO_MS
        private const val QUIETO = 0.25f
    }
}
