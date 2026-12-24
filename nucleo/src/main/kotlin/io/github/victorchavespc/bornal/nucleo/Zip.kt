package io.github.victorchavespc.bornal.nucleo

import java.io.Closeable
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

data class EntradaDoZip(val nome: String, val tamanho: Long, internal val comprimido: Long, internal val metodo: Int, internal val posicao: Long, internal val cifrado: Boolean) {
    val ehPasta: Boolean get() = nome.endsWith("/")
}

/** Uma linha de uma pasta do ZIP. [entrada] é nula quando for outra pasta. */
data class NoDoZip(val nome: String, val caminho: String, val entrada: EntradaDoZip?)

data class LinhaAchada(val arquivo: String, val linha: Int, val texto: String)

/**
 * Leitor de ZIP que só precisa de [Bytes]: abre arquivo da pasta, de disco USB-C ou escolhido pela pessoa, sem extrair nada.
 * O arquivo pode ser malicioso: todo endereço é conferido, e nenhum nome vira caminho no aparelho.
 */
class Zip(private val dados: Bytes) : Closeable {
    val entradas: List<EntradaDoZip> = lerLista()
    private val porNome by lazy { entradas.associateBy { it.nome } }

    fun entrada(nome: String): EntradaDoZip? = porNome[nome]

    fun abrir(entrada: EntradaDoZip): InputStream {
        if (entrada.cifrado) throw LivroInvalido("Arquivo protegido por senha")
        val cabeca = bloco(entrada.posicao, 30)
        if (cabeca.getInt(0) != 0x04034b50) throw LivroInvalido("Entrada estragada")
        val inicio = entrada.posicao + 30 + cabeca.curto(26) + cabeca.curto(28)
        if (inicio > dados.tamanho - entrada.comprimido) throw LivroInvalido("Entrada fora do arquivo")
        val corrente = Corrente(Trecho(dados, inicio, entrada.comprimido))
        return when (entrada.metodo) {
            0 -> corrente
            // O zlib do Java pede um byte a mais no fim, quando não há cabeçalho.
            8 -> object : InflaterInputStream(corrente, Inflater(true), 1 shl 15) {
                override fun close() { super.close(); inf.end() }
            }
            else -> throw LivroInvalido("Compactação que o Bornal não conhece")
        }
    }

    fun ler(entrada: EntradaDoZip, limite: Int = 8 shl 20): ByteArray = abrir(entrada).use { it.lerAte(limite) }

    /** Projeto baixado do GitHub vem dentro de uma pasta só: começa já dentro dela. */
    fun raiz(): String {
        val primeira = entradas.firstOrNull()?.nome?.substringBefore('/', "") ?: return ""
        return if (primeira.isNotEmpty() && entradas.all { it.nome.startsWith("$primeira/") }) "$primeira/" else ""
    }

    /** O que há direto em uma pasta: pastas primeiro, em ordem de nome. [pasta] vazia ou terminada em "/". */
    fun listar(pasta: String): List<NoDoZip> {
        val nos = LinkedHashMap<String, NoDoZip>()
        for (e in entradas) {
            if (!e.nome.startsWith(pasta) || e.nome.length == pasta.length) continue
            val resto = e.nome.substring(pasta.length)
            val nome = resto.substringBefore('/')
            if (nome.isEmpty()) continue
            if ('/' in resto) nos.getOrPut("$nome/") { NoDoZip(nome, "$pasta$nome/", null) } else nos[nome] = NoDoZip(nome, e.nome, e)
        }
        return nos.values.sortedWith(compareBy({ it.entrada != null }, { it.nome.lowercase() }))
    }

    /** Arquivos com o nome procurado; os de nome mais curto, que casam melhor, vêm antes. */
    fun porNome(consulta: String, maximo: Int = 50): List<EntradaDoZip> {
        val termos = consulta.lowercase().split(' ').filter { it.isNotBlank() }
        if (termos.isEmpty()) return emptyList()
        return entradas.asSequence().filter { !it.ehPasta }.filter { e -> val nome = e.nome.lowercase(); termos.all { it in nome } }
            .sortedWith(compareBy({ e -> val nome = e.nome.substringAfterLast('/').lowercase(); termos.none { it in nome } }, { it.nome.length })).take(maximo).toList()
    }

    /** Procura um texto dentro de todos os arquivos de texto, sem ligar para maiúsculas. [aoAchar] pode ser chamada de várias linhas de execução. */
    fun procurarTexto(texto: String, maximo: Int = 200, parar: () -> Boolean = { false }, aoAchar: (LinhaAchada) -> Unit) {
        val procurado = texto.toByteArray().minusculas()
        if (procurado.isEmpty()) return
        val candidatos = entradas.filter { !it.ehPasta && it.tamanho in 1..MAIOR_TEXTO && !it.cifrado }.iterator()
        val achadas = java.util.concurrent.atomic.AtomicInteger()
        val chega = AtomicBoolean(false)
        val trabalhos = List(Runtime.getRuntime().availableProcessors().coerceIn(1, 6)) {
            Thread {
                while (!chega.get()) {
                    if (parar()) return@Thread
                    val entrada = synchronized(candidatos) { if (candidatos.hasNext()) candidatos.next() else null } ?: return@Thread
                    val bytes = runCatching { ler(entrada, MAIOR_TEXTO.toInt()) }.getOrNull() ?: continue
                    if (!bytes.pareceTexto()) continue
                    val baixo = bytes.minusculas()
                    var de = baixo.achar(procurado, 0)
                    var linha = 1
                    var contado = 0
                    var nesteArquivo = 0
                    while (de >= 0 && nesteArquivo++ < POR_ARQUIVO) {
                        while (contado < de) if (bytes[contado++] == NOVA_LINHA) linha++
                        val comeco = (de downTo 1).firstOrNull { bytes[it - 1] == NOVA_LINHA } ?: 0
                        val fim = (de until bytes.size).firstOrNull { bytes[it] == NOVA_LINHA } ?: bytes.size
                        if (achadas.incrementAndGet() > maximo) { chega.set(true); break }
                        aoAchar(LinhaAchada(entrada.nome, linha, String(bytes, comeco, minOf(fim - comeco, 400), Charsets.UTF_8).trim()))
                        de = if (fim < bytes.size) baixo.achar(procurado, fim) else -1
                    }
                }
            }.apply { start() }
        }
        trabalhos.forEach { it.join() }
    }

    private fun lerLista(): List<EntradaDoZip> {
        val fim = acharFim()
        var quantas = fim.quantas
        var posicao = fim.lista
        if (quantas > MAIS_ENTRADAS || fim.tamanho > MAIOR_LISTA) throw LivroInvalido("Lista grande demais")
        val lista = bloco(posicao, fim.tamanho.toInt())
        posicao = 0
        val achadas = ArrayList<EntradaDoZip>(quantas.toInt().coerceAtMost(200_000))
        while (quantas-- > 0) {
            val p = posicao.toInt()
            if (p + 46 > lista.limit() || lista.getInt(p) != 0x02014b50) throw LivroInvalido("Lista estragada")
            val marcas = lista.curto(p + 8)
            val doNome = lista.curto(p + 28)
            val doExtra = lista.curto(p + 30)
            var tamanho = lista.longo32(p + 24)
            var comprimido = lista.longo32(p + 20)
            var onde = lista.longo32(p + 42)
            if (p + 46L + doNome + doExtra > lista.limit()) throw LivroInvalido("Lista estragada")
            // Acima de 4 GB, os números de verdade ficam num campo à parte.
            var e = p + 46 + doNome
            val fimDoExtra = e + doExtra
            while (e + 4 <= fimDoExtra) {
                val largura = lista.curto(e + 2)
                if (lista.curto(e) == 1) {
                    var q = e + 4
                    val limite = minOf(q + largura, fimDoExtra)
                    fun proximo(atual: Long): Long = if (atual == SEM_VALOR && q + 8 <= limite) lista.getLong(q).also { q += 8 } else atual
                    tamanho = proximo(tamanho); comprimido = proximo(comprimido); onde = proximo(onde)
                }
                e += 4 + largura
            }
            val nome = String(lista.array(), p + 46, doNome, if (marcas and 0x800 != 0) Charsets.UTF_8 else ANTIGO)
            if (tamanho < 0 || comprimido < 0 || onde < 0 || onde > dados.tamanho - 30) throw LivroInvalido("Entrada fora do arquivo")
            achadas += EntradaDoZip(nome, tamanho, comprimido, lista.curto(p + 10), onde, marcas and 1 != 0)
            posicao += 46L + doNome + doExtra + lista.curto(p + 32)
        }
        return achadas
    }

    private class Fim(val quantas: Long, val tamanho: Long, val lista: Long)

    private fun acharFim(): Fim {
        val quanto = minOf(dados.tamanho, 22L + 65_535)
        if (quanto < 22) throw LivroInvalido("Não é um ZIP")
        val base = dados.tamanho - quanto
        val cauda = bloco(base, quanto.toInt())
        val p = (cauda.limit() - 22 downTo 0).firstOrNull { cauda.getInt(it) == 0x06054b50 } ?: throw LivroInvalido("Não é um ZIP")
        var fim = Fim(cauda.curto(p + 10).toLong(), cauda.longo32(p + 12), cauda.longo32(p + 16))
        val localizador = base + p - 20
        if ((fim.quantas == 0xffffL || fim.tamanho == SEM_VALOR || fim.lista == SEM_VALOR) && localizador >= 0) {
            val l = bloco(localizador, 20)
            if (l.getInt(0) == 0x07064b50) {
                val g = bloco(l.getLong(8), 56)
                if (g.getInt(0) != 0x06064b50) throw LivroInvalido("Fim estragado")
                fim = Fim(g.getLong(32), g.getLong(40), g.getLong(48))
            }
        }
        if (fim.quantas < 0 || fim.tamanho < 0 || fim.lista < 0 || fim.lista > dados.tamanho - fim.tamanho) throw LivroInvalido("Lista fora do arquivo")
        return fim
    }

    private fun bloco(posicao: Long, quantos: Int): ByteBuffer {
        if (posicao < 0 || quantos < 0 || posicao > dados.tamanho - quantos) throw LivroInvalido("Endereço fora do arquivo")
        return ByteBuffer.wrap(ByteArray(quantos).also { dados.ler(posicao, it) }).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun ByteBuffer.curto(posicao: Int): Int = getShort(posicao).toInt() and 0xffff
    private fun ByteBuffer.longo32(posicao: Int): Long = getInt(posicao).toLong() and 0xffffffffL

    override fun close() = dados.close()

    private companion object {
        const val SEM_VALOR = 0xffffffffL
        const val MAIS_ENTRADAS = 3_000_000L
        const val MAIOR_LISTA = 256L shl 20
        const val MAIOR_TEXTO = 4L shl 20
        const val POR_ARQUIVO = 20
        const val NOVA_LINHA = '\n'.code.toByte()
        val ANTIGO: Charset = runCatching { Charset.forName("IBM437") }.getOrDefault(Charsets.UTF_8)
    }
}

/** Só letras sem acento: basta para código e não muda o tamanho do texto. */
private fun ByteArray.minusculas() = ByteArray(size) { i -> val b = this[i]; if (b in 65..90) (b + 32).toByte() else b }

private fun ByteArray.achar(procurado: ByteArray, de: Int): Int {
    val primeiro = procurado[0]
    for (i in de..size - procurado.size) {
        if (this[i] != primeiro) continue
        var j = 1
        while (j < procurado.size && this[i + j] == procurado[j]) j++
        if (j == procurado.size) return i
    }
    return -1
}

/** Texto não tem byte zero no começo; imagem e programa quase sempre têm. */
fun ByteArray.pareceTexto(): Boolean = (0 until minOf(size, 4096)).none { this[it] == 0.toByte() }

/** O que um arquivo é de verdade, pelo começo dele e não pelo nome. */
enum class TipoDeArquivo {
    ZIM, PDF, ZIP, IMAGEM, PAGINA, TEXTO, DESCONHECIDO;

    companion object {
        fun de(dados: Bytes, nome: String = ""): TipoDeArquivo {
            val comeco = ByteArray(minOf(dados.tamanho, 4096L).toInt()).also { if (it.isNotEmpty()) dados.ler(0, it) }
            fun tem(vararg bytes: Int) = comeco.size >= bytes.size && bytes.indices.all { comeco[it] == bytes[it].toByte() }
            return when {
                tem(0x5a, 0x49, 0x4d, 0x04) -> ZIM
                String(comeco, 0, minOf(comeco.size, 1024), Charsets.ISO_8859_1).contains("%PDF-") -> PDF
                tem(0x50, 0x4b, 3, 4) || tem(0x50, 0x4b, 5, 6) -> ZIP
                tem(0x89, 0x50, 0x4e, 0x47) || tem(0xff, 0xd8, 0xff) || tem(0x47, 0x49, 0x46, 0x38) || tem(0x52, 0x49, 0x46, 0x46) && comeco.size > 12 && String(comeco, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> IMAGEM
                !comeco.pareceTexto() -> DESCONHECIDO
                nome.substringAfterLast('.').lowercase() in setOf("html", "htm", "xhtml") -> PAGINA
                else -> TEXTO
            }
        }
    }
}
