package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Para conferir ditado: ler o som e contar palavra trocada, perdida ou inventada. */
object Falas {
    /** WAV de 16 mil amostras por segundo, um canal, 16 bits. */
    fun ler(arquivo: File): ShortArray {
        val dados = ByteBuffer.wrap(arquivo.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        var onde = 12
        while (String(dados.array(), onde, 4) != "data") onde += 8 + dados.getInt(onde + 4)
        val n = minOf(dados.getInt(onde + 4), dados.capacity() - onde - 8) / 2
        return ShortArray(n) { dados.getShort(onde + 8 + it * 2) }
    }

    fun palavras(texto: String) = texto.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter(String::isNotEmpty)

    fun erros(certo: List<String>, ouvido: List<String>): Int {
        var linha = IntArray(ouvido.size + 1) { it }
        certo.forEachIndexed { i, palavra ->
            val nova = IntArray(ouvido.size + 1); nova[0] = i + 1
            for (j in ouvido.indices) nova[j + 1] = minOf(linha[j] + (if (palavra == ouvido[j]) 0 else 1), linha[j + 1] + 1, nova[j] + 1)
            linha = nova
        }
        return linha.last()
    }
}
