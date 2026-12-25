package io.github.victorchavespc.bornal.nucleo

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Direção no céu: azimute a partir do norte verdadeiro, no sentido do relógio, e altura acima do horizonte. */
data class Posicao(val azimute: Double, val altura: Double)

data class DiaSolar(
    /** Instantes em milissegundos desde 1970; nulos quando o sol não nasce ou não se põe naquele dia. */
    val nascer: Long?, val por: Long?, val meioDia: Long, val crepusculoInicio: Long?, val crepusculoFim: Long?,
)

/**
 * Sol e lua com fórmulas de baixa precisão do Astronomical Almanac e de Jean Meeus (Astronomical Algorithms).
 * Erro típico: menos de 0,02 grau no sol e 0,3 grau na lua, bem abaixo do que se percebe a olho nu.
 */
object Ceu {
    private const val DIA = 86_400_000.0
    private const val HORIZONTE = -0.833
    private const val CREPUSCULO_CIVIL = -6.0

    private fun rad(graus: Double) = graus * PI / 180
    private fun graus(rad: Double) = rad * 180 / PI
    private fun volta(graus: Double) = ((graus % 360) + 360) % 360
    private fun diasJ2000(instante: Long) = instante / DIA + 2440587.5 - 2451545.0

    private class Equatorial(val ascensao: Double, val declinacao: Double)

    private fun paraEquatorial(longitude: Double, latitude: Double, d: Double): Equatorial {
        val e = rad(23.439 - 0.0000004 * d)
        val l = rad(longitude); val b = rad(latitude)
        val ascensao = atan2(sin(l) * cos(e) - tan(b) * sin(e), cos(l))
        return Equatorial(volta(graus(ascensao)), graus(asin(sin(b) * cos(e) + cos(b) * sin(e) * sin(l))))
    }

    private fun longitudeDoSol(d: Double): Double {
        val g = rad(volta(357.529 + 0.98560028 * d))
        return volta(volta(280.459 + 0.98564736 * d) + 1.915 * sin(g) + 0.020 * sin(2 * g))
    }

    private fun longitudeELatitudeDaLua(d: Double): Pair<Double, Double> {
        val l = 218.316 + 13.176396 * d
        val m = rad(134.963 + 13.064993 * d)
        val f = rad(93.272 + 13.229350 * d)
        val elongacao = rad(297.850 + 12.190749 * d)
        val ms = rad(357.529 + 0.98560028 * d)
        val longitude = l + 6.289 * sin(m) + 1.274 * sin(2 * elongacao - m) + 0.658 * sin(2 * elongacao) + 0.214 * sin(2 * m) - 0.186 * sin(ms) - 0.114 * sin(2 * f)
        val latitude = 5.128 * sin(f) + 0.281 * sin(m + f) + 0.278 * sin(m - f) + 0.173 * sin(2 * elongacao - f)
        return volta(longitude) to latitude
    }

    private fun noHorizonte(astro: Equatorial, d: Double, latitude: Double, longitude: Double): Posicao {
        val sideral = volta(280.46061837 + 360.98564736629 * d + longitude)
        val h = rad(volta(sideral - astro.ascensao))
        val fi = rad(latitude); val dec = rad(astro.declinacao)
        val altura = asin(sin(fi) * sin(dec) + cos(fi) * cos(dec) * cos(h))
        val azimute = atan2(-cos(dec) * sin(h), sin(dec) * cos(fi) - cos(dec) * cos(h) * sin(fi))
        return Posicao(volta(graus(azimute)), graus(altura))
    }

    /** Posição de um ponto fixo do céu, com ascensão reta e declinação em graus (J2000). */
    fun estrela(ascensao: Double, declinacao: Double, instante: Long, latitude: Double, longitude: Double): Posicao =
        noHorizonte(Equatorial(ascensao, declinacao), diasJ2000(instante), latitude, longitude)

    fun planeta(planeta: Planeta, instante: Long, latitude: Double, longitude: Double): Posicao {
        val d = diasJ2000(instante)
        val (lon, lat) = planeta.vistoDaTerra(d / 36525)
        return noHorizonte(paraEquatorial(lon, lat, d), d, latitude, longitude)
    }

    fun sol(instante: Long, latitude: Double, longitude: Double): Posicao {
        val d = diasJ2000(instante)
        return noHorizonte(paraEquatorial(longitudeDoSol(d), 0.0, d), d, latitude, longitude)
    }

    fun lua(instante: Long, latitude: Double, longitude: Double): Posicao {
        val d = diasJ2000(instante)
        val (lon, lat) = longitudeELatitudeDaLua(d)
        val geocentrica = noHorizonte(paraEquatorial(lon, lat, d), d, latitude, longitude)
        // Paralaxe: vista da superfície, a lua aparece até um grau mais baixa.
        return geocentrica.copy(altura = geocentrica.altura - 0.95 * cos(rad(geocentrica.altura)))
    }

    /** Fração iluminada da lua, de 0 (nova) a 1 (cheia), e se está crescendo. */
    fun fase(instante: Long): Pair<Double, Boolean> {
        val d = diasJ2000(instante)
        val (lon, lat) = longitudeELatitudeDaLua(d)
        val diferenca = volta(lon - longitudeDoSol(d))
        val elongacao = acos(cos(rad(diferenca)) * cos(rad(lat)))
        return (1 - cos(elongacao)) / 2 to (diferenca < 180)
    }

    /** Nascer e pôr do sol do dia local que contém [instante]; [fuso] é a diferença para UTC em milissegundos. */
    fun dia(instante: Long, latitude: Double, longitude: Double, fuso: Long): DiaSolar {
        val inicio = floor((instante + fuso) / DIA).toLong() * DIA.toLong() - fuso
        // Meio-dia solar: varre de 10 em 10 minutos e refina.
        var melhor = inicio
        for (t in inicio until inicio + DIA.toLong() step 600_000) if (sol(t, latitude, longitude).altura > sol(melhor, latitude, longitude).altura) melhor = t
        var a = melhor - 600_000; var b = melhor + 600_000
        repeat(30) {
            val m1 = a + (b - a) / 3; val m2 = b - (b - a) / 3
            if (sol(m1, latitude, longitude).altura < sol(m2, latitude, longitude).altura) a = m1 else b = m2
        }
        val meioDia = (a + b) / 2
        val meiaVolta = (DIA / 2).toLong()
        return DiaSolar(
            nascer = cruzar(meioDia - meiaVolta, meioDia, HORIZONTE, latitude, longitude),
            por = cruzar(meioDia + meiaVolta, meioDia, HORIZONTE, latitude, longitude),
            meioDia = meioDia,
            crepusculoInicio = cruzar(meioDia - meiaVolta, meioDia, CREPUSCULO_CIVIL, latitude, longitude),
            crepusculoFim = cruzar(meioDia + meiaVolta, meioDia, CREPUSCULO_CIVIL, latitude, longitude),
        )
    }

    /** Quando começa a clarear, se agora está escuro. Depois do anoitecer, vale o amanhecer do dia seguinte. */
    fun quandoClareia(instante: Long, latitude: Double, longitude: Double, fuso: Long): Long? {
        if (sol(instante, latitude, longitude).altura > CREPUSCULO_CIVIL) return null
        return (0..1L).firstNotNullOfOrNull { dias -> dia(instante + dias * DIA.toLong(), latitude, longitude, fuso).crepusculoInicio?.takeIf { it > instante } }
    }

    /** Acha o instante em que o sol cruza [altura], entre a noite e o meio-dia. */
    private fun cruzar(noite: Long, meioDia: Long, altura: Double, latitude: Double, longitude: Double): Long? {
        if (sol(noite, latitude, longitude).altura > altura || sol(meioDia, latitude, longitude).altura < altura) return null
        var baixo = noite; var alto = meioDia
        repeat(40) {
            val meio = (baixo + alto) / 2
            if (sol(meio, latitude, longitude).altura < altura) baixo = meio else alto = meio
        }
        return (baixo + alto) / 2
    }
}

/** Planetas visíveis a olho nu, pelos elementos orbitais aproximados do JPL, válidos de 1800 a 2050. */
enum class Planeta(private vararg val e: Double) {
    MERCURIO(0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081),
    VENUS(0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418),
    MARTE(1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131, -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343),
    JUPITER(5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714, 34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106),
    SATURNO(9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609, 49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794);

    /** Longitude e latitude eclípticas, em graus, vistas da Terra em [t] séculos desde o ano 2000. */
    internal fun vistoDaTerra(t: Double): Pair<Double, Double> {
        val (x, y, z) = lugar(e, t)
        val (tx, ty, tz) = lugar(TERRA, t)
        val dx = x - tx; val dy = y - ty; val dz = z - tz
        return Math.toDegrees(atan2(dy, dx)) to Math.toDegrees(atan2(dz, Math.hypot(dx, dy)))
    }

    private companion object {
        val TERRA = doubleArrayOf(1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668, 100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0)

        fun lugar(e: DoubleArray, t: Double): Triple<Double, Double, Double> {
            fun em(i: Int) = e[2 * i] + e[2 * i + 1] * t
            val a = em(0); val ex = em(1)
            val inclinacao = Math.toRadians(em(2)); val no = Math.toRadians(em(5)); val periastro = Math.toRadians(em(4)) - no
            val media = Math.toRadians((em(3) - em(4)) % 360)
            var excentrica = media + ex * sin(media)
            repeat(8) { excentrica -= (excentrica - ex * sin(excentrica) - media) / (1 - ex * cos(excentrica)) }
            val px = a * (cos(excentrica) - ex); val py = a * Math.sqrt(1 - ex * ex) * sin(excentrica)
            val cw = cos(periastro); val sw = sin(periastro); val co = cos(no); val so = sin(no); val ci = cos(inclinacao); val si = sin(inclinacao)
            return Triple(
                (cw * co - sw * so * ci) * px + (-sw * co - cw * so * ci) * py,
                (cw * so + sw * co * ci) * px + (-sw * so + cw * co * ci) * py,
                sw * si * px + cw * si * py,
            )
        }
    }
}

/** Estrelas e constelações que vão dentro do APK. */
class CartaDoCeu(val estrelas: List<Estrela>, val constelacoes: List<Constelacao>) {
    class Estrela(val ascensao: Double, val declinacao: Double, val grandeza: Double, val nome: String?)
    /** Cada traço é uma sequência de pontos (ascensão, declinação). */
    class Constelacao(val nome: String, val tracos: List<List<Pair<Double, Double>>>)

    companion object {
        fun ler(texto: String): CartaDoCeu {
            val estrelas = mutableListOf<Estrela>()
            val constelacoes = mutableListOf<Pair<String, MutableList<List<Pair<Double, Double>>>>>()
            texto.lineSequence().forEach { linha ->
                when (linha.take(2)) {
                    "e " -> linha.split(" ", limit = 5).let { estrelas += Estrela(it[1].toDouble(), it[2].toDouble(), it[3].toDouble(), it.getOrNull(4)) }
                    "c " -> constelacoes += linha.drop(2) to mutableListOf()
                    "t " -> constelacoes.last().second += linha.drop(2).split(" ").map { ponto -> ponto.split(",").let { it[0].toDouble() to it[1].toDouble() } }
                }
            }
            return CartaDoCeu(estrelas, constelacoes.map { (nome, tracos) -> Constelacao(nome, tracos) })
        }
    }
}
