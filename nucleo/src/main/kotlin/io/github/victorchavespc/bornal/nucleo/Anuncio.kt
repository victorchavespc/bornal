package io.github.victorchavespc.bornal.nucleo

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * O que um Bornal com a conversa ligada diz por Bluetooth a quem está perto: onde chamar ([canal]), o resumo do que carrega e um [numero] sorteado.
 * Nada aqui diz quem é a pessoa. Cabe em 13 bytes, o limite do anúncio que todo aparelho entende.
 */
data class Anuncio(val canal: Int, val resumo: Int, val numero: Int) {
    fun paraBytes(): ByteArray = ByteBuffer.allocate(TAMANHO).put(VERSAO).putShort(canal.toShort()).putInt(resumo).putInt(numero).array()

    companion object {
        private const val TAMANHO = 11
        private const val VERSAO: Byte = 1

        /** O resumo do malote encolhido para caber no anúncio. */
        fun resumir(malote: Long): Int = (malote xor (malote ushr 32)).toInt()

        fun ler(bytes: ByteArray?): Anuncio? {
            if (bytes == null || bytes.size < TAMANHO || bytes[0] != VERSAO) return null
            return ByteBuffer.wrap(bytes, 1, TAMANHO - 1).run { Anuncio(short.toInt() and 0xFFFF, int, int) }
        }
    }
}

/** Pedido de socorro repetido por Bluetooth, sem conexão nem resposta: qualquer Bornal por perto lê. [erro] em metros, [idade] da posição em minutos. */
data class SinalDeSocorro(val numero: Int, val bateria: Int?, val latitude: Double? = null, val longitude: Double? = null, val erro: Int? = null, val idade: Int = 0) {
    fun paraBytes(): ByteArray {
        val comPosicao = latitude != null && longitude != null
        return ByteBuffer.allocate(TAMANHO).put((VERSAO.toInt() or if (comPosicao) COM_POSICAO else 0).toByte()).put((bateria?.coerceIn(0, 100) ?: SEM_DADO).toByte())
            .tresBytes(if (latitude != null) ((latitude + 90) / 180 * MAIOR).roundToInt() else 0).tresBytes(if (longitude != null) ((longitude + 180) / 360 * MAIOR).roundToInt() else 0)
            .put((erro?.let { (it.coerceAtLeast(0) + PASSO - 1) / PASSO }?.coerceAtMost(SEM_DADO - 1) ?: SEM_DADO).toByte()).put(idade.coerceIn(0, 255).toByte())
            .tresBytes(numero and 0xFFFFFF).array()
    }

    companion object {
        const val TAMANHO = 13
        private const val VERSAO: Byte = 1
        private const val COM_POSICAO = 0x80
        private const val SEM_DADO = 255
        private const val PASSO = 5
        private const val MAIOR = 0xFFFFFF

        private fun ByteBuffer.tresBytes(n: Int) = put((n ushr 16).toByte()).put((n ushr 8).toByte()).put(n.toByte())
        private fun ByteBuffer.umByte() = get().toInt() and 255
        private fun ByteBuffer.tres() = (umByte() shl 16) or (umByte() shl 8) or umByte()

        fun ler(bytes: ByteArray?): SinalDeSocorro? {
            if (bytes == null || bytes.size < TAMANHO || bytes[0].toInt() and 0x7F != VERSAO.toInt()) return null
            return ByteBuffer.wrap(bytes).run {
                val comPosicao = umByte() and COM_POSICAO != 0
                val bateria = umByte().takeIf { it <= 100 }
                val latitude = tres().toDouble() / MAIOR * 180 - 90
                val longitude = tres().toDouble() / MAIOR * 360 - 180
                val erro = umByte().takeIf { it != SEM_DADO }?.let { it * PASSO }
                val idade = umByte()
                val numero = tres()
                if (comPosicao) SinalDeSocorro(numero, bateria, latitude, longitude, erro, idade) else SinalDeSocorro(numero, bateria)
            }
        }
    }
}

/** Diz se a pessoa está chegando perto de um sinal de rádio. A força do sinal pula muito, por isso só vale a média. */
class Aproximacao {
    enum class Distancia { MUITO_PERTO, PERTO, LONGE, MUITO_LONGE }
    enum class Rumo { CHEGANDO, AFASTANDO, IGUAL }
    data class Leitura(val forca: Double, val distancia: Distancia, val rumo: Rumo)

    private val medidas = ArrayDeque<Pair<Long, Int>>()
    private var ultimo = Rumo.IGUAL

    /** [forca] em dBm, sempre negativa. [agora] em milissegundos. */
    fun medir(forca: Int, agora: Long): Leitura {
        medidas.addLast(agora to forca.coerceIn(-120, 0))
        while (agora - medidas.first().first > JANELA * 2) medidas.removeFirst()
        val (antes, depois) = medidas.partition { agora - it.first > JANELA }
        // O meio da lista, e não a média: uma leitura absurda não muda o resultado.
        val media = depois.meio()
        if (antes.size >= POUCAS && depois.size >= POUCAS) {
            val mudou = media - antes.meio()
            ultimo = when { abs(mudou) < DEGRAU -> Rumo.IGUAL; mudou > 0 -> Rumo.CHEGANDO; else -> Rumo.AFASTANDO }
        }
        return Leitura(media, when { media > -55 -> Distancia.MUITO_PERTO; media > -70 -> Distancia.PERTO; media > -85 -> Distancia.LONGE; else -> Distancia.MUITO_LONGE }, ultimo)
    }

    private fun List<Pair<Long, Int>>.meio(): Double = map { it.second }.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2.0 }

    private companion object {
        const val JANELA = 4_000L
        const val POUCAS = 3
        const val DEGRAU = 3.0
    }
}
