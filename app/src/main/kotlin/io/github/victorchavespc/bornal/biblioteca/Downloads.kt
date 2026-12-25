package io.github.victorchavespc.bornal.biblioteca

import android.content.Context
import android.net.ConnectivityManager
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.DownloadParado
import io.github.victorchavespc.bornal.nucleo.DownloadRecusado
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.LivroInvalido
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.Zip
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.concurrent.TimeUnit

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
    @Volatile private var trabalhando = false

    fun aoAbrir() {
        if (_fila.value.any { it.situacao == Situacao.NA_FILA }) agendar()
    }

    fun pedir(pacotes: List<Pacote>) {
        mudar { fila -> fila + pacotes.filter { novo -> fila.none { it.pacote.id == novo.id } }.map(::Baixa) }
        // Um pedido repetido de algo pausado ou com falha é um "continue".
        pacotes.forEach { continuar(it.id) }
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
        mudarUm(id) { if (it.situacao == Situacao.BAIXANDO) it else it.copy(situacao = Situacao.NA_FILA, falha = null, soSemCobranca = false) }
        agendar()
    }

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

    private fun agendar(trocar: Boolean = false) {
        val rede = if (ajustes.soWifi.value || _fila.value.filter { it.situacao == Situacao.NA_FILA }.all { it.soSemCobranca }) NetworkType.UNMETERED else NetworkType.CONNECTED
        WorkManager.getInstance(contexto).enqueueUniqueWork(
            // Rodando: o novo pedido entra atrás, para nada ficar esquecido. Parado ou esperando para tentar de novo: começa já.
            TRABALHO, if (trabalhando && !trocar) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TrabalhoBaixar>().setConstraints(Constraints.Builder().setRequiredNetworkType(rede).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS).build(),
        )
    }

    /** Esvazia a fila. Devolve falso se a rede caiu e é preciso tentar mais tarde. */
    suspend fun trabalhar(parado: () -> Boolean, aoAndar: (Baixa) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        trabalhando = true
        val semRede = mutableSetOf<String>()
        try {
            while (!parado()) {
                val prontas = _fila.value.filter { it.situacao == Situacao.NA_FILA && it.pacote.id !in semRede }
                val vez = prontas.firstOrNull { !it.soSemCobranca || !comCobranca() }
                // Só sobrou o que espera uma rede sem cobrança: o trabalho recomeça quando ela aparecer.
                if (vez == null && prontas.isNotEmpty()) agendar()
                if (vez == null) break
                if (!baixar(vez, parado, aoAndar)) semRede += vez.pacote.id
            }
        } finally {
            trabalhando = false
        }
        semRede.isEmpty()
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
            mudarUm(id) { it.copy(situacao = Situacao.FALHOU, falha = erro.falha) }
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
        const val TRABALHO = "downloads"
        const val INTERVALO = 300_000_000L
        val FORMATO = Json { ignoreUnknownKeys = true }
        val LISTA = ListSerializer(Baixa.serializer())
    }
}

class TrabalhoBaixar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val downloads = applicationContext.servicos.downloads
        // Com o app fechado o Android pode negar o aviso fixo: o download segue em partes, sem ele.
        runCatching { setForeground(getForegroundInfo()) }
        var avisado = 0L
        val completo = downloads.trabalhar(parado = { isStopped }) { baixa ->
            val agora = System.nanoTime()
            if (agora - avisado > 1_000_000_000L) {
                avisado = agora
                runCatching { setForegroundAsync(aviso(baixa)) }
            }
        }
        return if (completo) Result.success() else Result.retry()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = aviso(null)

    private fun aviso(baixa: Baixa?): ForegroundInfo {
        val titulo = baixa?.let { applicationContext.getString(R.string.baixando_nome, it.pacote.nome) } ?: applicationContext.getString(R.string.baixando)
        val parte = baixa?.takeIf { it.total > 0 }?.let { it.feito.toFloat() / it.total } ?: 0f
        return ForegroundInfo(Avisos.ID_DOWNLOAD, Avisos.tarefa(applicationContext, titulo, parte), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
}
