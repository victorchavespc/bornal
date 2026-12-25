package io.github.victorchavespc.bornal.nucleo

import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tan

/** Lê quadros de um mapa PMTiles (versão 3). Quem desenha é o MapLibre; aqui se descobre nome de rua e se confere o arquivo. */
class Pmtiles(private val bytes: Bytes) : Closeable {
    private class Trecho(val numero: Long, val corrida: Long, val inicio: Long, val tamanho: Int)

    private val raiz: List<Trecho>
    private val folhas: Long
    private val dados: Long
    private val compactado: Boolean
    /** Verdadeiro para foto de satélite; falso para mapa desenhado na hora. */
    val ehImagem: Boolean
    val menorZoom: Int
    val maiorZoom: Int
    val oeste: Double
    val sul: Double
    val leste: Double
    val norte: Double

    init {
        val cabeca = parte(0, 127)
        val b = ByteBuffer.wrap(cabeca).order(ByteOrder.LITTLE_ENDIAN)
        if (String(cabeca, 0, 7, Charsets.US_ASCII) != "PMTiles" || cabeca[7].toInt() != 3) throw IOException("Não é um mapa PMTiles")
        folhas = b.getLong(40); dados = b.getLong(56)
        if (cabeca[97].toInt() != 2) throw IOException("Índice em formato desconhecido")
        compactado = cabeca[98].toInt() == 2; ehImagem = cabeca[99].toInt() in 2..5
        menorZoom = cabeca[100].toInt(); maiorZoom = cabeca[101].toInt()
        oeste = b.getInt(102) / 1e7; sul = b.getInt(106) / 1e7; leste = b.getInt(110) / 1e7; norte = b.getInt(114) / 1e7
        raiz = indice(b.getLong(8), b.getLong(16))
    }

    fun cobre(lugar: Lugar) = lugar.longitude in oeste..leste && lugar.latitude in sul..norte

    /** O conteúdo do quadro, já descompactado, ou nulo se o mapa não o tem. */
    fun quadro(zoom: Int, x: Int, y: Int): ByteArray? {
        val numero = numero(zoom, x, y)
        var lista = raiz
        repeat(4) {
            val achado = lista.getOrNull(lista.binarySearchBy(numero) { it.numero }.let { if (it >= 0) it else -it - 2 }) ?: return null
            if (achado.corrida > 0) {
                if (numero >= achado.numero + achado.corrida) return null
                return parte(dados + achado.inicio, achado.tamanho.toLong()).let { if (compactado) abrir(it) else it }
            }
            lista = indice(folhas + achado.inicio, achado.tamanho.toLong())
        }
        return null
    }

    /** O quadro mais detalhado do meio do mapa: se ele sai inteiro, o arquivo se deixa ler. */
    fun amostra(): ByteArray? = (maiorZoom downTo menorZoom).firstNotNullOfOrNull { zoom ->
        val lado = 1 shl zoom
        val seno = sin(Math.toRadians((sul + norte) / 2))
        quadro(zoom, (((oeste + leste) / 2 + 180) / 360 * lado).toInt().coerceIn(0, lado - 1), ((0.5 - ln((1 + seno) / (1 - seno)) / (4 * PI)) * lado).toInt().coerceIn(0, lado - 1))
    }

    override fun close() = bytes.close()

    private fun parte(inicio: Long, tamanho: Long): ByteArray {
        if (tamanho !in 0..LIMITE || inicio < 0 || inicio + tamanho > bytes.tamanho) throw IOException("Mapa incompleto")
        return ByteArray(tamanho.toInt()).also { bytes.ler(inicio, it, 0, it.size) }
    }

    private fun abrir(conteudo: ByteArray) = GZIPInputStream(ByteArrayInputStream(conteudo)).use { it.lerAte(LIMITE.toInt()) }

    private fun indice(inicio: Long, tamanho: Long): List<Trecho> {
        val p = LeitorProto(abrir(parte(inicio, tamanho)))
        val quantos = p.varint().toInt()
        if (quantos !in 0..1_000_000) throw IOException("Índice estragado")
        var numero = 0L
        val numeros = LongArray(quantos) { numero += p.varint(); numero }
        val corridas = LongArray(quantos) { p.varint() }
        val tamanhos = IntArray(quantos) { p.varint().toInt() }
        val inicios = LongArray(quantos)
        for (i in 0 until quantos) { val v = p.varint(); inicios[i] = if (v == 0L && i > 0) inicios[i - 1] + tamanhos[i - 1] else v - 1 }
        return List(quantos) { Trecho(numeros[it], corridas[it], inicios[it], tamanhos[it]) }
    }

    companion object {
        private const val LIMITE = 32L shl 20

        /** Posição do quadro na curva de Hilbert, a ordem do arquivo. */
        fun numero(zoom: Int, x: Int, y: Int): Long {
            var total = ((1L shl (2 * zoom)) - 1) / 3
            var a = x; var b = y
            var s = zoom - 1
            while (s >= 0) {
                val lado = 1 shl s
                val rx = if (a and lado > 0) 1 else 0; val ry = if (b and lado > 0) 1 else 0
                total += (lado.toLong() * lado) * ((3 * rx) xor ry)
                a = a and (lado - 1); b = b and (lado - 1)
                if (ry == 0) {
                    if (rx == 1) { a = lado - 1 - a; b = lado - 1 - b }
                    val t = a; a = b; b = t
                }
                s--
            }
            return total
        }
    }
}

/** Lê os campos de uma mensagem protobuf, o formato dos quadros vetoriais. */
internal class LeitorProto(private val b: ByteArray, private var i: Int = 0, private val fim: Int = b.size) {
    val acabou get() = i >= fim
    var campo = 0; private set
    private var forma = 0

    fun varint(): Long {
        var valor = 0L; var desloca = 0
        while (true) {
            if (i >= fim || desloca > 63) throw IOException("Dado estragado")
            val c = b[i++].toInt()
            valor = valor or ((c and 127).toLong() shl desloca)
            if (c >= 0) return valor
            desloca += 7
        }
    }

    fun proximo(): Boolean {
        if (acabou) return false
        val chave = varint().toInt()
        campo = chave ushr 3; forma = chave and 7
        return true
    }

    fun dentro(): LeitorProto {
        val tamanho = varint()
        if (forma != 2 || tamanho < 0 || tamanho > fim - i) throw IOException("Dado estragado")
        return LeitorProto(b, i, i + tamanho.toInt()).also { i += tamanho.toInt() }
    }

    fun texto() = dentro().let { String(b, it.i, it.fim - it.i, Charsets.UTF_8) }

    fun pular() {
        when (forma) { 0 -> varint(); 1 -> i += 8; 2 -> dentro(); 5 -> i += 4; else -> throw IOException("Dado estragado") }
    }
}

/** Descobre o nome da rua pelo mapa de ruas do estado: o mapa de rotas não guarda nomes. */
class NomesDeRua(private val mapa: Pmtiles) {
    private class Via(val nome: String, val linhas: List<IntArray>)
    private class Quadro(val x: Int, val y: Int, val vias: List<Via>)

    private val guardados = object : LinkedHashMap<Long, Quadro>(16, 0.75f, true) {
        override fun removeEldestEntry(velho: Map.Entry<Long, Quadro>) = size > 24
    }

    /** A rua a até [alcance] metros que segue na direção [rumo], ou a mais perto se ele não vier. */
    @Synchronized
    fun em(lugar: Lugar, rumo: Double? = null, alcance: Double = 25.0): String? {
        if (!mapa.cobre(lugar)) return null
        val escala = 1 shl ZOOM
        val px = (lugar.longitude + 180) / 360 * escala
        val py = (1 - asinh(tan(Math.toRadians(lugar.latitude))) / PI) / 2 * escala
        val quadro = runCatching { ler(floor(px).toInt(), floor(py).toInt()) }.getOrNull() ?: return null
        val x = (px - quadro.x) * LADO; val y = (py - quadro.y) * LADO
        val metrosPorPonto = 40_075_016.7 * kotlin.math.cos(Math.toRadians(lugar.latitude)) / escala / LADO
        var melhor: String? = null; var nota = alcance
        for (via in quadro.vias) for (linha in via.linhas) for (k in 0 until linha.size / 2 - 1) {
            val ax = linha[2 * k] - x; val ay = linha[2 * k + 1] - y; val dx = linha[2 * k + 2] - x - ax; val dy = linha[2 * k + 3] - y - ay
            val q = dx * dx + dy * dy
            val t = if (q == 0.0) 0.0 else (-(ax * dx + ay * dy) / q).coerceIn(0.0, 1.0)
            var distancia = kotlin.math.hypot(ax + dx * t, ay + dy * t) * metrosPorPonto
            if (distancia > alcance) continue
            if (rumo != null) {
                // A transversal passa mais perto da esquina que a própria rua: a direção desempata.
                val desvio = kotlin.math.abs(viradaEntre(rumo, Math.toDegrees(kotlin.math.atan2(dx, -dy)))).let { minOf(it, 180 - it) }
                distancia += desvio / 90 * alcance
            }
            if (distancia < nota) { nota = distancia; melhor = via.nome }
        }
        return melhor
    }

    private fun ler(x: Int, y: Int): Quadro = guardados.getOrPut(Pmtiles.numero(ZOOM, x, y)) {
        val vias = mutableListOf<Via>()
        val p = LeitorProto(mapa.quadro(ZOOM, x, y) ?: ByteArray(0))
        while (p.proximo()) if (p.campo == 3) vias += camada(p.dentro()) else p.pular()
        Quadro(x, y, vias)
    }

    private fun camada(p: LeitorProto): List<Via> {
        var nome = ""; var lado = LADO
        val desenhos = mutableListOf<LeitorProto>(); val chaves = mutableListOf<String>(); val valores = mutableListOf<String?>()
        while (p.proximo()) when (p.campo) {
            1 -> nome = p.texto()
            2 -> desenhos += p.dentro()
            3 -> chaves += p.texto()
            4 -> valores += p.dentro().let { v -> var texto: String? = null; while (v.proximo()) if (v.campo == 1) texto = v.texto() else v.pular(); texto }
            5 -> lado = p.varint().toInt()
            else -> p.pular()
        }
        if (nome != "roads") return emptyList()
        val chaveDoNome = chaves.indexOf("name")
        return desenhos.mapNotNull { d ->
            var texto: String? = null; var linhas = emptyList<IntArray>()
            while (d.proximo()) when (d.campo) {
                2 -> { val t = d.dentro(); while (!t.acabou) { val chave = t.varint().toInt(); val valor = t.varint().toInt(); if (chave == chaveDoNome) texto = valores.getOrNull(valor) } }
                4 -> linhas = geometria(d.dentro(), lado)
                else -> d.pular()
            }
            texto?.takeIf { it.isNotBlank() }?.let { Via(it, linhas) }
        }
    }

    private fun geometria(p: LeitorProto, lado: Int): List<IntArray> {
        val linhas = mutableListOf<IntArray>(); var pontos = mutableListOf<Int>()
        var x = 0; var y = 0
        while (!p.acabou) {
            val ordem = p.varint().toInt(); val vezes = ordem ushr 3
            if (ordem and 7 == 7) continue
            repeat(vezes) {
                if (ordem and 7 == 1) { if (pontos.size > 2) linhas += pontos.toIntArray(); pontos = mutableListOf() }
                x += zigue(p.varint()); y += zigue(p.varint())
                pontos += x * LADO / lado; pontos += y * LADO / lado
            }
        }
        if (pontos.size > 2) linhas += pontos.toIntArray()
        return linhas
    }

    private fun zigue(v: Long) = ((v ushr 1) xor -(v and 1)).toInt()

    private companion object { const val ZOOM = 14; const val LADO = 4096 }
}
