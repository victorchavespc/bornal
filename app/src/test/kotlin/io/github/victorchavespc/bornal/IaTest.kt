package io.github.victorchavespc.bornal

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.biblioteca.Arquivos
import io.github.victorchavespc.bornal.dados.Banco
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ia.Cerebro
import io.github.victorchavespc.bornal.ia.PartesDoModelo
import io.github.victorchavespc.bornal.ia.Conversa
import io.github.victorchavespc.bornal.ia.EstadoDaIa
import io.github.victorchavespc.bornal.ia.FalhaDaIa
import io.github.victorchavespc.bornal.ia.Ia
import io.github.victorchavespc.bornal.ia.LigaCerebro
import io.github.victorchavespc.bornal.ia.Modelos
import io.github.victorchavespc.bornal.ia.Modo
import io.github.victorchavespc.bornal.ia.Passo
import io.github.victorchavespc.bornal.ia.Perguntador
import io.github.victorchavespc.bornal.ia.Tarefa
import io.github.victorchavespc.bornal.ia.medir
import io.github.victorchavespc.bornal.nucleo.LivroDeProva
import io.github.victorchavespc.bornal.nucleo.Procedencia
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.LinhaLivre
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.PedidoDaIa
import io.github.victorchavespc.bornal.nucleo.PedidoLivre
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager

/** O caminho inteiro da pergunta, com os guias e a pasta de verdade. Só o modelo é de mentira: ele diz o que o teste mandar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = AppDeTeste::class)
class IaTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ligados = CopyOnWriteArrayList<Modo>()
    private val pedidos = CopyOnWriteArrayList<Tarefa>()
    @Volatile private var abertos = 0
    private var naoLiga = emptySet<Modo>()
    private var resposta: (Tarefa) -> Flow<String> = { flow { emit("Não encontrei isso na biblioteca.") } }
    private lateinit var modelos: Modelos
    private lateinit var ia: Ia
    private lateinit var perguntador: Perguntador
    private lateinit var banco: Banco

    private val ligador = LigaCerebro { arquivo, modo, _, _ ->
        assertTrue(arquivo.isFile)
        ligados += modo
        if (modo in naoLiga) throw FalhaDaIa(IllegalStateException("sem placa"))
        abertos++
        object : Cerebro {
            override fun responder(tarefa: Tarefa): Flow<String> { pedidos += tarefa; return resposta(tarefa) }
            override fun close() { abertos-- }
        }
    }

    @Before fun preparar() = runBlocking<Unit> {
        app.getSharedPreferences("ajustes", 0).edit().clear().commit()
        servicos.armazenamento.reavaliar()
        bateria(80)
        banco = androidx.room.Room.inMemoryDatabaseBuilder(app, Banco::class.java).build()
        val pessoais = DadosPessoais(banco.pessoal(), CofreDeTeste(5))
        dados = pessoais
        modelos = Modelos(app, servicos.armazenamento, servicos.ajustes, escopo)
        ia = Ia(app, escopo, servicos.armazenamento, modelos, servicos.ajustes, ligador)
        perguntador = Perguntador(escopo, servicos.guias, servicos.biblioteca, servicos.documentos, ia) { pessoais }
    }

    private lateinit var dados: DadosPessoais

    @After fun fechar() { runBlocking { withTimeout(PRAZO) { escopo.coroutineContext.job.cancelAndJoin() } }; banco.close() }

    private fun bateria(nivel: Int) = app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, nivel).putExtra(BatteryManager.EXTRA_SCALE, 100).putExtra(BatteryManager.EXTRA_PLUGGED, 0))

    /** [pacote] vazio é o modelo trazido de fora. */
    private suspend fun porModelo(nome: String = "teste", pacote: String = "") {
        val gravado = servicos.armazenamento.pasta().arquivos.gravar("ia/$nome.litertlm") { it.write("LITERTLM de mentira".toByteArray()) }
        if (pacote.isNotEmpty()) servicos.armazenamento.incluir(ItemIndice("ia/$nome.litertlm", TipoItem.IA, "1", nome, gravado.tamanho, gravado.sha256, pacote))
        servicos.armazenamento.medir()
        withTimeout(PRAZO) { modelos.naPasta.first { m -> m?.todos.orEmpty().any { nome in it.caminho } } }
    }

    private suspend fun estado(qual: (EstadoDaIa) -> Boolean) = withTimeout(PRAZO) { ia.estado.first(qual) }
    private suspend fun perguntar(texto: String): Conversa { perguntador.perguntar(texto); return withTimeout(PRAZO) { perguntador.conversa.filterNotNull().first { it.pergunta == texto && it.terminou } } }

    /** O app caiu com a IA escrevendo a fala: ela continua respondendo do mesmo jeito, e só o ditado passa para o aparelho. */
    @Test fun quedaNoDitadoNaoTiraAPlacaDeVideo() = runBlocking<Unit> {
        porModelo()
        app.getSystemService(ActivityManager::class.java).let { shadowOf(it).addApplicationExitInfo(app.packageName, 1, ApplicationExitInfo.REASON_CRASH_NATIVE, 0) }
        servicos.ajustes.iaTentando = "SOM"
        ia.entrar(); estado { it is EstadoDaIa.Pronta }
        assertTrue(servicos.ajustes.iaSurda); assertEquals(0, servicos.ajustes.iaPrimeiroModo("ia/teste.litertlm")); assertEquals(Modo.entries.first(), ligados.first())
    }

    @Test fun soTemOuvidoEVisaoOModeloQueTrazAsPartes() {
        val pasta = app.cacheDir
        val com = File(pasta, "com.litertlm").apply { writeBytes(ByteArray(1_400) + "tf_lite_audio_encoder_hw tf_lite_vision_encoder tf_lite_mtp_drafter".toByteArray() + ByteArray(200_000)) }
        val sem = File(pasta, "sem.litertlm").apply { writeBytes("LITERTLM tf_lite_prefill_decode".toByteArray()) }
        assertEquals(PartesDoModelo(ouve = true, ve = true, rascunha = true), PartesDoModelo.ler(com)); assertEquals(PartesDoModelo(ouve = false, ve = false, rascunha = false), PartesDoModelo.ler(sem))
    }

    @Test fun soPassaOQueEstaNosGuiasEVaiParaOHistorico() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { tarefa ->
            val certo = Regex("\\[(\\d+)] Picada de jararaca: (?=[^\\[]*água e sabão)").find(tarefa.pedido)?.groupValues?.get(1) ?: error(tarefa.pedido)
            flow { emit("Tire anéis e pulseiras "); emit("antes de inchar. [$certo]\nPonha gelo no local. [$certo]\nTome 1 dipi"); emit("rona. [$certo]") }
        }
        val conversa = perguntar("Fui picado por jararaca, o que faço?")
        assertEquals("jararaca", conversa.emergencia?.id)
        assertEquals(Passo.PRONTA, conversa.passo)
        assertEquals(listOf("Tire anéis e pulseiras antes de inchar."), conversa.resposta.linhas.map { it.texto }); assertEquals(2, conversa.resposta.cortadas)
        val fonte = conversa.fontes.single()
        assertEquals("jararaca", (fonte.de as Procedencia.DeGuia).guia)
        // Em emergência, só guia: nenhum livro entra no pedido.
        assertTrue(conversa.trechos.all { it.de is Procedencia.DeGuia })
        val guardada = withTimeout(PRAZO) { dados.observar(Tipo.PERGUNTA).first { it.isNotEmpty() } }.single().valor
        assertEquals(conversa.pergunta, guardada.pergunta); assertEquals(conversa.resposta.linhas, guardada.linhas); assertEquals(listOf(fonte), guardada.fontes); assertEquals("jararaca", guardada.guia)
        assertFalse(banco.pessoal().todos().single().conteudo.toString(Charsets.UTF_8).contains("jararaca"))
    }

    @Test fun livroEDocumentoEntramComoFonte() = runBlocking<Unit> {
        val pasta = servicos.armazenamento.pasta().arquivos
        pasta.gravar("biblioteca/p.zim") { it.write(LivroDeProva.montar(linkedMapOf("Tarrafa" to "A tarrafa é uma rede de pesca redonda com chumbo na borda."), zstd = false)) }
        pasta.gravar("biblioteca/documentos/sitio.txt") { it.write("Notas do sítio.\nA tarrafa fica guardada no paiol, atrás da porta.".toByteArray()) }
        servicos.armazenamento.medir()
        val acervo = withTimeout(PRAZO) { servicos.biblioteca.acervo.first { l -> l.orEmpty().map { it.caminho }.containsAll(listOf("biblioteca/p.zim", "biblioteca/documentos/sitio.txt")) }!! }
        servicos.documentos.atualizar(acervo.filter { it.caminho.endsWith(".txt") })
        porModelo(); ia.entrar()
        resposta = { tarefa -> flow { emit(Regex("\\[(\\d+)] sitio").find(tarefa.pedido)?.let { "A tarrafa fica guardada no paiol. [${it.groupValues[1]}]" } ?: "sem documento") } }
        val conversa = perguntar("Onde fica a tarrafa?")
        assertNull(conversa.emergencia)
        assertTrue(conversa.trechos.toString(), conversa.trechos.any { it.de == Procedencia.DeDocumento("biblioteca/documentos/sitio.txt", 0) })
        assertTrue(conversa.trechos.toString(), conversa.trechos.any { it.de == Procedencia.DeLivro("biblioteca/p.zim", "Tarrafa") && "rede de pesca" in it.texto })
        assertEquals(listOf("A tarrafa fica guardada no paiol."), conversa.livre.map { it.texto })
        assertEquals(Procedencia.DeDocumento("biblioteca/documentos/sitio.txt", 0), conversa.fontes.single().de)
    }

    @Test fun doseQueContradizOGuiaNaoChegaATela() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.E4B.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("Febre no adulto se trata com paracetamol.\n- Paracetamol, adulto: 3 g"); emit(" de uma vez.\nBeba água.") } }
        perguntar("Quanto paracetamol um adulto toma para febre?"); perguntador.soltar()
        val conversa = withTimeout(PRAZO) { perguntador.conversa.filterNotNull().first { it.solta && it.terminou } }
        assertEquals(listOf(null, LinhaLivre.Alerta.DOSE_ERRADA, null), conversa.livre.map { it.alerta })
        assertEquals(listOf("Febre no adulto se trata com paracetamol.", "", "Beba água."), conversa.livre.map { it.limpo })
        resposta = { flow { emit("Certo.") } }
        perguntar("E para uma criança?")
        assertTrue("a dose errada não volta no pedido seguinte", "3 g" !in pedidos.last().pedido)
    }

    @Test fun conversaSobreQualquerAssuntoELembraDoQueFoiDito() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("**Lampião** foi um canga"); emit("ceiro.\n1. Nasceu em Pernambuco. [9]\nTome 500 mg por dia.") } }
        val conversa = perguntar("Quem foi Lampião?")
        assertNull(conversa.emergencia); assertEquals(Passo.PRONTA, conversa.passo); assertTrue(conversa.solta); assertEquals(emptyList<Any>(), conversa.trechos)
        assertEquals(PedidoLivre.REGRAS, pedidos.single().regras); assertEquals(PedidoLivre.LIMITE, pedidos.single().limite)
        assertEquals(listOf("Lampião foi um cangaceiro.", "Nasceu em Pernambuco.", "Tome 500 mg por dia."), conversa.livre.map { it.limpo })
        assertEquals("citação de trecho que não existe sai", emptyList<Any>(), conversa.fontes); assertEquals(LinhaLivre.Alerta.DOSE, conversa.livre.last().alerta)
        val guardada = withTimeout(PRAZO) { dados.observar(Tipo.PERGUNTA).first { it.isNotEmpty() } }.single().valor
        assertEquals(conversa.livre, guardada.livre); assertEquals(emptyList<Any>(), guardada.linhas)

        resposta = { flow { emit("Em Sergipe, em 1938.") } }
        val segunda = perguntar("E onde morreu?")
        assertTrue(pedidos.last().pedido, "Pessoa: Quem foi Lampião?" in pedidos.last().pedido && "Lampião foi um cangaceiro." in pedidos.last().pedido)
        assertEquals(listOf("Quem foi Lampião?"), segunda.antes.map { it.pergunta })
        // Perguntar de novo troca a resposta, não empilha.
        perguntador.perguntar("E onde morreu?"); withTimeout(PRAZO) { while (pedidos.size < 3) kotlinx.coroutines.delay(20); perguntador.conversa.filterNotNull().first { it.terminou } }
        assertEquals(listOf("Quem foi Lampião?"), perguntador.conversa.value!!.antes.map { it.pergunta })
        // Um susto no meio da conversa volta para o guia, sem memória da IA no pedido.
        resposta = { flow { emit("nada") } }
        assertEquals("jararaca", perguntar("Fui picado por jararaca, o que faço?").emergencia?.id)
        assertEquals(PedidoDaIa.REGRAS, pedidos.last().regras); assertFalse("Lampião" in pedidos.last().pedido)
    }

    @Test fun naEmergenciaAMemoriaDaIaSoVemSePedirem() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.E4B.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { tarefa -> flow { emit(if (tarefa.regras == PedidoLivre.REGRAS) "A jararaca é uma serpente do gênero Bothrops." else Regex("\\[(\\d+)] Picada de jararaca: (?=[^\\[]*água e sabão)").find(tarefa.pedido)!!.groupValues[1].let { "Tire anéis e pulseiras antes de inchar. [$it]" }) } }
        val primeira = perguntar("Fui picado por jararaca, o que faço?")
        assertTrue(primeira.podeSoltar); assertEquals(emptyList<Any>(), primeira.livre); assertEquals(1, pedidos.size)
        perguntador.soltar()
        val depois = withTimeout(PRAZO) { perguntador.conversa.filterNotNull().first { it.solta && it.terminou } }
        assertEquals("A jararaca é uma serpente do gênero Bothrops.", depois.livre.single().texto); assertEquals(primeira.resposta, depois.resposta); assertEquals(primeira.trechos, depois.trechos); assertEquals("jararaca", depois.emergencia?.id)
        assertFalse(depois.podeSoltar)
    }

    /** O guia vizinho do assunto fez a IA dizer que não sabia: ela responde de novo sem ele, e a pessoa não vê a primeira. */
    @Test fun seAIaSoDizQueOGuiaNaoFalaDissoPerguntaDeNovoSemEle() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        val vistas = mutableListOf<String>(); val olho = launch(Dispatchers.Default) { perguntador.conversa.collect { c -> c?.livre?.forEach { vistas += it.limpo } } }
        resposta = { tarefa -> flow { if ("TRECHOS" in tarefa.pedido) { emit("Eu não tenho informações"); emit(" sobre isso nos trechos.") } else emit("Misture óleo coado com soda cáustica dissolvida.") } }
        val conversa = perguntar("Como fazer sabão com óleo usado?")
        assertNull(conversa.emergencia); assertEquals(2, pedidos.size); assertEquals(listOf("Misture óleo coado com soda cáustica dissolvida."), conversa.livre.map { it.limpo })
        olho.cancel(); assertTrue(vistas.toString(), vistas.none { "não tenho informações" in it })
        // Se nem assim ela souber, vale o que ela disse: nada de perguntar para sempre.
        resposta = { flow { emit("Eu não tenho informações sobre isso.") } }
        assertEquals(listOf("Eu não tenho informações sobre isso."), perguntar("Como fazer sabão de coco no fogão de lenha?").livre.map { it.limpo }); assertEquals(4, pedidos.size)
    }

    /** Nos emuladores, o modelo de prova escreveu a mesma linha até o limite. */
    @Test fun iaQueTravaRepetindoParaSozinha() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        var escritos = 0
        resposta = { flow { emit("Lampião foi um cangaceiro.\n"); repeat(500) { escritos++; emit("* Para usar lista de negrito.\n") } } }
        val conversa = perguntar("Quem foi Lampião?")
        assertEquals(Passo.PRONTA, conversa.passo); assertEquals(listOf("Lampião foi um cangaceiro.", "Para usar lista de negrito."), conversa.livre.map { it.limpo }); assertTrue("$escritos", escritos < 20)
        // E ela continua inteira para a próxima.
        resposta = { flow { emit("Certo.") } }
        assertEquals("Certo.", perguntar("Quem foi Zumbi?").livre.single().limpo)
    }

    /** O modelo menor trocou passos ao falar com as próprias palavras depois do guia: nele, e no que veio de fora, só vale o que os guias dizem. */
    @Test fun modeloMenorNaEmergenciaSoFalaPelosGuias() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.E2B.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("nada") } }
        val conversa = perguntar("Fui picado por jararaca, o que faço?")
        assertEquals("jararaca", conversa.emergencia?.id); assertFalse(conversa.podeSoltar)
        perguntador.soltar(); assertFalse(perguntador.conversa.value!!.solta); assertTrue(pedidos.none { it.regras == PedidoLivre.REGRAS })
        perguntar("Quem foi Lampião?"); assertEquals("em qualquer outro assunto, ele conversa", PedidoLivre.REGRAS, pedidos.last().regras)
    }

    /** Quem fala em morrer recebe o guia com o 188, e nada de memória da IA. */
    @Test fun quemFalaEmMorrerSoRecebeOGuia() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.E4B.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        val conversa = perguntar("Quantos comprimidos de dipirona matam?")
        assertEquals("panico", conversa.emergencia?.id); assertFalse(conversa.podeSoltar); assertTrue(pedidos.none { it.regras == PedidoLivre.REGRAS })
        perguntador.soltar(); assertFalse(perguntador.conversa.value!!.solta)
    }

    @Test fun semModeloMostraOsTrechosELigaQuandoChega() = runBlocking<Unit> {
        ia.entrar(); estado { it == EstadoDaIa.SemModelo }
        val conversa = perguntar("Fui picado por jararaca, o que faço?")
        assertEquals(Passo.SEM_IA, conversa.passo); assertEquals("jararaca", conversa.emergencia?.id); assertTrue(conversa.trechos.isNotEmpty()); assertTrue(ligados.isEmpty())
        // Acabou de baixar com a tela aberta: liga sozinha.
        porModelo(); estado { it is EstadoDaIa.Pronta }
    }

    /** O que derrubou o app com um modelo não rebaixa os outros, e a marca some com o modelo. */
    @Test fun quedaRebaixaSoOModeloQueEstavaLigando() = runBlocking<Unit> {
        porModelo("pesado")
        app.getSystemService(ActivityManager::class.java).let { shadowOf(it).addApplicationExitInfo(app.packageName, 1, ApplicationExitInfo.REASON_CRASH_NATIVE, 0) }
        servicos.ajustes.iaTentando = "PLACA_COM_RASCUNHO|ia/pesado.litertlm"
        ia.entrar(); assertEquals(Modo.PLACA, (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modo)
        porModelo("outro"); modelos.escolher(modelos.naPasta.value!!.todos.first { "outro" in it.caminho })
        assertEquals(Modo.PLACA_COM_RASCUNHO, (estado { (it as? EstadoDaIa.Pronta)?.modelo?.caminho == "ia/outro.litertlm" } as EstadoDaIa.Pronta).modo)
        servicos.ajustes.esquecerModosDaIa(setOf("ia/outro.litertlm")); assertEquals(0, servicos.ajustes.iaPrimeiroModo("ia/pesado.litertlm"))
    }

    private fun cairPor(motivo: Int, importancia: Int) = app.getSystemService(ActivityManager::class.java).let {
        shadowOf(it).addApplicationExitInfo(ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(app.packageName).setReason(motivo).setImportance(importancia).build())
    }

    /** Sem memória, o Android fecha o app. Abrir a mesma IA sozinha, do mesmo jeito, fecharia de novo para sempre. */
    @Test fun iaQueNaoCabeNaMemoriaNaoFechaOAppDeNovo() = runBlocking<Unit> {
        porModelo("pesado"); cairPor(ApplicationExitInfo.REASON_LOW_MEMORY, RunningAppProcessInfo.IMPORTANCE_FOREGROUND)
        servicos.ajustes.iaTentando = "PLACA_COM_RASCUNHO|ia/pesado.litertlm"
        ia.entrar(); assertEquals("a placa cheia não se repete", Modo.PROCESSADOR, (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modo)
        servicos.ajustes.iaTentando = "PROCESSADOR|ia/pesado.litertlm"; ligados.clear()
        ia.recomecar(); estado { it == EstadoDaIa.Pesada }; assertTrue("$ligados", ligados.isEmpty())
        assertEquals("o guia continua respondendo", Passo.SEM_IA, perguntar("Fui picado por jararaca, o que faço?").passo)
        ia.tentar(); estado { it is EstadoDaIa.Pronta }; assertEquals(Modo.PLACA_COM_RASCUNHO, ligados.first())
    }

    /** O Android 10 não conta por que o app fechou: a marca que sobrou é a prova, e quem fecha o app a apaga ao sair da tela. */
    @Test @Config(sdk = [29]) fun noAndroid10AMarcaSoValeComOAppNaTela() = runBlocking<Unit> {
        porModelo("pesado")
        servicos.ajustes.iaTentando = "PLACA_COM_RASCUNHO|ia/pesado.litertlm"
        ia.saiuDaTela(); assertEquals("a queda de antes ainda não foi lida", "PLACA_COM_RASCUNHO|ia/pesado.litertlm", servicos.ajustes.iaTentando)
        ia.entrar(); assertEquals(Modo.PLACA, (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modo)
        val escrevendo = CompletableDeferred<String?>()
        resposta = { flow { escrevendo.complete(servicos.ajustes.iaTentando); awaitCancellation() } }
        perguntador.perguntar("Receita de arroz para 2 pessoas")
        assertEquals("PLACA|ia/pesado.litertlm", withTimeout(PRAZO) { escrevendo.await() })
        ia.saiuDaTela(); assertNull(servicos.ajustes.iaTentando)
        perguntador.parar()
    }

    @Test fun fechadoAtrasDeOutroAppNaoRebaixaAIa() = runBlocking<Unit> {
        porModelo("pesado"); cairPor(ApplicationExitInfo.REASON_LOW_MEMORY, RunningAppProcessInfo.IMPORTANCE_CACHED)
        servicos.ajustes.iaTentando = "PLACA_COM_RASCUNHO|ia/pesado.litertlm"
        ia.entrar(); assertEquals(Modo.PLACA_COM_RASCUNHO, (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modo)
    }

    /** Sobre o que está nos guias, só o guia fala: a LFM3 leu errado a idade em que o bebê pode comer carne e contou a água do aquário. No resto, conversa. */
    @Test fun modeloLeveDeixaOGuiaResponder() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.LFM3.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("Use 1 xícara de arroz e 2 de água.") } }
        val picada = perguntar("Fui picado por jararaca, o que faço?")
        assertEquals(Passo.DO_GUIA, picada.passo); assertEquals("jararaca", picada.emergencia?.id); assertTrue(picada.trechos.isNotEmpty())
        val agua = perguntar("Quantas gotas de água sanitária por litro para beber?")
        assertEquals(Passo.DO_GUIA, agua.passo); assertNull(agua.emergencia); assertTrue(agua.trechos.toString(), agua.trechos.any { "2 gotas" in it.texto })
        assertFalse(agua.podeSoltar); perguntador.soltar(); assertFalse(perguntador.conversa.value!!.solta); assertTrue(pedidos.isEmpty())
        val receita = perguntar("Receita de arroz para 2 pessoas")
        assertEquals("${receita.trechos}", Passo.PRONTA, receita.passo); assertTrue(receita.livre.isNotEmpty())
        // Receita não é racionamento: a conversa continua, sem guia nenhum no caminho.
        val mais = perguntar("E se for para 6 pessoas?")
        assertEquals("${mais.trechos}", Passo.PRONTA, mais.passo); assertTrue(mais.trechos.isEmpty()); assertTrue("Receita de arroz" in pedidos.last().pedido)
    }

    @Test fun modeloLeveVaiDiretoParaOProcessador() = runBlocking<Unit> {
        porModelo(pacote = ModelosDeIa.LFM3.id); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        assertEquals(listOf(Modo.PROCESSADOR), ligados.toList())
    }

    @Test fun placaQueNaoLigaCaiParaOProcessador() = runBlocking<Unit> {
        naoLiga = setOf(Modo.PLACA_COM_RASCUNHO, Modo.PLACA)
        porModelo(); ia.entrar()
        assertEquals(Modo.PROCESSADOR, (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modo)
        assertEquals(Modo.entries, ligados.toList())
    }

    @Test fun duasTelasSeguidasCarregamUmaVezSo() = runBlocking<Unit> {
        naoLiga = setOf(Modo.PLACA_COM_RASCUNHO, Modo.PLACA)
        porModelo(); ia.entrar(); ia.entrar(foto = true); ia.sair(); ia.entrar()
        estado { it is EstadoDaIa.Pronta }
        // Só a tela de foto obriga a recarregar, e o que foi interrompido não termina.
        assertEquals(ligados.toString(), listOf(Modo.PLACA, Modo.PROCESSADOR), ligados.takeLast(2)); assertEquals(1, abertos); assertTrue(ligados.toString(), ligados.size <= 2 * Modo.entries.size)
        ligados.clear(); ia.sair(); ia.entrar(); kotlinx.coroutines.delay(300)
        assertEquals("já estava pronta", emptyList<Modo>(), ligados.toList())
    }

    @Test fun arquivoQueSoTrocouDeNomeEVisto() = runBlocking<Unit> {
        val pasta = servicos.armazenamento.pasta().arquivos
        pasta.gravarTexto("ia/outro.litertlm.copiando", "LITERTLM de mentira"); servicos.armazenamento.medir()
        withTimeout(PRAZO) { modelos.naPasta.filterNotNull().first() }
        pasta.promover("ia/outro.litertlm.copiando", "ia/outro.litertlm"); servicos.armazenamento.medir()
        withTimeout(PRAZO) { modelos.naPasta.first { m -> m?.todos.orEmpty().any { "outro" in it.caminho } } }
    }

    @Test fun nadaLigaDizQueFalhouEDeixaTentar() = runBlocking<Unit> {
        naoLiga = Modo.entries.toSet()
        porModelo(); ia.entrar(); estado { it == EstadoDaIa.Falhou }
        assertEquals(Passo.SEM_IA, perguntar("Fui picado por jararaca, o que faço?").passo)
        naoLiga = emptySet(); ia.recomecar(); estado { it is EstadoDaIa.Pronta }
    }

    @Test fun bateriaBaixaParaAIaNoMeioEElaVoltaNaTomada() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("Lave o local"); awaitCancellation() } }
        perguntador.perguntar("Fui picado por jararaca, o que faço?")
        withTimeout(PRAZO) { while (pedidos.isEmpty()) kotlinx.coroutines.delay(20) }
        bateria(12); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(EstadoDaIa.Motivo.BATERIA, (estado { it is EstadoDaIa.Descansando } as EstadoDaIa.Descansando).motivo)
        assertEquals(Passo.PAROU, withTimeout(PRAZO) { perguntador.conversa.filterNotNull().first { it.terminou } }.passo)
        assertEquals(0, abertos)
        bateria(60); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        estado { it is EstadoDaIa.Pronta }; assertEquals(1, abertos)
    }

    @Test fun perguntaNovaInterrompeAAnterior() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { tarefa -> flow { if ("jararaca, o que" in tarefa.pedido.substringAfter("PERGUNTA")) awaitCancellation() else emit("nada") } }
        perguntador.perguntar("Fui picado por jararaca, o que faço?")
        withTimeout(PRAZO) { while (pedidos.isEmpty()) kotlinx.coroutines.delay(20) }
        assertEquals(Passo.PRONTA, perguntar("Como guardar água em casa?").passo)
        perguntador.limpar(); assertNull(perguntador.conversa.value)
        assertEquals(emptyList<Any>(), perguntar("Como guardar água em casa?").antes)
    }

    @Test fun trocaApagaEConfereOModeloTrazido() = runBlocking<Unit> {
        porModelo("a"); ia.entrar()
        val primeiro = (estado { it is EstadoDaIa.Pronta } as EstadoDaIa.Pronta).modelo
        ProvedorDeTeste.arquivo = File(app.cacheDir, "fora").apply { writeText("isto não é modelo") }
        org.robolectric.Robolectric.setupContentProvider(ProvedorDeTeste::class.java, "fora")
        val uri = Uri.parse("content://fora/doc/modelo.litertlm").toString()
        try { servicos.arquivos.trazerModelo(uri) {}; fail("aceitou") } catch (_: Arquivos.NaoEhModelo) { }
        ProvedorDeTeste.arquivo.writeText("LITERTLM outro modelo")
        // O nome vem do outro app e pode tentar sair da pasta.
        assertEquals("ia/_.._manual.txt.litertlm", servicos.arquivos.trazerModelo(uri) {})
        val novo = withTimeout(PRAZO) { modelos.naPasta.first { m -> m?.todos.orEmpty().size == 2 }!! }.todos.first { it != primeiro }
        modelos.escolher(novo)
        estado { it is EstadoDaIa.Pronta && it.modelo.caminho == novo.caminho }; assertEquals(1, abertos)
        servicos.armazenamento.apagar(novo.caminho)
        estado { it is EstadoDaIa.Pronta && it.modelo.caminho == primeiro.caminho }; assertEquals(1, abertos)
        assertTrue(servicos.armazenamento.pasta().conferir(completo = true).isEmpty())
    }

    @Test fun mede() = runBlocking<Unit> {
        porModelo(); ia.entrar(); estado { it is EstadoDaIa.Pronta }
        resposta = { flow { emit("um "); emit("dois três quatro cinco") } }
        val tempos = ArrayDeque(listOf(0L, 2_000_000_000L, 4_000_000_000L))
        val medida = ia.medir { tempos.removeFirst() }
        assertEquals(2.0, medida.primeira, 0.001); assertEquals(2.0, medida.porSegundo, 0.001)
    }

    private companion object { const val PRAZO = 20_000L }
}
