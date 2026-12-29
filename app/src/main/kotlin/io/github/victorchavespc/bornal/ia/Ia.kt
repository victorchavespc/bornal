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
import android.system.OsConstants
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Repeticao
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface EstadoDaIa {
    data object Desligada : EstadoDaIa
    data object SemModelo : EstadoDaIa
    data object Ligando : EstadoDaIa
    /** [ouve]: também escreve o que a pessoa fala. [ve]: também lê fotos. */
    data class Pronta(val modelo: Modelo, val modo: Modo, val ouve: Boolean = false, val ve: Boolean = true) : EstadoDaIa
    /** Desligada para poupar o aparelho; volta sozinha quando ele melhora e a tela está aberta. */
    data class Descansando(val motivo: Motivo) : EstadoDaIa
    /** O modelo não abriu de jeito nenhum neste aparelho. */
    data object Falhou : EstadoDaIa
    /** Mesmo do jeito mais leve, este modelo fechou o app. Só volta a tentar se a pessoa pedir: sozinho, fecharia de novo a cada abertura. */
    data object Pesada : EstadoDaIa

    enum class Motivo { BATERIA, QUENTE }
}

/** Carrega o modelo quando uma tela da IA abre e solta a memória quando ela fecha, a bateria acaba ou o aparelho esquenta. */
class Ia(
    private val contexto: Context, private val escopo: CoroutineScope, private val armazenamento: Armazenamento, private val modelos: Modelos, private val ajustes: Ajustes,
    private val ligador: LigaCerebro = CerebroLiteRt.ligador(contexto),
) {
    private val _estado = MutableStateFlow<EstadoDaIa>(EstadoDaIa.Desligada)
    val estado: StateFlow<EstadoDaIa> = _estado
    /** Já se sabe antes de ele ligar. */
    val emUso: Modelo? get() = modelos.naPasta.value?.emUso

    private val uso = Mutex()
    private var cerebro: Cerebro? = null
    /** O modelo que está na memória ou a caminho dela, mesmo que não tenha ligado. */
    private var carregado: String? = null
    @Volatile private var respondendo: Job? = null
    private var telas = 0
    private var comFoto = false
    private var adeus: Job? = null
    private var trabalho: Job? = null
    /** Desligada, Ligando ou Descansando: para onde o último trabalho pedido leva. Comparar com o estado, que muda depois, carregaria o modelo duas vezes. */
    private var rumo: EstadoDaIa = EstadoDaIa.Desligada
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
        val faltaAParteDaFoto = foto && !comFoto && rumo == EstadoDaIa.Ligando
        if (foto) comFoto = true
        // Ligar a vigia já pode chamar [reavaliar] de volta.
        vigiar(true)
        if (faltaAParteDaFoto) recomecar() else reavaliar()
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
        irPara(EstadoDaIa.Desligada)
    }

    /** Outro modelo foi escolhido, ou a pessoa pediu para tentar de novo. */
    fun recomecar() = synchronized(this) {
        if (telas > 0 && motivoParaDescansar() == null) irPara(EstadoDaIa.Ligando, obrigar = true) else { irPara(EstadoDaIa.Desligada, obrigar = true); reavaliar() }
    }

    /** A pessoa tocou em tentar de novo. */
    fun tentar() = if (_estado.value == EstadoDaIa.Pesada) tentarPlaca() else recomecar()

    /** A pessoa quer dar outra chance à placa de vídeo, ou ao modelo que fechou o app. */
    fun tentarPlaca() { modelos.naPasta.value?.emUso?.let { ajustes.mudarIaPrimeiroModo(it.caminho, 0) }; recomecar() }

    init {
        // Trocar, apagar ou acabar de baixar um modelo vale na hora, para quem está com a tela aberta.
        escopo.launch { modelos.naPasta.filterNotNull().map { it.emUso?.caminho }.distinctUntilChanged().drop(1).collect { mudouDeModelo(it) } }
    }

    /** Quem abriu a tela no mesmo instante em que o modelo chegou já o está carregando: não carrega de novo. */
    private suspend fun mudouDeModelo(caminho: String?) {
        while (true) {
            synchronized(this) { trabalho }?.join()
            val resolvido = synchronized(this) { (trabalho?.isActive != true).also { if (it && carregado != caminho) recomecar() } }
            if (resolvido) return
        }
    }

    private fun reavaliar() = synchronized(this) {
        val motivo = motivoParaDescansar()
        if (motivo != null) irPara(EstadoDaIa.Descansando(motivo)) else if (telas > 0) irPara(EstadoDaIa.Ligando)
    }

    private fun irPara(novo: EstadoDaIa, obrigar: Boolean = false) {
        if (novo == rumo && !obrigar) return
        rumo = novo
        trocar {
            if (obrigar || novo != EstadoDaIa.Ligando) soltar()
            if (novo == EstadoDaIa.Ligando) ligar() else _estado.value = novo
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
        carregado = null
    }

    private suspend fun ligar() {
        if (cerebro != null) return
        val modelo = modelos.naPasta.filterNotNull().first().emUso
        if (modelo == null) { _estado.value = EstadoDaIa.SemModelo; return }
        carregado = modelo.caminho
        _estado.value = EstadoDaIa.Ligando
        aprenderComQueda()
        val arquivo = armazenamento.pasta().arquivos.resolver(modelo.caminho)
        val primeiro = maxOf(if (ModelosDeIa.soNoProcessador(modelo.pacote)) Modo.PROCESSADOR.ordinal else 0, ajustes.iaPrimeiroModo(modelo.caminho))
        if (primeiro > Modo.entries.lastIndex) { _estado.value = EstadoDaIa.Pesada; return }
        for (modo in Modo.entries.drop(primeiro)) {
            currentCoroutineContext().ensureActive()
            try {
                // Quem sai da tela no meio do carregamento não pode deixar o modelo perdido na memória.
                withContext(NonCancellable) { marcado(marca(modo, modelo)) { cerebro = ligador.ligar(arquivo, modo, comFoto, !ajustes.iaSurda) }; _estado.value = EstadoDaIa.Pronta(modelo, modo, cerebro?.ouve == true, cerebro?.ve == true) }
                Log.i(MARCA, "Modelo pronto: ${modelo.nome}, $modo")
                return
            } catch (erro: CancellationException) {
                throw erro
            } catch (erro: Exception) {
                Log.w(MARCA, "Não ligou em $modo", erro)
            } catch (erro: UnsatisfiedLinkError) {
                Log.w(MARCA, "A biblioteca da IA não existe neste aparelho", erro)
            }
        }
        _estado.value = EstadoDaIa.Falhou
    }

    /** Um defeito no programa da placa de vídeo derruba o app inteiro: a marca fica gravada durante o trabalho, para a próxima abertura saber. */
    private inline fun <T> marcado(marca: String, tarefa: () -> T): T {
        ajustes.iaTentando = marca; trabalhando = true
        try { return tarefa() } finally { trabalhando = false; ajustes.iaTentando = null }
    }

    /** Se o app caiu no meio do trabalho da IA, daqui em diante começa pelo jeito seguinte, mais garantido. */
    private fun aprenderComQueda() {
        val marca = ajustes.iaTentando
        ajustes.iaTentando = null
        // Foi escrevendo a fala: a IA continua do mesmo jeito, e quem escreve a fala passa a ser o aparelho.
        if (marca == SOM) { if (comoCaiu() == Queda.DEFEITO) { Log.w(MARCA, "O app caiu ao escrever a fala"); ajustes.iaSurda = true }; return }
        val tentava = Modo.entries.firstOrNull { it.name == marca?.substringBefore('|') }
        val queda = tentava?.let { comoCaiu() } ?: return
        Log.w(MARCA, "O app caiu em $tentava: $queda")
        // Faltou memória: as duas formas de usar a placa pedem quase o mesmo, então vai direto ao processador, que lê o modelo do arquivo.
        val seguinte = if (queda == Queda.MEMORIA && tentava != Modo.PROCESSADOR) Modo.PROCESSADOR.ordinal else tentava.ordinal + 1
        ajustes.mudarIaPrimeiroModo(marca!!.substringAfter('|'), seguinte)
    }

    /**
     * O Android 10 não conta por que o app fechou. Lá, a marca só vale com o Bornal na tela: quem fecha o app passa antes por aqui, e a que sobra
     * é de queda de verdade.
     */
    fun saiuDaTela() { if (trabalhando && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) ajustes.iaTentando = null }

    /** Há uma marca posta por esta abertura do app. A de uma queda anterior ainda está por ler. */
    @Volatile private var trabalhando = false

    private fun marca(modo: Modo, modelo: Modelo) = "${modo.name}|${modelo.caminho}"

    private enum class Queda { DEFEITO, MEMORIA }

    private fun comoCaiu(): Queda? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return Queda.DEFEITO // A marca que sobrou é a prova: ver [saiuDaTela].
        val ultima = runCatching { contexto.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(contexto.packageName, 0, 1).firstOrNull() }.getOrNull() ?: return null
        val semMemoria = ultima.reason == ApplicationExitInfo.REASON_LOW_MEMORY ||
            !ActivityManager.isLowMemoryKillReportSupported() && ultima.reason == ApplicationExitInfo.REASON_SIGNALED && ultima.status == OsConstants.SIGKILL
        return when {
            ultima.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || ultima.reason == ApplicationExitInfo.REASON_ANR -> Queda.DEFEITO
            // Atrás de outro app, o Android fecha qualquer um. Só conta se o Bornal estava na tela.
            semMemoria && ultima.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> Queda.MEMORIA
            else -> null
        }
    }

    /** Espera o modelo carregar. Falso quando ele não vai ligar agora. */
    suspend fun esperar(): Boolean = estado.first { it != EstadoDaIa.Desligada && it != EstadoDaIa.Ligando } is EstadoDaIa.Pronta

    /** Uma resposta por vez. Se o modelo sair da memória no meio, a coleta é cancelada. */
    fun responder(tarefa: Tarefa): Flow<String> = flow {
        uso.withLock {
            val ligado = cerebro ?: throw FalhaDaIa(IllegalStateException("Sem modelo"))
            val pronta = _estado.value as? EstadoDaIa.Pronta ?: throw FalhaDaIa(IllegalStateException("Sem modelo"))
            respondendo = currentCoroutineContext().job
            try { marcado(if (tarefa.som != null) SOM else marca(pronta.modo, pronta.modelo)) { emitAll(ligado.responder(tarefa).semVoltas()) } } finally { respondendo = null }
        }
    }

    /** Quem trava repetindo não se cala sozinho antes do limite. */
    private fun Flow<String>.semVoltas(): Flow<String> { val escrito = StringBuilder(); return transformWhile { pedaco -> escrito.append(pedaco); emit(pedaco); Repeticao.primeiraVolta(escrito) == null } }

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
        const val SOM = "SOM"
        const val ESPERA_AO_SAIR = 30_000L
        const val BATERIA_MINIMA = 15
    }
}
