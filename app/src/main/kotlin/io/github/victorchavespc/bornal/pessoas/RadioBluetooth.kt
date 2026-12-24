package io.github.victorchavespc.bornal.pessoas

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.nucleo.Anuncio
import io.github.victorchavespc.bornal.nucleo.SinalDeSocorro
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Outro Bornal com a conversa ligada, ouvido agora há pouco. [forca] em dBm, [visto] no relógio que não volta. */
data class Vizinho(val anuncio: Anuncio, val aparelho: BluetoothDevice, val forca: Int, val visto: Long)

/** Pedido de socorro ouvido por perto. */
data class SinalOuvido(val sinal: SinalDeSocorro, val forca: Int, val visto: Long, val primeiro: Long)

/**
 * Bluetooth de baixo consumo, sem parear: anuncia que há um Bornal aqui, ouve os outros e abre conexão direta com um deles.
 * Funciona com a tela apagada, e sem o rádio nada quebra: a conversa segue pelo Wi-Fi.
 */
@SuppressLint("MissingPermission") // Conferida em [situacao]; se a pessoa tirar a permissão no meio, a SecurityException é tratada.
class RadioBluetooth(private val contexto: Context) {
    enum class Situacao { SEM_RADIO, SEM_PERMISSAO, DESLIGADO, PRONTO }

    enum class Motivo { CONVERSA, SINAIS, BUSCA }

    private val adaptador: BluetoothAdapter? = contexto.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) }
    private val _situacao = MutableStateFlow(conferir())
    val situacao: StateFlow<Situacao> = _situacao
    private val _vizinhos = MutableStateFlow<Map<Int, Vizinho>>(emptyMap())
    val vizinhos: StateFlow<Map<Int, Vizinho>> = _vizinhos
    private val _sinais = MutableStateFlow<Map<Int, SinalOuvido>>(emptyMap())
    val sinais: StateFlow<Map<Int, SinalOuvido>> = _sinais
    private var avisadoEm = -ENTRE_AVISOS

    private val motivos = mutableSetOf<Motivo>()
    private var apressados = 0
    private val rapido get() = apressados > 0
    private var ouvindo: ScanCallback? = null
    private var ouvindoRapido = false
    private val conversa = Emissor(CONVERSA, conectavel = true, AdvertisingSetParameters.INTERVAL_MEDIUM, AdvertisingSetParameters.TX_POWER_HIGH)
    private val socorro = Emissor(SOCORRO, conectavel = false, AdvertisingSetParameters.INTERVAL_LOW, AdvertisingSetParameters.TX_POWER_HIGH)
    private var porta: BluetoothServerSocket? = null
    private var atender: ((InputStream, OutputStream) -> Unit)? = null

    /** Número com que os outros chamam este celular agora. Nulo sem rádio ou com a conversa desligada. */
    @Volatile var canal: Int? = null
        private set

    init {
        // O Bluetooth pode ser ligado e desligado pelos ajustes rápidos a qualquer hora.
        if (adaptador != null) ContextCompat.registerReceiver(
            contexto,
            object : BroadcastReceiver() { override fun onReceive(contexto: Context, intent: Intent) = revisar() },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun conferir(): Situacao = when {
        adaptador == null -> Situacao.SEM_RADIO
        faltam(contexto).isNotEmpty() -> Situacao.SEM_PERMISSAO
        !adaptador.isEnabled -> Situacao.DESLIGADO
        else -> Situacao.PRONTO
    }

    /** Põe o rádio no estado pedido. Chame também depois de a pessoa dar a permissão. */
    @Synchronized fun revisar() {
        val nova = conferir()
        _situacao.value = nova
        if (nova != Situacao.PRONTO) {
            // Rádio desligado: o Android já encerrou tudo; só falta esquecer.
            ouvindo = null; conversa.esquecer(); socorro.esquecer(); fecharPorta()
            _vizinhos.value = emptyMap(); _sinais.value = emptyMap()
            return
        }
        if (atender != null && porta == null) abrirPorta()
        conversa.comecar(); socorro.comecar()
        ouvir()
    }

    @Synchronized fun escutar(motivo: Motivo, sim: Boolean) {
        if (if (sim) motivos.add(motivo) else motivos.remove(motivo)) revisar()
    }

    /** Escuta sem pausa enquanto a pessoa olha a tela; com ela apagada, de tempos em tempos, para poupar bateria. */
    @Synchronized fun apressar(sim: Boolean) {
        val antes = rapido
        // Conta as telas: ao trocar de uma para outra, a nova chega antes de a velha sair.
        apressados = (apressados + if (sim) 1 else -1).coerceAtLeast(0)
        if (rapido != antes && conferir() == Situacao.PRONTO) ouvir()
    }

    private fun ouvir() {
        val quer = motivos.isNotEmpty()
        if (quer && ouvindo != null && ouvindoRapido == rapido) return
        val radio = adaptador?.bluetoothLeScanner ?: return
        try {
            ouvindo?.let(radio::stopScan); ouvindo = null
            if (!quer) return
            val nova = object : ScanCallback() {
                override fun onScanResult(tipo: Int, resultado: ScanResult) = chegou(resultado)
                override fun onScanFailed(erro: Int) { Log.w(MARCA, "Escuta falhou: $erro") }
            }
            // Com filtro, a escuta continua com a tela apagada.
            val filtros = listOf(CONVERSA, SOCORRO).map { ScanFilter.Builder().setServiceUuid(it).build() }
            radio.startScan(filtros, ScanSettings.Builder().setScanMode(if (rapido) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER).build(), nova)
            ouvindo = nova; ouvindoRapido = rapido
        } catch (erro: SecurityException) {
            Log.w(MARCA, "Sem permissão para escutar", erro)
        } catch (erro: IllegalStateException) {
            Log.w(MARCA, "Bluetooth desligando", erro)
        }
    }

    private fun chegou(resultado: ScanResult) {
        val agora = SystemClock.elapsedRealtime()
        val registro = resultado.scanRecord ?: return
        Anuncio.ler(registro.getServiceData(CONVERSA))?.let { anuncio ->
            _vizinhos.update { antes -> antes.filterValues { agora - it.visto < ESQUECER } + (anuncio.numero to Vizinho(anuncio, resultado.device, resultado.rssi, agora)) }
        }
        SinalDeSocorro.ler(registro.getServiceData(SOCORRO))?.let { sinal ->
            val antigo = _sinais.value[sinal.numero]
            val ouvido = SinalOuvido(sinal, resultado.rssi, agora, antigo?.primeiro ?: agora)
            _sinais.update { antes -> antes.filterValues { agora - it.visto < LEMBRAR_SINAL } + (sinal.numero to ouvido) }
            // Um aviso por minuto no máximo: ninguém enche o celular dos outros de alarmes falsos.
            if (antigo == null && agora - avisadoEm > ENTRE_AVISOS) { avisadoEm = agora; Avisos.socorroPorPerto(contexto, contexto.getString(R.string.sinal_ouvido_texto)) }
        }
    }

    /** Nulo para de anunciar. */
    @Synchronized fun anunciarConversa(anuncio: Anuncio?) = conversa.emitir(anuncio?.paraBytes(), _situacao.value == Situacao.PRONTO)

    @Synchronized fun anunciarSocorro(sinal: SinalDeSocorro?) = socorro.emitir(sinal?.paraBytes(), _situacao.value == Situacao.PRONTO)

    /** Deixa os outros chamarem. Cada chamada roda numa linha própria. */
    @Synchronized fun receber(como: ((InputStream, OutputStream) -> Unit)?) {
        atender = como
        if (como == null) fecharPorta() else revisar()
    }

    private fun abrirPorta() {
        val nova = try {
            adaptador!!.listenUsingInsecureL2capChannel()
        } catch (erro: IOException) {
            Log.w(MARCA, "Sem canal para receber", erro); return
        } catch (erro: SecurityException) {
            Log.w(MARCA, "Sem permissão para receber", erro); return
        }
        porta = nova; canal = nova.psm
        thread(isDaemon = true, name = "bluetooth-porta") {
            while (true) {
                val tomada = try { nova.accept() } catch (_: IOException) { break }
                thread(isDaemon = true, name = "bluetooth-conversa") { atender?.let { usar(tomada, it) } ?: tomada.close() }
            }
        }
    }

    private fun fecharPorta() {
        runCatching { porta?.close() }
        porta = null; canal = null
    }

    /** Conexão com prazo: quem sai do alcance no meio não prende a fila. */
    private fun usar(tomada: BluetoothSocket, conversar: (InputStream, OutputStream) -> Unit) {
        val vigia = thread(isDaemon = true, name = "bluetooth-vigia") { runCatching { Thread.sleep(PRAZO); tomada.close() } }
        try {
            tomada.use { conversar(it.inputStream, it.outputStream) }
        } catch (erro: IOException) {
            Log.i(MARCA, "Conversa interrompida: ${erro.message}")
        } finally {
            vigia.interrupt()
        }
    }

    /** Lança [IOException] se o vizinho não atender. Bloqueia: use fora da tela. */
    fun <T> chamar(vizinho: Vizinho, conversar: (InputStream, OutputStream) -> T): T {
        val tomada = try { vizinho.aparelho.createInsecureL2capChannel(vizinho.anuncio.canal) } catch (erro: SecurityException) { throw IOException(erro) }
        val vigia = thread(isDaemon = true, name = "bluetooth-vigia") { runCatching { Thread.sleep(PRAZO_PARA_ATENDER); if (!tomada.isConnected) tomada.close(); Thread.sleep(PRAZO); tomada.close() } }
        try {
            return tomada.use { it.connect(); conversar(it.inputStream, it.outputStream) }
        } catch (erro: SecurityException) {
            throw IOException(erro)
        } finally {
            vigia.interrupt()
        }
    }

    /** Um anúncio que se repete sozinho, com o rádio cuidando de tudo. O serviço vai no anúncio, para o filtro dos outros; os dados, na resposta. */
    private inner class Emissor(private val servico: ParcelUuid, private val conectavel: Boolean, private val ritmo: Int, private val potencia: Int) {
        private var dados: ByteArray? = null
        private var pedido: AdvertisingSetCallback? = null
        private var aberto: AdvertisingSet? = null

        fun emitir(novos: ByteArray?, pronto: Boolean) {
            if (novos == null) { parar(); return }
            if (dados?.contentEquals(novos) == true) return
            dados = novos
            if (!pronto) return
            val atual = aberto
            if (atual != null) runCatching { atual.setScanResponseData(resposta(novos)) }.onFailure { Log.w(MARCA, "Anúncio não mudou", it) } else comecar()
        }

        fun comecar() {
            val conteudo = dados ?: return
            if (pedido != null) return
            val radio = adaptador?.bluetoothLeAdvertiser ?: return
            val volta = object : AdvertisingSetCallback() {
                override fun onAdvertisingSetStarted(grupo: AdvertisingSet?, forca: Int, erro: Int) { synchronized(this@RadioBluetooth) {
                    if (pedido !== this) return
                    if (erro != ADVERTISE_SUCCESS || grupo == null) { Log.w(MARCA, "Anúncio recusado: $erro"); pedido = null; return }
                    aberto = grupo
                    // Pode ter mudado enquanto o rádio ligava.
                    dados?.takeIf { it !== conteudo }?.let { runCatching { grupo.setScanResponseData(resposta(it)) } }
                } }
            }
            val jeito = AdvertisingSetParameters.Builder().setLegacyMode(true).setConnectable(conectavel).setScannable(true).setInterval(ritmo).setTxPowerLevel(potencia).build()
            try {
                radio.startAdvertisingSet(jeito, AdvertiseData.Builder().addServiceUuid(servico).build(), resposta(conteudo), null, null, volta)
                pedido = volta
            } catch (erro: SecurityException) {
                Log.w(MARCA, "Sem permissão para anunciar", erro)
            } catch (erro: IllegalArgumentException) {
                Log.w(MARCA, "Este aparelho não anuncia", erro)
            }
        }

        fun parar() {
            dados = null
            pedido?.let { volta -> runCatching { adaptador?.bluetoothLeAdvertiser?.stopAdvertisingSet(volta) } }
            esquecer()
        }

        fun esquecer() { pedido = null; aberto = null }

        private fun resposta(bytes: ByteArray) = AdvertiseData.Builder().addServiceData(servico, bytes).build()
    }

    companion object {
        private const val MARCA = "BornalRadio"

        /** Sorteados para o Bornal. Mudar separa versões que não se ouvem mais. */
        private val CONVERSA = ParcelUuid.fromString("b04a1c0e-7d52-4f0b-9a36-5e1f8c2d7b01")
        private val SOCORRO = ParcelUuid.fromString("b04a1c0e-7d52-4f0b-9a36-5e1f8c2d7b02")
        private const val ESQUECER = 30_000L
        private const val LEMBRAR_SINAL = 10 * 60_000L
        private const val ENTRE_AVISOS = 60_000L
        private const val PRAZO_PARA_ATENDER = 12_000L
        private const val PRAZO = 60_000L

        fun faltam(contexto: Context): List<String> = (
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
            // Até o Android 11, ouvir por Bluetooth exige a permissão de localização.
            else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        ).filter { contexto.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }
}
