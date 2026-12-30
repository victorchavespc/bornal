package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadroTest {
    private fun Quadro.confere(x: Float, y: Float, lado: Float) { assertEquals(x, this.x, 0.01f); assertEquals(y, this.y, 0.01f); assertEquals(lado, this.lado, 0.01f) }

    @Test fun comecaNoMeioENaoSaiDaFoto() {
        val meio = Quadro.doMeio(1600, 1200)
        meio.confere(200f, 0f, 1200f)
        meio.mover(1f, 1f).confere(400f, 0f, 1200f); meio.mover(-9f, -9f).confere(0f, 0f, 1200f)
    }

    @Test fun oPontoSobOsDedosFicaParado() {
        val perto = Quadro.doMeio(1600, 1200).aproximar(2f, 0.25f, 0.75f)
        assertEquals(600f, perto.lado, 0.01f)
        assertEquals(200f + 0.25f * 1200, perto.x + 0.25f * 600, 0.01f); assertEquals(0.75f * 1200, perto.y + 0.75f * 600, 0.01f)
        perto.aproximar(0.5f, 0.25f, 0.75f).confere(200f, 0f, 1200f)
        perto.aproximar(1000f).let { assertEquals(160f, it.lado, 0.01f) }
        Quadro.doMeio(1600, 1200).aproximar(0.1f).confere(200f, 0f, 1200f)
    }

    @Test fun aReguaVaiEVolta() {
        val q = Quadro.doMeio(1600, 1200)
        listOf(0f, 0.3f, 0.7f, 1f).forEach { assertEquals(it, q.comPerto(it).perto, 0.001f) }
        assertEquals("Foto pequena não aproxima", 0f, Quadro.doMeio(100, 90).comPerto(1f).perto, 0f)
    }

    @Test fun oRecorteCabeSempre() {
        val pontos = IntArray(301 * 299)
        var q = Quadro.doMeio(301, 299)
        repeat(200) { i -> q = q.aproximar(if (i % 3 == 0) 0.83f else 1.11f, (i % 7) / 6f, (i % 5) / 4f).mover((i % 9 - 4) / 5f, (i % 11 - 5) / 5f); assertTrue(q.recortar(pontos).olhadas().isNotEmpty()) }
    }
}
