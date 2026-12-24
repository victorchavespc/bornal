package io.github.victorchavespc.bornal.nucleo

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.ln
import kotlin.math.max

/**
 * Lê o índice de busca que os livros do Kiwix trazem dentro deles (banco Xapian "glass" de um arquivo só).
 * Escrito para o Bornal, só com leitura: assim a busca no texto de um livro de 7 GB sai pronta, sem horas de preparo no celular.
 */
class IndiceDoLivro(private val dados: Bytes) {
    data class Achado(val caminho: String, val peso: Double)

    private class Tabela(val raiz: Long, val nivel: Int, val bloco: Int, val vazia: Boolean)

    private val listas: Tabela
    private val caminhos: Tabela
    val documentos: Int
    private val media: Double

    init {
        val c = ByteArray(minOf(1024L, dados.tamanho).toInt()).also { dados.ler(0, it) }
        if (c.size < 64 || !c.copyOfRange(0, MARCA.size).contentEquals(MARCA)) throw LivroInvalido("Índice de busca desconhecido")
        val l = Leitor(c, MARCA.size + 2 + 16)
        l.numero()
        val tabelas = List(TABELAS) {
            val raiz = l.numero()
            val valor = l.numero().toInt()
            l.numero()
            val bloco = l.numero().toInt() shl 11
            l.numero()
            l.pular(l.numero().toInt())
            if (bloco !in 2048..65536) throw LivroInvalido("Índice de busca estragado")
            Tabela(raiz, valor shr 2, bloco, vazia = valor and 1 != 0)
        }
        listas = tabelas[0]; caminhos = tabelas[1]
        documentos = l.numero().toInt()
        repeat(5) { l.numero() }
        media = if (documentos == 0) 1.0 else l.numero().toDouble() / documentos
    }

    /** Idioma do texto, como "por": decide como as palavras foram reduzidas ao radical. */
    val idioma: String = valor(listas, byteArrayOf(0, 0xc0.toByte()) + "language".toByteArray())?.toString(Charsets.UTF_8).orEmpty()

    /** Os melhores artigos para a pergunta, com o mesmo cálculo de relevância (BM25) do Kiwix. */
    fun procurar(consulta: String, maximo: Int = 20): List<Achado> {
        val termos = consulta.palavras().map(::radical).distinct().filter { it.toByteArray().size <= MAIOR_TERMO }
        val achadas = termos.mapNotNull(::ocorrencias)
        if (achadas.isEmpty()) return emptyList()
        val pesos = HashMap<Int, Double>()
        for (lista in achadas) {
            val raro = (documentos - lista.documentos.size + 0.5) / (lista.documentos.size + 0.5)
            val peso = ln(if (raro < 2) raro * 0.5 + 1 else raro)
            for (i in lista.documentos.indices) {
                val vezes = lista.vezes[i].toDouble()
                val comprimento = max(comprimentos.de(lista.documentos[i]) / media, 0.5)
                pesos.merge(lista.documentos[i], peso * 2 * vezes / (0.5 * comprimento + 0.5 + vezes), Double::plus)
            }
        }
        return pesos.entries.sortedWith(compareByDescending<Map.Entry<Int, Double>> { it.value }.thenBy { it.key }).asSequence()
            .mapNotNull { (documento, peso) -> valor(caminhos, ordenado(documento))?.let { Achado(it.toString(Charsets.UTF_8), peso) } }.take(maximo).toList()
    }

    internal fun contem(termo: String): Boolean = valor(listas, chave(termo)) != null

    private fun radical(palavra: String): String {
        if (idioma == "por" || idioma == "pt") return Radical.portugues(palavra)
        // Outros idiomas: o radical quase sempre é o começo da palavra. Fica o maior começo que existe no índice.
        for (tamanho in palavra.length downTo max(3, palavra.length - 5)) {
            val comeco = palavra.take(tamanho)
            if (valor(listas, chave(comeco)) != null) return comeco
        }
        return palavra
    }

    private class Lista(val documentos: IntArray, val vezes: IntArray) {
        fun de(documento: Int): Int = documentos.binarySearch(documento).let { if (it >= 0) vezes[it] else 0 }
    }

    private val comprimentos: Lista by lazy { ler(byteArrayOf(0, 0xe0.toByte()), semFim = true) ?: Lista(IntArray(0), IntArray(0)) }

    private fun ocorrencias(termo: String): Lista? = ler(chave(termo), semFim = false)

    /** Junta todos os pedaços da lista de um termo: o primeiro tem a contagem, os outros trazem o número do documento na chave. */
    private fun ler(chave: ByteArray, semFim: Boolean): Lista? {
        val cursor = Cursor(listas)
        if (!cursor.ir(chave)) return null
        var pedaco = Leitor(cursor.conteudo(), 0)
        // A lista de comprimentos não diz quantos tem: é um por documento.
        val quantos = pedaco.numero().toInt().let { if (semFim) documentos else it }
        pedaco.numero()
        if (quantos !in 0..documentos) throw LivroInvalido("Índice de busca estragado")
        val documentos = IntArray(quantos)
        val vezes = IntArray(quantos)
        var n = 0
        var documento = pedaco.numero() + 1
        while (true) {
            val ultimo = pedaco.byte() == '1'.code
            pedaco.numero()
            while (true) {
                if (n >= quantos) throw LivroInvalido("Índice de busca estragado")
                documentos[n] = documento.toInt()
                vezes[n++] = pedaco.numero().toInt()
                if (pedaco.acabou) break
                documento += pedaco.numero() + 1
            }
            if (ultimo) break
            if (!cursor.proximo()) throw LivroInvalido("Índice de busca estragado")
            val k = cursor.chave
            val prefixo = if (semFim) chave else chave + 0
            if (k.size <= prefixo.size || !k.copyOfRange(0, prefixo.size).contentEquals(prefixo)) throw LivroInvalido("Índice de busca estragado")
            documento = desordenado(k, prefixo.size)
            pedaco = Leitor(cursor.conteudo(), 0)
        }
        return Lista(documentos.copyOf(n), vezes.copyOf(n))
    }

    private fun valor(tabela: Tabela, chave: ByteArray): ByteArray? = Cursor(tabela).run { if (ir(chave)) conteudo() else null }

    private fun chave(termo: String) = termo.toByteArray()

    /** Percorre as folhas de uma tabela em ordem de chave. */
    private inner class Cursor(private val tabela: Tabela) {
        private val blocos = arrayOfNulls<ByteArray>(tabela.nivel + 1)
        private val lugares = IntArray(tabela.nivel + 1)

        private fun ByteArray.dois(i: Int) = (this[i].toInt() and 0xff shl 8) or (this[i + 1].toInt() and 0xff)
        private fun ByteArray.itens() = (dois(9) - COMECO) / 2
        private fun ByteArray.item(i: Int) = dois(COMECO + i * 2)

        private fun ler(numero: Long, nivel: Int): ByteArray {
            val b = ByteArray(tabela.bloco)
            dados.ler(numero * tabela.bloco, b)
            if (b[4].toInt() != nivel || b.dois(9) !in COMECO..b.size) throw LivroInvalido("Índice de busca estragado")
            return b
        }

        private fun filho(b: ByteArray, i: Int): Long = b.item(i).let { (b.dois(it).toLong() shl 16) or b.dois(it + 2).toLong() }
        private fun chaveDe(b: ByteArray, i: Int, folha: Boolean): ByteArray = (b.item(i) + if (folha) 2 else 4).let { b.copyOfRange(it + 1, it + 1 + (b[it].toInt() and 0xff)) }

        /** Vai até a primeira parte do item com esta chave. */
        fun ir(alvo: ByteArray): Boolean {
            if (tabela.vazia) return false
            var numero = tabela.raiz
            for (nivel in tabela.nivel downTo 1) {
                val b = ler(numero, nivel)
                // O último ramo cuja chave não passa do alvo. A primeira chave de cada ramo é vazia.
                var de = 0
                var ate = b.itens()
                while (ate - de > 1) {
                    val meio = (de + ate) ushr 1
                    val ordem = comparar(chaveDe(b, meio, false), alvo)
                    // Item partido entre folhas: a chave se repete com o número da parte, e a busca quer a primeira.
                    val parte = if (ordem == 0) (b.item(meio) + 4).let { b.dois(it + 1 + (b[it].toInt() and 0xff)) } else 1
                    if (ordem < 0 || ordem == 0 && parte <= 1) de = meio else ate = meio
                }
                blocos[nivel] = b; lugares[nivel] = de
                numero = filho(b, de)
            }
            val folha = ler(numero, 0)
            blocos[0] = folha
            var de = 0
            var ate = folha.itens()
            while (de < ate) {
                val meio = (de + ate) ushr 1
                if (comparar(chaveDe(folha, meio, true), alvo) < 0) de = meio + 1 else ate = meio
            }
            lugares[0] = de
            return de < folha.itens() && chave.contentEquals(alvo)
        }

        val chave: ByteArray get() = chaveDe(blocos[0]!!, lugares[0], true)

        private fun avancar(nivel: Int): Boolean {
            if (nivel > tabela.nivel) return false
            if (++lugares[nivel] < blocos[nivel]!!.itens()) return true
            if (!avancar(nivel + 1)) return false
            blocos[nivel] = ler(filho(blocos[nivel + 1]!!, lugares[nivel + 1]), nivel)
            lugares[nivel] = 0
            return true
        }

        fun proximo(): Boolean = avancar(0)

        /** Conteúdo do item atual, juntando as partes e descomprimindo se preciso. Deixa o cursor na última parte. */
        fun conteudo(): ByteArray {
            val saida = ByteArrayOutputStream()
            var comprimido = false
            while (true) {
                val b = blocos[0]!!
                val i = b.item(lugares[0])
                val marca = b.dois(i)
                val primeira = marca and 0x2000 != 0
                comprimido = marca and 0x8000 != 0
                val inicio = i + 3 + (b[i + 2].toInt() and 0xff) + if (primeira) 0 else 2
                val fim = i + (marca and 0x1fff) + 3
                if (inicio > fim || fim > b.size) throw LivroInvalido("Índice de busca estragado")
                saida.write(b, inicio, fim - inicio)
                if (saida.size() > MAIOR_CONTEUDO) throw LivroInvalido("Índice de busca estragado")
                if (marca and 0x4000 != 0) break
                if (!proximo()) throw LivroInvalido("Índice de busca estragado")
            }
            return if (comprimido) descomprimir(saida.toByteArray()) else saida.toByteArray()
        }

        private fun descomprimir(bytes: ByteArray): ByteArray {
            val motor = Inflater(true)
            try {
                motor.setInput(bytes + 0)
                val saida = ByteArrayOutputStream()
                val bloco = ByteArray(8192)
                while (!motor.finished()) {
                    val n = motor.inflate(bloco)
                    if (n == 0 && (motor.needsInput() || motor.needsDictionary()) || saida.size() > MAIOR_CONTEUDO) throw LivroInvalido("Índice de busca estragado")
                    saida.write(bloco, 0, n)
                }
                return saida.toByteArray()
            } catch (erro: java.util.zip.DataFormatException) {
                throw LivroInvalido("Índice de busca estragado: ${erro.message}")
            } finally {
                motor.end()
            }
        }
    }

    /** Números de 7 em 7 bits, do menor para o maior; o último tem o bit alto apagado. */
    private class Leitor(private val b: ByteArray, private var i: Int) {
        val acabou get() = i >= b.size

        fun byte(): Int = if (acabou) throw LivroInvalido("Índice de busca cortado") else b[i++].toInt() and 0xff
        fun pular(quantos: Int) { i += quantos }

        fun numero(): Long {
            var valor = 0L
            var casa = 0
            while (true) {
                val parte = byte()
                valor = valor or ((parte and 0x7f).toLong() shl casa)
                if (parte < 0x80) return valor
                casa += 7
                if (casa > 56) throw LivroInvalido("Índice de busca estragado")
            }
        }
    }

    companion object {
        private val MARCA = byteArrayOf(0x0f, 0x0d) + "Xapian Glass".toByteArray()
        private const val TABELAS = 6
        private const val COMECO = 11
        private const val MAIOR_TERMO = 64
        private const val MAIOR_CONTEUDO = 16 shl 20

        /** Número em bytes que ficam na ordem certa: os primeiros bits ligados dizem quantos bytes vêm além de dois. */
        internal fun ordenado(numero: Int): ByteArray {
            val bits = 32 - numero.countLeadingZeroBits()
            val bytes = max(2, (bits + 5) / 7)
            val saida = ByteArray(bytes)
            for (i in 0 until bytes) saida[bytes - 1 - i] = if (i < 4) (numero ushr (8 * i)).toByte() else 0
            saida[0] = (saida[0].toInt() or (0xff00 ushr (bytes - 2))).toByte()
            return saida
        }

        internal fun desordenado(b: ByteArray, de: Int): Long {
            val extras = (b[de].toInt() and 0xff).let { primeiro -> (0..7).first { primeiro and (0x80 shr it) == 0 } }
            if (de + 2 + extras > b.size) throw LivroInvalido("Índice de busca estragado")
            var valor = (b[de].toInt() and (0x7f shr extras)).toLong()
            for (i in 1 until 2 + extras) valor = (valor shl 8) or (b[de + i].toLong() and 0xff)
            return valor
        }
    }
}

/** Palavras como o índice as separa: sem acento, em minúsculas, só letras e números. */
internal fun String.palavras(): List<String> = semAcento().split(Regex("[^\\p{L}\\p{N}_]+")).filter(String::isNotEmpty)
