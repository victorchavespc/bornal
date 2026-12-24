package io.github.victorchavespc.bornal.ferramentas

import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.nucleo.Barometro
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Guarda a pressão das últimas 24 horas e avisa quando ela cai depressa, sinal de tempestade chegando. */
class VigiaDoTempo(private val contexto: Context) {
    private val guardado = contexto.getSharedPreferences("barometro", Context.MODE_PRIVATE)

    private val _leituras = MutableStateFlow(Barometro.ler(guardado.getString("leituras", "").orEmpty()))
    val leituras: StateFlow<List<Barometro.Leitura>> = _leituras

    private val _ligado = MutableStateFlow(guardado.getBoolean("ligado", false))
    val ligado: StateFlow<Boolean> = _ligado

    /** Pressão ao nível do mar usada para a altitude; muda quando a pessoa calibra. */
    var noMar: Double
        get() = guardado.getFloat("no_mar", Barometro.PADRAO_NO_MAR.toFloat()).toDouble()
        set(valor) = guardado.edit { putFloat("no_mar", valor.toFloat()) }

    fun ligar(ligar: Boolean) {
        guardado.edit { putBoolean("ligado", ligar) }
        _ligado.value = ligar
        val tarefas = WorkManager.getInstance(contexto)
        if (ligar) tarefas.enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<LerPressao>(INTERVALO, TimeUnit.MINUTES).build())
        else tarefas.cancelUniqueWork(NOME)
    }

    @Synchronized
    fun anotar(pressao: Double, agora: Long = System.currentTimeMillis()) {
        val ultima = _leituras.value.lastOrNull()
        if (ultima != null && agora - ultima.instante in 0 until ESPACO) return
        val novas = _leituras.value.filter { agora - it.instante in 0..DIA } + Barometro.Leitura(agora, pressao)
        guardado.edit { putString("leituras", Barometro.escrever(novas)) }
        _leituras.value = novas
    }

    /** Uma medida em segundo plano. Avisa no máximo uma vez a cada 6 horas. */
    internal suspend fun medir() {
        val medidas = withTimeoutOrNull(10_000) { contexto.servicos.sensores.pressao().take(5).toList() } ?: return
        if (medidas.isEmpty()) return
        anotar(medidas.average())
        val agora = System.currentTimeMillis()
        if (Barometro.alerta(_leituras.value) && agora - guardado.getLong("avisado", 0) > DIA / 4) {
            guardado.edit { putLong("avisado", agora) }
            Avisos.tempestade(contexto, contexto.getString(R.string.barometro_alerta), contexto.getString(R.string.barometro_alerta_texto))
        }
    }

    class LerPressao(contexto: Context, dados: WorkerParameters) : CoroutineWorker(contexto, dados) {
        override suspend fun doWork(): Result {
            applicationContext.servicos.vigia.medir()
            return Result.success()
        }
    }

    private companion object {
        const val NOME = "barometro"
        const val INTERVALO = 15L
        const val ESPACO = 10 * 60_000L
        const val DIA = 86_400_000L
    }
}
