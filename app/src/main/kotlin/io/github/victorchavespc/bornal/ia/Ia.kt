package io.github.victorchavespc.bornal.ia

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface EstadoDaIa {
    data object Desligada : EstadoDaIa
    data object SemModelo : EstadoDaIa
    data object Ligando : EstadoDaIa
    data class Pronta(val modelo: Modelo, val modo: Modo) : EstadoDaIa
    /** Desligada para poupar o aparelho; volta sozinha quando ele melhora e a tela está aberta. */
    data class Descansando(val motivo: Motivo) : EstadoDaIa
    /** O modelo não abriu de jeito nenhum neste aparelho. */
    data object Falhou : EstadoDaIa

    enum class Motivo { BATERIA, QUENTE }
}

/** Carrega o modelo quando uma tela da IA abre e solta a memória quando ela fecha, a bateria acaba ou o aparelho esquenta. */
class Ia(
    private val contexto: Context, private val escopo: CoroutineScope, private val armazenamento: Armazenamento, private val modelos: Modelos, private val ajustes: Ajustes,
    private val ligador: LigaCerebro = CerebroLiteRt.ligador(contexto),
) {
    private val _estado = MutableStateFlow<EstadoDaIa>(EstadoDaIa.Desligada)
    val estado: StateFlow<EstadoDaIa> = _estado

    private val uso = Mutex()
    private var cerebro: Cerebro? = null
    @Volatile private var respondendo: Job? = null
    private var telas = 0
    private var comFoto = false
    private var adeus: Job? = null
    private var trabalho: Job? = null
    private val energia = contexto.getSystemService(PowerManager::class.java)
    private var bateriaBaixa = false
    private var vigiando = false

    private val vigiaDaBateria = object : BroadcastReceiver() {
        override fun onReceive(contexto: Context, aviso: Intent) { bateriaBaixa = baixa(aviso); reavaliar() }
    }
    private val vigiaDoCalor = PowerManager.OnThermalStatusChangedListener { reavaliar() }

    /** Uma tela da IA abriu. [foto]: ela vai ler imagem, o que pede uma parte a mais do modelo. */
    fun entrar(foto: Boolean = false) = synchronized(this) {
        telas++
        adeus?.cancel(); adeus = null
        vigiar(true)
        if (foto && !comFoto) { comFoto = true; recomecar() } else reavaliar()
    }

    /** Sai da memória pouco depois: abrir a página de uma fonte e voltar não pode custar outros 10 segundos. */
    fun sair() = synchronized(this) {
        telas = (telas - 1).coerceAtLeast(0)
        if (telas == 0) adeus = escopo.launch { delay(ESPERA_AO_SAIR); encerrar() }
    }

    private fun encerrar() = synchronized(this) {
        if (telas > 0) return@synchronized
        comFoto = false
        vigiar(false)
        trocar { soltar(); _estado.value = EstadoDaIa.Desligada }
    }

    /** Outro modelo foi escolhido, ou a pessoa pediu para tentar de novo. */
    fun recomecar() = synchronized(this) { trocar { soltar(); ligar() } }

    /** A pessoa quer dar outra chance à placa de vídeo. */
    fun tentarPlaca() { ajustes.iaSemPlaca = false; recomecar() }

    private fun reavaliar() = synchronized(this) {
        val motivo = motivoParaDescansar()
        val atual = _estado.value
        when {
            motivo != null && atual != EstadoDaIa.Descansando(motivo) -> trocar { soltar(); _estado.value = EstadoDaIa.Descansando(motivo) }
            motivo == null && telas > 0 && (atual == EstadoDaIa.Desligada || atual == EstadoDaIa.SemModelo || atual is EstadoDaIa.Descansando) -> trocar { ligar() }
        }
    }

    private fun motivoParaDescansar() = when {
        bateriaBaixa -> EstadoDaIa.Motivo.BATERIA
        energia.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> EstadoDaIa.Motivo.QUENTE
        else -> null
    }

    /** Uma troca de cada vez. A IA para de escrever antes de o modelo sair da memória. */
    private fun trocar(tarefa: suspend () -> Unit) {
        val anterior = trabalho
        trabalho = escopo.launch(Dispatchers.IO) {
            anterior?.cancelAndJoin()
            respondendo?.cancelAndJoin()
            uso.withLock { tarefa() }
        }
    }

    private suspend fun soltar() = withContext(NonCancellable) {
        cerebro?.let { runCatching { it.close() }.onFailure { erro -> Log.w(MARCA, "O modelo não fechou direito", erro) } }
        cerebro = null
        ajustes.iaTentando = null
    }

    private suspend fun ligar() {
        if (cerebro != null) return
        val modelo = modelos.naPasta.filterNotNull().first().emUso
        if (modelo == null) { _estado.value = EstadoDaIa.SemModelo; return }
        _estado.value = EstadoDaIa.Ligando
        aprenderComQueda()
        val arquivo = armazenamento.pasta().arquivos.resolver(modelo.caminho)
        val modos = if (ajustes.iaSemPlaca) listOf(Modo.PROCESSADOR) else Modo.entries
        for (modo in modos) {
            currentCoroutineContext().job.let { if (!it.isActive) throw CancellationException() }
            // Um defeito no programa da placa de vídeo derruba o app inteiro: a marca fica gravada antes, para a próxima vez evitar.
            ajustes.iaTentando = modo.name
            try {
                cerebro = withContext(NonCancellable) { ligador.ligar(arquivo, modo, comFoto) }
                Log.i(MARCA, "Modelo pronto: ${modelo.nome}, $modo")
                _estado.value = EstadoDaIa.Pronta(modelo, modo)
                return
            } catch (erro: CancellationException) {
                throw erro
            } catch (erro: Exception) {
                Log.w(MARCA, "Não ligou em $modo", erro)
            } catch (erro: UnsatisfiedLinkError) {
                Log.w(MARCA, "A biblioteca da IA não existe neste aparelho", erro)
            }
        }
        ajustes.iaTentando = null
        _estado.value = EstadoDaIa.Falhou
    }

    /** Se o app caiu com o modelo na placa de vídeo, daqui em diante usa só o processador. */
    private fun aprenderComQueda() {
        val tentava = ajustes.iaTentando ?: return
        ajustes.iaTentando = null
        if (tentava != Modo.PROCESSADOR.name && caiu()) { Log.w(MARCA, "O app caiu em $tentava: fica no processador"); ajustes.iaSemPlaca = true }
    }

    private fun caiu(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return true
        val ultima = runCatching { contexto.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(contexto.packageName, 0, 1).firstOrNull() }.getOrNull() ?: return false
        return ultima.reason in setOf(ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_LOW_MEMORY)
    }

    /** Uma resposta por vez. Se o modelo sair da memória no meio, a coleta é cancelada. */
    fun responder(tarefa: Tarefa): Flow<String> = flow {
        uso.withLock {
            val ligado = cerebro ?: throw FalhaDaIa(IllegalStateException("Sem modelo"))
            respondendo = currentCoroutineContext().job
            emitAll(ligado.responder(tarefa))
        }
    }.onCompletion { respondendo = null }

    private fun vigiar(ligar: Boolean) {
        if (ligar == vigiando) return
        vigiando = ligar
        if (ligar) {
            // A primeira leitura vem na hora: bateria baixa nem chega a carregar o modelo.
            contexto.registerReceiver(vigiaDaBateria, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { bateriaBaixa = baixa(it) }
            energia.addThermalStatusListener(vigiaDoCalor)
        } else {
            contexto.unregisterReceiver(vigiaDaBateria)
            energia.removeThermalStatusListener(vigiaDoCalor)
        }
    }

    private fun baixa(aviso: Intent): Boolean {
        val total = aviso.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
        val carregando = aviso.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return total > 0 && !carregando && aviso.getIntExtra(BatteryManager.EXTRA_LEVEL, total) * 100 / total <= BATERIA_MINIMA
    }

    private companion object {
        const val MARCA = "BornalIa"
        const val ESPERA_AO_SAIR = 30_000L
        const val BATERIA_MINIMA = 15
    }
}
