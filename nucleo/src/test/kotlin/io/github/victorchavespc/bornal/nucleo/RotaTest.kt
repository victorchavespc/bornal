package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RotaTest {
    private val perfis = File(System.getProperty("bornal.perfis"))
    private val mapas = System.getenv("BORNAL_MAPAS").orEmpty()
    private val itaberaba = Lugar(-12.5268, -40.3080)
    private val salvador = Lugar(-12.9714, -38.5014)

    @Test fun nomeDoArquivoDeRota() {
        assertEquals("W45_S15", Roteirista.quadro(itaberaba)); assertEquals("W40_S15", Roteirista.quadro(salvador)); assertEquals("E0_N45", Roteirista.quadro(Lugar(48.0, 2.0)))
        assertEquals(listOf("W45_S15", "W40_S15"), Roteirista.quadrosEntre(itaberaba, salvador))
    }

    @Test fun numeroDoQuadro() {
        // Valores da especificação do PMTiles.
        assertEquals(listOf(0L, 1L, 2L, 3L, 4L, 5L), listOf(Pmtiles.numero(0, 0, 0), Pmtiles.numero(1, 0, 0), Pmtiles.numero(1, 0, 1), Pmtiles.numero(1, 1, 1), Pmtiles.numero(1, 1, 0), Pmtiles.numero(2, 0, 0)))
        assertEquals(19078479L, Pmtiles.numero(12, 3423, 1763))
    }

    @Test fun semMapaDizQualFalta() {
        try {
            Roteirista(perfis, File("nao-existe")).calcular(itaberaba, salvador, Transporte.CARRO); fail()
        } catch (erro: RotaImpossivel) {
            assertEquals(FalhaDeRota.FALTA_MAPA, erro.falha); assertEquals(listOf("W45_S15", "W40_S15"), erro.faltam)
        }
    }

    @Test fun regraQueNaoCarregaViraFalhaENaoQueda() {
        val pasta = Files.createTempDirectory("rota").toFile()
        try {
            perfis.copyRecursively(pasta)
            val carro = File(pasta, "car-vario.brf")
            val modelo = Regex("---model:(\\S+)").find(carro.readText())!!.groupValues[1]
            Class.forName(modelo)
            carro.writeText(carro.readText().replace(modelo, "nao.existe"))
            File(pasta, "W45_S15.rd5").writeBytes(ByteArray(0))
            Roteirista(pasta, pasta).calcular(itaberaba, Lugar(-12.515321, -40.311074), Transporte.CARRO); fail()
        } catch (erro: RotaImpossivel) {
            assertEquals(FalhaDeRota.ERRO, erro.falha); assertTrue(erro.message.orEmpty().contains("nao.existe"))
        } finally {
            pasta.deleteRecursively()
        }
    }

    @Test fun leAResposta() {
        val rota = Roteirista.ler("""{"features":[{"properties":{"filtered ascend":"12","voicehints":[[1,5,0,80.0,90],[2,13,3,10.0,20]],"times":[0,10,20.5,30]},
            "geometry":{"coordinates":[[-40.3,-12.5,300],[-40.3,-12.499],[-40.299,-12.499],[-40.299,-12.498]]}}]}""", Transporte.PE)
        assertEquals(listOf(Instrucao(1, Manobra.DIREITA), Instrucao(2, Manobra.ROTATORIA, 3), Instrucao(3, Manobra.CHEGADA)), rota.instrucoes)
        assertEquals(12, rota.subida); assertEquals(30f, rota.duracao); assertEquals(331.0, rota.total, 3.0)
        assertEquals(0.0, rota.lugarEm(50.0)!!.second, 0.5); assertEquals(90.0, rota.lugarEm(150.0)!!.second, 0.5)
    }

    @Test fun rotasDeVerdadeNaBahia() {
        assumeTrue("Sem mapas de prova", File(mapas, "W45_S15.rd5").exists())
        val roteirista = Roteirista(perfis, File(mapas))
        val longe = roteirista.calcular(itaberaba, salvador, Transporte.CARRO)
        println("Itaberaba a Salvador: ${distanciaLegivel(longe.total)}, ${duracaoLegivel(longe.duracao)}, ${longe.pontos.size} pontos, ${longe.instrucoes.size} instruções")
        assertTrue(longe.total in 250_000.0..320_000.0); assertTrue(longe.duracao in 10_000f..22_000f)
        assertTrue(longe.pontos.last().metrosAte(salvador) < 250)
        val upa = Lugar(-12.515321, -40.311074)
        for (transporte in Transporte.entries) {
            val rota = roteirista.calcular(itaberaba, upa, transporte)
            println("$transporte: ${distanciaLegivel(rota.total)}, ${duracaoLegivel(rota.duracao)}, ${rota.instrucoes}")
            assertTrue(rota.total in 1_200.0..4_000.0); assertTrue(rota.pontos.last().metrosAte(upa) < 100)
            assertEquals(Manobra.CHEGADA, rota.instrucoes.last().manobra); assertTrue(rota.instrucoes.zipWithNext().all { (a, b) -> a.ponto <= b.ponto })
        }
        val mapa = Pmtiles(BytesDeArquivo(File(mapas, "ruas.pmtiles").inputStream().channel))
        val nomes = NomesDeRua(mapa)
        val comNomes = roteirista.calcular(itaberaba, upa, Transporte.CARRO).comNomes { lugar, rumo -> nomes.em(lugar, rumo) }
        println(comNomes.instrucoes.map { "${it.manobra} ${it.rua}" })
        assertTrue(comNomes.instrucoes.count { it.rua.isNotEmpty() } >= comNomes.instrucoes.size - 2)
        assertEquals(14, mapa.maiorZoom); assertTrue(mapa.cobre(itaberaba)); assertEquals(null, nomes.em(salvador)); assertEquals(null, mapa.quadro(14, 0, 0))
        // No meio do mar não há caminho por perto.
        try { roteirista.calcular(Lugar(-13.4, -37.5), salvador, Transporte.PE); fail() } catch (erro: RotaImpossivel) { println("mar: ${erro.falha} ${erro.message}"); assertEquals(FalhaDeRota.LONGE_DE_CAMINHO, erro.falha) }
    }
}
