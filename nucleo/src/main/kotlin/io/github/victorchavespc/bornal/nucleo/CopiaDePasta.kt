package io.github.victorchavespc.bornal.nucleo

import java.io.IOException
import java.io.RandomAccessFile

data class PlanoDeCopia(val arquivos: Int, val total: Long, val maiorArquivo: Long)

class CopiaCancelada : IOException("Cópia cancelada")

/** Copia a pasta Bornal inteira para um disco, conferindo cada arquivo. Pode ser interrompida e retomada. */
class CopiaDePasta(private val origem: RaizSegura, private val destino: RaizSegura) {

    private fun arquivos(): List<String> = origem.listar().filterNot { it.endsWith(RaizSegura.SUFIXO_PARCIAL) }

    fun planejar(): PlanoDeCopia {
        val tamanhos = arquivos().map { origem.tamanho(it) }
        return PlanoDeCopia(tamanhos.size, tamanhos.sum(), tamanhos.maxOrNull() ?: 0)
    }

    fun executar(cancelar: () -> Boolean = { false }, progresso: (feito: Long, total: Long) -> Unit = { _, _ -> }): PlanoDeCopia {
        val plano = planejar()
        var feito = 0L
        // O índice vai por último: uma cópia pela metade nunca parece completa.
        val ordem = arquivos().sortedBy { it == PastaBornal.INDICE }
        for (caminho in ordem) {
            val tamanho = origem.tamanho(caminho)
            if (!jaCopiado(caminho, tamanho)) {
                val gravado = origem.abrir(caminho).use { entrada ->
                    destino.gravar(caminho) { saida ->
                        val bloco = ByteArray(1 shl 17)
                        var parcial = 0L
                        while (true) {
                            if (cancelar()) throw CopiaCancelada()
                            val lidos = entrada.read(bloco)
                            if (lidos < 0) break
                            saida.write(bloco, 0, lidos)
                            parcial += lidos
                            progresso(feito + parcial, plano.total)
                        }
                    }
                }
                if (destino.sha256(caminho) != gravado.sha256) {
                    destino.apagar(caminho)
                    throw IOException("O arquivo $caminho não foi gravado corretamente")
                }
            }
            feito += tamanho
            progresso(feito, plano.total)
        }
        return plano
    }

    private fun jaCopiado(caminho: String, tamanho: Long): Boolean =
        destino.existe(caminho) && destino.tamanho(caminho) == tamanho && destino.sha256(caminho) == origem.sha256(caminho)

    companion object {
        const val LIMITE_FAT32 = 4L * 1024 * 1024 * 1024 - 1
        private const val PROVA = ".bornal-prova"

        /**
         * Discos em FAT32 recusam arquivo de 4 GB. Pergunta ao próprio disco, sem gravar 4 GB de verdade.
         * Lança IOException se o disco não aceitar nem um arquivo pequeno (desconectado ou protegido).
         */
        fun aceitaArquivoGrande(disco: RaizSegura): Boolean {
            val prova = disco.resolver(PROVA)
            try {
                RandomAccessFile(prova, "rw").use { arquivo ->
                    arquivo.setLength(1)
                    return try {
                        arquivo.setLength(LIMITE_FAT32 + 1)
                        true
                    } catch (_: IOException) {
                        false
                    }
                }
            } finally {
                prova.delete()
            }
        }
    }
}
