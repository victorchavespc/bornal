package io.github.victorchavespc.bornal.nucleo

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Um ponto na Terra, em graus (WGS 84, que na prática coincide com o SIRGAS 2000 usado no Brasil). */
data class Lugar(val latitude: Double, val longitude: Double) {
    init { require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Coordenada fora da Terra" } }

    /** "-12,97140, -38,50140" seria ambíguo com vírgula: aqui o decimal é ponto, como nos mapas da internet. */
    fun decimal(): String = String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)

    fun grausMinutosSegundos(): String = gms(latitude, "N", "S") + " " + gms(longitude, "L", "O")

    /** Coordenada UTM (metros sem arredondar para cima, como nas cartas), usada em cartas topográficas e por equipes de resgate: "24L 554111 8566002". */
    fun utm(): String? {
        if (latitude !in -80.0..84.0) return null
        val fuso = (floor((longitude + 180) / 6).toInt() + 1).coerceAtMost(60)
        val faixa = "CDEFGHJKLMNPQRSTUVWXX"[floor((latitude + 80) / 8).toInt()]
        val (leste, norte) = metrosUtm(fuso) ?: return null
        return "$fuso$faixa ${leste.toLong()} ${norte.toLong()}"
    }

    /** Leste e norte, em metros, no [fuso] pedido. */
    internal fun metrosUtm(fuso: Int): Pair<Double, Double>? {
        if (latitude !in -80.0..84.0) return null
        val a = 6378137.0; val f = 1 / 298.257223563; val k0 = 0.9996
        val e2 = f * (2 - f); val el2 = e2 / (1 - e2)
        val fi = Math.toRadians(latitude); val dl = Math.toRadians(longitude - (fuso * 6 - 183))
        val n = a / sqrt(1 - e2 * sin(fi) * sin(fi)); val t = tan(fi) * tan(fi); val c = el2 * cos(fi) * cos(fi); val aa = cos(fi) * dl
        val m = a * ((1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256) * fi - (3 * e2 / 8 + 3 * e2 * e2 / 32 + 45 * e2 * e2 * e2 / 1024) * sin(2 * fi) +
            (15 * e2 * e2 / 256 + 45 * e2 * e2 * e2 / 1024) * sin(4 * fi) - 35 * e2 * e2 * e2 / 3072 * sin(6 * fi))
        val a2 = aa * aa
        val leste = k0 * n * (aa + (1 - t + c) * a2 * aa / 6 + (5 - 18 * t + t * t + 72 * c - 58 * el2) * a2 * a2 * aa / 120) + 500_000
        val norte = k0 * (m + n * tan(fi) * (a2 / 2 + (5 - t + 9 * c + 4 * c * c) * a2 * a2 / 24 + (61 - 58 * t + t * t + 600 * c - 330 * el2) * a2 * a2 * a2 / 720)) +
            if (latitude < 0) 10_000_000 else 0
        return leste to norte
    }

    private fun gms(valor: Double, positivo: String, negativo: String): String {
        val decimos = (abs(valor) * 36_000).roundToLong()
        return String.format(Locale.forLanguageTag("pt-BR"), "%d°%02d'%04.1f\"%s", decimos / 36_000, decimos / 600 % 60, decimos % 600 / 10.0, if (valor < 0) negativo else positivo)
    }
}

/** Para calcular sol e céu sem GPS: basta o estado, o erro é de poucos minutos. */
enum class Capital(val nome: String, latitude: Double, longitude: Double) {
    ARACAJU("Aracaju", -10.91, -37.07), BELEM("Belém", -1.46, -48.50), BELO_HORIZONTE("Belo Horizonte", -19.92, -43.94), BOA_VISTA("Boa Vista", 2.82, -60.67),
    BRASILIA("Brasília", -15.79, -47.88), CAMPO_GRANDE("Campo Grande", -20.44, -54.65), CUIABA("Cuiabá", -15.60, -56.10), CURITIBA("Curitiba", -25.43, -49.27),
    FLORIANOPOLIS("Florianópolis", -27.60, -48.55), FORTALEZA("Fortaleza", -3.72, -38.54), GOIANIA("Goiânia", -16.68, -49.25), JOAO_PESSOA("João Pessoa", -7.12, -34.86),
    MACAPA("Macapá", 0.03, -51.07), MACEIO("Maceió", -9.67, -35.74), MANAUS("Manaus", -3.10, -60.02), NATAL("Natal", -5.79, -35.21), PALMAS("Palmas", -10.18, -48.33),
    PORTO_ALEGRE("Porto Alegre", -30.03, -51.23), PORTO_VELHO("Porto Velho", -8.76, -63.90), RECIFE("Recife", -8.05, -34.88), RIO_BRANCO("Rio Branco", -9.97, -67.81),
    RIO_DE_JANEIRO("Rio de Janeiro", -22.91, -43.17), SALVADOR("Salvador", -12.97, -38.50), SAO_LUIS("São Luís", -2.53, -44.30), SAO_PAULO("São Paulo", -23.55, -46.63),
    TERESINA("Teresina", -5.09, -42.80), VITORIA("Vitória", -20.32, -40.34);

    val lugar = Lugar(latitude, longitude)
}
