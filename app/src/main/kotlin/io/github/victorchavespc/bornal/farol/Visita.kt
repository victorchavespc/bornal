package io.github.victorchavespc.bornal.farol

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Atualizador
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.DownloadParado
import io.github.victorchavespc.bornal.nucleo.DownloadRecusado
import io.github.victorchavespc.bornal.nucleo.Endereco
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.Vitrine
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import javax.net.SocketFactory

/** Outro Bornal com o Farol ligado. [endereco] é http://192.168.0.5:8080. */
data class Vizinho(val endereco: String, val vitrine: Vitrine)

data class Copia(
    val endereco: String, val itens: List<ItemIndice>, val prontos: Set<String> = emptySet(), val atual: String? = null, val feito: Long = 0,
    /** A rede caiu e o app está tentando de novo. */
    val esperando: Boolean = false, val falhas: Map<String, FalhaDeDownload> = emptyMap(), val terminou: Boolean = false,
) {
    val total get() = itens.sumOf { it.tamanho }
    val jaVeio get() = itens.filter { it.caminho in prontos }.sumOf { it.tamanho } + feito
}

/** O lado de quem recebe: acha outro Bornal na rede local e copia dele, continuando de onde parou e conferindo cada arquivo. */
class Visita(
    private val contexto: Context, private val escopo: CoroutineScope, private val armazenamento: Armazenamento, private val presenca: Presenca, private val atualizador: Atualizador,
    private val espera: Long = 5_000,
) {
    private val rede = RedeLocal(contexto)
    private val _copia = MutableStateFlow<Copia?>(null)
    val copia: StateFlow<Copia?> = _copia
    private var trabalho: Job? = null

    private fun conexao(endereco: String) = Conexao(saida(endereco))
    private fun saida(endereco: String): SocketFactory = runCatching { rede.saidaPara(InetAddress.getByName(URI(endereco).host)) }.getOrDefault(SocketFactory.getDefault())

    /** Nulo se ali não há um Bornal respondendo. */
    suspend fun visitar(endereco: String): Vizinho? = withContext(Dispatchers.IO) {
        runCatching { Vizinho(endereco, Vitrine.ler(conexao(endereco).baixar("$endereco/bornal.json", Vitrine.MAIOR).toString(Charsets.UTF_8))) }.getOrNull()
    }

    /** Procura enquanto alguém estiver olhando: pelo anúncio na rede e, no ponto de acesso, batendo em quem o criou. */
    fun procurar(): Flow<List<Vizinho>> = channelFlow {
        val achados = LinkedHashMap<String, Vizinho>()
        val trava = Mutex()
        suspend fun tentar(endereco: String) {
            if (trava.withLock { endereco in achados }) return
            val vizinho = visitar(endereco) ?: return
            trava.withLock { achados[endereco] = vizinho; send(achados.values.toList()) }
        }
        val gerente = contexto.getSystemService(NsdManager::class.java)
        val vez = Mutex()
        val escuta = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) { launch { vez.withLock { resolver(gerente, info)?.let { tentar(it) } } } }
            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(tipo: String) = Unit
            override fun onDiscoveryStopped(tipo: String) = Unit
            override fun onStartDiscoveryFailed(tipo: String, erro: Int) { Log.i(MARCA, "Sem busca na rede: $erro") }
            override fun onStopDiscoveryFailed(tipo: String, erro: Int) = Unit
        }
        val buscando = runCatching { gerente.discoverServices(Farol.TIPO, NsdManager.PROTOCOL_DNS_SD, escuta) }.isSuccess
        try {
            launch(Dispatchers.IO) {
                while (isActive) {
                    val nossos = rede.enderecos().toSet()
                    rede.donosDaRede().filter { it !in nossos }.forEach { dono -> Farol.PORTAS.take(2).forEach { tentar("http://${dono.hostAddress}:$it") } }
                    delay(4_000)
                }
            }
            awaitCancellation()
        } finally {
            if (buscando) runCatching { gerente.stopServiceDiscovery(escuta) }
        }
    }

    /** O Android só resolve um nome por vez. */
    @Suppress("DEPRECATION")
    private suspend fun resolver(gerente: NsdManager, info: NsdServiceInfo): String? = kotlinx.coroutines.withTimeoutOrNull(8_000) {
        kotlinx.coroutines.suspendCancellableCoroutine { volta ->
            runCatching {
                gerente.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, erro: Int) { if (volta.isActive) volta.resumeWith(Result.success(null)) }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val onde = info.host?.takeIf { it is java.net.Inet4Address && it !in rede.enderecos() }?.let { "http://${it.hostAddress}:${info.port}" }
                        if (volta.isActive) volta.resumeWith(Result.success(onde))
                    }
                })
            }.onFailure { if (volta.isActive) volta.resumeWith(Result.success(null)) }
        }
    }

    fun copiar(vizinho: Vizinho, itens: List<ItemIndice>) {
        if (trabalho?.isActive == true || itens.isEmpty()) return
        _copia.value = Copia(vizinho.endereco, itens)
        presenca.ocupar(Ocupacao.COPIA)
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(R.string.receber_copiando, comSom = false, parar = ::parar))
        trabalho = escopo.launch(Dispatchers.IO) {
            try {
                itens.forEach { copiarUm(vizinho.endereco, it) }
                _copia.update { it?.copy(atual = null, feito = 0, terminou = true) }
            } finally {
                presenca.liberar(Ocupacao.COPIA)
                ServicoAtivo.desligar(contexto, NOME)
            }
        }
    }

    private suspend fun copiarUm(endereco: String, item: ItemIndice) = coroutineScope {
        val pacote = Pacote(item.pacote.ifEmpty { item.caminho }, item.nome, item.tipo, item.versao, "$endereco/pacote/${Endereco.codificar(item.caminho)}", item.tamanho, item.caminho, sha256 = item.sha256)
        while (true) {
            _copia.update { it?.copy(atual = item.caminho, feito = 0) }
            try {
                val pasta = armazenamento.pasta()
                var ultimo = 0L
                Baixador(pasta.arquivos, conexao(endereco)).baixar(pacote, parar = { !isActive }) { feito, total ->
                    val agora = System.nanoTime()
                    if (agora - ultimo > 300_000_000L || feito == total) { ultimo = agora; _copia.update { it?.copy(feito = feito, esperando = false) } }
                }
                armazenamento.incluir(item)
                _copia.update { it?.copy(prontos = it.prontos + item.caminho, feito = 0, esperando = false) }
                return@coroutineScope
            } catch (_: DownloadParado) {
                return@coroutineScope
            } catch (erro: DownloadRecusado) {
                _copia.update { it?.copy(falhas = it.falhas + (item.caminho to erro.falha), feito = 0) }
                return@coroutineScope
            } catch (erro: IOException) {
                // Afastou-se, a rede trocou: o que veio fica guardado e continua quando voltar.
                Log.i(MARCA, "Cópia esperando a rede", erro)
                _copia.update { it?.copy(esperando = true) }
                delay(espera)
            }
        }
    }

    /** O que já veio fica guardado: pedir de novo continua de onde parou. */
    fun parar() {
        trabalho?.cancel()
        _copia.value = null
    }

    fun fechar() = _copia.update { copia -> copia.takeUnless { it?.terminou == true } }

    /** Atualiza o app com o instalador do outro aparelho, com a mesma conferência de assinatura de sempre. */
    suspend fun atualizarApp(vizinho: Vizinho) {
        val instalador = vizinho.vitrine.instalador ?: return
        atualizador.receberDeVizinho(vizinho.vitrine.versao, vizinho.vitrine.codigo, instalador, "${vizinho.endereco}/Bornal.apk", conexao(vizinho.endereco))
    }

    companion object {
        private const val MARCA = "BornalVisita"
        private const val NOME = "visita"
        private val DIGITADO = Regex("""^(?:http://)?(\d{1,3}(?:\.\d{1,3}){3})(?::(\d{1,5}))?/?.*$""")

        /** O que a pessoa digitou ou leu do código, no formato certo, ou nulo. */
        fun ler(texto: String): String? = DIGITADO.matchEntire(texto.trim())?.destructured?.let { (numero, porta) ->
            if (numero.split('.').all { it.toInt() <= 255 } && (porta.isEmpty() || porta.toInt() in 1..65535)) "http://$numero:${porta.ifEmpty { "${Farol.PORTAS.first}" }}" else null
        }
    }
}
