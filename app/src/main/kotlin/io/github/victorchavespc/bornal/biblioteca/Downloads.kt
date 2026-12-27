package io.github.victorchavespc.bornal.biblioteca

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.DownloadParado
import io.github.victorchavespc.bornal.nucleo.DownloadRecusado
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.LivroInvalido
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.nucleo.Zip
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.tarefa.SegundoPlano
import io.github.victorchavespc.bornal.tarefa.Transferencia
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable enum class Situacao { NA_FILA, BAIXANDO, PAUSADO, FALHOU }

@Serializable data class Baixa(val pacote: Pacote, val situacao: Situacao = Situacao.NA_FILA, val feito: Long = 0, val total: Long = pacote.tamanho, val falha: FalhaDeDownload? = null,
    /** Pedido pelo Guardião, e não pela pessoa: nunca gasta o pacote de dados, qualquer que seja a escolha dela para os outros. */
    val soSemCobranca: Boolean = false,
)

/** Fila de downloads: um por vez, só em Wi-Fi se a pessoa não mudar, e sempre continuando de onde parou. */
class Downloads(
    private val contexto: Context, private val ajustes: Ajustes, private val armazenamento: Armazenamento,
    private val comCobranca: () -> Boolean = { contexto.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered },
    private val criarBaixador: (RaizSegura) -> Baixador = { Baixador(it) },
) {
    private val _fila = MutableStateFlow(ler())
    val fila: StateFlow<List<Baixa>> = _fila
    private val umPorVez = Mutex()
    @Volatile private var trabalhando = false
    /** Como o último trabalho foi agendado: só em rede sem cobrança, e a pedido da pessoa. */
    private var agendado: Pair<Boolean, Boolean>? = null

    /** O app pode ter sido aberto pelo próprio download, que o Android recomeçou: nesse caso não há o que agendar. */
    suspend fun aoAbrir() {
        trocarModelos()
        if (parada() && !SegundoPlano.pendente(contexto, Transferencia.BIBLIOTECA)) agendar()
    }

    /** A versão nova do app trocou o modelo que estava na fila: baixa o que ela usa, e o pedaço do antigo não serve. */
    private suspend fun trocarModelos() = withContext(Dispatchers.IO) {
        for ((antigo) in _fila.value) {
            val novo = (ModelosDeIa.atual(antigo.id) ?: VozGravada.ATUAL?.takeIf { it.id == antigo.id })?.takeIf { it.sha256 != antigo.sha256 } ?: continue
            runCatching { armazenamento.pasta().arquivos.apagarParcial(antigo.caminho) }
            mudar { fila -> fila.map { if (it.pacote.id == antigo.id) it.copy(pacote = novo, feito = 0, total = novo.tamanho) else it }.distinctBy { it.pacote.id } }
        }
    }

    /** Onde vão ficar os arquivos que ainda estão na fila. */
    fun esperados(): Set<String> = _fila.value.map { it.pacote.caminho }.toSet()

    /** Com a pessoa ali, o que esperava para tentar de novo começa já, e segue com o app fechado. */
    fun aoEntrarNaTela() {
        if (parada()) agendar(trocar = true)
    }

    private fun parada() = !trabalhando && _fila.value.any { it.situacao == Situacao.NA_FILA }

    fun pedir(pacotes: List<Pacote>) {
        mudar { fila -> fila + pacotes.filter { novo -> fila.none { it.pacote.id == novo.id } }.map(::Baixa) }
        // Um pedido repetido de algo pausado ou com falha é um "continue".
        pacotes.forEach { retomar(it.id) }
        agendar()
    }

    /** O Guardião troca o que envelheceu ou se estragou. O que a pessoa pausou ou já pediu fica como ela deixou. */
    fun pedirSemCobranca(pacotes: List<Pacote>) {
        val novos = pacotes.filter { novo -> _fila.value.none { it.pacote.id == novo.id } }
        if (novos.isEmpty()) return
        mudar { fila -> fila + novos.map { Baixa(it, soSemCobranca = true) } }
        agendar()
    }

    fun pausar(id: String) = mudarUm(id) { it.copy(situacao = Situacao.PAUSADO) }

    fun continuar(id: String) {
        retomar(id)
        agendar()
    }

    private fun retomar(id: String) = mudarUm(id) { if (it.situacao == Situacao.BAIXANDO) it else it.copy(situacao = Situacao.NA_FILA, falha = null, soSemCobranca = false) }

    /** Desiste e apaga o pedaço que já veio. */
    suspend fun cancelar(id: String) {
        val baixa = _fila.value.firstOrNull { it.pacote.id == id } ?: return
        mudar { fila -> fila.filterNot { it.pacote.id == id } }
        withContext(Dispatchers.IO) { runCatching { armazenamento.pasta().arquivos.apagarParcial(baixa.pacote.caminho) } }
    }

    fun mudarSoWifi(ligado: Boolean) {
        ajustes.mudarSoWifi(ligado)
        // A regra de rede vale para o trabalho inteiro: troca o que está rodando, sem perder o que já veio.
        if (_fila.value.any { it.situacao == Situacao.NA_FILA || it.situacao == Situacao.BAIXANDO }) agendar(trocar = true)
    }

    private fun agendar(trocar: Boolean = false) = synchronized(this) {
        val esperando = _fila.value.filter { it.situacao == Situacao.NA_FILA || it.situacao == Situacao.BAIXANDO }
        val semCobranca = ajustes.soWifi.value || esperando.all { it.soSemCobranca }
        val como = semCobranca to esperando.any { !it.soSemCobranca }
        // Quem já está rodando pega o pedido novo sozinho, se a rede for a mesma. O que o app começou por conta própria não resiste à tela apagada.
        if (trabalhando && !trocar && como == agendado) return
        agendado = como
        SegundoPlano.agendar(contexto, Transferencia.BIBLIOTECA, semCobranca, aPedido = como.second)
    }

    /** Esvazia a fila. Devolve falso se a rede caiu e é preciso tentar mais tarde. */
    suspend fun trabalhar(parado: () -> Boolean, aoAndar: (Baixa) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        umPorVez.withLock {
            trabalhando = true
            val semRede = mutableSetOf<String>()
            try {
                while (true) {
                    val vez = proxima(parado, semRede) ?: break
                    if (!baixar(vez, parado, aoAndar)) semRede += vez.pacote.id
                }
            } finally {
                trabalhando = false
            }
            semRede.isEmpty()
        }
    }

    /** Escolhe e encerra de uma vez só: um pedido que chegue agora ou entra nesta rodada, ou já acha a fila parada e agenda outra. */
    private fun proxima(parado: () -> Boolean, semRede: Set<String>): Baixa? = synchronized(this) {
        val prontas = if (parado()) emptyList() else _fila.value.filter { it.situacao == Situacao.NA_FILA && it.pacote.id !in semRede }
        val vez = prontas.firstOrNull { !it.soSemCobranca || !comCobranca() }
        if (vez == null) {
            trabalhando = false
            // Só sobrou o que espera uma rede sem cobrança: o trabalho recomeça quando ela aparecer.
            if (prontas.isNotEmpty()) agendar()
        }
        vez
    }

    private suspend fun baixar(baixa: Baixa, parado: () -> Boolean, aoAndar: (Baixa) -> Unit): Boolean {
        val pacote = baixa.pacote
        val id = pacote.id
        val pasta = armazenamento.pasta()
        mudarUm(id) { it.copy(situacao = Situacao.BAIXANDO) }
        fun atual() = _fila.value.firstOrNull { it.pacote.id == id }
        var ultimo = 0L
        try {
            val gravado = criarBaixador(pasta.arquivos).baixar(pacote, parar = { parado() || atual()?.situacao != Situacao.BAIXANDO }) { feito, total ->
                val agora = System.nanoTime()
                if (agora - ultimo > INTERVALO || feito == total) {
                    ultimo = agora
                    // Só na memória: gravar a fila a cada passo gastaria o armazenamento à toa.
                    _fila.update { fila -> fila.map { if (it.pacote.id == id) it.copy(feito = feito, total = total) else it } }
                    atual()?.let(aoAndar)
                }
            }
            // A pasta mudou de lugar no meio do caminho: o arquivo ficou na antiga, então recomeça na certa.
            if (armazenamento.pasta().arquivos.raiz != pasta.arquivos.raiz) throw IOException("A pasta mudou")
            // O GitHub não informa o SHA-256 do código: a prova é o ZIP abrir inteiro até a lista do fim.
            if (pacote.sha256 == null && pacote.urlDoSha256 == null && pacote.caminho.endsWith(".zip")) try {
                Zip(pasta.arquivos.abrirBytes(pacote.caminho)).close()
            } catch (_: LivroInvalido) {
                pasta.arquivos.apagar(pacote.caminho)
                throw DownloadRecusado(FalhaDeDownload.NAO_CONFERE)
            }
            armazenamento.incluir(ItemIndice(pacote.caminho, pacote.tipo, pacote.versao, pacote.nome, gravado.tamanho, gravado.sha256, pacote.id))
            mudar { fila -> fila.filterNot { it.pacote.id == id } }
            return true
        } catch (_: DownloadParado) {
            mudarUm(id) { if (it.situacao == Situacao.BAIXANDO) it.copy(situacao = Situacao.NA_FILA) else it }
            return true
        } catch (erro: DownloadRecusado) {
            Log.w(MARCA, "Download recusado: ${erro.falha}")
            // Quem não passa na conferência é apagado: a barra mostra o que sobrou de verdade na pasta.
            val sobrou = runCatching { pasta.arquivos.tamanhoParcial(pacote.caminho) }.getOrDefault(0)
            mudarUm(id) { it.copy(situacao = Situacao.FALHOU, falha = erro.falha, feito = sobrou) }
            return true
        } catch (erro: IOException) {
            Log.i(MARCA, "Rede caiu; tenta de novo", erro)
            mudarUm(id) { if (it.situacao == Situacao.BAIXANDO) it.copy(situacao = Situacao.NA_FILA) else it }
            return false
        }
    }

    private fun mudarUm(id: String, troca: (Baixa) -> Baixa) = mudar { fila -> fila.map { if (it.pacote.id == id) troca(it) else it } }

    private fun mudar(troca: (List<Baixa>) -> List<Baixa>) = synchronized(this) {
        _fila.update(troca)
        ajustes.filaDeDownloads = FORMATO.encodeToString(LISTA, _fila.value)
    }

    /** O que estava baixando quando o app fechou volta para a fila. */
    private fun ler(): List<Baixa> = ajustes.filaDeDownloads?.let { runCatching { FORMATO.decodeFromString(LISTA, it) }.getOrNull() }.orEmpty()
        .map { if (it.situacao == Situacao.BAIXANDO) it.copy(situacao = Situacao.NA_FILA) else it }

    private companion object {
        const val MARCA = "BornalBaixa"
        const val INTERVALO = 300_000_000L
        val FORMATO = Json { ignoreUnknownKeys = true }
        val LISTA = ListSerializer(Baixa.serializer())
    }
}
