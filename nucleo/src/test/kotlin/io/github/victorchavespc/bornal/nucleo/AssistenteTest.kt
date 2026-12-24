package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistenteTest {
    @Test fun escolheOModeloPelaMemoria() {
        assertEquals(ModelosDeIa.E4B, ModelosDeIa.para(11L shl 30))
        assertEquals(ModelosDeIa.E2B, ModelosDeIa.para(7L shl 30))
        assertTrue(ModelosDeIa.apertado(3L shl 30)); assertFalse(ModelosDeIa.apertado(7L shl 30))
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
