package io.github.victorchavespc.bornal.tarefa

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Download grande, que segue com o app fechado e a tela apagada. [numero] fica longe dos que o WorkManager usa, que começam do zero. */
enum class Transferencia(val numero: Int, val nome: String, val aviso: Int, @StringRes val titulo: Int, val trabalho: Class<out TrabalhoDeDownload>) {
    ATUALIZACAO(2_000_000_001, "atualizar-agora", Avisos.ID_ATUALIZANDO, R.string.atualizacao_consultando, TrabalhoAtualizarAgora::class.java),
    BIBLIOTECA(2_000_000_002, "downloads", Avisos.ID_DOWNLOAD, R.string.baixando, TrabalhoBaixar::class.java);

    /** Devolve falso se a rede faltou e é preciso continuar mais tarde. */
    internal suspend fun executar(contexto: Context, parado: () -> Boolean, avisar: (String, Float) -> Unit): Boolean {
        var avisado = 0L
        fun aviso(parte: Float, texto: () -> String) {
            val agora = System.nanoTime()
            if (avisado != 0L && agora - avisado < UM_SEGUNDO || parado()) return
            avisado = agora
            avisar(texto(), parte)
        }
        return insistir(parado) {
            when (this) {
                ATUALIZACAO -> contexto.servicos.atualizador.atenderPedido(parado) { versao, parte -> aviso(parte) { contexto.getString(R.string.atualizacao_baixando, versao) } }
                BIBLIOTECA -> contexto.servicos.downloads.trabalhar(parado) { baixa ->
                    aviso(if (baixa.total > 0) baixa.feito.toFloat() / baixa.total else 0f) { contexto.getString(R.string.baixando_nome, baixa.pacote.nome) }
                }
            }
        }
    }

    private companion object { const val UM_SEGUNDO = 1_000_000_000L }
}

/** Queda curta de rede é esperada aqui dentro: devolver a vez faria o recomeço depender do Android, que com a tela apagada demora. */
internal suspend fun insistir(parado: () -> Boolean, tarefa: suspend () -> Boolean): Boolean {
    repeat(20) {
        if (tarefa()) return true
        repeat(15) { if (parado()) return false; delay(1_000) }
    }
    return false
}

/**
 * Do Android 14 em diante, o próprio sistema cuida do download pedido pela pessoa: não para com a tela apagada nem com o app fechado,
 * e recomeça sozinho quando a rede volta. Antes disso, um serviço com aviso fixo.
 */
object SegundoPlano {
    /** [aPedido] falso é para o que o app decidiu sozinho: o Android não deixa tratar isso como pedido da pessoa. */
    fun agendar(contexto: Context, qual: Transferencia, soSemCobranca: Boolean, aPedido: Boolean = true) {
        val trabalhos = WorkManager.getInstance(contexto)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (aPedido && agendarNoSistema(contexto, qual, soSemCobranca)) { trabalhos.cancelUniqueWork(qual.nome); return }
            agenda(contexto).cancel(qual.numero)
        }
        val rede = Constraints.Builder().setRequiredNetworkType(if (soSemCobranca) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
        trabalhos.enqueueUniqueWork(
            qual.nome, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequest.Builder(qual.trabalho).setConstraints(rede).setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS).build(),
        )
    }

    /** Já há um rodando ou esperando a rede. Consulta o disco: não chamar na tela. */
    fun pendente(contexto: Context, qual: Transferencia): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && agenda(contexto).getPendingJob(qual.numero) != null ||
            WorkManager.getInstance(contexto).getWorkInfosForUniqueWork(qual.nome).get().any { !it.state.isFinished }

    /** Falso quando o app não está na tela: o Android só aceita o pedido com a pessoa ali. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun agendarNoSistema(contexto: Context, qual: Transferencia, soSemCobranca: Boolean): Boolean = agenda(contexto).schedule(
        JobInfo.Builder(qual.numero, ComponentName(contexto, ServicoDeDownload::class.java)).setUserInitiated(true).setPersisted(true)
            .setRequiredNetworkType(if (soSemCobranca) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
            .setBackoffCriteria(10_000, JobInfo.BACKOFF_POLICY_LINEAR).build(),
    ) == JobScheduler.RESULT_SUCCESS

    private fun agenda(contexto: Context) = contexto.getSystemService(JobScheduler::class.java)
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class ServicoDeDownload : JobService() {
    private val paradas = ConcurrentHashMap<Int, AtomicBoolean>()

    override fun onStartJob(parametros: JobParameters): Boolean {
        val qual = Transferencia.entries.firstOrNull { it.numero == parametros.jobId } ?: return false
        val parado = AtomicBoolean()
        paradas.put(parametros.jobId, parado)?.set(true)
        fun avisar(titulo: String, parte: Float) = setNotification(parametros, qual.aviso, Avisos.tarefa(this, titulo, parte), JOB_END_NOTIFICATION_POLICY_REMOVE)
        avisar(getString(qual.titulo), 0f)
        servicos.escopo.launch {
            val completo = try {
                qual.executar(this@ServicoDeDownload, parado::get, ::avisar)
            } catch (erro: Exception) {
                Log.e("BornalBaixa", "O download em segundo plano falhou", erro)
                true
            }
            if (!parado.get()) jobFinished(parametros, !completo)
        }
        return true
    }

    /** A rede caiu ou o Android precisou da vez: ele mesmo recomeça depois, e o que já veio fica guardado. */
    override fun onStopJob(parametros: JobParameters): Boolean {
        paradas.remove(parametros.jobId)?.set(true)
        return true
    }
}

abstract class TrabalhoDeDownload(contexto: Context, parametros: WorkerParameters, private val qual: () -> Transferencia) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        // Com o app fechado o Android pode negar o aviso fixo: o download segue em partes, sem ele.
        runCatching { setForeground(getForegroundInfo()) }
        val completo = qual().executar(applicationContext, { isStopped }) { titulo, parte -> runCatching { setForegroundAsync(aviso(titulo, parte)) } }
        return if (completo) Result.success() else Result.retry()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = aviso(applicationContext.getString(qual().titulo), 0f)

    private fun aviso(titulo: String, parte: Float) = ForegroundInfo(qual().aviso, Avisos.tarefa(applicationContext, titulo, parte), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
}

class TrabalhoAtualizarAgora(contexto: Context, parametros: WorkerParameters) : TrabalhoDeDownload(contexto, parametros, { Transferencia.ATUALIZACAO })

class TrabalhoBaixar(contexto: Context, parametros: WorkerParameters) : TrabalhoDeDownload(contexto, parametros, { Transferencia.BIBLIOTECA })
