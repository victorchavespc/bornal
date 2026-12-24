package io.github.victorchavespc.bornal.atualizacao

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.victorchavespc.bornal.MainActivity
import io.github.victorchavespc.bornal.R

/** Todas as notificações do app. Sem permissão, nada quebra: a mesma informação aparece na tela Início. */
object Avisos {
    private const val CANAL_ATUALIZACAO = "atualizacao"
    const val CANAL_TAREFAS = "tarefas"
    private const val ID_NOVIDADES = 1
    private const val ID_CONFIRMAR = 2
    private const val ID_FALHA = 3
    const val ID_COPIA = 4

    fun criarCanais(contexto: Context) = gerente(contexto).createNotificationChannels(
        listOf(
            NotificationChannel(CANAL_ATUALIZACAO, contexto.getString(R.string.canal_atualizacao), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CANAL_TAREFAS, contexto.getString(R.string.canal_tarefas), NotificationManager.IMPORTANCE_LOW),
        ),
    )

    fun permitidos(contexto: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        contexto.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun novidades(contexto: Context, versao: String, itens: List<String>) = mostrar(
        contexto, ID_NOVIDADES, contexto.getString(R.string.aviso_atualizado, versao), itens.joinToString("\n"), abrirApp(contexto),
    )

    fun confirmar(contexto: Context, tela: Intent) = mostrar(
        contexto, ID_CONFIRMAR, contexto.getString(R.string.aviso_confirmar), contexto.getString(R.string.aviso_confirmar_texto),
        PendingIntent.getActivity(contexto, 1, tela, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    )

    fun falha(contexto: Context, falha: Falha) = mostrar(
        contexto, ID_FALHA, contexto.getString(falha.motivo), contexto.getString(falha.caminho), abrirApp(contexto),
    )

    fun tarefa(contexto: Context, titulo: String, parte: Float): Notification = NotificationCompat.Builder(contexto, CANAL_TAREFAS)
        .setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setOngoing(true).setOnlyAlertOnce(true)
        .setProgress(100, (parte * 100).toInt(), false).setContentIntent(abrirApp(contexto)).build()

    private fun mostrar(contexto: Context, id: Int, titulo: String, texto: String, aoTocar: PendingIntent) {
        if (!permitidos(contexto)) return
        gerente(contexto).notify(
            id,
            NotificationCompat.Builder(contexto, CANAL_ATUALIZACAO)
                .setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(texto.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setContentIntent(aoTocar).setAutoCancel(true).build(),
        )
    }

    private fun abrirApp(contexto: Context) = PendingIntent.getActivity(
        contexto, 0, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun gerente(contexto: Context) = contexto.getSystemService(NotificationManager::class.java)
}
