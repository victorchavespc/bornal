package io.github.victorchavespc.bornal.nucleo

import java.io.IOException

/** O disco escolhido não aceita um arquivo deste tamanho (FAT32). */
class DiscoNaoAceita : IOException("O disco não aceita arquivo de 4 GB")
class FaltaEspaco(val falta: Long) : IOException("Falta espaço")

/** Leva um pacote de uma pasta Bornal a outra, conferindo o que foi gravado. A pasta pessoal nunca sai por aqui. */
class Mudanca(private val de: PastaBornal, private val para: PastaBornal) {

    fun copiar(caminho: String, cancelar: () -> Boolean = { false }, progresso: (Float) -> Unit = {}): ItemIndice {
        val item = de.lerIndice().itens.firstOrNull { it.caminho == caminho } ?: de.registrar(caminho, tipoPeloCaminho(caminho), "", caminho.substringAfterLast('/'))
        de.paraEntregar(caminho)
        if (para.arquivos.existe(caminho) && para.arquivos.tamanho(caminho) == item.tamanho && para.arquivos.sha256(caminho) == item.sha256) return incluir(item)
        if (para.arquivos.raiz.usableSpace < item.tamanho) throw FaltaEspaco(item.tamanho - para.arquivos.raiz.usableSpace)
        if (item.tamanho > CopiaDePasta.LIMITE_FAT32 && !CopiaDePasta.aceitaArquivoGrande(para.arquivos)) throw DiscoNaoAceita()
        val gravado = de.arquivos.abrir(caminho).use { entrada ->
            para.arquivos.gravar(caminho) { saida ->
                val bloco = ByteArray(1 shl 18)
                var feito = 0L
                while (true) {
                    if (cancelar()) throw CopiaCancelada()
                    val lidos = entrada.read(bloco)
                    if (lidos < 0) break
                    saida.write(bloco, 0, lidos)
                    feito += lidos
                    if (item.tamanho > 0) progresso((feito.toFloat() / item.tamanho).coerceAtMost(1f) * PARTE_DA_COPIA)
                }
            }
        }
        // Lê de volta do disco: gravar sem erro não garante que ficou certo.
        val relido = para.arquivos.sha256(caminho) { lido ->
            if (cancelar()) throw CopiaCancelada()
            if (item.tamanho > 0) progresso(PARTE_DA_COPIA + (1 - PARTE_DA_COPIA) * (lido.toFloat() / item.tamanho).coerceAtMost(1f))
        }
        if (relido != gravado.sha256 || relido != item.sha256) {
            para.arquivos.apagar(caminho)
            throw IOException("O arquivo $caminho não foi gravado corretamente")
        }
        return incluir(item)
    }

    private fun incluir(item: ItemIndice): ItemIndice {
        para.gravarIndice(para.lerIndice().com(item))
        return item
    }

    companion object {
        private const val PARTE_DA_COPIA = 0.7f

        fun tipoPeloCaminho(caminho: String): TipoItem = when {
            caminho == PastaBornal.INSTALADOR -> TipoItem.APP
            caminho.startsWith("biblioteca/codigo/") -> TipoItem.CODIGO
            caminho.startsWith("biblioteca/") -> if (caminho.endsWith(".zim", ignoreCase = true)) TipoItem.BIBLIOTECA else TipoItem.DOCUMENTO
            caminho.startsWith("mapas/") -> TipoItem.MAPA
            caminho.startsWith("rotas/") -> TipoItem.ROTA
            caminho.startsWith("ia/") -> TipoItem.IA
            else -> TipoItem.OUTRO
        }
    }
}
