package io.github.victorchavespc.bornal.pessoas

import android.app.Application
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.dados.Cofre
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.EuMesmo
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mensagem
import io.github.victorchavespc.bornal.dados.Particular
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Anuncio
import io.github.victorchavespc.bornal.nucleo.Carta
import io.github.victorchavespc.bornal.nucleo.Cartao
import io.github.victorchavespc.bornal.nucleo.Encontro
import io.github.victorchavespc.bornal.nucleo.Envelope
import io.github.victorchavespc.bornal.nucleo.Especie
import io.github.victorchavespc.bornal.nucleo.Identidade
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Malote
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.PortaDeConversa
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.Recebida
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** [aparelhos]: quantos Bornais há ao alcance agora. */
data class EstadoDaConversa(val ligada: Boolean = false, val aparelhos: Int = 0, val temWifi: Boolean = false, val semPorta: Boolean = false)

/** Uma mensagem da sala aberta, com autor conferido pela assinatura. */
data class NaSala(val id: String, val de: Cartao, val nome: String, val texto: String, val ponto: Ponto?, val quando: Long, val minha: Boolean)

/**
 * Conversa entre celulares próximos, sem internet. Cada celular carrega as cartas dos outros por até 3 dias e as entrega a quem encontrar.
 * Desligada, nada é anunciado, ouvido nem recebido.
 */
class Conversas(
    private val app: Application, private val escopo: CoroutineScope, private val ajustes: Ajustes, private val presenca: Presenca, private val localizacao: Localizacao,
    private val cofre: Cofre, val radio: RadioBluetooth, portas: Iterable<Int> = PortaDeConversa.PORTAS,
    uwb: MedidorUwb? = if (Build.VERSION.SDK_INT >= 36) UwbDoAndroid(app) else null, private val pessoais: () -> DadosPessoais,
) {
    private val _estado = MutableStateFlow(EstadoDaConversa())
    val estado: StateFlow<EstadoDaConversa> = _estado
    private val _sala = MutableStateFlow<List<NaSala>>(emptyList())
    val sala: StateFlow<List<NaSala>> = _sala
    val pessoas: Flow<List<Guardado<Pessoa>>> get() = pessoais().observar(Tipo.PESSOA)
    val perfil: Flow<EuMesmo?> get() = pessoais().observar(Tipo.EU).map { it.firstOrNull()?.valor }

    val achador = Achador(app, escopo, this, presenca, uwb)

    private val rede = RedeDeConversa(app, escopo, portas)
    private val guardados = RaizSegura(File(app.noBackupFilesDir, "conversa"))
    private val malote = Malote { SystemClock.elapsedRealtime() }
    private var maloteLido = false
    private val abrindo = Mutex()
    private val mudando = Mutex()
    private var eu: Identidade? = null
    private var nome = ""

    /** Sorteado de novo de tempos em tempos: quem escuta o rádio não segue ninguém por ele. */
    @Volatile var numero = Random.nextInt()
        private set
    private var trocarNumeroEm = 0L
    @Volatile private var bloqueados: Set<String> = emptySet()
    private val mudou = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val novidadeNoRadio = Channel<Unit>(Channel.CONFLATED)
    private val novidadeNaRede = Channel<Unit>(Channel.CONFLATED)
    private val chegadas = Channel<Pair<Envelope, Long>>(Channel.UNLIMITED)
    private var trabalhos: List<Job> = emptyList()

    /** Por número do aparelho: até quando deixar em paz, e quantas vezes seguidas falhou. */
    private val descanso = ConcurrentHashMap<Int, Pair<Long, Int>>()

    /** Resumos dos dois lados depois da última troca: enquanto não mudarem, não há por que chamar de novo. */
    private class Combinado(val meu: Long, val deles: Int?, val quando: Long)
    private val combinados = ConcurrentHashMap<Any, Combinado>()
    private val vistosNaRede = ConcurrentHashMap<Int, Long>()

    // Quem eu sou

    /** Cria a identidade na primeira vez. Ela vai na cópia pessoal: num aparelho novo, a pessoa continua a mesma para os outros. */
    private suspend fun identidade(): Identidade = abrindo.withLock {
        eu ?: withContext(Dispatchers.Default) {
            val guardada = pessoais().ler(Tipo.EU, EU)
            nome = guardada?.nome.orEmpty()
            val lida = guardada?.let { runCatching { Identidade.ler(it.segredo) }.getOrNull() }
            (lida ?: Identidade.nova().also { pessoais().gravar(Tipo.EU, EuMesmo(it.segredo, nome), EU) }).also { eu = it }
        }
    }

    suspend fun meuCartao(): Cartao = identidade().cartao

    suspend fun mudarNome(novo: String) {
        val quem = identidade()
        nome = novo.trim()
        pessoais().gravar(Tipo.EU, EuMesmo(quem.segredo, nome), EU)
    }

    // Ligar e desligar

    /** Fica ligada até a pessoa desligar: volta depois de o app fechar, atualizar ou o celular reiniciar. */
    @Synchronized fun ligar() {
        if (_estado.value.ligada) { radio.revisar(); return }
        ajustes.conversaLigada = true
        _estado.value = EstadoDaConversa(ligada = true, temWifi = false)
        ServicoAtivo.ligar(app, NOME, tarefa(comPosicao = false))
        trabalhos = listOf(
            escopo.launch(Dispatchers.IO) {
                identidade(); lerMalote(); mostrarSala()
                // Se o app caiu entre receber e abrir, a carta ainda está no malote.
                malote.todos().filter { !it.minha && !it.envelope.aberto }.forEach { chegadas.trySend(it.envelope to malote.idade(it)) }
                launch { pessoas.map { lista -> lista.filter { it.valor.situacao == Pessoa.Situacao.BLOQUEADA }.map { it.id }.toSet() }.distinctUntilChanged().collect { bloqueados = it; tirarBloqueados() } }
                val porta = rede.ligar { entrada, saida -> encontrar(entrada, saida, chamei = false) }
                _estado.update { it.copy(semPorta = !porta) }
                radio.receber { entrada, saida -> encontrar(entrada, saida, chamei = false) }
                radio.escutar(RadioBluetooth.Motivo.CONVERSA, true)
                launch { cuidarDoRadio() }
                launch { cuidarDaRede() }
                launch { darPosicao() }
                launch { guardarMalote() }
            },
            escopo.launch(Dispatchers.Default) { for ((envelope, idade) in chegadas) abrir(envelope, idade) },
        )
    }

    @Synchronized fun desligar() {
        ajustes.conversaLigada = false
        trabalhos.forEach { it.cancel() }; trabalhos = emptyList()
        radio.anunciarConversa(null); radio.receber(null); radio.escutar(RadioBluetooth.Motivo.CONVERSA, false)
        escopo.launch(Dispatchers.IO) { rede.desligar(); if (maloteLido) gravarMalote() }
        achador.parar()
        ServicoAtivo.desligar(app, NOME)
        vistosNaRede.clear(); descanso.clear(); combinados.clear()
        _estado.value = EstadoDaConversa()
    }

    private var telas = 0

    /** Pessoa cuja conversa está na tela: as mensagens dela não viram aviso. */
    @Volatile var aberta: String? = null

    /** Com uma tela da conversa aberta a escuta é contínua, e o app não se atualiza no meio. */
    @Synchronized fun naTela(sim: Boolean) {
        radio.apressar(sim)
        telas = (telas + if (sim) 1 else -1).coerceAtLeast(0)
        if (telas == 0) presenca.liberar(Ocupacao.CHAT) else presenca.ocupar(Ocupacao.CHAT)
        if (sim) { escopo.launch(Dispatchers.IO) { lerMalote(); mostrarSala() }; avisarVizinhos() }
    }

    /** Até o Android 11, o Bluetooth só escuta com a tela apagada se a tarefa disser que usa a posição. */
    private fun tarefa(comPosicao: Boolean) = TarefaAtiva(R.string.conversa_ligada, comSom = false, comPosicao = comPosicao || Build.VERSION.SDK_INT < Build.VERSION_CODES.S, diaTodo = true, parar = ::desligar)

    // Malote

    private suspend fun lerMalote() = abrindo.withLock {
        if (maloteLido) return@withLock
        maloteLido = true
        runCatching { if (guardados.existe(MALOTE)) malote.ler(cofre.decifrar(guardados.abrir(MALOTE).use { it.readBytes() }), System.currentTimeMillis()) }.onFailure { Log.w(MARCA, "Malote estragado: começa vazio", it) }
    }

    private fun gravarMalote() = synchronized(guardados) {
        runCatching { guardados.raiz.mkdirs(); guardados.gravar(MALOTE) { it.write(cofre.cifrar(malote.paraBytes(System.currentTimeMillis()))) } }.onFailure { Log.w(MARCA, "Malote não gravado", it) }
    }

    @OptIn(FlowPreview::class)
    private suspend fun guardarMalote() = mudou.debounce(ESPERA_PARA_GRAVAR).collect { gravarMalote() }

    private fun aoMudarMalote() { mostrarSala(); mudou.tryEmit(Unit); avisarVizinhos() }

    private fun avisarVizinhos() { novidadeNoRadio.trySend(Unit); novidadeNaRede.trySend(Unit) }

    @Synchronized private fun mostrarSala() {
        val agora = System.currentTimeMillis()
        val antes = _sala.value.associateBy { it.id }
        _sala.value = malote.todos().filter { it.envelope.aberto && it.envelope.autor?.id !in bloqueados }.mapNotNull { item ->
            antes[item.envelope.id] ?: item.envelope.naSala()?.let { (de, carta) -> NaSala(item.envelope.id, de, carta.nome, carta.texto, carta.ponto, agora - malote.idade(item), item.minha).takeIf { carta.texto.isNotEmpty() || carta.ponto != null } }
        }.sortedBy { it.quando }
    }

    // Mandar

    suspend fun escreverNaSala(texto: String, ponto: Ponto? = null) {
        val carta = Carta(Especie.TEXTO, System.currentTimeMillis(), nome, texto, ponto)
        val quem = identidade(); lerMalote()
        malote.guardar(Envelope.paraTodos(quem, carta.copy(nome = nome)), minha = true)
        aoMudarMalote()
    }

    suspend fun escreverPara(id: String, texto: String, ponto: Ponto? = null) {
        // Primeiro na conversa, depois no malote: o recibo pode voltar antes de esta linha acabar.
        mandar(id, Carta(Especie.TEXTO, System.currentTimeMillis(), texto = texto, ponto = ponto)) { envelope -> mudarParticular(id) { it + Mensagem(envelope.id, true, System.currentTimeMillis(), texto, ponto) } }
    }

    /** Fecha a carta para uma pessoa e põe no malote. Nulo se a pessoa não existe mais. */
    suspend fun mandar(id: String, carta: Carta, horas: Int = Envelope.MAIOR_VIDA, antes: suspend (Envelope) -> Unit = {}): Envelope? = withContext(Dispatchers.Default) {
        val para = pessoais().ler(Tipo.PESSOA, id)?.let { Cartao.ler(it.cartao) } ?: return@withContext null
        val quem = identidade(); lerMalote()
        Envelope.particular(quem, para, carta.copy(nome = nome), horas).also { antes(it); malote.guardar(it, minha = true); aoMudarMalote() }
    }

    /** Some deste celular. Quem já recebeu continua com ela. */
    fun apagarDaSala(id: String) { malote.apagar(id); _sala.update { lista -> lista.filterNot { it.id == id } }; aoMudarMalote() }

    // Pessoas

    /** Devolve o id da pessoa, ou nulo se o código é o meu. [conferida]: lido da tela do outro. */
    suspend fun adicionar(cartao: Cartao, comNome: String, conferida: Boolean): String? {
        if (cartao == identidade().cartao) return null
        mudando.withLock {
            val antes = pessoais().ler(Tipo.PESSOA, cartao.id)
            val nova = antes?.copy(situacao = Pessoa.Situacao.ACEITA, conferida = antes.conferida || conferida) ?: Pessoa(cartao.paraTexto(), comNome.ifBlank { cartao.codigo.take(4) }, conferida = conferida)
            pessoais().gravar(Tipo.PESSOA, nova, cartao.id)
        }
        mandar(cartao.id, Carta(Especie.OLA, System.currentTimeMillis()))
        return cartao.id
    }

    suspend fun mudarPessoa(id: String, como: (Pessoa) -> Pessoa) = mudando.withLock {
        val antes = pessoais().ler(Tipo.PESSOA, id) ?: return@withLock
        val depois = como(antes)
        if (depois != antes) pessoais().gravar(Tipo.PESSOA, depois, id)
    }

    /** Vale para contato e para quem só apareceu na sala aberta. */
    suspend fun bloquear(cartao: Cartao, comNome: String) {
        mudando.withLock {
            val antes = pessoais().ler(Tipo.PESSOA, cartao.id) ?: Pessoa(cartao.paraTexto(), comNome.ifBlank { cartao.codigo.take(4) })
            pessoais().gravar(Tipo.PESSOA, antes.copy(situacao = Pessoa.Situacao.BLOQUEADA, daFamilia = false, naoLidas = 0), cartao.id)
        }
        // Vale já, sem esperar o banco avisar: ela pode estar chegando neste instante.
        bloqueados = bloqueados + cartao.id
        tirarBloqueados()
    }

    /** As mensagens que já vieram de quem foi bloqueado deixam de aparecer e de ser levadas adiante por este celular. */
    private fun tirarBloqueados() { malote.apagarSe { it.envelope.autor?.id in bloqueados }; aoMudarMalote() }

    suspend fun apagarPessoa(id: String) = mudando.withLock { pessoais().apagar(id); pessoais().apagar(conversaDe(id)) }

    fun particular(id: String): Flow<List<Mensagem>> = pessoais().observar(Tipo.PARTICULAR).map { lista -> lista.firstOrNull { it.id == conversaDe(id) }?.valor?.mensagens.orEmpty() }.distinctUntilChanged()

    suspend fun lida(id: String) { Avisos.tirarMensagem(app, id); mudarPessoa(id) { it.copy(naoLidas = 0) } }

    private suspend fun mudarParticular(id: String, como: (List<Mensagem>) -> List<Mensagem>) = mudando.withLock {
        val antes = pessoais().ler(Tipo.PARTICULAR, conversaDe(id))?.mensagens.orEmpty()
        val depois = como(antes).takeLast(MAIS_MENSAGENS)
        if (depois != antes) pessoais().gravar(Tipo.PARTICULAR, Particular(depois), conversaDe(id))
    }

    // Receber

    private fun encontrar(entrada: InputStream, saida: OutputStream, chamei: Boolean): Encontro.Resultado {
        // Com a tela apagada, o processador dormiria no meio da troca.
        val trava = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bornal:conversa").apply { setReferenceCounted(false); acquire(MAIOR_ENCONTRO) }
        try {
            val resultado = Encontro(malote, numero, { it.autor?.id !in bloqueados }) { envelope, idade -> if (!envelope.aberto) chegadas.trySend(envelope to idade) }.conversar(entrada, saida, chamei)
            val agora = SystemClock.elapsedRealtime()
            descanso[resultado.outro] = agora + DESCANSO to 0
            combinados[resultado.outro] = Combinado(malote.resumo(), null, agora)
            if (resultado.enviadas > 0) escopo.launch { marcarLevadas() }
            if (resultado.recebidas > 0 || resultado.enviadas > 0) aoMudarMalote()
            return resultado
        } finally {
            if (trava.isHeld) trava.release()
        }
    }

    private suspend fun marcarLevadas() {
        val levadas = malote.todos().filter { it.minha && it.entregue && !it.envelope.aberto }.map { it.envelope.id }.toSet()
        if (levadas.isEmpty()) return
        pessoais().observar(Tipo.PARTICULAR).first().forEach { conversa ->
            if (conversa.valor.mensagens.any { it.id in levadas && it.estado == Mensagem.Estado.GUARDADA }) mudarParticular(conversa.id.removePrefix(CONVERSA)) { lista ->
                lista.map { if (it.id in levadas && it.estado == Mensagem.Estado.GUARDADA) it.copy(estado = Mensagem.Estado.LEVADA) else it }
            }
        }
    }

    /** Tenta abrir uma carta particular. As que não são para mim seguem no malote, fechadas. */
    private suspend fun abrir(envelope: Envelope, idade: Long) {
        val recebida = envelope.para(identidade()) ?: return
        // Chegou ao destino: não precisa mais ser levada.
        malote.apagar(envelope.id)
        try {
            tratar(envelope.id, recebida, System.currentTimeMillis() - idade)
        } catch (erro: android.database.sqlite.SQLiteException) {
            Log.w(MARCA, "Carta não guardada", erro)
        }
        aoMudarMalote()
    }

    private suspend fun tratar(numeroDaCarta: String, recebida: Recebida, mandadaEm: Long) {
        val (de, carta) = recebida
        val id = de.id
        val pessoa = pessoais().ler(Tipo.PESSOA, id)
        if (pessoa == null) {
            // Alguém que leu o meu código. Fica à espera da minha resposta, sem poder encher a lista.
            if (carta.especie != Especie.OLA && carta.especie != Especie.TEXTO || pessoas.first().count { it.valor.situacao == Pessoa.Situacao.PEDIU } >= MAIS_PEDIDOS) return
            mudando.withLock { pessoais().gravar(Tipo.PESSOA, Pessoa(de.paraTexto(), carta.nome.ifBlank { de.codigo.take(4) }, Pessoa.Situacao.PEDIU), id) }
            Avisos.mensagem(app, id, app.getString(R.string.conversa_pediu, carta.nome.ifBlank { de.codigo.take(4) }), app.getString(R.string.conversa_pediu_texto))
        } else if (pessoa.situacao == Pessoa.Situacao.BLOQUEADA) return
        val aceita = pessoa?.situacao == Pessoa.Situacao.ACEITA
        // O relógio do outro pode estar errado: a hora vem do tempo de estrada, e a da posição, de quanto ela já tinha.
        val ponto = carta.ponto?.let { it.copy(quando = mandadaEm - (carta.quando - it.quando).coerceAtLeast(0)) }
        when (carta.especie) {
            Especie.TEXTO -> {
                if (carta.texto.isEmpty() && ponto == null) return
                mudarParticular(id) { lista -> if (lista.any { it.id == numeroDaCarta }) lista else (lista + Mensagem(numeroDaCarta, false, mandadaEm, carta.texto, ponto)).sortedBy { it.quando } }
                val lendo = aberta == id
                mudarPessoa(id) { it.copy(naoLidas = if (lendo) 0 else it.naoLidas + 1, ponto = maisNovo(it.ponto, ponto)) }
                if (aceita) {
                    mandar(id, Carta(Especie.RECIBO, System.currentTimeMillis(), chegaram = listOf(numeroDaCarta)))
                    if (!lendo) Avisos.mensagem(app, id, pessoa.nome, carta.texto.ifEmpty { app.getString(R.string.conversa_mandou_posicao) })
                }
            }
            Especie.RECIBO -> if (aceita) {
                val chegaram = carta.chegaram.toSet()
                mudarParticular(id) { lista -> lista.map { if (it.minha && it.id in chegaram) it.copy(estado = Mensagem.Estado.ENTREGUE) else it } }
                chegaram.forEach(malote::apagar)
            }
            Especie.POSICAO -> if (aceita && ponto != null) mudarPessoa(id) { it.copy(ponto = maisNovo(it.ponto, ponto)) }
            Especie.BUSCA -> if (aceita) carta.busca?.let { if (System.currentTimeMillis() - mandadaEm < VALE_A_BUSCA) achador.chegou(id, pessoa, it) }
            Especie.OLA -> Unit
        }
    }

    private fun maisNovo(antes: Ponto?, depois: Ponto?) = listOfNotNull(antes, depois).maxByOrNull { it.quando }

    // Vizinhos

    private suspend fun cuidarDoRadio() {
        while (true) {
            val agora = SystemClock.elapsedRealtime()
            if (agora > trocarNumeroEm && !numeroPreso) { numero = Random.nextInt(); trocarNumeroEm = agora + TROCAR_NUMERO }
            val meu = malote.resumo()
            val resumo = Anuncio.resumir(meu)
            radio.anunciarConversa(radio.canal?.let { Anuncio(it, resumo, numero) })
            val perto = radio.vizinhos.value.values.filter { agora - it.visto < AO_ALCANCE }
            vistosNaRede.values.removeIf { agora - it > AO_ALCANCE_NA_REDE }
            _estado.update { if (it.ligada) it.copy(aparelhos = (perto.map { v -> v.anuncio.numero } + vistosNaRede.keys).distinct().size, temWifi = rede.haRede()) else it }
            for (vizinho in perto.sortedByDescending { it.forca }) {
                val deles = vizinho.anuncio
                if (deles.resumo == resumo) continue
                // Os dois se veem ao mesmo tempo: o de número menor chama já, o outro só se nada acontecer.
                val (ate, falhas) = descanso.getOrPut(deles.numero) { agora + (if (numero < deles.numero) 0 else VEZ_DO_OUTRO) to 0 }
                if (agora < ate) continue
                // Depois da troca ainda pode haver diferença que ninguém resolve, como uma carta que um deles já apagou. O primeiro resumo que ele anuncia vira a referência.
                val feito = combinados[deles.numero]
                if (feito != null && feito.meu == meu) {
                    if (feito.deles == null) combinados[deles.numero] = Combinado(meu, deles.resumo, feito.quando)
                    if (feito.deles == null || feito.deles == deles.resumo) continue
                }
                try {
                    radio.chamar(vizinho) { entrada, saida -> encontrar(entrada, saida, chamei = true) }
                } catch (erro: IOException) {
                    Log.i(MARCA, "Vizinho não atendeu: ${erro.message}")
                    descanso[deles.numero] = SystemClock.elapsedRealtime() + (DESCANSO shl falhas.coerceAtMost(4)) to falhas + 1
                }
            }
            withTimeoutOrNull(if (perto.isEmpty() && !presenca.naTela) 10_000 else 3_000) { novidadeNoRadio.receive() }
        }
    }

    private suspend fun cuidarDaRede() {
        while (true) {
            for (vizinho in rede.vizinhos()) {
                // Sem novidade minha, basta uma visita por minuto: se a novidade for dele, é ele quem chama.
                val feito = combinados[vizinho]
                if (feito != null && feito.meu == malote.resumo() && SystemClock.elapsedRealtime() - feito.quando < VISITA) continue
                try {
                    val outro = rede.chamar(vizinho) { entrada, saida -> encontrar(entrada, saida, chamei = true) }.outro
                    vistosNaRede[outro] = SystemClock.elapsedRealtime()
                    combinados[vizinho] = Combinado(malote.resumo(), null, SystemClock.elapsedRealtime())
                } catch (erro: IOException) {
                    Log.i(MARCA, "Ninguém em ${vizinho.port}: ${erro.message}")
                }
            }
            withTimeoutOrNull(if (presenca.naTela) 8_000 else 30_000) { novidadeNaRede.receive() }
        }
    }

    /** Enquanto alguém me procura, o número não muda: é por ele que o outro mede a distância. */
    @Volatile var numeroPreso = false

    // Posição da família

    /** Onde estou agora, ou nulo se em [espera] não veio posição boa. */
    suspend fun ondeEstou(espera: Long = 20_000): Ponto? = withTimeoutOrNull(espera) {
        localizacao.acompanhar().firstOrNull { it.erro < 100 && System.currentTimeMillis() - it.instante < 2 * 60_000 }
    }?.let { Ponto(it.lugar.latitude, it.lugar.longitude, it.erro.roundToInt(), it.instante) }

    private suspend fun darPosicao() {
        var ultima: Ponto? = null
        var mandadaEm = 0L
        val anteriores = mutableMapOf<String, String>()
        var comPosicao = false
        while (true) {
            val familia = pessoas.first().filter { it.valor.daFamilia && it.valor.situacao == Pessoa.Situacao.ACEITA }.map { it.id }
            val pode = familia.isNotEmpty() && localizacao.permitida()
            if (pode != comPosicao) { comPosicao = pode; ServicoAtivo.ligar(app, NOME, tarefa(pode)) }
            if (pode) ondeEstou()?.let { aqui ->
                val agora = SystemClock.elapsedRealtime()
                val andou = ultima?.let { Lugar(it.latitude, it.longitude).metrosAte(Lugar(aqui.latitude, aqui.longitude)) } ?: Double.MAX_VALUE
                val novos = familia.filter { it !in anteriores }
                if (andou > ANDOU || agora - mandadaEm > REPETIR_POSICAO || novos.isNotEmpty()) {
                    ultima = aqui; mandadaEm = agora
                    for (id in familia) {
                        // A posição velha não precisa mais correr por aí.
                        anteriores[id]?.let(malote::apagar)
                        mandar(id, Carta(Especie.POSICAO, System.currentTimeMillis(), ponto = aqui), horas = VIDA_DA_POSICAO)?.let { anteriores[id] = it.id }
                    }
                }
            }
            anteriores.keys.retainAll(familia.toSet())
            // Quem acabou de ser escolhido não espera a próxima volta.
            withTimeoutOrNull(if (Ocupacao.MODO_PANE in presenca.ocupacoes.value) REPETIR_POSICAO else ENTRE_POSICOES) { pessoas.map { lista -> lista.filter { it.valor.daFamilia }.map { it.id }.toSet() }.distinctUntilChanged().first { it != familia.toSet() } }
        }
    }

    companion object {
        const val MAIS_MENSAGENS = 500
        private const val MARCA = "BornalConversa"
        private const val NOME = "conversa"
        private const val EU = "eu"
        private const val CONVERSA = "conversa-"
        private const val MALOTE = "malote"
        private const val MAIS_PEDIDOS = 20
        private const val ESPERA_PARA_GRAVAR = 3_000L
        private const val DESCANSO = 6_000L
        private const val VEZ_DO_OUTRO = 5_000L
        private const val MAIOR_ENCONTRO = 75_000L
        private const val AO_ALCANCE = 25_000L
        private const val AO_ALCANCE_NA_REDE = 100_000L
        private const val VISITA = 45_000L
        private const val TROCAR_NUMERO = 15 * 60_000L
        private const val VALE_A_BUSCA = 10 * 60_000L
        private const val ANDOU = 30.0
        private const val ENTRE_POSICOES = 3 * 60_000L
        private const val REPETIR_POSICAO = 15 * 60_000L
        private const val VIDA_DA_POSICAO = 6

        private fun conversaDe(id: String) = "$CONVERSA$id"
    }
}
