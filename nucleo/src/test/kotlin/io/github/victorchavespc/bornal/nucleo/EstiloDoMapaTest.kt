package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EstiloDoMapaTest {
    private val cores = mapOf("claro" to CoresDoMapa.CLARO, "escuro" to CoresDoMapa.ESCURO, "sol" to CoresDoMapa.SOL, "vermelho" to CoresDoMapa.VERMELHO)
    private val bahia = FonteDeMapa("ba", "pmtiles://file:///x/ruas-ba.pmtiles", listOf(-46.7, -18.4, -37.3, -8.5))

    @Test fun estiloValidoEmTodasAsAparencias() {
        for ((nome, cor) in cores) for (satelites in listOf(emptyList(), listOf(FonteDeMapa("itaberaba", "pmtiles://file:///x/s.pmtiles", bahia.caixa)))) {
            val estilo = GeoJson.confere(EstiloDoMapa.montar("pmtiles://asset://mundo.pmtiles", listOf(bahia), satelites, cor, "asset://fontes/{fontstack}/{range}.pbf")).jsonObject
            val fontes = estilo.getValue("sources").jsonObject.keys; val camadas = estilo.getValue("layers").jsonArray.map { it.jsonObject }
            assertEquals(camadas.size, camadas.map { it.getValue("id") }.toSet().size)
            for (c in camadas) c["source"]?.let { assertTrue("$nome ${c["id"]}", it.jsonPrimitive.content in fontes) }
            assertTrue(EstiloDoMapa.PREENCHIDAS.all { it in fontes })
        }
    }

    /** Grava os estilos para conferir no navegador, quando se pede. */
    @Test fun gravaParaOlhar() {
        val saida = System.getenv("BORNAL_ESTILOS") ?: return
        for ((nome, cor) in cores) for (foto in listOf(false, true)) File(saida, "$nome${if (foto) "-foto" else ""}.json").writeText(EstiloDoMapa.montar(
            "pmtiles://http://localhost:8123/mundo.pmtiles", listOf(bahia.copy(endereco = "pmtiles://http://localhost:8123/ruas.pmtiles")),
            if (foto) listOf(FonteDeMapa("itaberaba", "pmtiles://http://localhost:8123/sat.pmtiles", bahia.caixa)) else emptyList(), cor, "http://localhost:8123/fontes/{fontstack}/{range}.pbf",
        ))
    }

    @Test fun geojson() {
        assertEquals("""{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"nome":"a\"b","ordem":2},"geometry":{"type":"Point","coordinates":[-40.3,-12.5]}}]}""", GeoJson.colecao(listOf(GeoJson.ponto(Lugar(-12.5, -40.3), mapOf("nome" to "a\"b", "ordem" to 2, "nada" to null)))))
    }
}
