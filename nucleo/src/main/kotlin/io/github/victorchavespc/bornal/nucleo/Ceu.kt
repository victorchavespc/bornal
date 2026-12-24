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
    val nascer: Long?, val por: Long?, val meioDia: Long, val crepusculoFim: Long?,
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
            crepusculoFim = cruzar(meioDia + meiaVolta, meioDia, CREPUSCULO_CIVIL, latitude, longitude),
        )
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
