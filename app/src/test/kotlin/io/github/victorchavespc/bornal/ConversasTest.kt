package io.github.victorchavespc.bornal

import android.Manifest
import android.location.Location
import android.location.LocationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.dados.Banco
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mensagem
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.nucleo.Busca
import io.github.victorchavespc.bornal.nucleo.Carta
import io.github.victorchavespc.bornal.nucleo.Cartao
import io.github.victorchavespc.bornal.nucleo.Encontro
import io.github.victorchavespc.bornal.nucleo.Envelope
import io.github.victorchavespc.bornal.nucleo.Especie
import io.github.victorchavespc.bornal.nucleo.Identidade
import io.github.victorchavespc.bornal.nucleo.Malote
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.RadioUwb
import io.github.victorchavespc.bornal.pessoas.Conversas
import io.github.victorchavespc.bornal.pessoas.EstadoDaBusca
import io.github.victorchavespc.bornal.pessoas.MedidaUwb
import io.github.victorchavespc.bornal.pessoas.MedidorUwb
import io.github.victorchavespc.bornal.pessoas.PedidoPorRadio
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** O app de verdade de um lado; do outro, outra pessoa com o mesmo núcleo, falando pela rede do próprio computador. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 31, 33, 34, 36], application = AppDeTeste::class)
class ConversasTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val porta = ServerSocket(0).use { it.localPort }
    private lateinit var banco: Banco
    private lateinit var dados: DadosPessoais
    private lateinit var conversas: Conversas
    private val medidos = mutableListOf<Triple<RadioUwb, RadioUwb, Boolean>>()
    private var aoMedir: (MedidaUwb) -> Unit = {}
    private val uwb = object : MedidorUwb {
        override suspend fun preparar() = RadioUwb("0a0b", chave = "00112233")
        override fun medir(meu: RadioUwb, dele: RadioUwb, sessao: Int, chamei: Boolean, aoMedir: (MedidaUwb) -> Unit) { medidos += Triple(meu, dele, chamei); this@ConversasTest.aoMedir = aoMedir }
        override fun parar() = Unit
    }

    private fun nova() = Conversas(app, escopo, servicos.ajustes, servicos.presenca, servicos.localizacao, CofreDeTeste(7), servicos.radio, listOf(porta), uwb) { dados }

    /** Outro celular com o Bornal. */
    private inner class Outra(val nome: String) {
        val eu = Identidade.nova()
        val malote = Malote { System.nanoTime() / 1_000_000 }
        val abertas = mutableListOf<Carta>()
        private val numero = Random.nextInt()

        fun encontrar() = Socket("127.0.0.1", porta).use {
            it.soTimeout = 5_000
            Encontro(malote, numero) { envelope, _ -> envelope.para(eu)?.let { r -> abertas += r.carta } }.conversar(it.getInputStream(), it.getOutputStream(), chamei = true)
        }

        fun mandar(para: Cartao, texto: String = "", especie: Especie = Especie.TEXTO, ponto: Ponto? = null, chegaram: List<String> = emptyList(), busca: Busca? = null) =
            Envelope.particular(eu, para, Carta(especie, System.currentTimeMillis(), nome, texto, ponto, chegaram, busca)).also { malote.guardar(it, minha = true) }

        fun naSala(texto: String) = Envelope.paraTodos(eu, Carta(Especie.TEXTO, System.currentTimeMillis(), nome, texto)).also { malote.guardar(it, minha = true) }

        /** Encontra de novo até chegar uma carta como esta. */
        suspend fun esperar(qual: (Carta) -> Boolean): Carta = withTimeout(PRAZO) { while (abertas.none(qual)) { encontrar(); delay(50) }; abertas.first(qual) }
    }

    @Before fun preparar() = runBlocking<Unit> {
        app.getSharedPreferences("ajustes", 0).edit().clear().commit()
        File(app.noBackupFilesDir, "conversa").deleteRecursively()
        banco = Room.inMemoryDatabaseBuilder(app, Banco::class.java).build()
        dados = DadosPessoais(banco.pessoal(), CofreDeTeste(5))
        conversas = nova()
    }

    @After fun fechar() {
        conversas.desligar()
        // Espera a última carta sair: com o banco já fechado, o erro cairia na prova seguinte.
        runBlocking { withTimeout(PRAZO) { escopo.coroutineContext.job.cancelAndJoin() } }
        banco.close()
    }

    private suspend fun ligar() { conversas.ligar(); withTimeout(PRAZO) { while (runCatching { Socket("127.0.0.1", porta).close() }.isFailure) delay(20) } }
    private suspend fun pessoa(id: String, qual: (Pessoa) -> Boolean): Pessoa = withTimeout(PRAZO) { conversas.pessoas.first { lista -> lista.any { it.id == id && qual(it.valor) } }.first { it.id == id }.valor }
    private suspend fun mensagens(id: String, qual: (List<Mensagem>) -> Boolean) = withTimeout(PRAZO) { conversas.particular(id).first(qual) }
    private suspend fun lista(): List<Guardado<Pessoa>> = conversas.pessoas.first()

    @Test fun desligadaNinguemEntra() = runBlocking<Unit> {
        assertTrue("começa desligada", !servicos.ajustes.conversaLigada && !conversas.estado.value.ligada)
        assertTrue(runCatching { Socket("127.0.0.1", porta).close() }.isFailure)
        ligar(); assertTrue(servicos.ajustes.conversaLigada)
        conversas.desligar(); assertFalse(servicos.ajustes.conversaLigada)
        withTimeout(PRAZO) { while (runCatching { Socket("127.0.0.1", porta).close() }.isSuccess) delay(20) }
    }

    @Test fun conversaDeIdaEVoltaComRecibo() = runBlocking<Unit> {
        ligar(); conversas.mudarNome("  Ana ")
        val bia = Outra("Bia")
        val id = conversas.adicionar(bia.eu.cartao, "Bia", conferida = true)!!
        assertEquals("Ana", bia.esperar { it.especie == Especie.OLA }.nome)
        conversas.escreverPara(id, "Estou no abrigo da escola")
        assertEquals(Mensagem.Estado.GUARDADA, mensagens(id) { it.isNotEmpty() }.single().estado)
        bia.esperar { it.texto == "Estou no abrigo da escola" }
        val enviada = mensagens(id) { it.single().estado == Mensagem.Estado.LEVADA }.single()
        bia.mandar(conversas.meuCartao(), especie = Especie.RECIBO, chegaram = listOf(enviada.id)); bia.encontrar()
        mensagens(id) { it.single().estado == Mensagem.Estado.ENTREGUE }

        val resposta = bia.mandar(conversas.meuCartao(), "Indo aí", ponto = Ponto(-12.9, -38.5, 8, System.currentTimeMillis())); bia.encontrar()
        val chegou = mensagens(id) { it.size == 2 }.last()
        assertEquals("Indo aí", chegou.texto); assertFalse(chegou.minha); assertEquals(-12.9, chegou.ponto!!.latitude, 1e-9)
        // O recibo volta, a posição aparece na pessoa e a mensagem conta como não lida até abrir.
        assertEquals(listOf(resposta.id), bia.esperar { it.especie == Especie.RECIBO }.chegaram)
        pessoa(id) { it.naoLidas == 1 && it.ponto?.longitude == -38.5 && it.conferida }
        conversas.lida(id); pessoa(id) { it.naoLidas == 0 }
        // Repetir o encontro não repete a mensagem.
        bia.encontrar(); delay(200); assertEquals(2, conversas.particular(id).first().size)
        conversas.apagarPessoa(id); assertTrue(lista().isEmpty() && conversas.particular(id).first().isEmpty())
    }

    @Test fun desconhecidoPrecisaSerAceito() = runBlocking<Unit> {
        ligar()
        val bia = Outra("Bia")
        bia.mandar(conversas.meuCartao(), "Oi, li o seu código"); bia.encontrar()
        val pedido = pessoa(bia.eu.cartao.id) { it.situacao == Pessoa.Situacao.PEDIU }
        assertEquals("Bia", pedido.nome); assertFalse(pedido.conferida)
        assertEquals("Oi, li o seu código", mensagens(bia.eu.cartao.id) { it.isNotEmpty() }.single().texto)
        // Antes de aceitar, ela não recebe sinal nenhum de que chegou.
        bia.encontrar(); delay(200); bia.encontrar(); assertTrue(bia.abertas.isEmpty())
        conversas.adicionar(bia.eu.cartao, "", conferida = false); pessoa(bia.eu.cartao.id) { it.situacao == Pessoa.Situacao.ACEITA && it.nome == "Bia" }
        bia.esperar { it.especie == Especie.OLA }
        // Posição e busca de estranho não abrem conversa, e os pedidos têm limite.
        val estranho = Outra("X").apply { mandar(conversas.meuCartao(), especie = Especie.POSICAO, ponto = Ponto(1.0, 1.0, 1, 1)); mandar(conversas.meuCartao(), especie = Especie.BUSCA, busca = Busca(Busca.Passo.PEDIR, 1)); encontrar() }
        repeat(25) { Outra("n$it").apply { mandar(conversas.meuCartao(), "oi"); encontrar() } }
        withTimeout(PRAZO) { conversas.pessoas.first { l -> l.count { it.valor.situacao == Pessoa.Situacao.PEDIU } == 20 } }
        delay(500); assertEquals(20, lista().count { it.valor.situacao == Pessoa.Situacao.PEDIU }); assertTrue(lista().none { it.id == estranho.eu.cartao.id })
        assertNull("o meu próprio código", conversas.adicionar(conversas.meuCartao(), "Eu", conferida = true))
    }

    @Test fun bloqueadaSomeENaoPassaPorAqui() = runBlocking<Unit> {
        ligar()
        val bia = Outra("Bia"); val caio = Outra("Caio")
        bia.naSala("Água na praça"); bia.encontrar(); caio.naSala("Obrigado"); caio.encontrar()
        val sala = withTimeout(PRAZO) { conversas.sala.first { it.size == 2 } }
        assertEquals(setOf("Bia" to "Água na praça", "Caio" to "Obrigado"), sala.map { it.nome to it.texto }.toSet())
        conversas.bloquear(bia.eu.cartao, "Bia")
        withTimeout(PRAZO) { conversas.sala.first { lista -> lista.map { it.nome } == listOf("Caio") } }
        bia.naSala("Ainda estou aqui"); bia.mandar(conversas.meuCartao(), "Me desbloqueia"); bia.encontrar(); delay(300)
        assertEquals(listOf("Caio"), conversas.sala.value.map { it.nome }); assertTrue(conversas.particular(bia.eu.cartao.id).first().isEmpty())
        // Quem chega depois não recebe daqui as mensagens dela.
        val dora = Outra("Dora"); dora.encontrar()
        assertEquals(listOf("Caio"), dora.malote.todos().mapNotNull { it.envelope.naSala()?.carta?.nome })
        conversas.apagarDaSala(conversas.sala.value.single().id); withTimeout(PRAZO) { conversas.sala.first { it.isEmpty() } }
    }

    @Test fun levaCartaDeOutrosSemAbrirEGuardaCifrado() = runBlocking<Unit> {
        ligar()
        val bia = Outra("Bia"); val caio = Outra("Caio")
        bia.mandar(caio.eu.cartao, "Encontro no posto"); bia.naSala("Ponte caída"); bia.encontrar()
        withTimeout(PRAZO) { conversas.sala.first { it.isNotEmpty() } }
        assertTrue(lista().isEmpty())
        // O app fecha e abre de novo com a carta ainda na bolsa.
        conversas.desligar()
        val arquivo = File(app.noBackupFilesDir, "conversa/malote")
        withTimeout(PRAZO) { while (!arquivo.exists() || runCatching { Socket("127.0.0.1", porta).close() }.isSuccess) delay(20) }
        assertFalse("Ponte" in arquivo.readBytes().toString(Charsets.UTF_8))
        conversas = nova(); ligar()
        caio.encontrar(); assertEquals("Encontro no posto", caio.abertas.single().texto)
        assertEquals("Ponte caída", withTimeout(PRAZO) { conversas.sala.first { it.isNotEmpty() } }.single().texto)
        // A identidade também continua a mesma.
        assertEquals(conversas.meuCartao(), nova().meuCartao())
    }

    @Test fun buscaSoComPermissao() = runBlocking<Unit> {
        ligar()
        val bia = Outra("Bia")
        val id = conversas.adicionar(bia.eu.cartao, "Bia", conferida = true)!!
        val rival = RadioUwb("0c0d", chave = "aabbccdd")
        bia.mandar(conversas.meuCartao(), especie = Especie.BUSCA, busca = Busca(Busca.Passo.PEDIR, 77, 5, rival)); bia.encontrar()
        withTimeout(PRAZO) { conversas.achador.pedido.first { it?.first == id } }
        assertEquals(EstadoDaBusca.Parada, conversas.achador.estado.value); bia.encontrar(); assertTrue(bia.abertas.none { it.especie == Especie.BUSCA })
        conversas.achador.permitir()
        val sim = bia.esperar { it.busca?.passo == Busca.Passo.ACEITAR }.busca!!
        assertEquals(77, sim.sessao); assertEquals(conversas.numero, sim.anuncio); assertEquals("0a0b", sim.uwb!!.endereco); assertEquals("a chave é a de quem procura", rival.chave, sim.uwb!!.chave)
        assertEquals(EstadoDaBusca.SendoAchado(id), conversas.achador.estado.value); assertTrue(Ocupacao.BUSCA in servicos.presenca.ocupacoes.value)
        withTimeout(PRAZO) { while (medidos.isEmpty()) delay(10) }; assertFalse(medidos.single().third)
        bia.mandar(conversas.meuCartao(), especie = Especie.BUSCA, busca = Busca(Busca.Passo.PARAR, 77)); bia.encontrar()
        withTimeout(PRAZO) { conversas.achador.estado.first { it == EstadoDaBusca.Parada } }; assertFalse(Ocupacao.BUSCA in servicos.presenca.ocupacoes.value)

        // Agora eu procuro: a medida exata chega à tela, e o fim avisa a outra pessoa.
        medidos.clear(); conversas.achador.procurar(id)
        val peco = bia.esperar { it.busca?.passo == Busca.Passo.PEDIR }.busca!!
        bia.mandar(conversas.meuCartao(), especie = Especie.BUSCA, busca = Busca(Busca.Passo.ACEITAR, peco.sessao, 5, rival)); bia.encontrar()
        withTimeout(PRAZO) { conversas.achador.estado.first { it is EstadoDaBusca.Achando && it.temUwb }; while (medidos.isEmpty()) delay(10) }; assertTrue(medidos.single().third)
        aoMedir(MedidaUwb(3.2, -20.0, 1)); assertEquals(3.2, (conversas.achador.estado.value as EstadoDaBusca.Achando).uwb!!.metros, 0.0)
        conversas.achador.parar(); bia.esperar { it.busca?.passo == Busca.Passo.PARAR && it.busca!!.sessao == peco.sessao }

        // Quem é da família acha sem perguntar.
        conversas.mudarPessoa(id) { it.copy(daFamilia = true) }
        bia.mandar(conversas.meuCartao(), especie = Especie.BUSCA, busca = Busca(Busca.Passo.PEDIR, 99, 5)); bia.encontrar()
        bia.esperar { it.busca?.passo == Busca.Passo.ACEITAR && it.busca!!.sessao == 99 }
    }

    @Test fun posicaoSoParaQuemFoiEscolhido() = runBlocking<Unit> {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val gerente = app.getSystemService(LocationManager::class.java)
        shadowOf(gerente).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(gerente).setLastKnownLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply { latitude = -12.5; longitude = -39.25; accuracy = 12f; time = System.currentTimeMillis(); elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos() })
        ligar()
        val bia = Outra("Bia"); val caio = Outra("Caio")
        val id = conversas.adicionar(bia.eu.cartao, "Bia", conferida = true)!!; conversas.adicionar(caio.eu.cartao, "Caio", conferida = true)
        conversas.mudarPessoa(id) { it.copy(daFamilia = true) }
        val ponto = bia.esperar { it.especie == Especie.POSICAO }.ponto
        assertNotNull(ponto); assertEquals(-39.25, ponto!!.longitude, 1e-9); assertEquals(12, ponto.erro)
        caio.encontrar(); assertTrue(caio.abertas.none { it.especie == Especie.POSICAO })
        // A posição dela também chega, com a hora em que foi medida, e não a da entrega.
        val medida = System.currentTimeMillis() - 120_000
        bia.mandar(conversas.meuCartao(), especie = Especie.POSICAO, ponto = Ponto(-12.0, -38.0, 5, medida)); bia.encontrar()
        val dela = pessoa(id) { it.ponto != null }.ponto!!
        assertEquals(medida.toDouble(), dela.quando.toDouble(), 3_000.0)
    }

    @Test fun pedidoDeSocorroChegaNaSalaEAvisaQuandoAcaba() = runBlocking<Unit> {
        ligar()
        val sinal = PedidoPorRadio(app, escopo, servicos.radio, servicos.localizacao, servicos.presenca) { conversas }
        sinal.ligar(); sinal.ligar()
        assertTrue(Ocupacao.SINAL in servicos.presenca.ocupacoes.value); val numero = sinal.mandando.value!!.numero
        val bia = Outra("Bia")
        withTimeout(PRAZO) { while (bia.malote.todos().size != 1) { bia.encontrar(); delay(50) } }
        assertEquals("uma vez só, mesmo tocando duas", app.getString(R.string.sinal_na_sala), bia.malote.todos().single().envelope.naSala()!!.carta.texto)
        assertEquals(numero, sinal.mandando.value!!.numero)
        sinal.desligar()
        assertNull(sinal.mandando.value); assertFalse(Ocupacao.SINAL in servicos.presenca.ocupacoes.value)
        withTimeout(PRAZO) { while (bia.malote.todos().none { it.envelope.naSala()!!.carta.texto == app.getString(R.string.sinal_acabou) }) { bia.encontrar(); delay(50) } }
    }

    private companion object { const val PRAZO = 15_000L }
}
