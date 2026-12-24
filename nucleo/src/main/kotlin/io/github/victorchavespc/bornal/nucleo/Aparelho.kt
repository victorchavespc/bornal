package io.github.victorchavespc.bornal.nucleo

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Como o aparelho está no espaço, a partir da matriz de rotação do Android (9 valores, linha por linha):
 * leste, norte e para cima, vistos dos eixos x (direita da tela), y (topo da tela) e z (para fora da tela).
 */
class Atitude(private val r: FloatArray) {
    /** Para onde aponta, em graus a partir do norte magnético. Deitado vale o topo da tela; em pé, as costas do aparelho. */
    val rumo: Double get() {
        val emPe = abs(r[8]) < 0.6
        val (leste, norte) = if (emPe) -r[2] to -r[5] else r[1] to r[4]
        return volta(Math.toDegrees(atan2(leste.toDouble(), norte.toDouble())))
    }

    /** Ângulo da borda comprida com o horizonte: positivo com o topo para cima. */
    val mira: Double get() = graus(r[7])

    /** Ângulo da borda curta com o horizonte: positivo com o lado direito para cima. */
    val lado: Double get() = graus(r[6])

    /** Inclinação da tela em relação ao chão: 0 deitado, 90 em pé. */
    val inclinacao: Double get() = Math.toDegrees(atan2(hypot(r[6], r[7]).toDouble(), abs(r[8]).toDouble()))

    private fun graus(seno: Float) = Math.toDegrees(asin(seno.toDouble().coerceIn(-1.0, 1.0)))

    companion object {
        fun volta(graus: Double) = ((graus % 360) + 360) % 360

        /** Menor giro de [de] até [para], entre -180 e 180: evita o ponteiro dar a volta inteira ao cruzar o norte. */
        fun giro(de: Double, para: Double): Double = (volta(para - de) + 180) % 360 - 180

        private val PONTOS = listOf("N", "NE", "L", "SE", "S", "SO", "O", "NO")
        fun ponto(rumo: Double): String = PONTOS[((volta(rumo) + 22.5) / 45).toInt() % 8]
    }
}

/** Uma inspiração e uma expiração contadas, no compasso do guia do NHS. */
object Respiracao {
    const val CONTAGEM = 5
    /** Minutos recomendados. */
    const val MINUTOS = 5

    data class Momento(val inspirando: Boolean, val conta: Int, val parte: Float)

    fun em(tempo: Long): Momento {
        val noCiclo = tempo % (2 * CONTAGEM * 1000L)
        val inspirando = noCiclo < CONTAGEM * 1000L
        val naMetade = noCiclo % (CONTAGEM * 1000L)
        return Momento(inspirando, (naMetade / 1000).toInt() + 1, naMetade / (CONTAGEM * 1000f))
    }
}

/** Dose de hipoclorito a 2,5% ou água sanitária de 2 a 2,5%, na tabela do Ministério da Saúde e da Funasa. */
enum class DoseDeCloro(val litros: Int, val gotas: Int?, val mililitros: Int?) {
    UM(1, 2, null), DOIS(2, 4, null), CINCO(5, 10, null), DEZ(10, 20, null), VINTE(20, null, 2), DUZENTOS(200, null, 15), MIL(1000, null, 100);

    companion object {
        const val ESPERA_MINUTOS = 30
        const val FERVURA_MINUTOS = 5
        const val SOL_MINUTOS = 300
    }
}
