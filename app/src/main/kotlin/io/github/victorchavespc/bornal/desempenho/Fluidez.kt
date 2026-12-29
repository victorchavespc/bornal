package io.github.victorchavespc.bornal.desempenho

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import io.github.victorchavespc.bornal.R
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Conta quadros desenhados e os que passaram do prazo. Tempos em nanossegundos. */
class Quadros {
    var total = 0L; private set
    var atrasados = 0L; private set
    var pior = 0L; private set

    @Synchronized fun contar(tempo: Long, prazo: Long) { total++; if (tempo > prazo) atrasados++; if (tempo > pior) pior = tempo }

    @Synchronized fun copia() = Quadros().also { it.total = total; it.atrasados = atrasados; it.pior = pior }
}

/**
 * Mede, enquanto o app está aberto, o que só o aparelho de verdade mostra: abertura, quadros atrasados e gasto de bateria.
 * Fica só na memória, some ao fechar o app e só sai daqui se a pessoa enviar o resultado.
 */
class Fluidez(private val contexto: Context) {
    val tela = Quadros()
    val mapa = Quadros()
    @Volatile private var desde = SystemClock.elapsedRealtime()
    @Volatile private var carga = contador()
    private val linha by lazy { Handler(HandlerThread("fluidez", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper) }
    @Volatile private var abertura: Long? = null
    @Volatile private var periodo = SEGUNDO / 60
    private val esperas = mutableListOf<Long>()

    /** Os quadros que trouxeram a tela e os de depois, com ela parada ou rolando. */
    private class DaTela { val abrindo = Quadros(); val depois = Quadros(); fun atrasados() = abrindo.copia().atrasados + depois.copia().atrasados }
    private val telas = ConcurrentHashMap<String, DaTela>()
    @Volatile private var onde: DaTela? = null
    @Volatile private var mudou = 0L

    init {
        // Entrou ou saiu da tomada: a conta da bateria recomeça.
        val tomada = object : BroadcastReceiver() { override fun onReceive(c: Context, aviso: Intent) { desde = SystemClock.elapsedRealtime(); carga = contador() } }
        contexto.registerReceiver(tomada, IntentFilter(Intent.ACTION_POWER_CONNECTED).apply { addAction(Intent.ACTION_POWER_DISCONNECTED) })
    }

    fun vigiar(janela: Activity) {
        // Processo que já estava de pé, por aviso ou tarefa, não conta como abertura.
        val abrindo = abertura == null && SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < 5_000
        janela.window.addOnFrameMetricsAvailableListener(Window.OnFrameMetricsAvailableListener { _, medida, _ ->
            val primeiro = medida.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
            if (primeiro) { if (abrindo && abertura == null) abertura = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() }
            else quadroDaTela(medida.getMetric(FrameMetrics.TOTAL_DURATION), if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) medida.getMetric(FrameMetrics.DEADLINE) else periodo, medida.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP))
        }, linha)
    }

    /** A tela que acabou de ser pedida. Da [rota] fica só o nome dela: o que a pessoa abriu ali não entra na conta. */
    fun foiPara(rota: String, agora: Long = System.nanoTime()) { mudou = agora; onde = telas.getOrPut(rota.substringBefore('/').substringBefore('?')) { DaTela() } }

    internal fun quadroDaTela(tempo: Long, prazo: Long, quando: Long) {
        tela.contar(tempo, prazo)
        onde?.run { if (quando - mudou < ABRINDO) abrindo else depois }?.contar(tempo, prazo)
    }

    /** O mapa desenha por conta própria, fora dos quadros da tela. [segundos] é o tempo que ele levou neste. */
    fun quadroDoMapa(segundos: Double) = mapa.contar((segundos * SEGUNDO).toLong(), periodo)

    /** Quanto cada visita ao mapa esperou até ele aparecer inteiro, em milissegundos. */
    fun mapaInteiro(espera: Long) { synchronized(esperas) { esperas += espera } }

    /** Vale a taxa mais alta vista: parada, a tela descansa em taxas menores. */
    fun taxa(hertz: Float) { if (hertz > 0) periodo = minOf(periodo, (SEGUNDO / hertz).toLong()) }

    fun texto(): String = listOfNotNull(
        abertura?.let { contexto.getString(R.string.fluidez_abertura, it.toInt()) },
        quadros(R.string.fluidez_tela, tela.copia()),
        telasLentas(),
        quadros(R.string.fluidez_mapa, mapa.copia()),
        synchronized(esperas) { esperas.sorted() }.takeIf { it.isNotEmpty() }?.let { contexto.getString(R.string.fluidez_espera, it[it.size / 2].toInt(), it.last().toInt()) },
        bateria(),
    ).joinToString("\n")

    private fun quadros(frase: Int, q: Quadros): String? {
        if (q.total == 0L) return null
        val parte = String.format(PORTUGUES, "%.1f%%", q.atrasados * 100.0 / q.total)
        return contexto.getString(frase, (SEGUNDO.toDouble() / periodo).roundToInt(), String.format(PORTUGUES, "%,d", q.total), parte, (q.pior / 1_000_000).toInt())
    }

    /** Diz onde procurar: atraso só ao abrir é uma tela pesada de montar, e atraso depois é a rolagem ou uma animação dela. */
    private fun telasLentas(): String? = telas.entries.filter { it.value.atrasados() > 0 }.sortedByDescending { it.value.atrasados() }.take(5).joinToString("\n") { (nome, tela) ->
        val a = tela.abrindo.copia(); val d = tela.depois.copia()
        contexto.getString(R.string.fluidez_da_tela, nome.replaceFirstChar { it.uppercase(PORTUGUES) }, a.atrasados, a.total, a.pior / 1_000_000, d.atrasados, d.total, d.pior / 1_000_000)
    }.ifEmpty { null }

    /** O contador do aparelho anda aos poucos: menos de 10 minutos não diz nada. */
    private fun bateria(): String? {
        val minutos = (SystemClock.elapsedRealtime() - desde) / 60_000
        val gasto = (carga - contador()) / 1000
        if (minutos < 10 || carga <= 0 || gasto <= 0) return null
        return contexto.getString(R.string.fluidez_bateria, gasto, minutos.toInt())
    }

    private fun contador() = contexto.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)

    private companion object {
        const val SEGUNDO = 1_000_000_000L
        /** Do toque até a passagem de tela acabar, com folga. */
        const val ABRINDO = SEGUNDO / 2
        val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR")
    }
}
