package io.github.victorchavespc.bornal.tarefa

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.victorchavespc.bornal.MainActivity
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.servicos

/** Algo que a pessoa ligou e que precisa continuar com a tela apagada ou com o telefone na frente. */
class TarefaAtiva(
    @param:StringRes val titulo: Int, val comSom: Boolean, val comPosicao: Boolean = false,
    /** Passa o dia ligada: não segura o processador, porque o rádio a acorda, e volta sozinha se o Android fechar o app. */
    val diaTodo: Boolean = false, val parar: () -> Unit,
)

/** Mantém o app acordado enquanto houver tarefa ligada, com aviso fixo e botão Parar. */
class ServicoAtivo : Service() {
    private var acordado: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent?.action == PARAR) tarefas.values.toList().forEach { it.parar() }
        val ativas = tarefas.values.toList()
        // O Android exige o aviso mesmo que a tarefa já tenha acabado neste meio-tempo.
        try {
            ServiceCompat.startForeground(this, Avisos.ID_TAREFA, aviso(ativas), tipo(ativas))
        } catch (_: SecurityException) {
            // Voltando sozinho depois de reiniciar o celular, o Android não deixa usar a posição até a pessoa abrir o app.
            ServiceCompat.startForeground(this, Avisos.ID_TAREFA, aviso(ativas), semPosicao())
        }
        if (ativas.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            val trava = acordado ?: getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bornal:tarefa").apply { setReferenceCounted(false) }.also { acordado = it }
            if (ativas.any { !it.diaTodo }) trava.acquire(LIMITE) else if (trava.isHeld) trava.release()
        }
        return if (ativas.any { it.diaTodo }) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        acordado?.takeIf { it.isHeld }?.release()
        acordado = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun aviso(ativas: List<TarefaAtiva>): Notification {
        val fixo = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return NotificationCompat.Builder(this, Avisos.CANAL_TAREFAS)
            .setSmallIcon(R.drawable.ic_aviso).setOngoing(true).setOnlyAlertOnce(true)
            .setContentTitle(ativas.joinToString(", ") { getString(it.titulo) }.ifEmpty { getString(R.string.app_nome) })
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), fixo))
            .addAction(0, getString(R.string.parar), PendingIntent.getService(this, 1, Intent(this, ServicoAtivo::class.java).setAction(PARAR), fixo))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun tipo(ativas: List<TarefaAtiva>): Int {
        var tipo = 0
        if (ativas.any { it.comSom }) tipo = tipo or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        // Sem este tipo, o GPS para quando a tela apaga. O Android recusa se a pessoa tirou a permissão no meio do caminho.
        if (ativas.any { it.comPosicao } && servicos.localizacao.permitida()) tipo = tipo or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        return if (tipo != 0) tipo else semPosicao()
    }

    private fun semPosicao() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE

    companion object {
        private const val PARAR = "parar"
        private const val LIMITE = 12 * 3_600_000L
        private val tarefas = java.util.concurrent.ConcurrentHashMap<String, TarefaAtiva>()

        fun ligar(contexto: Context, nome: String, tarefa: TarefaAtiva) {
            tarefas[nome] = tarefa
            avisar(contexto)
        }

        fun desligar(contexto: Context, nome: String) {
            if (tarefas.remove(nome) != null) avisar(contexto)
        }

        /** Para tarefa que passa de um dia para o outro, como o Farol: o prazo do bloqueio de sono recomeça. */
        fun renovar(contexto: Context) = avisar(contexto)

        private fun avisar(contexto: Context) {
            val pedido = Intent(contexto, ServicoAtivo::class.java)
            // Recusado quando o app está em segundo plano: a tarefa segue, só sem a garantia contra a tela apagada.
            runCatching { if (tarefas.isEmpty()) contexto.stopService(pedido) else ContextCompat.startForegroundService(contexto, pedido) }
        }
    }
}
