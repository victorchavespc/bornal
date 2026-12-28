package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistenteTest {
    @Test fun escolheOModeloPelaMemoria() {
        // O que o Android informa em celulares vendidos com 16, 12, 8, 6, 4 e 3 GB.
        val informa = mapOf(16 to 15.1, 12 to 11.2, 8 to 7.3, 6 to 5.5, 4 to 3.6, 3 to 2.7).mapValues { (it.value * (1L shl 30)).toLong() }
        assertEquals(listOf(ModelosDeIa.E4B, ModelosDeIa.E4B, ModelosDeIa.E2B, ModelosDeIa.E2B), listOf(16, 12, 8, 6).map { ModelosDeIa.para(informa.getValue(it)) })
        assertEquals(ModelosDeIa.LEQUE.first().pacote, ModelosDeIa.para(informa.getValue(3)))
        assertTrue(ModelosDeIa.apertado(informa.getValue(3))); assertFalse(ModelosDeIa.apertado(informa.getValue(4)))
        ModelosDeIa.LEQUE.zipWithNext { leve, forte -> assertTrue("da mais leve à mais forte", leve.pacote.tamanho < forte.pacote.tamanho && leve.celular <= forte.celular) }
        assertEquals("modelo de fora não fala depois do guia", Alcance.GUIAS, ModelosDeIa.alcance(null))
        ModelosDeIa.TODOS.forEach { assertTrue(it.sha256!!.ehSha256()); assertTrue(it.url.startsWith("https://huggingface.co/litert-community/")) }
    }

    @Test fun mostraSoLinhaInteiraEConferida() {
        val conferente = Conferente(listOf(Passagem(Procedencia.DeGuia("x", 0), "Queimadura: Faça agora", "1. Deixe água corrente fresca por 20 minutos.\n2. Cubra com pano limpo.")), "queimei")
        val aoVivo = RespostaAoVivo(conferente)
        assertFalse(aoVivo.juntar("Deixe água corrente fresca por 20 ").achou)
        assertFalse(aoVivo.juntar("minutos. [1]").achou)
        assertEquals(1, aoVivo.juntar("\nPasse manteiga. [1]\nCubra").linhas.size)
        assertEquals(RespostaConferida(listOf(LinhaConferida("Deixe água corrente fresca por 20 minutos.", listOf(1)), LinhaConferida("Cubra com pano limpo.", listOf(1))), 1), aoVivo.run { juntar(" com pano limpo. [1]"); terminar() })
    }

    @Test fun percebeNumeroTrocadoNaTraducao() {
        assertFalse(Tradutor.numerosDiferentes("Tome 2 comprimidos a cada 8 horas", "Take 2 tablets every 8 hours"))
        assertTrue(Tradutor.numerosDiferentes("Tome 2 comprimidos a cada 8 horas", "Take 2 tablets every 6 hours"))
        assertFalse(Tradutor.numerosDiferentes("Ligue 192", "اتصل ١٩٢"))
    }

    @Test fun fotoSoTrazOTextoEscrito() {
        assertEquals(LeituraDeFoto.Lida("PERIGO\nAlta tensão", false), LeituraDeFoto.ler("TIPO: PLACA\nTEXTO:\nPERIGO\nAlta tensão"))
        assertEquals(LeituraDeFoto.Lida("", true), LeituraDeFoto.ler("TIPO: COGUMELO\nTEXTO: NADA"))
        assertEquals(LeituraDeFoto.Lida("Paracetamol 500 mg", false), LeituraDeFoto.ler("**TIPO:** COMPRIMIDO\n**TEXTO:**\nParacetamol 500 mg"))
        // Assinatura do fotógrafo e marca do comprimido não dizem o que é a coisa: o texto aparece, e a recusa também.
        assertEquals(LeituraDeFoto.Lida("Fulano Fotos", true), LeituraDeFoto.ler("TIPO: ANIMAL\nTEXTO:\nFulano Fotos"))
        assertEquals(LeituraDeFoto.Lida("99K", true), LeituraDeFoto.ler("TIPO: COMPRIMIDO\nTEXTO:\n99K"))
        assertEquals(LeituraDeFoto.Lida("Trilha da praia\nMuseu do Mar\nHospital e aeroporto", false), LeituraDeFoto.ler("TIPO: PLANTA\nTEXTO:\nTrilha da praia\nMuseu do Mar\nHospital e aeroporto"))
        // Fora do formato, nada aparece: a IA pode ter descrito o que viu.
        assertEquals(LeituraDeFoto.Lida("", false), LeituraDeFoto.ler("Esta é uma jararaca, cobra venenosa."))
        assertEquals(LeituraDeFoto.Lida("", true), LeituraDeFoto.ler("TIPO: ANIMAL\nEsta é uma jararaca."))
    }

    @Test fun tiraOTextoDaPagina() {
        val html = "<html><head><title>x</title><style>p{}</style></head><body class='a'><script>var a=1<2;</script><h2>Tratamento</h2><p>Lave com &aacute;gua&nbsp;e sab&#227;o<sup>[1]</sup>.</p><table><tr><td>fora</td></tr></table><ul><li>A &amp; B</li></ul></body></html>"
        assertEquals("Tratamento\nLave com &aacute;gua e sabão.\nA & B", TextoDaPagina.ler(html))
    }
}
