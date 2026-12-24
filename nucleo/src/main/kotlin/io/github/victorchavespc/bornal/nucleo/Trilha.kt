package io.github.victorchavespc.bornal.nucleo

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** [quando] em milissegundos desde 1970, zero se o arquivo não informa. */
data class PontoDeTrilha(val lugar: Lugar, val altitude: Double? = null, val quando: Long = 0)

/** Caminho percorrido, em partes: uma pausa abre outra. */
class Trilha(val partes: List<List<PontoDeTrilha>>) {
    val metros by lazy { partes.sumOf { parte -> parte.zipWithNext().sumOf { (a, b) -> a.lugar.metrosAte(b.lugar) } } }
    val milissegundos by lazy { partes.sumOf { parte -> if (parte.size < 2) 0 else (parte.last().quando - parte.first().quando).coerceAtLeast(0) } }

    /** Soma das subidas, sem contar o tremor do GPS: só vale a que passa de 8 m. */
    val subida by lazy {
        partes.sumOf { parte ->
            var fundo = Double.NaN; var soma = 0.0
            for (altitude in parte.mapNotNull { it.altitude }) when {
                fundo.isNaN() || altitude < fundo -> fundo = altitude
                altitude - fundo >= 8 -> { soma += altitude - fundo; fundo = altitude }
            }
            soma
        }
    }
    val vazia get() = partes.all { it.isEmpty() }

    /** Texto curto para guardar: cada número é a diferença para o anterior. */
    fun compactar(): String = partes.filter { it.isNotEmpty() }.joinToString("\n") { parte ->
        var lat = 0L; var lon = 0L; var alt = 0; var quando = 0L
        parte.joinToString(" ") { p ->
            val a = (p.lugar.latitude * 1e6).roundToLong(); val o = (p.lugar.longitude * 1e6).roundToLong(); val t = p.quando / 1000; val h = p.altitude?.roundToInt()
            listOf(a - lat, o - lon, t - quando, h?.let { it - alt } ?: "").joinToString(",").also { lat = a; lon = o; quando = t; if (h != null) alt = h }
        }
    }

    companion object {
        fun abrir(texto: String): Trilha = Trilha(texto.lines().filter { it.isNotBlank() }.map { linha ->
            var lat = 0L; var lon = 0L; var alt = 0; var quando = 0L
            linha.split(' ').map { p ->
                val c = p.split(',')
                lat += c[0].toLong(); lon += c[1].toLong(); quando += c[2].toLong()
                val altitude = c[3].toIntOrNull()?.let { alt += it; alt.toDouble() }
                PontoDeTrilha(Lugar(lat / 1e6, lon / 1e6), altitude, quando * 1000)
            }
        })
    }
}

/** Escolhe os pontos do GPS que valem a pena guardar. */
class Gravacao(inicio: Trilha = Trilha(emptyList())) {
    private val partes = inicio.partes.map { it.toMutableList() }.toMutableList()
    private var emPausa = true
    val trilha get() = Trilha(partes.map { it.toList() })

    fun pausar() { emPausa = true }

    /** Verdadeiro quando o ponto entrou. */
    fun chegou(lugar: Lugar, altitude: Double?, precisao: Double, quando: Long): Boolean {
        if (precisao > 35) return false
        val ultimo = if (emPausa) null else partes.lastOrNull()?.lastOrNull()
        if (ultimo != null && ultimo.lugar.metrosAte(lugar) < maxOf(5.0, precisao / 2)) return false
        if (emPausa) { partes += mutableListOf<PontoDeTrilha>(); emPausa = false }
        partes.last() += PontoDeTrilha(lugar, altitude, quando)
        // Dias de gravação: tira um ponto sim, um não, da parte mais longa.
        if (partes.sumOf { it.size } > MAXIMO) partes.maxBy { it.size }.let { maior -> val fim = maior.last(); val fica = maior.filterIndexed { i, _ -> i % 2 == 0 }; maior.clear(); maior += fica; if (maior.last() != fim) maior += fim }
        return true
    }

    private companion object { const val MAXIMO = 40_000 }
}

data class PontoMarcado(val nome: String, val lugar: Lugar, val nota: String = "")

/** Arquivo GPX: o formato que qualquer aplicativo de mapa ou aparelho de GPS entende. */
class Gpx(val pontos: List<PontoMarcado> = emptyList(), val trilhas: List<Pair<String, Trilha>> = emptyList()) {
    fun paraTexto(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Bornal\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (p in pontos) append("<wpt ${posicao(p.lugar)}><name>${p.nome.limpo()}</name>${if (p.nota.isBlank()) "" else "<desc>${p.nota.limpo()}</desc>"}</wpt>\n")
        for ((nome, trilha) in trilhas) {
            append("<trk><name>${nome.limpo()}</name>\n")
            for (parte in trilha.partes) {
                append("<trkseg>\n")
                for (p in parte) {
                    append("<trkpt ${posicao(p.lugar)}>")
                    p.altitude?.let { append("<ele>${String.format(Locale.ROOT, "%.0f", it)}</ele>") }
                    if (p.quando > 0) append("<time>${Instant.ofEpochMilli(p.quando / 1000 * 1000)}</time>")
                    append("</trkpt>\n")
                }
                append("</trkseg>\n")
            }
            append("</trk>\n")
        }
        append("</gpx>\n")
    }

    private fun posicao(l: Lugar) = String.format(Locale.ROOT, "lat=\"%.6f\" lon=\"%.6f\"", l.latitude, l.longitude)

    private fun String.limpo() = filterNot { it.isISOControl() && it != '\n' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    companion object {
        private const val MAXIMO = 500_000

        /** Aceita pontos, trilhas e rotas. O arquivo vem de fora: posição inválida é pulada e entidade externa não abre. */
        fun ler(entrada: InputStream): Gpx {
            val fabrica = SAXParserFactory.newInstance()
            for (recurso in listOf("http://xml.org/sax/features/external-general-entities", "http://xml.org/sax/features/external-parameter-entities")) runCatching { fabrica.setFeature(recurso, false) }
            runCatching { fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            val pontos = mutableListOf<PontoMarcado>(); val trilhas = mutableListOf<Pair<String, Trilha>>()
            var achouGpx = false; var total = 0
            try {
                fabrica.newSAXParser().parse(InputSource(entrada), object : DefaultHandler() {
                    private val texto = StringBuilder()
                    private var lugar: Lugar? = null; private var altitude: Double? = null; private var quando = 0L; private var nome = ""; private var nota = ""; private var nomeDaTrilha = ""
                    private var partes = mutableListOf<MutableList<PontoDeTrilha>>()

                    override fun startElement(uri: String?, local: String?, qName: String, a: Attributes) {
                        texto.setLength(0)
                        when (qName.substringAfter(':')) {
                            "gpx" -> achouGpx = true
                            "trk", "rte" -> { partes = mutableListOf(); nomeDaTrilha = ""; if (qName.endsWith("rte")) partes += mutableListOf<PontoDeTrilha>() }
                            "trkseg" -> partes += mutableListOf<PontoDeTrilha>()
                            "wpt", "trkpt", "rtept" -> {
                                if (++total > MAXIMO) throw IOException("Pontos demais")
                                lugar = runCatching { Lugar(a.getValue("lat").toDouble(), a.getValue("lon").toDouble()) }.getOrNull()
                                altitude = null; quando = 0; nome = ""; nota = ""
                            }
                        }
                    }

                    override fun characters(letras: CharArray, inicio: Int, quantas: Int) { if (texto.length < 10_000) texto.append(letras, inicio, quantas) }

                    override fun endElement(uri: String?, local: String?, qName: String) {
                        val valor = texto.toString().trim(); texto.setLength(0)
                        when (qName.substringAfter(':')) {
                            "name" -> if (lugar != null) nome = valor else nomeDaTrilha = valor
                            "desc", "cmt" -> if (nota.isEmpty()) nota = valor
                            "ele" -> altitude = valor.toDoubleOrNull()?.takeIf { it in -500.0..9_000.0 }
                            "time" -> quando = runCatching { Instant.parse(valor).toEpochMilli() }.getOrDefault(0)
                            "wpt" -> { lugar?.let { pontos += PontoMarcado(nome, it, nota) }; lugar = null }
                            "trkpt", "rtept" -> { lugar?.let { if (partes.isEmpty()) partes += mutableListOf<PontoDeTrilha>(); partes.last() += PontoDeTrilha(it, altitude, quando) }; lugar = null }
                            "trk", "rte" -> partes.filter { it.isNotEmpty() }.let { if (it.isNotEmpty()) trilhas += nomeDaTrilha to Trilha(it) }
                        }
                    }

                    override fun resolveEntity(publico: String?, sistema: String?) = InputSource(java.io.StringReader(""))
                })
            } catch (erro: org.xml.sax.SAXException) {
                throw IOException("GPX ilegível", erro)
            }
            if (!achouGpx) throw IOException("Não é um arquivo GPX")
            return Gpx(pontos, trilhas)
        }
    }
}
