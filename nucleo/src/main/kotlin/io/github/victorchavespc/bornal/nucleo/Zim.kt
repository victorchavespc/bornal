package io.github.victorchavespc.bornal.nucleo

import com.github.luben.zstd.ZstdInputStream
import org.tukaani.xz.XZInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Leitura em qualquer ponto de um arquivo, por várias telas ao mesmo tempo. */
interface Bytes : Closeable {
    val tamanho: Long
    fun ler(posicao: Long, destino: ByteArray, inicio: Int = 0, quantos: Int = destino.size)
}

class BytesDeArquivo(private val canal: FileChannel, private val aoFechar: Closeable = canal) : Bytes {
    override val tamanho: Long = canal.size()

    override fun ler(posicao: Long, destino: ByteArray, inicio: Int, quantos: Int) {
        val espaco = ByteBuffer.wrap(destino, inicio, quantos)
        var de = posicao
        while (espaco.hasRemaining()) {
            val lidos = canal.read(espaco, de)
            if (lidos < 0) throw EOFException("Arquivo termina antes do esperado")
            de += lidos
        }
    }

    override fun close() { canal.close(); aoFechar.close() }
}

/** Um pedaço de outro arquivo, como o índice de busca dentro de um livro. */
class Trecho(private val origem: Bytes, private val inicio: Long, override val tamanho: Long) : Bytes {
    override fun ler(posicao: Long, destino: ByteArray, inicio: Int, quantos: Int) {
        if (posicao < 0 || posicao + quantos > tamanho) throw EOFException("Fora do trecho")
        origem.ler(this.inicio + posicao, destino, inicio, quantos)
    }

    override fun close() = Unit
}

class LivroInvalido(motivo: String) : IOException(motivo)

/** Artigo, imagem ou outro item de um livro. [caminho] já vem com o espaço de nomes, como em "C/Salvador". */
data class ItemDoLivro(val numero: Int, val caminho: String, val titulo: String, val tipo: String?, internal val grupo: Int, internal val parte: Int, internal val desvio: Int)

/**
 * Leitor de livros no formato ZIM, o do Kiwix, escrito a partir da descrição pública do formato:
 * https://wiki.openzim.org/wiki/ZIM_file_format
 * Todo número lido do arquivo é conferido antes do uso: o livro pode vir de qualquer lugar.
 */
class Zim(private val dados: Bytes) : Closeable {
    private val versaoMenor: Int
    val quantos: Int
    private val grupos: Int
    private val enderecos: Long
    private val inicioDosGrupos: Long
    private val principal: Int
    private val conferencia: Long
    private val tipos: List<String>

    init {
        if (dados.tamanho < CABECALHO) throw LivroInvalido("Arquivo curto demais")
        val c = bloco(0, CABECALHO)
        if (c.getInt(0) != MARCA) throw LivroInvalido("Não é um livro ZIM")
        if (c.getShort(4).toInt() !in 5..6) throw LivroInvalido("Versão de livro desconhecida")
        versaoMenor = c.getShort(6).toInt()
        quantos = c.getInt(24)
        grupos = c.getInt(28)
        enderecos = c.getLong(32)
        inicioDosGrupos = c.getLong(48)
        principal = c.getInt(64)
        conferencia = c.getLong(72)
        if (quantos < 0 || grupos < 0) throw LivroInvalido("Livro grande demais")
        conferirFaixa(enderecos, quantos * 8L)
        conferirFaixa(inicioDosGrupos, grupos * 8L)
        tipos = lerTipos(c.getLong(56))
    }

    /** Livros novos guardam os artigos em "C"; os antigos, em "A". */
    val espacoDosArtigos: Char = if (versaoMenor >= 1) 'C' else 'A'

    private fun bloco(posicao: Long, quantos: Int): ByteBuffer {
        val destino = ByteArray(quantos)
        dados.ler(posicao, destino)
        return ByteBuffer.wrap(destino).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun conferirFaixa(posicao: Long, quantos: Long) {
        if (posicao < 0 || quantos < 0 || posicao > dados.tamanho - quantos) throw LivroInvalido("Endereço fora do livro")
    }

    private fun lerTipos(posicao: Long): List<String> {
        if (posicao < 0 || posicao >= dados.tamanho) throw LivroInvalido("Endereço fora do livro")
        val texto = bloco(posicao, minOf(64 * 1024L, dados.tamanho - posicao).toInt()).array()
        val achados = mutableListOf<String>()
        var i = 0
        while (true) {
            val fim = texto.proximoZero(i)
            if (fim == i) return achados
            achados += String(texto, i, fim - i, Charsets.UTF_8)
            i = fim + 1
        }
    }

    private fun ByteArray.proximoZero(de: Int): Int {
        for (i in de until size) if (this[i] == 0.toByte()) return i
        throw LivroInvalido("Texto sem fim")
    }

    fun item(numero: Int): ItemDoLivro {
        if (numero !in 0 until quantos) throw LivroInvalido("Item fora do livro")
        val posicao = bloco(enderecos + numero * 8L, 8).getLong(0)
        if (posicao < 0 || posicao > dados.tamanho - 12) throw LivroInvalido("Endereço fora do livro")
        // Endereço e título quase sempre cabem em meio bloco; os raros maiores são lidos de novo, inteiros.
        for (tamanho in intArrayOf(512, 8 * 1024, 256 * 1024)) {
            val b = bloco(posicao, minOf(tamanho.toLong(), dados.tamanho - posicao).toInt())
            try {
                return montar(numero, b)
            } catch (erro: LivroInvalido) {
                if (b.limit() < tamanho || tamanho > 100_000) throw erro
            }
        }
        throw LivroInvalido("Item ilegível")
    }

    private fun montar(numero: Int, b: ByteBuffer): ItemDoLivro {
        val tipo = b.getShort(0).toInt() and 0xffff
        val desvio = tipo == DESVIO
        val inicio = if (desvio) 12 else 16
        if (b.limit() <= inicio) throw LivroInvalido("Item cortado")
        val bytes = b.array()
        val fimEndereco = bytes.proximoZero(inicio)
        val fimTitulo = bytes.proximoZero(fimEndereco + 1)
        val endereco = String(bytes, inicio, fimEndereco - inicio, Charsets.UTF_8)
        val titulo = String(bytes, fimEndereco + 1, fimTitulo - fimEndereco - 1, Charsets.UTF_8)
        return ItemDoLivro(
            numero, "${Char(b.get(3).toInt() and 0xff)}/$endereco", titulo.ifEmpty { endereco }, if (desvio) null else tipos.getOrNull(tipo) ?: "application/octet-stream",
            grupo = if (desvio) -1 else b.getInt(8), parte = if (desvio) -1 else b.getInt(12), desvio = if (desvio) b.getInt(8) else -1,
        )
    }

    /** Segue os desvios até o item de verdade. */
    fun destino(item: ItemDoLivro): ItemDoLivro {
        var atual = item
        repeat(MAXIMO_DE_DESVIOS) {
            if (atual.desvio < 0) return atual
            atual = item(atual.desvio)
        }
        throw LivroInvalido("Desvio sem fim")
    }

    /** Procura pelo caminho exato; os itens estão em ordem de bytes. */
    fun procurar(caminho: String): ItemDoLivro? {
        val posicao = primeiroNaoMenor(quantos, caminho) { item(it).caminho }
        return if (posicao < quantos) item(posicao).takeIf { it.caminho == caminho } else null
    }

    private inline fun primeiroNaoMenor(total: Int, alvo: String, chave: (Int) -> String): Int {
        val procurado = alvo.toByteArray()
        var de = 0
        var ate = total
        while (de < ate) {
            val meio = (de + ate) ushr 1
            if (comparar(chave(meio).toByteArray(), procurado) < 0) de = meio + 1 else ate = meio
        }
        return de
    }

    fun paginaInicial(): ItemDoLivro? = principal.takeIf { it in 0 until quantos }?.let { destino(item(it)) } ?: procurar("W/mainPage")?.let(::destino)

    fun metadado(nome: String): String? = procurar("M/$nome")?.let { conteudo(destino(it), 1 shl 20).toString(Charsets.UTF_8) }

    fun capa(): ByteArray? = (procurar("M/Illustration_48x48@1") ?: procurar("I/favicon.png") ?: procurar("-/favicon"))?.let { conteudo(destino(it), 1 shl 20) }

    // Títulos em ordem, só dos artigos.
    private val listaDeTitulos: Pair<Bytes, Int>? by lazy {
        val lista = procurar("X/listing/titleOrdered/v1") ?: procurar("X/listing/titleOrdered/v0")
        val trecho = lista?.let { trecho(destino(it)) }
        if (trecho != null) trecho to (trecho.tamanho / 4).toInt()
        else bloco(40, 8).getLong(0).takeIf { it > 0 && it < dados.tamanho - quantos * 4L }?.let { Trecho(dados, it, quantos * 4L) to quantos }
    }

    val artigos: Int get() = listaDeTitulos?.second ?: 0

    fun artigo(ordem: Int): ItemDoLivro {
        val (lista, total) = listaDeTitulos ?: throw LivroInvalido("Livro sem lista de títulos")
        if (ordem !in 0 until total) throw LivroInvalido("Artigo fora do livro")
        val numero = ByteArray(4).also { lista.ler(ordem * 4L, it) }
        return item(ByteBuffer.wrap(numero).order(ByteOrder.LITTLE_ENDIAN).getInt(0))
    }

    /** Artigos cujo título começa com [inicio], também com a primeira letra maiúscula, como nas enciclopédias. */
    fun porTitulo(inicio: String, maximo: Int = 20): List<ItemDoLivro> {
        val total = artigos
        if (inicio.isBlank() || total == 0) return emptyList()
        val achados = LinkedHashMap<Int, ItemDoLivro>()
        for (forma in linkedSetOf(inicio, inicio.replaceFirstChar(Char::titlecase), inicio.split(' ').joinToString(" ") { it.replaceFirstChar(Char::titlecase) })) {
            // Livro antigo mistura imagens e estilos na mesma lista: o espaço de nomes vem antes do título.
            fun chave(ordem: Int) = artigo(ordem).let { "${it.caminho[0]}/${it.titulo}" }
            val procurado = "$espacoDosArtigos/$forma"
            var i = primeiroNaoMenor(total, procurado, ::chave)
            while (i < total && achados.size < maximo) {
                val item = artigo(i++)
                if (!"${item.caminho[0]}/${item.titulo}".startsWith(procurado)) break
                achados.putIfAbsent(destino(item).numero, item)
            }
        }
        return achados.values.toList()
    }

    // Conteúdo

    private class Grupo(val inicio: Long, val fim: Long, val compressao: Int, val estendido: Boolean)

    private fun grupo(numero: Int): Grupo {
        if (numero !in 0 until grupos) throw LivroInvalido("Grupo fora do livro")
        val inicio = bloco(inicioDosGrupos + numero * 8L, 8).getLong(0)
        val fim = if (numero + 1 < grupos) bloco(inicioDosGrupos + (numero + 1) * 8L, 8).getLong(0) else conferencia
        conferirFaixa(inicio, 1)
        val marca = bloco(inicio, 1).get(0).toInt()
        // Nem todo livro grava os grupos em ordem: o próximo endereço só serve de limite quando faz sentido.
        return Grupo(inicio + 1, if (fim > inicio && fim <= dados.tamanho) fim else dados.tamanho, marca and 0x0f, marca and 0x10 != 0)
    }

    /** Onde está um item guardado sem compressão: vídeo, imagem e índice são lidos direto, sem ocupar memória. */
    fun trecho(item: ItemDoLivro): Bytes? {
        val g = grupo(item.grupo)
        if (g.compressao > 1) return null
        val largura = if (g.estendido) 8 else 4
        val primeiro = bloco(g.inicio, largura).numero(0, largura)
        if (item.parte < 0 || (item.parte + 2L) * largura > primeiro) throw LivroInvalido("Parte fora do grupo")
        val par = bloco(g.inicio + item.parte.toLong() * largura, largura * 2)
        val de = par.numero(0, largura)
        val ate = par.numero(largura, largura)
        if (de < 0 || ate < de) throw LivroInvalido("Parte com tamanho inválido")
        conferirFaixa(g.inicio + de, ate - de)
        return Trecho(dados, g.inicio + de, ate - de)
    }

    private fun ByteBuffer.numero(posicao: Int, largura: Int): Long = if (largura == 8) getLong(posicao) else getInt(posicao).toLong() and 0xffffffffL

    /** Conteúdo inteiro na memória, até [limite] bytes. */
    fun conteudo(item: ItemDoLivro, limite: Int = MAXIMO_NA_MEMORIA): ByteArray {
        val direto = trecho(item)
        if (direto != null) {
            if (direto.tamanho > limite) throw LivroInvalido("Item grande demais para a memória")
            return ByteArray(direto.tamanho.toInt()).also { direto.ler(0, it) }
        }
        val aberto = grupoAberto(item.grupo)
        val largura = if (aberto.estendido) 8 else 4
        val b = ByteBuffer.wrap(aberto.bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (item.parte < 0 || (item.parte + 2L) * largura > aberto.bytes.size) throw LivroInvalido("Parte fora do grupo")
        val de = b.numero(item.parte * largura, largura)
        val ate = b.numero((item.parte + 1) * largura, largura)
        if (de < 0 || ate < de || ate > aberto.bytes.size || ate - de > limite) throw LivroInvalido("Parte com tamanho inválido")
        return aberto.bytes.copyOfRange(de.toInt(), ate.toInt())
    }

    private class GrupoAberto(val bytes: ByteArray, val estendido: Boolean)

    /** Os últimos grupos abertos: uma página puxa texto, estilo e figuras do mesmo grupo. */
    private val abertos = object : LinkedHashMap<Int, GrupoAberto>(16, 0.75f, true) {
        override fun removeEldestEntry(maisAntigo: Map.Entry<Int, GrupoAberto>): Boolean {
            if (size > 1 && values.sumOf { it.bytes.size.toLong() } > MEMORIA_DE_GRUPOS) entries.iterator().run { next(); remove() }
            return false
        }
    }

    private fun grupoAberto(numero: Int): GrupoAberto {
        synchronized(abertos) { abertos[numero] }?.let { return it }
        val g = grupo(numero)
        val entrada = Corrente(dados, g.inicio, g.fim)
        val aberta: InputStream = when (g.compressao) {
            4 -> XZInputStream(entrada, 64 * 1024)
            5 -> ZstdInputStream(entrada)
            else -> throw LivroInvalido("Compressão ${g.compressao} não é usada em livros atuais")
        }
        val bytes = aberta.use { it.lerAte(MAXIMO_NA_MEMORIA) }
        return GrupoAberto(bytes, g.estendido).also { synchronized(abertos) { abertos[numero] = it } }
    }

    /** O índice de busca que vem dentro do livro, se houver. */
    fun indiceDeBusca(): Bytes? = (procurar("X/fulltext/xapian") ?: procurar("Z//fulltextIndex/xapian"))?.let { trecho(destino(it)) }

    /** Confere o livro inteiro com o resumo MD5 que ele traz no fim. */
    fun integro(aoLer: (Long) -> Unit = {}): Boolean {
        if (conferencia !in 0..dados.tamanho - 16) return false
        val resumo = java.security.MessageDigest.getInstance("MD5")
        val bloco = ByteArray(1 shl 18)
        var posicao = 0L
        while (posicao < conferencia) {
            val n = minOf(bloco.size.toLong(), conferencia - posicao).toInt()
            dados.ler(posicao, bloco, 0, n)
            resumo.update(bloco, 0, n)
            posicao += n
            aoLer(posicao)
        }
        return resumo.digest().contentEquals(ByteArray(16).also { dados.ler(conferencia, it) })
    }

    override fun close() = dados.close()

    private companion object {
        const val CABECALHO = 80
        const val MARCA = 0x044D495A
        const val DESVIO = 0xffff
        const val MAXIMO_DE_DESVIOS = 20
        const val MAXIMO_NA_MEMORIA = 64 shl 20
        const val MEMORIA_DE_GRUPOS = 24L shl 20
    }
}

internal fun comparar(a: ByteArray, b: ByteArray): Int {
    for (i in 0 until minOf(a.size, b.size)) {
        val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
        if (d != 0) return d
    }
    return a.size - b.size
}

/** Lê tudo, mas para antes de estourar a memória se quem envia mentir sobre o tamanho. */
fun InputStream.lerAte(limite: Int): ByteArray {
    val saida = java.io.ByteArrayOutputStream(1 shl 16)
    val bloco = ByteArray(1 shl 16)
    while (true) {
        val n = read(bloco)
        if (n < 0) return saida.toByteArray()
        if (saida.size() + n > limite) throw LivroInvalido("Conteúdo grande demais para a memória")
        saida.write(bloco, 0, n)
    }
}

/** Os primeiros [quantos] bytes, ou menos, se acabar antes. O readNBytes do Java só existe do Android 13 em diante. */
fun InputStream.lerComeco(quantos: Int): ByteArray {
    val comeco = ByteArray(quantos)
    var lidos = 0
    while (lidos < quantos) lidos += read(comeco, lidos, quantos - lidos).also { if (it < 0) return comeco.copyOf(lidos) }
    return comeco
}

/** Um pedaço de [Bytes] lido em sequência. */
class Corrente(private val dados: Bytes, private var posicao: Long = 0, private val fim: Long = dados.tamanho) : InputStream() {
    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xff }

    override fun read(destino: ByteArray, inicio: Int, quantos: Int): Int {
        if (quantos == 0) return 0
        val n = minOf(quantos.toLong(), fim - posicao).toInt()
        if (n <= 0) return -1
        dados.ler(posicao, destino, inicio, n)
        posicao += n
        return n
    }

    override fun skip(quantos: Long): Long = quantos.coerceIn(0, fim - posicao).also { posicao += it }
    override fun available(): Int = (fim - posicao).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
