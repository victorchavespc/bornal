package io.github.victorchavespc.bornal.nucleo

import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Pacote de voz: um arquivo só, com as frases dos guias já gravadas por uma voz natural, cada uma um som Ogg Opus.
 * Gravar antes deixa usar uma voz grande demais para o celular, e nada precisa ser calculado numa emergência.
 *
 * Formato, tudo em ordem de rede: marca, número de frases, e para cada uma a chave (8 bytes), o começo (8) e o tamanho (4),
 * em ordem de chave. Depois, os sons. O começo conta do início do arquivo.
 */
class VozGravada private constructor(private val chaves: LongArray, private val comecos: LongArray, private val tamanhos: IntArray) {
    data class Som(val comeco: Long, val tamanho: Int)

    val frases get() = chaves.size

    fun som(frase: String): Som? = chaves.binarySearch(chave(frase)).takeIf { it >= 0 }?.let { Som(comecos[it], tamanhos[it]) }

    /** Os sons do texto inteiro, ou nulo se faltar algum: trocar de voz no meio da leitura confunde mais do que ajuda. */
    fun sons(trechos: List<Locucao.Trecho>): List<Pair<Som, Int>>? = trechos.map { t -> (som(t.texto) ?: return null) to t.pausa }.takeIf { it.isNotEmpty() }

    companion object {
        const val EXTENSAO = ".voz"
        const val CAMINHO = "${ModelosDeIa.PASTA}/voz-natural$EXTENSAO"

        private const val ARQUIVO = "bornal-fd5e164f-a93d-202612272116$EXTENSAO"

        /** O pacote que esta versão do app baixa. Gravou de novo? Troque o arquivo, o tamanho e a soma, que o fim do fluxo Voz imprime: quem já tem o antigo recebe o novo. */
        val ATUAL: Pacote? = Pacote(
            "ia/voz-natural", "Companheira, a voz que lê os guias", TipoItem.IA, "202612272116",
            "https://github.com/victorchavespc/bornal/releases/download/voz/$ARQUIVO", 53_892_198, CAMINHO,
            idioma = "por", sha256 = "9ef2092a7204bf7764bc7979f60f814fa214083a5cb4c33d947781857671d46c",
        )

        /** O que a pessoa ouve ao escolher a voz. */
        const val AMOSTRA = "1. Deite a pessoa de lado. Se ela não respirar, ligue 192."
        private val MARCA = "BORNALV1".toByteArray()
        private const val FICHA = 8 + 8 + 4
        private const val MAIOR_LISTA = 100_000
        private const val MAIOR_SOM = 4 shl 20

        /** A pontuação fica na chave, porque muda a entonação. Espaço repetido, não. */
        fun chave(frase: String): Long = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(frase.trim().replace(Regex("\\s+"), " ").toByteArray())).getLong()

        fun ehVoz(dados: Bytes): Boolean = dados.tamanho > MARCA.size && ByteArray(MARCA.size).also { dados.ler(0, it, 0, it.size) }.contentEquals(MARCA)

        /** Lê só a lista. Arquivo cortado ou mexido é recusado inteiro. */
        fun abrir(dados: Bytes): VozGravada {
            if (!ehVoz(dados) || dados.tamanho < MARCA.size + 4) throw IOException("Não é um pacote de voz")
            val quantas = ByteBuffer.wrap(ByteArray(4).also { dados.ler(MARCA.size.toLong(), it, 0, 4) }).getInt()
            val fim = MARCA.size + 4 + quantas.toLong() * FICHA
            if (quantas !in 1..MAIOR_LISTA || fim > dados.tamanho) throw IOException("Pacote de voz estragado")
            val lista = ByteBuffer.wrap(ByteArray(quantas * FICHA).also { dados.ler(MARCA.size + 4L, it, 0, it.size) })
            val chaves = LongArray(quantas); val comecos = LongArray(quantas); val tamanhos = IntArray(quantas)
            for (i in 0 until quantas) {
                chaves[i] = lista.getLong(); comecos[i] = lista.getLong(); tamanhos[i] = lista.getInt()
                if (comecos[i] < fim || tamanhos[i] !in 1..MAIOR_SOM || comecos[i] > dados.tamanho - tamanhos[i] || (i > 0 && chaves[i] <= chaves[i - 1])) throw IOException("Pacote de voz estragado")
            }
            return VozGravada(chaves, comecos, tamanhos)
        }

        /** Monta o pacote. Quem grava é o Actions; aqui fica para o formato ter um dono só. */
        fun montar(sons: Map<String, ByteArray>): ByteArray {
            val emOrdem = sons.entries.map { chave(it.key) to it.value }.distinctBy { it.first }.sortedBy { it.first }
            var comeco = MARCA.size + 4L + emOrdem.size * FICHA
            val saida = ByteBuffer.allocate((comeco + emOrdem.sumOf { it.second.size.toLong() }).toInt()).put(MARCA).putInt(emOrdem.size)
            emOrdem.forEach { (chave, som) -> saida.putLong(chave).putLong(comeco).putInt(som.size); comeco += som.size }
            emOrdem.forEach { saida.put(it.second) }
            return saida.array()
        }

        /** Tudo o que o app lê em voz alta dos guias: o texto corrido e os passos de SOCORRO, um a um. */
        fun frasesDe(guias: List<Guia>): List<String> = (Locucao.de(AMOSTRA) + guias.flatMap { g ->
            Locucao.de(g.textoCorrido()) + g.passos.flatMapIndexed { i, passo -> Locucao.de("${i + 1}. $passo") }
        }).map { it.texto }.distinct()
    }
}
