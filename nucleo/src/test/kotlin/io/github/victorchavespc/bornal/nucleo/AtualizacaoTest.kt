package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtualizacaoTest {
    private val boa = ManifestoVersao(
        RegrasAtualizacao.PACOTE, 5, "0.2.0", 29,
        "https://github.com/victorchavespc/bornal/releases/download/v0.2.0/bornal.apk", 1000, "a".repeat(64), listOf("Novo"),
    )

    @Test fun soBaixaVersaoMaiorEOficial() {
        assertEquals(Avaliacao.Baixar(boa), RegrasAtualizacao.avaliar(boa, 4, 37))
        assertEquals(Avaliacao.EmDia, RegrasAtualizacao.avaliar(boa, 5, 37))
        assertEquals(Avaliacao.EmDia, RegrasAtualizacao.avaliar(boa, 6, 37))
        listOf(
            boa.copy(pacote = "outro.app"),
            boa.copy(minSdk = 40),
            boa.copy(url = "http://github.com/victorchavespc/bornal/releases/download/x.apk"),
            boa.copy(url = "https://exemplo.com/bornal.apk"),
            boa.copy(url = "https://github.com/victorchavespc/bornal/releases/download/../../../outro/x.apk"),
            boa.copy(sha256 = "curto"),
            boa.copy(tamanho = 0),
        ).forEach { assertTrue(it.toString(), RegrasAtualizacao.avaliar(it, 4, 37) is Avaliacao.Recusar) }
    }

    @Test fun nuncaInstalaEmUso() {
        assertTrue(RegrasAtualizacao.podeInstalar(naTela = false, ocupacoes = emptySet()))
        assertFalse(RegrasAtualizacao.podeInstalar(naTela = true, ocupacoes = emptySet()))
        Ocupacao.entries.forEach { assertFalse(RegrasAtualizacao.podeInstalar(false, setOf(it))) }
    }

    @Test fun leManifestoComCampoDesconhecido() {
        val texto = """{"pacote":"p","versionCode":1,"versionName":"0","minSdk":29,"url":"u","tamanho":1,"sha256":"s","futuro":true}"""
        assertEquals(1L, ManifestoVersao.ler(texto).versionCode)
    }
}
