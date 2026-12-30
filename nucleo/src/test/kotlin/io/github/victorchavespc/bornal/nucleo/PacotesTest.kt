package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacotesTest {
    private fun catalogo() = javaClass.getResourceAsStream("/livro/catalogo.xml")!!.use(CatalogoKiwix::ler)

    @Test fun leOCatalogo() {
        val medicina = catalogo().first { it.id == "wikipedia_pt_medicine/maxi" }
        assertEquals("2026-10", medicina.versao); assertEquals("por", medicina.idioma); assertEquals(TipoItem.BIBLIOTECA, medicina.tipo)
        assertEquals("biblioteca/wikipedia_pt_medicine_maxi_2026-10.zim", medicina.caminho)
        assertTrue(medicina.url, medicina.url.startsWith("https://") && medicina.url.endsWith(".zim"))
        assertEquals(medicina.url + ".sha256", medicina.urlDoSha256)
        assertTrue(medicina.tamanho > 100_000_000); assertTrue(medicina.nome.isNotBlank())
    }

    @Test fun catalogoComCaminhoMaliciosoNaoEntra() {
        fun entrada(url: String) = """<feed xmlns="http://www.w3.org/2005/Atom"><entry><name>x</name><title>X</title><link rel="http://opds-spec.org/acquisition/open-access" href="$url" length="10"/></entry></feed>""".byteInputStream()
        assertEquals(1, CatalogoKiwix.ler(entrada("https://a.org/x_2026-01.zim")).size)
        listOf("http://a.org/x.zim", "https://a.org/..zim", "https://a.org/x.apk", "https://a.org/%2e%2e%2fx.zim", "https://a.org/").forEach { assertTrue(it, CatalogoKiwix.ler(entrada(it)).isEmpty()) }
    }

    @Test fun kitCabeNoEspacoEComecaPeloMaisUtil() {
        val tudo = catalogo()
        val giga = 1_000_000_000L
        for (espaco in listOf(0L, giga / 5, giga / 2, giga * 3, giga * 10, giga * 50)) assertTrue(Kit.montar(tudo, espaco).sumOf { it.tamanho } <= espaco)
        assertEquals(listOf("wikipedia_pt_medicine/nopic", "wikivoyage_pt_all/maxi"), Kit.montar(tudo, giga / 5).map { it.id })
        assertEquals("wikipedia_pt_all/mini", Kit.montar(tudo, giga * 3)[1].id)
        assertEquals("wikipedia_pt_all/nopic", Kit.montar(tudo, giga * 10)[1].id)
        assertTrue(Kit.montar(tudo, giga * 50).none { it.idioma != "por" })
        // Os mapas entram todos ou nenhum, logo depois da medicina.
        val mapas = listOf(Pacote("ruas", "Ruas", TipoItem.MAPA, "2026-12", "https://exemplo.invalid/r", giga / 4, "mapas/r"), Pacote("quadro", "Caminhos", TipoItem.ROTA, "2026-12", "https://exemplo.invalid/q", giga / 4, "rotas/q"))
        assertEquals(listOf("ruas", "quadro"), Kit.montar(tudo, giga * 3, mapas).map { it.id }.subList(1, 3))
        assertTrue(Kit.montar(tudo, giga * 3, mapas).sumOf { it.tamanho } <= giga * 3)
        assertTrue(Kit.montar(tudo, giga / 5, mapas).none { it in mapas })
        // A voz vem primeiro e também respeita o espaço.
        val voz = Pacote("ia/voz-natural", "Voz natural", TipoItem.IA, "1", "https://exemplo.invalid/v", giga / 20, "ia/v")
        assertEquals(voz, Kit.montar(tudo, giga * 3, mapas, voz).first()); assertTrue(voz !in Kit.montar(tudo, giga / 50, mapas, voz))
        for (espaco in listOf(0L, giga / 20, giga / 5, giga * 3)) assertTrue(Kit.montar(tudo, espaco, mapas, voz).sumOf { it.tamanho } <= espaco)
        val ditado = PacoteDeDitado.ATUAL
        assertTrue(ditado in Kit.montar(tudo, giga * 10, mapas, voz, listOf(ditado))); assertTrue("Num kit pequeno, livro e mapa valem mais", ditado !in Kit.montar(tudo, giga * 3, mapas, voz, listOf(ditado)))
        for (espaco in listOf(giga * 3, giga * 4, giga * 10)) assertTrue(Kit.montar(tudo, espaco, mapas, voz, listOf(ditado)).sumOf { it.tamanho } <= espaco)
    }

    @Test fun projetosDoGitHub() {
        listOf("torvalds/linux", " https://github.com/torvalds/linux ", "github.com/torvalds/linux/", "https://www.github.com/torvalds/linux/tree/master/kernel", "https://github.com/torvalds/linux.git").forEach { assertEquals(it, "torvalds/linux", Projeto.ler(it)) }
        listOf("", "linux", "https://example.com/a/b", "../..", "a/..", "a b/c", "https://github.com/a", "a/b?x=1").forEach { assertNull(it, Projeto.ler(it)) }
        val p = Projeto.pacote("Dono/Um.Projeto", "2026-12-24")
        assertEquals("biblioteca/codigo/dono-um.projeto.zip", p.caminho); assertEquals("https://codeload.github.com/Dono/Um.Projeto/zip/HEAD", p.url)
    }
}
