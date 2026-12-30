package io.github.victorchavespc.bornal.nucleo

import java.io.IOException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Um arquivo com várias peças dentro, que o app lê direto da pasta, sem copiar para a memória.
 *
 * Formato, tudo em ordem de rede: marca de 8 letras, número de peças, e para cada uma o nome (1 byte de tamanho e as letras), o começo (8 bytes) e o tamanho (8).
 * Depois, as peças. O começo conta do início do arquivo. Quem monta é scripts/ditado/montar.py e scripts/plantas/montar.py.
 */
internal class PacoteDePecas(marca: String, private val nome: String, private val pecas: List<String>) {
    private val marca = marca.toByteArray()

    fun ehDeste(dados: Bytes): Boolean = dados.tamanho > marca.size && ByteArray(marca.size).also { dados.ler(0, it, 0, it.size) }.contentEquals(marca)

    /** Arquivo cortado ou mexido é recusado inteiro. */
    fun abrir(canal: FileChannel): Map<String, ByteBuffer> {
        val dados = BytesDeArquivo(canal)
        if (!ehDeste(dados)) throw IOException("Não é um pacote de $nome")
        val lista = ByteBuffer.wrap(ByteArray(minOf(LISTA.toLong(), dados.tamanho).toInt()).also { dados.ler(0, it, 0, it.size) }).position(marca.size)
        try {
            val achadas = List(lista.getInt().also { if (it !in 1..9) throw IOException("Pacote de $nome estragado") }) {
                val chamada = ByteArray(lista.get().toInt()).also(lista::get).decodeToString()
                Triple(chamada, lista.getLong(), lista.getLong())
            }
            return achadas.associate { (chamada, comeco, tamanho) ->
                if (comeco < lista.position() || tamanho !in 1..Int.MAX_VALUE.toLong() || comeco > dados.tamanho - tamanho) throw IOException("Pacote de $nome estragado")
                chamada to canal.map(FileChannel.MapMode.READ_ONLY, comeco, tamanho)
            }.also { if (!it.keys.containsAll(pecas)) throw IOException("Pacote de $nome incompleto") }
        } catch (erro: BufferUnderflowException) { throw IOException("Pacote de $nome estragado", erro) }
    }

    private companion object { const val LISTA = 4096 }
}
