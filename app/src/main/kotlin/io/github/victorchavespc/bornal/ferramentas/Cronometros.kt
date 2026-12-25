package io.github.victorchavespc.bornal.ferramentas

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.edit
import io.github.victorchavespc.bornal.MainActivity
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Contagens que tocam na hora certa mesmo com o app fechado, o celular dormindo ou depois de reiniciar. */
class Cronometros(private val contexto: Context) {
    enum class Tipo(@param:StringRes val aviso: Int) {
        FERVURA(R.string.agua_pronta_fervura), CLORO(R.string.agua_pronta_cloro), SOL(R.string.agua_pronta_sol)
    }

    data class Contagem(val fim: Long, val duracao: Long)

    private val guardado = contexto.getSharedPreferences("cronometros", Context.MODE_PRIVATE)
    private val alarmes = contexto.getSystemService(AlarmManager::class.java)

    private val _ativas = MutableStateFlow(lerGuardadas())
    val ativas: StateFlow<Map<Tipo, Contagem>> = _ativas

    fun comecar(tipo: Tipo, minutos: Int) {
        val duracao = minutos * 60_000L
        val contagem = Contagem(System.currentTimeMillis() + duracao, duracao)
        guardado.edit { putString(tipo.name, "${contagem.fim} $duracao") }
        _ativas.value += tipo to contagem
        marcar(tipo, contagem.fim)
    }

    fun cancelar(tipo: Tipo) {
        guardado.edit { remove(tipo.name) }
        _ativas.value -= tipo
        alarmes.cancel(alarme(tipo))
        Avisos.tirarAlarme(contexto, tipo.ordinal)
    }

    internal fun tocar(tipo: Tipo) = Avisos.alarme(contexto, tipo.ordinal, contexto.getString(tipo.aviso))

    /** O Android esquece os alarmes ao desligar. */
    internal fun remarcar() = _ativas.value.forEach { (tipo, contagem) -> marcar(tipo, contagem.fim) }

    private fun marcar(tipo: Tipo, fim: Long) {
        val exato = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()
        if (exato) {
            val tela = PendingIntent.getActivity(contexto, 0, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            alarmes.setAlarmClock(AlarmManager.AlarmClockInfo(fim, tela), alarme(tipo))
        } else {
            alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fim, alarme(tipo))
        }
    }

    private fun alarme(tipo: Tipo) = PendingIntent.getBroadcast(
        contexto, tipo.ordinal, Intent(contexto, RecebeAlarme::class.java).setAction(tipo.name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun lerGuardadas(): Map<Tipo, Contagem> = Tipo.entries.mapNotNull { tipo ->
        val (fim, duracao) = guardado.getString(tipo.name, null)?.split(" ")?.mapNotNull(String::toLongOrNull)?.takeIf { it.size == 2 } ?: return@mapNotNull null
        tipo to Contagem(fim, duracao)
    }.toMap()
}

class RecebeAlarme : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val cronometros = contexto.servicos.cronometros
        val pane = contexto.servicos.pane
        val acao = intent.action.orEmpty()
        if (acao == Intent.ACTION_BOOT_COMPLETED) { cronometros.remarcar(); return pane.remarcar() }
        if (acao.startsWith(ModoPane.LEMBRETE)) return pane.lembrar(acao.removePrefix(ModoPane.LEMBRETE).toIntOrNull() ?: return)
        Cronometros.Tipo.entries.firstOrNull { it.name == intent.action }?.let(cronometros::tocar)
    }
}
