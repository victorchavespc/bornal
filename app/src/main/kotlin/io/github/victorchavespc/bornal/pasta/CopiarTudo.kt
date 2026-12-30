package io.github.victorchavespc.bornal.pasta

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.nucleo.CopiaDePasta
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class Disco(val nome: String, val raiz: String, val livre: Long)

sealed interface EstadoCopia {
    data object Parada : EstadoCopia
    data class Copiando(val parte: Float) : EstadoCopia
    data object Pronta : EstadoCopia
    data object DiscoFat32 : EstadoCopia
    data class SemEspaco(val falta: Long) : EstadoCopia
    data class Falhou(val motivo: String) : EstadoCopia
}

/** Copia a pasta inteira para um disco USB-C ou cartão de memória escolhido pela pessoa. */
object CopiarTudo {
    private const val TRABALHO = "copiar-tudo"
    internal const val RAIZ = "raiz"
    internal val andamento = MutableStateFlow<EstadoCopia>(EstadoCopia.Parada)
    val estado: StateFlow<EstadoCopia> = andamento

    fun discos(contexto: Context): List<Disco> {
        val raizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            contexto.getSystemService(StorageManager::class.java).storageVolumes
                .filter { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
                .mapNotNull { volume -> volume.directory?.let { volume.getDescription(contexto) to it } }
        } else {
            // Fora da pasta que o sistema reserva para ele, o app só lê o cartão no Android 10.
            contexto.getExternalFilesDirs(null).drop(1).filterNotNull().mapNotNull { pasta -> pasta.path.substringBefore("/Android/", "").takeIf(String::isNotEmpty)?.let { File(it).name to pasta } }
        }
        // O cartão que já guarda parte da pasta não serve de cópia dela.
        val emUso = contexto.servicos.armazenamento.estado.value?.pasta?.cartao?.id
        return raizes.filter { (_, raiz) -> emUso == null || emUso !in raiz.path.split('/') }.map { (nome, raiz) -> Disco(nome, raiz.path, raiz.usableSpace) }
    }

    fun iniciar(contexto: Context, disco: Disco) {
        andamento.value = EstadoCopia.Copiando(0f)
        WorkManager.getInstance(contexto).enqueueUniqueWork(
            TRABALHO, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<TrabalhoCopiar>().setInputData(workDataOf(RAIZ to disco.raiz)).build(),
        )
    }

    fun cancelar(contexto: Context) {
        WorkManager.getInstance(contexto).cancelUniqueWork(TRABALHO)
        andamento.value = EstadoCopia.Parada
    }
}

class TrabalhoCopiar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val servicos = applicationContext.servicos
        servicos.presenca.ocupar(Ocupacao.COPIA)
        try {
            runCatching { setForeground(getForegroundInfo()) }
            CopiarTudo.andamento.value = copiar(File(inputData.getString(CopiarTudo.RAIZ)!!))
            Result.success()
        } catch (erro: IOException) {
            CopiarTudo.andamento.value = if (isStopped) EstadoCopia.Parada else EstadoCopia.Falhou(erro.message.orEmpty())
            Result.failure()
        } finally {
            servicos.presenca.liberar(Ocupacao.COPIA)
        }
    }

    private suspend fun copiar(raiz: File): EstadoCopia {
        val servicos = applicationContext.servicos
        servicos.copiaPessoal.gravarSeMudou()
        val disco = RaizSegura(raiz)
        val copia = CopiaDePasta(servicos.armazenamento.pasta().arquivos, RaizSegura(disco.criarPasta(PastaBornal.NOME)))
        val plano = copia.planejar()
        if (plano.total > raiz.usableSpace) return EstadoCopia.SemEspaco(plano.total - raiz.usableSpace)
        if (plano.maiorArquivo > CopiaDePasta.LIMITE_FAT32 && !CopiaDePasta.aceitaArquivoGrande(disco)) return EstadoCopia.DiscoFat32
        var avisado = -1
        copia.executar(cancelar = { isStopped }) { feito, total ->
            val parte = if (total == 0L) 1f else feito.toFloat() / total
            CopiarTudo.andamento.value = EstadoCopia.Copiando(parte)
            val centesimo = (parte * 100).toInt()
            if (centesimo != avisado) {
                avisado = centesimo
                setForegroundAsync(aviso(parte))
            }
        }
        return EstadoCopia.Pronta
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = aviso(0f)

    private fun aviso(parte: Float) = ForegroundInfo(
        Avisos.ID_COPIA,
        Avisos.tarefa(applicationContext, applicationContext.getString(R.string.copiar_andamento), parte),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )
}
