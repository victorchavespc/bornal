package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FarolTest {
    @Test fun muralGuardaLimpaEContem() {
        val guardados = mutableListOf<List<Recado>>()
        val mural = Mural { guardados += it }
        assertEquals(Mural.Resultado.ESCRITO, mural.escrever(" Ana\n", " Estou na praça\n\u202Eoi\u0000 ", "a", 1_000))
        assertEquals("Ana" to "Estou na praça\noi", mural.todos().single().let { it.quem to it.texto })
        assertEquals(Mural.Resultado.VAZIO, mural.escrever("Ana", " \u200B\n ", "a", 1_000))
        assertEquals(Mural.Resultado.ESCRITO, mural.escrever("Ana", "Estou na praça\noi", "a", 1_001)); assertEquals(1, mural.todos().size)
        repeat(Mural.POR_JANELA - 1) { assertEquals(Mural.Resultado.ESCRITO, mural.escrever("", "n$it", "a", 2_000)) }
        assertEquals(Mural.Resultado.DEPRESSA_DEMAIS, mural.escrever("", "mais um", "a", 3_000))
        assertEquals(Mural.Resultado.ESCRITO, mural.escrever("", "de outro", "b", 3_000)); assertEquals("de outro", mural.todos().first().texto)
        assertEquals(Mural.Resultado.ESCRITO, mural.escrever("", "depois", "a", 63_001))
        assertEquals(Mural.MAIOR_TEXTO, Mural().apply { escrever("x", "y".repeat(9_000), "c", 0) }.todos().single().texto.length)
        repeat(300) { mural.escrever("", "muitos $it", "p$it", 90_000) }; assertEquals(Mural.MAIS_RECADOS, mural.todos().size)
        assertEquals(guardados.last(), Mural.ler(Mural.paraTexto(guardados.last())))
        val id = mural.todos().first().id; mural.apagar(id); assertTrue(mural.todos().none { it.id == id })
    }

    @Test fun vitrineSoMostraPacotesELimpaOQueVemDeFora() {
        val sha = "a".repeat(64)
        fun item(caminho: String, tamanho: Long = 1) = ItemIndice(caminho, TipoItem.BIBLIOTECA, "1", caminho, tamanho, sha)
        val indice = Indice(itens = listOf(item("Instalar-Bornal.apk"), item("biblioteca/a.zim"), item("mapas/b.map"), item("indice.json"), item("exportados/c.gpx"), item("pessoal/d")))
        val vitrine = Vitrine.de(indice, "0.2.0", 5) { it.caminho != "mapas/b.map" }
        assertEquals(listOf("biblioteca/a.zim"), vitrine.itens.map { it.caminho }); assertEquals("Instalar-Bornal.apk", vitrine.instalador!!.caminho)
        assertEquals(vitrine, Vitrine.ler(vitrine.paraTexto()))
        val ruim = Vitrine(versao = "x".repeat(99), codigo = 1, instalador = item("biblioteca/x.apk"), itens = listOf("../a", "/a", "indice.json", "Instalar-Bornal.apk", "pessoal/a", "PESSOAL/a", "biblioteca/../pessoal/a", "biblioteca/", "biblioteca", "exportados/a", "biblioteca/a.parcial", "mapas/ok").map { item(it) } + item("ia/negativo", -1))
        val lida = Vitrine.ler(ruim.paraTexto())
        assertEquals(listOf("mapas/ok"), lida.itens.map { it.caminho }); assertNull(lida.instalador); assertEquals(40, lida.versao.length)
    }
}
