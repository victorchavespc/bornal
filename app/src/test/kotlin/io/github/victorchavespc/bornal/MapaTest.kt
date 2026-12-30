package io.github.victorchavespc.bornal

import android.Manifest
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.dados.Banco
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.mapa.ArquivoDeMapa
import io.github.victorchavespc.bornal.mapa.Gravador
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.MesaDoMapa
import io.github.victorchavespc.bornal.mapa.Precisao
import io.github.victorchavespc.bornal.mapa.TextoDaRota
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.TipoDeSoro
import io.github.victorchavespc.bornal.mapa.Vista
import io.github.victorchavespc.bornal.nucleo.Aviso
import io.github.victorchavespc.bornal.nucleo.FalhaDeRota
import io.github.victorchavespc.bornal.nucleo.Instrucao
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Manobra
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.PontoDeTrilha
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.Trilha
import io.github.victorchavespc.bornal.nucleo.comoRota
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.ui.primeiroTelefone
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Lugares, navegação e trilha com a pasta de verdade, um banco pequeno e um GPS de mentira. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppDeTeste::class)
class MapaTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val centro = Lugar(-12.5276, -40.3070)

    /** As mesmas tabelas que scripts/mapas/lugares.py grava. */
    private fun porBanco() = runBlocking {
        app.servicos.armazenamento.reavaliar()
        val pasta = app.servicos.armazenamento.pasta().arquivos
        pasta.criarPasta("mapas")
        SQLiteDatabase.openOrCreateDatabase(pasta.resolver("mapas/lugares-ba-2026-12.db"), null).use { b ->
            listOf(
                "CREATE TABLE sobre(chave TEXT PRIMARY KEY, valor TEXT)",
                "CREATE TABLE lugar(id INTEGER PRIMARY KEY, tipo INTEGER, nome TEXT, lat REAL, lon REAL, cidade TEXT, endereco TEXT, telefone TEXT, horario TEXT, peso INTEGER)",
                "CREATE VIRTUAL TABLE busca USING fts4(content=\"\", texto)",
                "CREATE TABLE soro(cnes TEXT PRIMARY KEY, nome TEXT, cidade TEXT, endereco TEXT, telefone TEXT, telefone_cnes TEXT, lat REAL, lon REAL, precisao TEXT, tipos TEXT, suprido TEXT)",
                "INSERT INTO sobre VALUES('versao','2026-12'),('lista_data','2026-08-31'),('lista_url','https://www.gov.br/lista')",
                "INSERT INTO soro VALUES('1','Hospital Regional','Itaberaba','Rua A, 1','(75) 3251-1111 / 3251-2222','(75) 3251-1111',-12.53,-40.30,'cnes','jararaca,cascavel,escorpiao','')",
                "INSERT INTO soro VALUES('2','Hospital da Serra','Lençóis','','não disponível','(75) 3334-0000',-12.56,-41.39,'cidade','jararaca','Recebe de Seabra')",
            ).forEach(b::execSQL)
            fun lugar(id: Int, tipo: TipoDeLugar, nome: String, lat: Double, lon: Double, cidade: String, busca: String) {
                b.execSQL("INSERT INTO lugar VALUES($id,${tipo.codigo},?,$lat,$lon,?,NULL,NULL,NULL,0)", arrayOf(nome, cidade))
                b.execSQL("INSERT INTO busca(docid,texto) VALUES($id,?)", arrayOf(busca))
            }
            lugar(1, TipoDeLugar.CIDADE, "Itaberaba", -12.5276, -40.3070, "", "itaberaba")
            lugar(2, TipoDeLugar.FARMACIA, "Farmácia São João", -12.5290, -40.3050, "Itaberaba", "farmacia sao joao itaberaba")
            lugar(3, TipoDeLugar.FARMACIA, "Farmácia do Povo", -12.60, -38.90, "Santo Amaro", "farmacia do povo santo amaro")
            lugar(4, TipoDeLugar.RUA, "Rua Rui Barbosa", -12.5270, -40.3000, "Itaberaba", "rua rui barbosa itaberaba")
            lugar(5, TipoDeLugar.RUA, "Rua Rui Barbosa", -13.0, -38.5, "Salvador", "rua rui barbosa salvador")
            lugar(6, TipoDeLugar.UPA, "UPA 24h", -12.5400, -40.3100, "Itaberaba", "upa 24h itaberaba")
        }
        app.servicos.armazenamento.medir()
    }

    /** Mapa recém-baixado: a câmera vai até ele uma vez, e nunca tira a pessoa do que ela está vendo. */
    @Test fun mapaNovoApareceNaPrimeiraVisita() {
        val bahia = ArquivoDeMapa("mapas/ba.pmtiles", "", listOf(-46.6, -18.4, -37.3, -8.5), 1)
        val sergipe = ArquivoDeMapa("mapas/se.pmtiles", "", listOf(-38.3, -11.6, -36.4, -9.5), 1)
        val mesa = MesaDoMapa(Vista.BRASIL)
        assertEquals(listOf(Lugar(-18.4, -46.6), Lugar(-8.5, -37.3)), mesa.cantosDoQueChegou(listOf(bahia), emptySet()))
        assertEquals("só o que chegou agora", listOf(Lugar(-11.6, -38.3), Lugar(-9.5, -36.4)), mesa.cantosDoQueChegou(listOf(bahia, sergipe), setOf(bahia.caminho)))
        assertEquals("nada novo", emptyList<Lugar>(), mesa.cantosDoQueChegou(listOf(bahia), setOf(bahia.caminho)))
        mesa.vista = Vista(centro, 14.0)
        assertEquals("já olhava de perto", emptyList<Lugar>(), mesa.cantosDoQueChegou(listOf(bahia), emptySet()))
        mesa.vista = Vista.BRASIL
        mesa.mostrar(LugarNoMapa("Hospital", TipoDeLugar.HOSPITAL, centro))
        assertEquals("havia outra coisa para mostrar", emptyList<Lugar>(), mesa.cantosDoQueChegou(listOf(bahia), emptySet()))
    }

    @Test fun achaLugares() = runBlocking<Unit> {
        porBanco()
        val lugares = app.servicos.lugares
        assertEquals(listOf("Farmácia São João", "Farmácia do Povo"), lugares.maisPerto(setOf(TipoDeLugar.FARMACIA), centro).map { it.nome })
        assertEquals(listOf("UPA 24h"), lugares.maisPerto(setOf(TipoDeLugar.HOSPITAL, TipoDeLugar.UPA), centro, 1).map { it.nome })
        assertEquals(listOf("Farmácia São João"), lugares.naCaixa(setOf(TipoDeLugar.FARMACIA), listOf(-40.4, -12.6, -40.2, -12.5)).map { it.nome })
        assertEquals("a cidade vem antes das ruas dela", "Itaberaba", lugares.procurar("itaberaba", null).first().nome)
        assertEquals(listOf("Itaberaba", "Salvador"), lugares.procurar("Rúa Rui Barb", centro).map { it.cidade })
        assertEquals(listOf("Salvador"), lugares.procurar("rua rui barbosa, Salvador", centro).map { it.cidade })
        // O que a pessoa digita não vira comando.
        for (estranho in listOf("\"", "a OR b*", "'; DROP TABLE lugar; --", "NEAR/2", "(", "-", "")) lugares.procurar(estranho, null)
        assertEquals(2, lugares.maisPerto(setOf(TipoDeLugar.FARMACIA), centro).size)
    }

    @Test fun hospitaisComSoro() = runBlocking<Unit> {
        porBanco()
        val lugares = app.servicos.lugares
        assertEquals(2, lugares.comSoro().size)
        assertEquals(listOf("Hospital Regional"), lugares.comSoro(TipoDeSoro.CASCAVEL).map { it.nome })
        val (regional, serra) = lugares.comSoro(TipoDeSoro.JARARACA)
        assertEquals("o do CNES já está na lista", "", regional.soro!!.segundoTelefone)
        assertEquals("7532511111", regional.telefone.primeiroTelefone())
        assertEquals(Precisao.CIDADE, serra.soro!!.precisao)
        assertEquals("sem telefone na lista, vale o do CNES", "(75) 3334-0000", serra.telefone)
        assertEquals("2026-08-31", lugares.dados()!!.listaDoSoro)
    }

    @Test fun bancoEstragadoNaoDerruba() = runBlocking<Unit> {
        app.servicos.armazenamento.reavaliar()
        app.servicos.armazenamento.pasta().arquivos.run { gravarTexto("mapas/lugares-xx.db", "isto não é um banco"); gravarTexto("mapas/ruas-xx.pmtiles", "nem isto um mapa") }
        app.servicos.armazenamento.medir()
        val mapas = app.servicos.mapas.prontos()
        assertTrue(mapas.ruas.isEmpty())
        assertEquals(emptyList<Any>(), app.servicos.lugares.procurar("itaberaba", null))
        assertEquals(emptyList<Any>(), app.servicos.lugares.comSoro())
    }

    /** Seguir em frente na mesma rua não vira linha, mas a distância dela não se perde. */
    @Test fun caminhoEscritoSoTemCurva() {
        val pontos = (0..4).map { Lugar(-12.9 - it * 0.001, -38.5) }
        val rota = RotaPronta(Transporte.CARRO, pontos, listOf(Instrucao(1, Manobra.DIREITA, rua = "Rua A"), Instrucao(2, Manobra.SEGUIR, rua = "Rua A"), Instrucao(3, Manobra.SEGUIR, rua = "Rua B"), Instrucao(4, Manobra.CHEGADA)), FloatArray(5), 0)
        assertEquals(
            listOf("Vire à direita, Rua A" to "Depois de 100 metros", "Siga em frente, Rua B" to "Depois de 200 metros", "Chegada" to "Depois de 100 metros"),
            TextoDaRota(app.resources).porEscrito(rota).map { (_, frase, quanto) -> frase to quanto },
        )
    }

    @Test fun oQueAVozDiz() {
        val textos = TextoDaRota(app.resources)
        val direita = Instrucao(3, Manobra.DIREITA, rua = "Rua Rui Barbosa")
        assertEquals("Em 250 metros, vire à direita, Rua Rui Barbosa, e depois faça o retorno.", textos.falar(Aviso(direita, 240.0, false, Instrucao(4, Manobra.RETORNO))))
        assertEquals("Vire à direita, Rua Rui Barbosa.", textos.falar(Aviso(direita, null, false, null)))
        assertEquals("Siga por 12 quilômetros.", textos.falar(Aviso(direita, 12_100.0, true, null)))
        assertEquals("Em 1,2 quilômetro, na rotatória, pegue a saída 2.", textos.falar(Aviso(Instrucao(3, Manobra.ROTATORIA, 2), 1_190.0, false, null)))
        assertEquals("Seu destino está a 100 metros.", textos.falar(Aviso(Instrucao(3, Manobra.CHEGADA), 104.0, false, null)))
        assertEquals("Seu destino é aqui.", textos.falar(Aviso(Instrucao(3, Manobra.CHEGADA), null, false, null)))
    }

    private fun gps(lugar: Lugar, velocidade: Float = 1.2f) {
        // O app pede uma leitura por segundo; o relógio do Robolectric só anda quando mandam.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        val gerente = app.getSystemService(LocationManager::class.java)
        shadowOf(gerente).simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
            latitude = lugar.latitude; longitude = lugar.longitude; accuracy = 5f; speed = velocidade; time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
        shadowOf(android.os.Looper.getMainLooper()).idle()
        // O GPS verdadeiro também não manda duas leituras ao mesmo tempo.
        Thread.sleep(60)
    }

    private fun liberarGps() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private suspend fun esperar(condicao: () -> Boolean) = withTimeout(10_000) { while (!condicao()) { shadowOf(android.os.Looper.getMainLooper()).idle(); kotlinx.coroutines.delay(20) } }

    @Test fun gravaATrilhaEVoltaPorEla() = runBlocking<Unit> {
        liberarGps()
        val servicos = app.servicos
        val banco = Room.inMemoryDatabaseBuilder(app, Banco::class.java).build()
        val pessoais = DadosPessoais(banco.pessoal(), CofreDeTeste(5))
        val gravador = Gravador(app, servicos.escopo, servicos.localizacao, servicos.presenca) { pessoais }
        gravador.comecar()
        assertTrue("uma atualização não pode cortar a gravação", Ocupacao.TRILHA in servicos.presenca.ocupacoes.value)
        Thread.sleep(200)
        val passos = (0..10).map { Lugar(centro.latitude + it * 0.0003, centro.longitude) }
        passos.forEach(::gps)
        esperar { (gravador.emCurso.value?.trilha?.partes?.firstOrNull()?.size ?: 0) >= 9 }
        val id = gravador.terminar()
        assertNotNull(id)
        assertFalse(Ocupacao.TRILHA in servicos.presenca.ocupacoes.value)
        val guardada = withTimeout(10_000) { pessoais.observar(Tipo.TRILHA).first { it.isNotEmpty() } }.single()
        assertEquals(id, guardada.id)
        assertTrue("${guardada.valor.metros}", guardada.valor.metros in 250.0..340.0)

        // Volta: a rota sai do fim e termina onde a trilha começou.
        val volta = Trilha.abrir(guardada.valor.pontos).comoRota()!!
        assertTrue(volta.pontos.last().metrosAte(passos.first()) < 40)
        servicos.navegador.seguirTrilha(volta, "volta")
        servicos.navegador.comecar()
        assertTrue(Ocupacao.NAVEGACAO in servicos.presenca.ocupacoes.value)
        Thread.sleep(200)
        passos.reversed().forEach(::gps)
        gps(volta.pontos.last())
        esperar { servicos.navegador.viagem.value?.chegou == true }
        assertFalse("chegou: a atualização já pode entrar", Ocupacao.NAVEGACAO in servicos.presenca.ocupacoes.value)
        servicos.navegador.parar()
        assertNull(servicos.navegador.viagem.value)
        banco.close()
    }

    @Test fun trilhaDeUmPontoSoNaoViraNada() {
        assertNull(Trilha(listOf(listOf(PontoDeTrilha(centro)))).comoRota())
        app.servicos.gravador.comecar()
        assertNull(app.servicos.gravador.terminar())
    }

    @Test fun semMapaDeCaminhosAvisa() = runBlocking<Unit> {
        app.servicos.armazenamento.reavaliar()
        app.servicos.navegador.planejar(centro, Lugar(-12.6, -40.3), "lá", Transporte.PE)
        val fim = withTimeout(20_000) { app.servicos.navegador.viagem.first { it?.calculando == false } }
        assertEquals(FalhaDeRota.FALTA_MAPA, fim!!.falha!!.falha)
    }

    /** Com os mapas de verdade ao lado (variável BORNAL_MAPAS): do centro ao hospital mais perto, com nome de rua. */
    @Test fun rotaAteOHospitalMaisPerto() = runBlocking<Unit> {
        val mapas = System.getenv("BORNAL_MAPAS")?.let(::File)
        assumeTrue("sem os mapas", mapas != null)
        app.servicos.armazenamento.reavaliar()
        val pasta = app.servicos.armazenamento.pasta().arquivos
        pasta.criarPasta("mapas"); pasta.criarPasta("rotas")
        mapas!!.listFiles()!!.forEach { arquivo ->
            val destino = if (arquivo.name.endsWith(".rd5")) "rotas/${arquivo.name}" else "mapas/${arquivo.name}"
            if (arquivo.isFile) pasta.gravar(destino) { saida -> arquivo.inputStream().use { it.copyTo(saida) } }
        }
        app.servicos.armazenamento.medir()
        val hospital = app.servicos.lugares.maisPerto(setOf(TipoDeLugar.HOSPITAL, TipoDeLugar.UPA), centro, 1).single()
        val rota = app.servicos.navegador.rota(centro, hospital.lugar, Transporte.CARRO)
        println("${hospital.nome}: ${rota.total.toInt()} m, ${rota.instrucoes.map { TextoDaRota(app.resources).instrucao(it) }}")
        assertTrue("${rota.total}", rota.total in 100.0..10_000.0)
        assertTrue(rota.instrucoes.any { it.rua.isNotEmpty() })
        println(app.servicos.lugares.procurar("hospital itaberaba", centro).map { it.nome })
        println(app.servicos.lugares.comSoro(TipoDeSoro.JARARACA).sortedBy { it.lugar.metrosAte(centro) }.take(3).map { "${it.nome}, ${it.cidade}, ${it.telefone}, ${it.soro}" })
    }
}
