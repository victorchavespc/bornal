package io.github.victorchavespc.bornal.nucleo

import com.github.luben.zstd.ZstdOutputStream
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class BytesNaMemoria(var bytes: ByteArray) : Bytes {
    override val tamanho get() = bytes.size.toLong()
    override fun ler(posicao: Long, destino: ByteArray, inicio: Int, quantos: Int) { bytes.copyInto(destino, inicio, posicao.toInt(), posicao.toInt() + quantos) }
    override fun close() = Unit
}

/** Monta um livro ZIM pequeno, com as três compressões, desvio, títulos e índice, para testar sem baixar nada. */
object LivroDeProva {
    /** Escrita de novo aqui, para o livro de prova não herdar um erro do leitor. */
    private fun ordem(a: ByteArray, b: ByteArray): Int = a.zip(b).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> (x.toInt() and 255) - (y.toInt() and 255) } ?: (a.size - b.size)

    private class Item(val caminho: String, val titulo: String, val tipo: String?, val conteudo: ByteArray = ByteArray(0), val para: String? = null, val grupo: Int = 0)

    /** Com as marcas que as páginas da Wikipédia trazem, e sem o aviso da largura do celular, que nem todo livro tem. */
    private fun pagina(nome: String, texto: String) =
        "<!DOCTYPE html><html><head><title>$nome</title><link rel=\"stylesheet\" href=\"estilo.css\"></head><body class=\"mediawiki\"><h1 class=\"firstHeading\">$nome</h1><div class=\"mw-parser-output\"><p>$texto</p></div></body></html>"

    /** O Zstandard do app só roda em Android: os testes dele na máquina usam [zstd] falso. Livro [deWiki] abre sem código nenhum. */
    fun montar(artigos: Map<String, String>, indice: ByteArray? = null, zstd: Boolean = true, nome: String = "Livro de prova", deWiki: Boolean = false): ByteArray {
        val itens = mutableListOf(
            Item("C/estilo.css", "", "text/css", "body{}".toByteArray(), grupo = 1),
            Item("C/desvio", "Um desvio", null, para = "C/" + artigos.keys.first()),
            Item("M/Language", "", "text/plain", "por".toByteArray(), grupo = 2),
            Item("M/Title", "", "text/plain", nome.toByteArray(), grupo = 2),
            Item("W/mainPage", "", null, para = "C/" + artigos.keys.first()),
        )
        artigos.entries.forEachIndexed { i, (artigo, texto) -> itens += Item("C/$artigo", artigo.replace('_', ' '), "text/html", pagina(artigo, texto).toByteArray(), grupo = i % 2) }
        if (deWiki) itens += Item("M/Scraper", "", "text/plain", "mwoffliner 1.17.5".toByteArray(), grupo = 2)
        if (indice != null) itens += Item("X/fulltext/xapian", "", "application/octet-stream+xapian", indice, grupo = 2)
        itens += Item("X/listing/titleOrdered/v1", "", "application/octet-stream+zimlisting", grupo = 3)
        itens.sortWith { a, b -> ordem(a.caminho.toByteArray(), b.caminho.toByteArray()) }
        val numero = itens.withIndex().associate { it.value.caminho to it.index }
        val porTitulo = itens.filter { it.tipo == "text/html" || it.caminho == "C/desvio" }.sortedWith { a, b -> ordem(a.titulo.toByteArray(), b.titulo.toByteArray()) }
        val titulos = ByteBuffer.allocate(porTitulo.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { porTitulo.forEach { putInt(numero.getValue(it.caminho)) } }.array()
        val tipos = itens.mapNotNull { it.tipo }.distinct()

        // 0: zstd; 1: xz; 2: sem compressão; 3: sem compressão, com endereços de 8 bytes.
        val partes = (0..3).map { g -> itens.filter { it.tipo != null && it.grupo == g } }
        val grupos = partes.mapIndexed { g, lista ->
            val largura = if (g == 3) 8 else 4
            val conteudos = lista.map { if (it.caminho.startsWith("X/listing")) titulos else it.conteudo }
            val dentro = ByteArrayOutputStream()
            var onde = (lista.size + 1L) * largura
            fun por(n: Long) = dentro.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(n).array(), 0, largura)
            por(onde); conteudos.forEach { onde += it.size; por(onde) }
            conteudos.forEach(dentro::write)
            val saida = ByteArrayOutputStream()
            saida.write(intArrayOf(if (zstd) 5 else 1, 4, 1, 0x11)[g])
            when {
                g == 0 && zstd -> ZstdOutputStream(saida).use { it.write(dentro.toByteArray()) }
                g == 1 -> XZOutputStream(saida, LZMA2Options(1)).use { it.write(dentro.toByteArray()) }
                else -> saida.write(dentro.toByteArray())
            }
            saida.toByteArray()
        }

        val listaDeTipos = tipos.joinToString("") { "$it\u0000" }.toByteArray() + 0
        val entradas = itens.map { item ->
            val fim = "${item.caminho.drop(2)}\u0000${item.titulo}\u0000".toByteArray()
            ByteBuffer.allocate(16 + fim.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort((if (item.tipo == null) 0xffff else tipos.indexOf(item.tipo)).toShort()); put(0); put(item.caminho[0].code.toByte()); putInt(0)
                if (item.tipo == null) putInt(numero.getValue(item.para!!)) else { putInt(item.grupo); putInt(partes[item.grupo].indexOf(item)) }
                put(fim)
            }.let { it.array().copyOf(it.position()) }
        }
        val inicioDasEntradas = 80L + listaDeTipos.size
        val enderecos = inicioDasEntradas + entradas.sumOf { it.size }
        val enderecosDosGrupos = enderecos + itens.size * 8
        val inicioDosGrupos = enderecosDosGrupos + grupos.size * 8
        val conferencia = inicioDosGrupos + grupos.sumOf { it.size }
        val livro = ByteBuffer.allocate(conferencia.toInt() + 16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x044D495A); putShort(6); putShort(1); put(ByteArray(16)); putInt(itens.size); putInt(grupos.size)
            putLong(enderecos); putLong(-1); putLong(enderecosDosGrupos); putLong(80); putInt(numero.getValue("W/mainPage")); putInt(-1); putLong(conferencia)
            put(listaDeTipos); entradas.forEach(::put)
            entradas.runningFold(inicioDasEntradas) { onde, e -> onde + e.size }.dropLast(1).forEach(::putLong)
            grupos.runningFold(inicioDosGrupos) { onde, g -> onde + g.size }.dropLast(1).forEach(::putLong)
            grupos.forEach(::put)
        }.array()
        MessageDigest.getInstance("MD5").digest(livro.copyOf(conferencia.toInt())).copyInto(livro, conferencia.toInt())
        return livro
    }
}
