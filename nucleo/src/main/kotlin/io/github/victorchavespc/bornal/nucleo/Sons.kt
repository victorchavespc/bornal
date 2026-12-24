package io.github.victorchavespc.bornal.nucleo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class Apito { SOCORRO, MONTANHA, SIRENE, CONTINUO }

/** Sons calculados na hora, em 16 bits e um canal. O trecho devolvido é feito para repetir sem emenda. */
object Sons {
    const val TAXA = 44_100

    /** Faixa em que o ouvido é mais sensível e o alto-falante do celular rende mais. */
    private const val AGUDO = 3_150.0
    private const val RAMPA = 0.004

    private class Trecho(segundos: Double) {
        val amostras = ShortArray((segundos * TAXA).toInt())

        /** Soma um tom de [de] a [ate] segundos; a rampa curta evita estalo. [frequencia] recebe o tempo desde o começo do tom. */
        fun tom(de: Double, ate: Double, volume: Double = 0.95, frequencia: (Double) -> Double) {
            val inicio = (de * TAXA).toInt(); val fim = min((ate * TAXA).toInt(), amostras.size)
            var fase = 0.0
            for (i in inicio until fim) {
                val t = (i - inicio).toDouble() / TAXA
                fase += 2 * PI * frequencia(t) / TAXA
                val envelope = min(1.0, min(t, (fim - i).toDouble() / TAXA) / RAMPA)
                amostras[i] = (sin(fase) * envelope * volume * Short.MAX_VALUE).toInt().toShort()
            }
        }
    }

    fun apito(tipo: Apito): ShortArray = when (tipo) {
        // Três sopros e pausa: pedido de socorro mais conhecido.
        Apito.SOCORRO -> Trecho(8.0).apply { repeat(3) { n -> tom(n * 1.5, n * 1.5 + 1.0) { apitado(it) } } }
        // Sinal alpino: seis por minuto, um a cada 10 segundos, e um minuto de pausa.
        Apito.MONTANHA -> Trecho(120.0).apply { repeat(6) { n -> tom(n * 10.0, n * 10.0 + 1.5) { apitado(it) } } }
        Apito.SIRENE -> Trecho(4.0).apply { tom(0.0, 4.0) { t -> 1_900 - 1_100 * cos(2 * PI * t / 4) } }
        Apito.CONTINUO -> Trecho(1.0).apply { tom(0.0, 1.0) { AGUDO } }
    }.amostras

    /** O trinado da bolinha do apito de juiz chama mais atenção que um tom liso. */
    private fun apitado(t: Double) = AGUDO + 180 * sin(2 * PI * 28 * t)

    /** Um ciclo da RCP: batidas curtas nas compressões e tom longo e grave na hora de soprar. */
    fun rcp(ritmo: RitmoRcp): ShortArray {
        val compressoes = if (ritmo.comRespiracoes) ritmo.compressoesPorCiclo else 110
        val batida = RitmoRcp.INTERVALO / 1000
        val sopro = RitmoRcp.RESPIRACAO / 1000
        val sopros = if (ritmo.comRespiracoes) ritmo.respiracoes else 0
        return Trecho(compressoes * batida + sopros * sopro).apply {
            repeat(compressoes) { n -> tom(n * batida, n * batida + 0.06) { 1_600.0 } }
            repeat(sopros) { n -> tom(compressoes * batida + n * sopro, compressoes * batida + n * sopro + 1.0, 0.6) { 520.0 } }
        }.amostras
    }

    fun morse(pulsos: List<Morse.Pulso>, unidadeMs: Int, frequencia: Double = 800.0): ShortArray {
        val unidade = unidadeMs / 1000.0
        return Trecho(pulsos.sumOf { it.unidades } * unidade).apply {
            var t = 0.0
            pulsos.forEach { pulso ->
                val fim = t + pulso.unidades * unidade
                if (pulso.ligado) tom(t, fim) { frequencia }
                t = fim
            }
        }.amostras
    }
}
