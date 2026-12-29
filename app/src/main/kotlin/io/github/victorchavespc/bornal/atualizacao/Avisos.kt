package io.github.victorchavespc.bornal.atualizacao

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.victorchavespc.bornal.MainActivity
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ui.Ferramenta
import io.github.victorchavespc.bornal.ui.Rota

/** Todas as notificações do app. Sem permissão, nada quebra: a mesma informação aparece na tela Início. */
object Avisos {
    private const val CANAL_ATUALIZACAO = "atualizacao"
    const val CANAL_TAREFAS = "tarefas"
    private const val ID_NOVIDADES = 1
    private const val ID_CONFIRMAR = 2
    private const val ID_FALHA = 3
    const val ID_COPIA = 4
    const val ID_TAREFA = 5
    private const val ID_TEMPESTADE = 6
    private const val ID_VALIDADE = 7
    const val ID_DOWNLOAD = 8
    private const val ID_ALARME = 100
    private const val ID_MENSAGEM = 9
    private const val ID_SOCORRO = 10
    private const val ID_PANE = 11
    private const val ID_GUARDIAO = 12
    const val ID_ATUALIZANDO = 13
    private const val CANAL_PANE = "pane"
    private const val CANAL_GUARDIAO = "guardiao"
    private const val CANAL_CONVERSA = "conversa"
    private const val CANAL_SOCORRO = "socorro_por_perto"
    private const val CANAL_ALARME = "alarme"
    private const val CANAL_TEMPESTADE = "tempestade"
    private const val CANAL_VALIDADE = "validade"

    fun criarCanais(contexto: Context) = gerente(contexto).createNotificationChannels(
        listOf(
            NotificationChannel(CANAL_ATUALIZACAO, contexto.getString(R.string.canal_atualizacao), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CANAL_TAREFAS, contexto.getString(R.string.canal_tarefas), NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CANAL_VALIDADE, contexto.getString(R.string.canal_validade), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CANAL_CONVERSA, contexto.getString(R.string.canal_conversa), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CANAL_SOCORRO, contexto.getString(R.string.canal_socorro), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CANAL_PANE, contexto.getString(R.string.pane_titulo), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CANAL_GUARDIAO, contexto.getString(R.string.guardiao_titulo), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CANAL_TEMPESTADE, contexto.getString(R.string.canal_tempestade), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CANAL_ALARME, contexto.getString(R.string.canal_alarme), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
            },
        ),
    )

    /** Só existe do Android 13 em diante. Pedida num mais antigo, ele responde na hora, sem mostrar nada. */
    const val PERMISSAO = "android.permission.POST_NOTIFICATIONS"

    fun permitidos(contexto: Context) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) contexto.checkSelfPermission(PERMISSAO) == PackageManager.PERMISSION_GRANTED
        else contexto.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun novidades(contexto: Context, versao: String, itens: List<String>) = mostrar(
        contexto, ID_NOVIDADES, contexto.getString(R.string.aviso_atualizado, versao), itens.joinToString("\n"), abrirApp(contexto),
    )

    fun confirmar(contexto: Context, tela: Intent) = mostrar(
        contexto, ID_CONFIRMAR, contexto.getString(R.string.aviso_confirmar), contexto.getString(R.string.aviso_confirmar_texto),
        PendingIntent.getActivity(contexto, 1, tela, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    )

    fun tempestade(contexto: Context, titulo: String, texto: String) = mostrar(contexto, ID_TEMPESTADE, titulo, texto, abrirApp(contexto), CANAL_TEMPESTADE)

    fun validade(contexto: Context, titulo: String, texto: String) = mostrar(contexto, ID_VALIDADE, titulo, texto, abrirApp(contexto), CANAL_VALIDADE)

    /** Uma notificação por pessoa: a nova substitui a anterior. */
    fun mensagem(contexto: Context, pessoa: String, titulo: String, texto: String) = mostrar(contexto, ID_MENSAGEM, titulo, texto, abrirApp(contexto, Rota.conversaCom(pessoa)), CANAL_CONVERSA, pessoa)

    fun tirarMensagem(contexto: Context, pessoa: String) = gerente(contexto).cancel(pessoa, ID_MENSAGEM)

    fun socorroPorPerto(contexto: Context, texto: String) = mostrar(contexto, ID_SOCORRO, contexto.getString(R.string.sinal_ouvido), texto, abrirApp(contexto, Ferramenta.SINAL_RADIO.rota), CANAL_SOCORRO)

    fun pane(contexto: Context, titulo: String, texto: String) = mostrar(contexto, ID_PANE, titulo, texto, abrirApp(contexto, Ferramenta.PANE.rota), CANAL_PANE)
    fun tirarPane(contexto: Context) = gerente(contexto).cancel(ID_PANE)

    fun guardiao(contexto: Context, texto: String) = mostrar(contexto, ID_GUARDIAO, contexto.getString(R.string.guardiao_achou), texto, abrirApp(contexto, Ferramenta.GUARDIAO.rota), CANAL_GUARDIAO)

    /** Toca o som de alarme até a pessoa mexer no aviso. */
    fun alarme(contexto: Context, numero: Int, titulo: String) {
        if (!permitidos(contexto)) return
        val aviso = NotificationCompat.Builder(contexto, CANAL_ALARME)
            .setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(abrirApp(contexto)).setAutoCancel(true).build()
        aviso.flags = aviso.flags or Notification.FLAG_INSISTENT
        gerente(contexto).notify(ID_ALARME + numero, aviso)
    }

    fun tirarAlarme(contexto: Context, numero: Int) = gerente(contexto).cancel(ID_ALARME + numero)

    fun falha(contexto: Context, falha: Falha) = mostrar(
        contexto, ID_FALHA, contexto.getString(falha.motivo), contexto.getString(falha.caminho), abrirApp(contexto),
    )

    fun tarefa(contexto: Context, titulo: String, parte: Float): Notification = NotificationCompat.Builder(contexto, CANAL_TAREFAS)
        .setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setOngoing(true).setOnlyAlertOnce(true)
        .setProgress(100, (parte * 100).toInt(), false).setContentIntent(abrirApp(contexto)).build()

    private fun mostrar(contexto: Context, id: Int, titulo: String, texto: String, aoTocar: PendingIntent, canal: String = CANAL_ATUALIZACAO, etiqueta: String? = null) {
        if (!permitidos(contexto)) return
        gerente(contexto).notify(
            etiqueta, id,
            NotificationCompat.Builder(contexto, canal)
                .setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(texto.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setContentIntent(aoTocar).setAutoCancel(true).build(),
        )
    }

    private fun abrirApp(contexto: Context, tela: String? = null) = PendingIntent.getActivity(
        contexto, tela.hashCode(), Intent(contexto, MainActivity::class.java).apply { tela?.let { putExtra(MainActivity.TELA, it) } }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun gerente(contexto: Context) = contexto.getSystemService(NotificationManager::class.java)
}
