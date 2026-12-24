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
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mantimento
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.nucleo.Estoque
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Uma vez por dia confere os mantimentos e avisa 30 dias antes, 7 dias antes e no dia em que vencem. */
class VigiaDeValidade(contexto: Context, dados: WorkerParameters) : CoroutineWorker(contexto, dados) {
    override suspend fun doWork(): Result {
        val guardado = applicationContext.getSharedPreferences("validade", Context.MODE_PRIVATE)
        val mantimentos = applicationContext.servicos.pessoais.observar(Tipo.MANTIMENTO).first()
        val (novos, avisados) = novidades(mantimentos, guardado.getStringSet("avisados", null).orEmpty(), LocalDate.now().toEpochDay())
        if (novos.isNotEmpty() && Avisos.permitidos(applicationContext)) {
            Avisos.validade(applicationContext, applicationContext.getString(R.string.mantimentos_aviso), novos.joinToString(", ") { it.nome })
            guardado.edit { putStringSet("avisados", avisados) }
        }
        return Result.success()
    }

    companion object {
        fun ligar(contexto: Context) {
            WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
                "validade", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<VigiaDeValidade>(1, TimeUnit.DAYS).build(),
            )
        }

        /** O que ainda não foi avisado, e a lista do que passa a estar avisado. A validade entra na marca: se mudar, avisa de novo. */
        fun novidades(mantimentos: List<Guardado<Mantimento>>, avisados: Set<String>, hoje: Long): Pair<List<Mantimento>, Set<String>> {
            val devidos = mantimentos.mapNotNull { m -> m.valor.validade?.let { v -> Estoque.aviso(v, hoje)?.let { "${m.id} $v $it" to m.valor } } }
            return devidos.filter { it.first !in avisados }.map { it.second } to devidos.map { it.first }.toSet()
        }
    }
}
