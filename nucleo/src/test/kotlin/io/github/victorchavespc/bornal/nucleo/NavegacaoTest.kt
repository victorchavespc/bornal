package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavegacaoTest {
    private val inicio = Lugar(-12.5268, -40.3080)
    private val esquina = inicio.aFrente(1_000.0, 0.0)
    private val fim = esquina.aFrente(600.0, 90.0)
    private fun rota(transporte: Transporte = Transporte.CARRO) = RotaPronta(transporte, listOf(inicio, inicio.aFrente(500.0, 0.0), esquina, fim), listOf(Instrucao(2, Manobra.DIREITA, rua = "Rua A"), Instrucao(3, Manobra.CHEGADA)), floatArrayOf(0f, 50f, 100f, 160f), 0)

    @Test fun andaAvisaEChega() {
        val nav = Navegacao(rota()); val avisos = mutableListOf<Aviso>()
        var ultimo: Andamento? = null
        for (m in 0..990 step 10) ultimo = nav.andar(inicio.aFrente(m.toDouble(), 0.0).aFrente(8.0, 90.0), 5.0, 10.0, 0.0)!!.also { it.aviso?.let(avisos::add); assertEquals(SituacaoNaRota.NO_CAMINHO, it.situacao) }
        assertEquals(listOf(true, false, false), avisos.map { it.siga }); assertNull(avisos.last().metros); assertEquals("Rua A", avisos.last().instrucao.rua)
        assertEquals(250.0, avisos[1].metros!!, 60.0)
        assertEquals(10.0, ultimo!!.metrosAteProxima, 2.0); assertEquals(610.0, ultimo.faltam, 5.0); assertEquals(61f, ultimo.segundos, 2f)
        val fins = (0..600 step 10).map { nav.andar(esquina.aFrente(it.toDouble(), 90.0), 5.0, 10.0, 90.0)!! }
        assertEquals(Manobra.CHEGADA, fins[5].proxima.manobra); assertEquals(SituacaoNaRota.CHEGOU, fins.last().situacao)
        assertEquals(1, fins.count { it.aviso?.metros == null && it.aviso != null })
    }

    /** O mapa mira onde a pessoa vai estar quando ele chegar lá: segue a rota na esquina, para na chegada e não inventa nada fora dela. */
    @Test fun olhaUmPoucoAFrentePelaRota() {
        val nav = Navegacao(rota())
        fun daqui(lugar: Lugar, velocidade: Double, rumo: Double, segundos: Double = 1.0, idade: Double = 0.0) = nav.andar(lugar, 5.0, velocidade, rumo, idade)!!.daquiA(segundos)
        val (reto, paraONorte) = daqui(inicio.aFrente(400.0, 0.0), 20.0, 0.0)
        assertEquals(420.0, inicio.metrosAte(reto), 1.0); assertEquals(0.0, viradaEntre(0.0, paraONorte), 0.5)
        val (virou, paraOLeste) = daqui(inicio.aFrente(990.0, 0.0), 20.0, 0.0)
        assertEquals(10.0, esquina.metrosAte(virou), 1.0); assertEquals(90.0, paraOLeste, 0.5)
        // A leitura que demorou meio segundo para chegar já ficou para trás; a de um minuto atrás não diz mais nada.
        assertEquals(430.0, inicio.metrosAte(daqui(inicio.aFrente(400.0, 0.0), 20.0, 0.0, idade = 0.5).first), 1.0)
        assertEquals(400.0, inicio.metrosAte(daqui(inicio.aFrente(400.0, 0.0), 20.0, 0.0, idade = 60.0).first), 1.0)
        val parado = daqui(inicio.aFrente(990.0, 0.0), 0.0, 0.0)
        assertEquals(990.0, inicio.metrosAte(parado.first), 1.0)
        assertEquals(0.0, fim.metrosAte(daqui(esquina.aFrente(540.0, 90.0), 20.0, 90.0, 10.0).first), 1.0)
        val longe = esquina.aFrente(300.0, 0.0)
        assertEquals(longe, daqui(longe, 20.0, 0.0).first)
    }

    @Test fun sairDoCaminhoPedeOutraRota() {
        val nav = Navegacao(rota())
        nav.andar(inicio.aFrente(300.0, 0.0), 5.0)
        val fora = (1..4).map { nav.andar(inicio.aFrente(300.0, 0.0).aFrente(30.0 * it + 30, 270.0), 5.0, 8.0, 270.0)!!.situacao }
        assertEquals(SituacaoNaRota.NO_CAMINHO, fora[0]); assertEquals(SituacaoNaRota.FORA, fora[3])
        // Um salto isolado do GPS não refaz a rota.
        val outra = Navegacao(rota()); outra.andar(inicio, 5.0)
        assertEquals(SituacaoNaRota.NO_CAMINHO, outra.andar(inicio.aFrente(100.0, 90.0), 5.0)!!.situacao)
        assertEquals(SituacaoNaRota.NO_CAMINHO, outra.andar(inicio.aFrente(20.0, 0.0), 5.0)!!.situacao)
        assertNull(outra.andar(inicio, 500.0))
    }

    @Test fun contraMaoPedeOutraRota() {
        val nav = Navegacao(rota())
        val situacoes = (0..8).map { nav.andar(inicio.aFrente(500.0 - it * 10, 0.0), 5.0, 8.0, 180.0)!!.situacao }
        assertEquals(SituacaoNaRota.NO_CAMINHO, situacoes[2]); assertEquals(SituacaoNaRota.FORA, situacoes.last())
    }

    @Test fun idaEVoltaPelaMesmaRua() {
        val volta = inicio.aFrente(1_000.0, 0.0)
        val nav = Navegacao(RotaPronta(Transporte.PE, listOf(inicio, volta, inicio.aFrente(100.0, 0.0)), listOf(Instrucao(1, Manobra.RETORNO), Instrucao(2, Manobra.CHEGADA)), floatArrayOf(0f, 700f, 1300f), 0))
        for (m in 0..1000 step 20) nav.andar(inicio.aFrente(m.toDouble(), 0.0), 5.0, 1.4, 0.0)
        val voltando = nav.andar(inicio.aFrente(900.0, 0.0), 5.0, 1.4, 180.0)!!
        assertEquals(800.0, voltando.faltam, 10.0)
    }

    @Test fun trilhaGuardaEGpxVolta() {
        val g = Gravacao()
        assertTrue(g.chegou(inicio, 270.0, 5.0, 1_700_000_000_000)); assertTrue(!g.chegou(inicio.aFrente(2.0, 0.0), 270.0, 5.0, 1_700_000_001_000)); assertTrue(!g.chegou(inicio.aFrente(50.0, 0.0), 270.0, 90.0, 1_700_000_002_000))
        for (i in 1..10) assertTrue(g.chegou(inicio.aFrente(i * 10.0, 0.0), 270.0 + i * 3, 5.0, 1_700_000_000_000 + i * 10_000L))
        g.pausar(); g.chegou(fim, null, 5.0, 1_700_001_000_000); g.chegou(fim.aFrente(30.0, 0.0), null, 5.0, 1_700_001_030_000)
        val trilha = g.trilha
        assertEquals(2, trilha.partes.size); assertEquals(130.0, trilha.metros, 0.5); assertEquals(130_000L, trilha.milissegundos); assertEquals(27.0, trilha.subida, 3.1)
        val aberta = Trilha.abrir(trilha.compactar())
        assertEquals(trilha.metros, aberta.metros, 1.0); assertEquals(trilha.milissegundos, aberta.milissegundos); assertNull(aberta.partes[1][0].altitude); assertEquals(273.0, aberta.partes[0][1].altitude)
        assertTrue(Trilha.abrir("").vazia)
        val gpx = Gpx(listOf(PontoMarcado("Água & <bica>", inicio, "boa")), listOf("Ida" to trilha))
        val lido = Gpx.ler(gpx.paraTexto().byteInputStream())
        assertEquals("Água & <bica>", lido.pontos.single().nome); assertEquals("boa", lido.pontos.single().nota)
        assertEquals("Ida", lido.trilhas.single().first); assertEquals(trilha.metros, lido.trilhas.single().second.metros, 1.0); assertEquals(1_700_000_010_000, lido.trilhas.single().second.partes[0][1].quando)
    }

    @Test fun gpxDeForaNaoEngana() {
        val rota = Gpx.ler("""<gpx><rte><name>R</name><rtept lat="-12.5" lon="-40.3"/><rtept lat="999" lon="0"/><rtept lat="-12.6" lon="-40.3"/></rte><wpt lat="x" lon="y"/></gpx>""".byteInputStream())
        assertEquals(2, rota.trilhas.single().second.partes.single().size); assertTrue(rota.pontos.isEmpty())
        for (ruim in listOf("", "isto não é gpx", "<html></html>", "<gpx><trk>", "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><gpx><wpt lat=\"1\" lon=\"1\"><name>&x;</name></wpt></gpx>")) assertNotNull(ruim, runCatching { Gpx.ler(ruim.byteInputStream()) }.exceptionOrNull() as? java.io.IOException)
    }

    @Test fun listaDeMapasSoAceitaDoProjeto() {
        val sha = "a".repeat(64)
        fun pacote(id: String, url: String, caminho: String) = """{"id":"$id","nome":"N","tipo":"MAPA","versao":"2026-12","url":"$url","tamanho":5,"caminho":"$caminho","sha256":"$sha","parte":"base"}"""
        val casa = "https://github.com/victorchavespc/bornal/releases/download/mapas/x"
        val lista = ListaDeMapas.ler("""{"formato":1,"novo":1,"estados":[{"sigla":"BA","nome":"Bahia","caixa":[-46.7,-18.4,-37.3,-8.5],"pacotes":["a","b","c"]},{"sigla":"XX","nome":"X","caixa":[1],"pacotes":["a"]}],
            "pacotes":[${pacote("a", casa, "mapas/ruas-ba-2026-12.pmtiles")},${pacote("b", "https://exemplo.com/x", "mapas/b.db")},${pacote("c", casa, "mapas/../pessoal/c.db")}]}""")
        assertEquals(listOf("a"), lista.pacotes.map { it.id }); assertEquals(listOf("a"), lista.estados.single().pacotes); assertEquals(1, lista.de(lista.estados.single(), "base").size)
        assertEquals(lista, ListaDeMapas.ler(lista.paraTexto()))
    }

    @Test fun achaOEstadoDaPessoa() {
        val estados = listOf(EstadoNoMapa("BA", "Bahia", listOf(-46.7, -18.5, -37.2, -8.4), listOf("a")), EstadoNoMapa("MG", "Minas Gerais", listOf(-51.2, -23.1, -39.7, -14.1), listOf("b")), EstadoNoMapa("SE", "Sergipe", listOf(-38.4, -11.7, -36.2, -9.4), listOf("c")))
        val lista = ListaDeMapas(1, estados)
        assertEquals(listOf("BA"), lista.perto(Lugar(-12.53, -40.31)).map { it.sigla })
        assertEquals("SE", lista.perto(Lugar(-10.91, -37.07)).first().sigla)
        // Na divisa os retângulos se cruzam: os dois aparecem.
        assertEquals(setOf("BA", "MG"), lista.perto(Lugar(-15.5, -41.0)).map { it.sigla }.toSet())
        assertEquals(emptyList<EstadoNoMapa>(), lista.perto(Lugar(38.7, -9.1)))
    }
}
