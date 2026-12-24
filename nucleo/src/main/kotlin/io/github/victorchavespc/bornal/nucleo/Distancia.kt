package io.github.victorchavespc.bornal.nucleo

import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val DIAMETRO = 12_742_017.6

/** Metros em linha reta até [outro]. */
fun Lugar.metrosAte(outro: Lugar): Double {
    val a = Math.toRadians(latitude); val b = Math.toRadians(outro.latitude)
    val s1 = sin((b - a) / 2); val s2 = sin(Math.toRadians(outro.longitude - longitude) / 2)
    return DIAMETRO * asin(sqrt((s1 * s1 + cos(a) * cos(b) * s2 * s2).coerceIn(0.0, 1.0)))
}

/** Direção até [outro], em graus a partir do norte verdadeiro. */
fun Lugar.rumoAte(outro: Lugar): Double {
    val a = Math.toRadians(latitude); val b = Math.toRadians(outro.latitude); val dl = Math.toRadians(outro.longitude - longitude)
    return (Math.toDegrees(atan2(sin(dl) * cos(b), cos(a) * sin(b) - sin(a) * cos(b) * cos(dl))) + 360) % 360
}

/** Onde fica o ponto a [metros] daqui, na direção [rumo]. */
fun Lugar.aFrente(metros: Double, rumo: Double): Lugar {
    val d = metros / (DIAMETRO / 2); val a = Math.toRadians(latitude); val r = Math.toRadians(rumo)
    val b = asin(sin(a) * cos(d) + cos(a) * sin(d) * cos(r))
    val l = Math.toRadians(longitude) + atan2(sin(r) * sin(d) * cos(a), cos(d) - sin(a) * sin(b))
    return Lugar(Math.toDegrees(b), (Math.toDegrees(l) + 540) % 360 - 180)
}

/** O ponto de um trecho mais perto de um lugar: [parte] vai de 0 (começo) a 1 (fim). Para trechos de até uns 50 km. */
class NoTrecho(val metros: Double, val parte: Double, val lugar: Lugar)

fun Lugar.noTrecho(de: Lugar, ate: Lugar): NoTrecho {
    val porGrau = Math.toRadians(DIAMETRO / 2); val aperto = porGrau * cos(Math.toRadians(latitude))
    val ax = (de.longitude - longitude) * aperto; val ay = (de.latitude - latitude) * porGrau
    val bx = (ate.longitude - longitude) * aperto; val by = (ate.latitude - latitude) * porGrau
    val quadrado = (bx - ax) * (bx - ax) + (by - ay) * (by - ay)
    val parte = if (quadrado == 0.0) 0.0 else (-(ax * (bx - ax) + ay * (by - ay)) / quadrado).coerceIn(0.0, 1.0)
    val lugar = Lugar(de.latitude + (ate.latitude - de.latitude) * parte, de.longitude + (ate.longitude - de.longitude) * parte)
    return NoTrecho(hypot(ax + (bx - ax) * parte, ay + (by - ay) * parte), parte, lugar)
}

/** Diferença entre duas direções, de -180 a 180: negativa quando [para] está à esquerda. */
fun viradaEntre(de: Double, para: Double): Double = ((para - de) % 360 + 540) % 360 - 180

/** "350 m", "2,4 km", "38 km": só a precisão que serve para decidir. */
fun distanciaLegivel(metros: Double): String {
    val brasil = Locale.forLanguageTag("pt-BR")
    return when {
        metros < 100 -> "${(metros / 5).roundToInt() * 5} m"
        metros < 995 -> "${(metros / 10).roundToInt() * 10} m"
        metros < 9_950 -> String.format(brasil, "%.1f km", metros / 1_000)
        else -> String.format(brasil, "%,.0f km", metros / 1_000)
    }
}

/** Entende o que a pessoa digita ou cola como posição. Nulo quando o texto não é uma coordenada. */
object LeituraDeLugar {
    private val DECIMAL = Regex("""([+-]?\d{1,2}(?:\.\d+)?)°?\s*[,;\s]\s*([+-]?\d{1,3}(?:\.\d+)?)°?""")
    private val COM_VIRGULA = Regex("""([+-]?\d{1,2},\d+)°?\s*[;,\s]\s*([+-]?\d{1,3},\d+)°?""")
    private val GEO = Regex("""geo:([+-]?\d{1,2}(?:\.\d+)?),([+-]?\d{1,3}(?:\.\d+)?)(?:[,;?].*)?""")
    private val NA_PAGINA = Regex("""https?://\S*?(?:[@=/]|%3D)([+-]?\d{1,2}\.\d{3,}),(?:%20)?([+-]?\d{1,3}\.\d{3,}).*""")
    private const val PARTE = """(\d{1,3})\s*[°º]\s*(?:(\d{1,2}(?:[.,]\d+)?)\s*['’′]\s*)?(?:(\d{1,2}(?:[.,]\d+)?)\s*(?:["”″]|'')\s*)?"""
    private val GRAUS = Regex("""$PARTE([NS])\s*[,;]?\s*$PARTE([LEOW])""")
    private val UTM = Regex("""(\d{1,2})\s*([C-HJ-NP-X])\s+(\d{6})(?:\s*m?\s*E)?[\s,]+(\d{1,7})(?:\s*m?\s*N)?""")

    fun ler(digitado: String): Lugar? {
        val texto = digitado.trim()
        val grande = texto.uppercase(Locale.ROOT)
        return runCatching {
            (GEO.matchEntire(texto) ?: DECIMAL.matchEntire(texto) ?: NA_PAGINA.matchEntire(texto))?.let { Lugar(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
                ?: COM_VIRGULA.matchEntire(texto)?.let { Lugar(it.groupValues[1].numero(), it.groupValues[2].numero()) }
                ?: GRAUS.matchEntire(grande)?.groupValues?.let { g -> Lugar(graus(g, 1, g[4] == "S"), graus(g, 5, g[8] in "OW")) }
                ?: UTM.matchEntire(grande)?.groupValues?.let { g -> deUtm(g[1].toInt(), g[2][0], g[3].toDouble(), g[4].toDouble()) }
        }.getOrNull()
    }

    private fun String.numero() = replace(',', '.').toDouble()

    private fun graus(g: List<String>, inicio: Int, negativo: Boolean): Double {
        val minutos = g[inicio + 1].ifEmpty { "0" }.numero(); val segundos = g[inicio + 2].ifEmpty { "0" }.numero()
        require(minutos < 60 && segundos < 60)
        return (g[inicio].toDouble() + minutos / 60 + segundos / 3600) * if (negativo) -1 else 1
    }

    /** O contrário de [Lugar.utm]: chega perto por contas e acerta o resto por tentativa, até menos de 1 m. */
    private fun deUtm(fuso: Int, faixa: Char, leste: Double, norte: Double): Lugar? {
        if (fuso !in 1..60) return null
        val sul = faixa < 'N'
        var ponto = Lugar((if (sul) norte - 10_000_000 else norte) / 110_600, (fuso * 6 - 183).toDouble())
        repeat(30) {
            val (l, n) = ponto.metrosUtm(fuso) ?: return null
            val dn = norte - (n + if (sul && ponto.latitude >= 0) 10_000_000 else 0) + if (!sul && ponto.latitude < 0) 10_000_000 else 0
            ponto = Lugar(ponto.latitude + dn / 110_600, ponto.longitude + (leste - l) / (111_320 * cos(Math.toRadians(ponto.latitude))))
        }
        return ponto
    }
}
