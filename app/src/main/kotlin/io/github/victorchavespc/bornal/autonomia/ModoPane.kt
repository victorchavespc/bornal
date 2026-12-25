package io.github.victorchavespc.bornal.autonomia

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.ferramentas.RecebeAlarme
import io.github.victorchavespc.bornal.nucleo.Energia
import io.github.victorchavespc.bornal.nucleo.EtapaDaPane
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Pane
import io.github.victorchavespc.bornal.nucleo.PassoDaPane
import io.github.victorchavespc.bornal.nucleo.RoteiroDaPane
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.ui.Aparencia
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Economia de bateria e roteiro de 72 horas para quando a internet some. O app só oferece: quem liga e desliga é a pessoa. */
class ModoPane(
    private val contexto: Context,
    private val ajustes: Ajustes,
    private val presenca: Presenca,
    private val temInternet: suspend () -> Boolean = { contexto.temInternet() },
    private val agora: () -> Long = System::currentTimeMillis,
) {
    /** [ligadoEm] e [semInternetDesde] são instantes, zero quando não valem. [faltou]: a internet faltou alguma vez com o modo ligado. */
    data class Estado(
        val ligadoEm: Long = 0, val feitos: Set<String> = emptySet(), val semInternetDesde: Long = 0, val oferecer: Boolean = false,
        val faltou: Boolean = false, val voltou: Boolean = false, val medidas: List<Energia.Medida> = emptyList(),
    ) {
        val ligado get() = ligadoEm > 0
    }

    private val guardado: SharedPreferences = contexto.getSharedPreferences("pane", Context.MODE_PRIVATE)
    private val alarmes = contexto.getSystemService(AlarmManager::class.java)
    private val _estado = MutableStateFlow(
        Estado(
            guardado.getLong(LIGADO, 0), guardado.getStringSet(FEITOS, null).orEmpty().toSet(), guardado.getLong(SEM_INTERNET, 0),
            faltou = guardado.getBoolean(FALTOU, false), medidas = Energia.ler(guardado.getString(MEDIDAS, "").orEmpty()),
        ),
    )
    val estado: StateFlow<Estado> = _estado
    val etapas: List<EtapaDaPane> by lazy { RoteiroDaPane.ler(contexto.assets.open("pane.txt").use { it.readBytes() }.toString(Charsets.UTF_8)) }

    private val _avisar = MutableStateFlow(!guardado.getBoolean(SEM_AVISO, false))
    /** A pessoa quer ser avisada quando a internet some por horas. */
    val avisar: StateFlow<Boolean> = _avisar

    fun mudarAvisar(sim: Boolean) { guardado.edit { putBoolean(SEM_AVISO, !sim) }; _avisar.value = sim }

    fun aoAbrir() {
        if (_estado.value.ligado) presenca.ocupar(Ocupacao.MODO_PANE)
        WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(TRABALHO, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<VigiaDeInternet>(1, TimeUnit.HOURS).build())
    }

    fun ligar() {
        if (_estado.value.ligado) return
        val instante = agora()
        guardado.edit { putString(APARENCIA, ajustes.aparencia.value.name) }
        // A luz vermelha gasta ainda menos: quem está nela continua nela.
        if (ajustes.aparencia.value != Aparencia.VERMELHA) ajustes.mudarAparencia(Aparencia.ESCURA)
        presenca.ocupar(Ocupacao.MODO_PANE)
        mudar { it.copy(ligadoEm = instante, feitos = emptySet(), oferecer = false, faltou = it.semInternetDesde > 0, voltou = false) }
        marcarLembretes()
        medirBateria()
    }

    fun desligar() {
        if (!_estado.value.ligado) return
        cancelarLembretes()
        // Se a pessoa escolheu outra aparência no meio do caminho, vale a escolha dela.
        val antes = Aparencia.entries.firstOrNull { it.name == guardado.getString(APARENCIA, null) }
        if (antes != null && ajustes.aparencia.value == Aparencia.ESCURA) ajustes.mudarAparencia(antes)
        presenca.liberar(Ocupacao.MODO_PANE)
        mudar { it.copy(ligadoEm = 0, feitos = emptySet(), faltou = false, voltou = false) }
        Avisos.tirarPane(contexto)
    }

    fun marcar(passo: PassoDaPane, feito: Boolean) = mudar { it.copy(feitos = if (feito) it.feitos + passo.id else it.feitos - passo.id) }

    /** "Agora não": o cartão só volta em outra falta de internet. Com o modo ligado, a pessoa quis continuar nele depois que ela voltou. */
    fun dispensar() {
        guardado.edit { putLong(DISPENSADO, _estado.value.semInternetDesde) }
        mudar { it.copy(oferecer = false, faltou = false, voltou = false) }
    }

    /** Uma olhada na internet e na bateria: a cada hora com o app fechado, e sempre que ele aparece. */
    suspend fun conferir() {
        val tem = temInternet()
        val instante = agora()
        mudar {
            val desde = Pane.semInternetDesde(it.semInternetDesde, tem, contexto.modoAviao(), instante)
            it.copy(
                semInternetDesde = desde, faltou = it.ligado && (it.faltou || !tem), voltou = it.ligado && it.faltou && tem,
                oferecer = !it.ligado && Pane.oferecer(desde, instante) && guardado.getLong(DISPENSADO, 0) != desde,
            )
        }
        medirBateria()
        avisarSeMudou()
    }

    private fun avisarSeMudou() {
        val atual = _estado.value
        val assunto = when { atual.oferecer -> "falta ${atual.semInternetDesde}"; atual.voltou -> "volta ${atual.ligadoEm}"; else -> return }
        if (!_avisar.value || presenca.naTela || !Avisos.permitidos(contexto) || guardado.getString(AVISADO, null) == assunto) return
        guardado.edit { putString(AVISADO, assunto) }
        if (atual.oferecer) Avisos.pane(contexto, contexto.getString(R.string.pane_oferta), contexto.getString(R.string.pane_oferta_texto))
        else Avisos.pane(contexto, contexto.getString(R.string.pane_voltou), contexto.getString(R.string.pane_voltou_texto))
    }

    // Lembretes

    /** O Android esquece os alarmes ao desligar. */
    internal fun remarcar() { if (_estado.value.ligado) marcarLembretes() }

    private fun marcarLembretes() = RoteiroDaPane.lembretes(etapas, _estado.value.ligadoEm, agora(), ZoneId.systemDefault()).forEach { (etapa, quando) ->
        // Lembrete não precisa do minuto exato: assim ele toca com o celular dormindo e sem pedir mais uma permissão.
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, alarme(etapa))
    }

    private fun cancelarLembretes() = etapas.indices.forEach { alarmes.cancel(alarme(it)) }

    private fun alarme(etapa: Int) = PendingIntent.getBroadcast(
        contexto, etapa, Intent(contexto, RecebeAlarme::class.java).setAction("$LEMBRETE$etapa"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun lembrar(etapa: Int) {
        val esta = etapas.getOrNull(etapa)?.takeIf { _estado.value.ligado } ?: return
        Avisos.pane(contexto, contexto.getString(R.string.pane_lembrete, esta.titulo), esta.passos.joinToString("\n") { "• ${it.texto}" })
    }

    // Bateria

    fun medirBateria() { medida()?.let { nova -> mudar { it.copy(medidas = Energia.juntar(it.medidas, nova)) } } }

    private fun medida(): Energia.Medida? {
        val aviso = contexto.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        // O contador do aparelho mede muito mais fino que a porcentagem; nem todos têm.
        val contador = contexto.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val nivel = aviso.getIntExtra(BatteryManager.EXTRA_LEVEL, -1).toDouble() / aviso.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (contador <= 0 && nivel <= 0) return null
        return Energia.Medida(agora(), if (contador > 0) contador.toDouble() else nivel, aviso.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    /** Horas até a bateria acabar no ritmo das últimas horas, ou nulo se ainda não dá para saber. */
    fun horasDeBateria(medidas: List<Energia.Medida>): Double? {
        if (medidas.lastOrNull()?.carregando == true) return null
        Energia.horasQueRestam(medidas)?.let { return it }
        // Enquanto a conta própria não tem meia hora de medidas, serve a do Android, se ele tiver uma.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return contexto.getSystemService(PowerManager::class.java).batteryDischargePrediction?.takeIf { !it.isZero && !it.isNegative }?.let { it.toMinutes() / 60.0 }
    }

    @Synchronized
    private fun mudar(troca: (Estado) -> Estado) {
        val novo = troca(_estado.value)
        if (novo == _estado.value) return
        guardado.edit {
            putLong(LIGADO, novo.ligadoEm); putStringSet(FEITOS, novo.feitos); putLong(SEM_INTERNET, novo.semInternetDesde)
            putBoolean(FALTOU, novo.faltou); putString(MEDIDAS, Energia.escrever(novo.medidas))
        }
        _estado.value = novo
    }

    class VigiaDeInternet(contexto: Context, dados: WorkerParameters) : CoroutineWorker(contexto, dados) {
        override suspend fun doWork(): Result { applicationContext.servicos.pane.conferir(); return Result.success() }
    }

    companion object {
        const val LEMBRETE = "pane-"
        private const val TRABALHO = "internet"
        private const val LIGADO = "ligado_em"
        private const val FEITOS = "feitos"
        private const val SEM_INTERNET = "sem_internet_desde"
        private const val FALTOU = "faltou"
        private const val MEDIDAS = "medidas"
        private const val SEM_AVISO = "sem_aviso"
        private const val APARENCIA = "aparencia_antes"
        /** A falta de internet, pelo instante em que começou, para a qual a pessoa disse "agora não". */
        private const val DISPENSADO = "dispensado"
        private const val AVISADO = "avisado"
    }
}

fun Context.modoAviao() = Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

/**
 * Pergunta ao Android se alguma rede chega mesmo à internet, sem mandar nada por ela: Wi-Fi ligado não quer dizer internet.
 * Escuta as redes em vez de ler a atual, que some para um app em segundo plano quando o celular dorme.
 */
suspend fun Context.temInternet(): Boolean {
    val gerente = getSystemService(ConnectivityManager::class.java)
    val achou = CompletableDeferred<Boolean>()
    val ouvinte = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(rede: Network) { achou.complete(true) } }
    val pedido = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED).build()
    gerente.registerNetworkCallback(pedido, ouvinte)
    return try { withTimeoutOrNull(ESPERA_PELA_REDE) { achou.await() } ?: false } finally { gerente.unregisterNetworkCallback(ouvinte) }
}

private const val ESPERA_PELA_REDE = 2_000L
