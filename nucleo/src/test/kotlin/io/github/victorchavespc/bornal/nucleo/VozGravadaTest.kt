package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VozGravadaTest {
    private fun bytes(dados: ByteArray) = object : Bytes {
        override val tamanho = dados.size.toLong()
        override fun ler(posicao: Long, destino: ByteArray, inicio: Int, quantos: Int) { dados.copyInto(destino, inicio, posicao.toInt(), posicao.toInt() + quantos) }
        override fun close() = Unit
    }
    private val sons = mapOf("Passo 1. Lave as mãos." to ByteArray(30) { 1 }, "Ligue um nove dois." to ByteArray(50) { 2 }, "Espere." to ByteArray(7) { 3 })
    private val pacote = VozGravada.montar(sons)

    @Test fun cadaFraseAchaOSeuSom() {
        val voz = VozGravada.abrir(bytes(pacote))
        assertEquals(3, voz.frases)
        sons.forEach { (frase, som) -> voz.som(frase)!!.let { assertArrayEquals(frase, som, pacote.copyOfRange(it.comeco.toInt(), it.comeco.toInt() + it.tamanho)) } }
        assertEquals(voz.som("Espere."), voz.som("  Espere. ")); assertNull(voz.som("Espere!"))
    }

    /** Uma frase sem gravação faz o texto inteiro ir para a voz do aparelho. */
    @Test fun textoSoTocaSeTiverTodasAsFrases() {
        val voz = VozGravada.abrir(bytes(pacote))
        assertEquals(listOf(30, 50), voz.sons(Locucao.de("1. Lave as mãos. Ligue 192."))!!.map { it.first.tamanho })
        assertNull(voz.sons(Locucao.de("1. Lave as mãos. Chame ajuda."))); assertNull(voz.sons(emptyList()))
    }

    @Test fun recusaArquivoEstragado() {
        assertFalse(VozGravada.ehVoz(bytes("LITERTLM e mais".toByteArray()))); assertTrue(VozGravada.ehVoz(bytes(pacote)))
        val casos = listOf(
            pacote.copyOf(10), pacote.copyOf(40), pacote.copyOf(pacote.size - 1), "nada disso".toByteArray(), ByteArray(0),
            pacote.copyOf().also { it[8] = 0x7F }, pacote.copyOf().also { it[8 + 4 + 8] = 0x7F }, pacote.copyOf().also { it[8 + 4 + 8] = -1 },
            pacote.copyOf().also { for (i in 16..19) it[8 + 4 + i] = 0 }, pacote.copyOf().also { p -> p.copyInto(p, 32, 12, 20) },
        )
        casos.forEachIndexed { i, dados -> assertThrows("caso $i", IOException::class.java) { VozGravada.abrir(bytes(dados)) } }
    }

    /** "Sem gotas" soa como "cem gotas": quem só ouve entende uma dose. Antes de coisa que se conta, o guia diz de outro jeito. */
    @Test fun semNaoSeConfundeComCem() {
        val naoSeConta = setOf("elas", "eles", "gases", "pus", "mais", "antes")
        val duvidosas = VozGravada.frasesDe(Caso.guias()).filter { f -> Regex("(?<!\\p{L})sem (\\p{L}+s)(?!\\p{L})", RegexOption.IGNORE_CASE).findAll(f).any { it.groupValues[1].lowercase() !in naoSeConta } }
        assertTrue(duvidosas.joinToString("\n"), duvidosas.isEmpty())
    }

    /** Tudo o que a tela lê tem de estar na lista do que se grava. */
    @Test fun aListaCobreGuiasEPassos() {
        val guias = Caso.guias()
        val frases = VozGravada.frasesDe(guias)
        val lista = frases.toSet()
        assertEquals(frases.size, lista.size); assertEquals(frases.size, frases.map(VozGravada::chave).toSet().size)
        guias.forEach { g ->
            assertTrue(g.id, Locucao.de(g.textoCorrido()).all { it.texto in lista })
            g.passos.forEachIndexed { i, passo -> assertTrue("${g.id} $i", Locucao.de("${i + 1}. $passo").all { it.texto in lista }) }
        }
        assertTrue("${frases.maxOf { it.length }}", frases.all { it.isNotBlank() && it.length < 600 })
        System.getenv("BORNAL_FRASES")?.let { File(it).writeText(frases.joinToString("\n") { f -> "%016x\t%s\t%s".format(VozGravada.chave(f), f, PorExtenso.de(f)) }) }
        // Quem grava é scripts/voz/gravar.py. Aqui os sons viram o pacote, e o pacote é aberto de volta com todas as frases.
        System.getenv("BORNAL_SONS")?.let { pasta ->
            // Frase que nenhuma tentativa acertou fica de fora: o texto dela segue na voz do aparelho.
            val sons = frases.associateWith { File(pasta, "%016x.ogg".format(VozGravada.chave(it))) }.filterValues { it.exists() }.mapValues { it.value.readBytes() }
            sons.forEach { (f, som) -> assertTrue(f, som.size > 200 && String(som, 0, 4) == "OggS") }
            val pronto = File(System.getenv("BORNAL_VOZ")).apply { writeBytes(VozGravada.montar(sons)) }.readBytes()
            val aberta = VozGravada.abrir(bytes(pronto))
            sons.forEach { (f, som) -> val onde = aberta.som(f)!!; assertTrue(f, som.contentEquals(pronto.copyOfRange(onde.comeco.toInt(), onde.comeco.toInt() + onde.tamanho))) }
        }
        // O que a pessoa ouve inteiro na voz gravada: BORNAL_CONFERE é um pacote pronto, e BORNAL_COBERTURA recebe as leituras que ainda saem pela voz do aparelho.
        System.getenv("BORNAL_CONFERE")?.let { pronto ->
            val voz = VozGravada.abrir(bytes(File(pronto).readBytes()))
            val leituras = guias.flatMap { g -> listOf("guia ${g.id}" to g.textoCorrido()) + g.passos.mapIndexed { i, passo -> "passo ${g.id} ${i + 1}" to "${i + 1}. $passo" } }
            val sem = leituras.filter { (_, texto) -> voz.sons(Locucao.de(texto)) == null }.map { it.first }
            File(System.getenv("BORNAL_COBERTURA")).writeText("guias ${guias.size - sem.count { it.startsWith("guia") }} de ${guias.size}, passos ${leituras.size - guias.size - sem.count { it.startsWith("passo") }} de ${leituras.size - guias.size}\n" + sem.joinToString("") { "$it\n" })
        }
        println("frases ${frases.size} letras ${frases.sumOf { it.length }} maior ${frases.maxOf { it.length }}")
    }
}
