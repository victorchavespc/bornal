package io.github.victorchavespc.bornal.nucleo

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tan

/** Distância de um raio pelo tempo entre o clarão e o trovão. */
object Raio {
    /** Velocidade do som no ar, em metros por segundo, para a temperatura em graus Celsius. */
    fun velocidadeDoSom(temperatura: Double = 25.0) = 331.3 + 0.606 * temperatura
    fun distanciaKm(segundos: Double, temperatura: Double = 25.0) = segundos * velocidadeDoSom(temperatura) / 1000
}

object Barometro {
    const val PADRAO_NO_MAR = 1013.25

    /** Altitude em metros pela atmosfera padrão internacional. */
    fun altitude(pressao: Double, noMar: Double = PADRAO_NO_MAR) = 44330.0 * (1 - (pressao / noMar).pow(1 / 5.255))

    /** Pressão ao nível do mar que explica a leitura numa altitude conhecida: serve para calibrar. */
    fun noNivelDoMar(pressao: Double, altitude: Double) = pressao / (1 - altitude / 44330.0).pow(5.255)

    data class Leitura(val instante: Long, val pressao: Double)

    /** Queda rápida em 3 horas, em hPa, na escala do serviço de meteorologia britânico (Met Office). */
    const val QUEDA_RAPIDA = -3.6

    fun alerta(leituras: List<Leitura>): Boolean = (tendencia(leituras) ?: 0.0) <= QUEDA_RAPIDA

    /** Uma leitura por linha, "instante pressão", para guardar em texto. Linha estragada é pulada. */
    fun escrever(leituras: List<Leitura>): String = leituras.joinToString("\n") { "${it.instante} ${it.pressao}" }

    fun ler(texto: String): List<Leitura> = texto.lines().mapNotNull { linha ->
        val (instante, pressao) = linha.split(" ").takeIf { it.size == 2 } ?: return@mapNotNull null
        Leitura(instante.toLongOrNull() ?: return@mapNotNull null, pressao.toDoubleOrNull() ?: return@mapNotNull null)
    }

    /** Variação em 3 horas, em hPa, ou nulo se ainda não há 2 horas de leituras. */
    fun tendencia(leituras: List<Leitura>): Double? {
        val ultima = leituras.maxByOrNull { it.instante } ?: return null
        val janela = leituras.filter { ultima.instante - it.instante <= 3 * HORA }
        val primeira = janela.minBy { it.instante }
        val tempo = ultima.instante - primeira.instante
        if (tempo < 2 * HORA) return null
        return (ultima.pressao - primeira.pressao) * 3 * HORA / tempo
    }

    private const val HORA = 3_600_000.0
}

/** Decaimento da radiação depois de uma explosão nuclear: regra do 7-10, taxa proporcional a t elevado a -1,2. */
object Precipitacao {
    /** Fração da taxa medida [horasDaMedida] horas após a explosão que ainda resta em [horas]. */
    fun fracao(horasDaMedida: Double, horas: Double) = (horas / horasDaMedida).pow(-1.2)

    /** Horas após a explosão para a taxa cair até [fracao] da taxa da primeira hora. */
    fun horasAte(fracao: Double) = fracao.pow(-1 / 1.2)

    /** Dose acumulada entre dois momentos, em múltiplos da taxa de 1 hora. */
    fun dose(deHoras: Double, ateHoras: Double) = (deHoras.pow(-0.2) - ateHoras.pow(-0.2)) / 0.2
}

object Medidas {
    /** Altura de algo a uma distância conhecida, pelos ângulos do topo e da base (graus; base abaixo do olho é negativa). */
    fun altura(distancia: Double, topo: Double, base: Double) = distancia * (tangente(topo) - tangente(base))

    /** Distância pela altura do olho e pelo ângulo para baixo até o pé do objeto. */
    fun distancia(alturaDoOlho: Double, anguloParaBaixo: Double) = alturaDoOlho / tangente(abs(anguloParaBaixo))

    private fun tangente(graus: Double) = tan(Math.toRadians(graus))
}

enum class Grandeza { COMPRIMENTO, MASSA, VOLUME, TEMPERATURA, VELOCIDADE, PRESSAO, AREA, ENERGIA }

enum class Unidade(val grandeza: Grandeza, val simbolo: String, private val fator: Double, private val desvio: Double = 0.0) {
    MILIMETRO(Grandeza.COMPRIMENTO, "mm", 0.001), CENTIMETRO(Grandeza.COMPRIMENTO, "cm", 0.01), METRO(Grandeza.COMPRIMENTO, "m", 1.0),
    QUILOMETRO(Grandeza.COMPRIMENTO, "km", 1000.0), POLEGADA(Grandeza.COMPRIMENTO, "pol", 0.0254), PE(Grandeza.COMPRIMENTO, "pé", 0.3048),
    JARDA(Grandeza.COMPRIMENTO, "jd", 0.9144), MILHA(Grandeza.COMPRIMENTO, "mi", 1609.344), MILHA_NAUTICA(Grandeza.COMPRIMENTO, "mn", 1852.0),
    LEGUA(Grandeza.COMPRIMENTO, "légua", 6600.0),
    GRAMA(Grandeza.MASSA, "g", 0.001), QUILO(Grandeza.MASSA, "kg", 1.0), TONELADA(Grandeza.MASSA, "t", 1000.0),
    ONCA(Grandeza.MASSA, "oz", 0.028349523125), LIBRA(Grandeza.MASSA, "lb", 0.45359237), ARROBA(Grandeza.MASSA, "@", 15.0),
    MILILITRO(Grandeza.VOLUME, "mL", 0.001), LITRO(Grandeza.VOLUME, "L", 1.0), METRO_CUBICO(Grandeza.VOLUME, "m³", 1000.0),
    GALAO(Grandeza.VOLUME, "gal (EUA)", 3.785411784),
    CELSIUS(Grandeza.TEMPERATURA, "°C", 1.0), FAHRENHEIT(Grandeza.TEMPERATURA, "°F", 5.0 / 9, -32.0 * 5 / 9), KELVIN(Grandeza.TEMPERATURA, "K", 1.0, -273.15),
    METRO_POR_SEGUNDO(Grandeza.VELOCIDADE, "m/s", 1.0), QUILOMETRO_POR_HORA(Grandeza.VELOCIDADE, "km/h", 1 / 3.6),
    MILHA_POR_HORA(Grandeza.VELOCIDADE, "mph", 0.44704), NO(Grandeza.VELOCIDADE, "nó", 1852.0 / 3600),
    HECTOPASCAL(Grandeza.PRESSAO, "hPa", 100.0), QUILOPASCAL(Grandeza.PRESSAO, "kPa", 1000.0), BAR(Grandeza.PRESSAO, "bar", 100_000.0),
    PSI(Grandeza.PRESSAO, "psi", 6894.757293168), ATMOSFERA(Grandeza.PRESSAO, "atm", 101_325.0), MMHG(Grandeza.PRESSAO, "mmHg", 133.322387415),
    METRO_QUADRADO(Grandeza.AREA, "m²", 1.0), HECTARE(Grandeza.AREA, "ha", 10_000.0), QUILOMETRO_QUADRADO(Grandeza.AREA, "km²", 1_000_000.0),
    TAREFA_BAIANA(Grandeza.AREA, "tarefa (BA)", 4356.0), ALQUEIRE_PAULISTA(Grandeza.AREA, "alq. paulista", 24_200.0),
    WATT_HORA(Grandeza.ENERGIA, "Wh", 3600.0), QUILOWATT_HORA(Grandeza.ENERGIA, "kWh", 3_600_000.0), QUILOCALORIA(Grandeza.ENERGIA, "kcal", 4184.0),
    QUILOJOULE(Grandeza.ENERGIA, "kJ", 1000.0);

    fun converter(valor: Double, para: Unidade): Double {
        require(grandeza == para.grandeza) { "Não dá para converter $simbolo em ${para.simbolo}" }
        return (valor * fator + desvio - para.desvio) / para.fator
    }
}

enum class Vitima { ADULTO, CRIANCA, BEBE }

/** Marca o ritmo da RCP: 110 por minuto, contínuo ou em ciclos com pausa para respirações. */
class RitmoRcp(val comRespiracoes: Boolean, val compressoesPorCiclo: Int = 30, val respiracoes: Int = 2) {
    sealed interface Momento {
        data class Comprimir(val numero: Int) : Momento
        data class Respirar(val numero: Int) : Momento
    }

    /** O que fazer no instante dado, em milissegundos desde o começo. */
    fun em(tempo: Long): Momento {
        if (!comRespiracoes) return Momento.Comprimir((tempo / INTERVALO).toInt() + 1)
        val duracaoDasCompressoes = compressoesPorCiclo * INTERVALO
        val noCiclo = tempo.toDouble() % (duracaoDasCompressoes + respiracoes * RESPIRACAO)
        return if (noCiclo < duracaoDasCompressoes) Momento.Comprimir((noCiclo / INTERVALO).toInt() + 1)
        else Momento.Respirar(((noCiclo - duracaoDasCompressoes) / RESPIRACAO).toInt() + 1)
    }

    companion object {
        const val POR_MINUTO = 110
        const val INTERVALO = 60_000.0 / POR_MINUTO
        /** Uma respiração de 1 segundo e o tempo de o peito baixar. */
        const val RESPIRACAO = 2_000.0
        /** Segundos até trocar com outra pessoa: quem comprime cansa antes de perceber. */
        const val TROCA = 120
    }
}

/** Tempo estimado até a bateria acabar, pela queda observada. */
object Bateria {
    data class Amostra(val instante: Long, val porcento: Double)

    fun horasRestantes(amostras: List<Amostra>): Double? {
        val a = amostras.minByOrNull { it.instante } ?: return null
        val b = amostras.maxBy { it.instante }
        val gasto = a.porcento - b.porcento
        val horas = (b.instante - a.instante) / 3_600_000.0
        return if (horas < 0.5 || gasto <= 0) null else b.porcento * horas / gasto
    }
}
