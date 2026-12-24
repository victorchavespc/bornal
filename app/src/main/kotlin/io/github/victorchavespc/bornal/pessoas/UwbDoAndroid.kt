package io.github.victorchavespc.bornal.pessoas

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.ranging.RangingCapabilities
import android.ranging.RangingData
import android.ranging.RangingDevice
import android.ranging.RangingManager
import android.ranging.RangingPreference
import android.ranging.RangingSession
import android.ranging.SessionConfig
import android.ranging.raw.RawInitiatorRangingConfig
import android.ranging.raw.RawRangingDevice
import android.ranging.raw.RawResponderRangingConfig
import android.ranging.uwb.UwbAddress
import android.ranging.uwb.UwbComplexChannel
import android.ranging.uwb.UwbRangingCapabilities
import android.ranging.uwb.UwbRangingParams
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.victorchavespc.bornal.nucleo.RadioUwb
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** UWB pela medição de distância do próprio Android, que existe a partir do 16. Sem biblioteca do Google Play. */
@RequiresApi(36)
@SuppressLint("MissingPermission") // Conferida em [preparar].
class UwbDoAndroid(private val contexto: Context) : MedidorUwb {
    private val gerente: RangingManager? = contexto.getSystemService(RangingManager::class.java)
    private val fila = Executors.newSingleThreadExecutor()
    private var aberta: RangingSession? = null

    override suspend fun preparar(): RadioUwb? {
        if (gerente == null || contexto.checkSelfPermission(PERMISSAO) != PackageManager.PERMISSION_GRANTED) return null
        val pode = capacidades() ?: return null
        val canal = listOf(9, 5).firstOrNull { it in pode.supportedChannels } ?: return null
        val preambulo = listOf(11, 10, 9, 12).firstOrNull { it in pode.supportedPreambleIndexes } ?: return null
        if (UwbRangingParams.CONFIG_UNICAST_DS_TWR !in pode.supportedConfigIds) return null
        val chave = ByteArray(TAMANHO_DA_CHAVE).also(SecureRandom()::nextBytes)
        return RadioUwb(UwbAddress.createRandomShortAddress().addressBytes.emTexto(), canal, preambulo, chave.emTexto())
    }

    private suspend fun capacidades(): UwbRangingCapabilities? = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { volta ->
            val escuta = object : RangingManager.RangingCapabilitiesCallback {
                override fun onRangingCapabilities(tudo: RangingCapabilities) {
                    runCatching { gerente!!.unregisterCapabilitiesCallback(this) }
                    val ligado = tudo.technologyAvailability[RangingManager.UWB] == RangingCapabilities.ENABLED
                    if (volta.isActive) volta.resume(tudo.uwbCapabilities?.takeIf { ligado && it.isDistanceMeasurementSupported })
                }
            }
            runCatching { gerente!!.registerCapabilitiesCallback(fila, escuta) }.onFailure { Log.w(MARCA, "UWB não respondeu", it); if (volta.isActive) volta.resume(null) }
        }
    }

    @Synchronized override fun medir(meu: RadioUwb, dele: RadioUwb, sessao: Int, chamei: Boolean, aoMedir: (MedidaUwb) -> Unit) {
        parar()
        try {
            val ajuste = UwbRangingParams.Builder(sessao, UwbRangingParams.CONFIG_UNICAST_DS_TWR, meu.endereco(), dele.endereco())
                .setComplexChannel(UwbComplexChannel.Builder().setChannel(meu.canal).setPreambleIndex(meu.preambulo).build())
                // Quem procura sorteia a chave; o outro usa a mesma.
                .setSessionKeyInfo(meu.chave.emBytes()).setRangingUpdateRate(RawRangingDevice.UPDATE_RATE_FREQUENT).build()
            val outro = RawRangingDevice.Builder().setRangingDevice(RangingDevice.Builder().setUuid(UUID.randomUUID()).build()).setUwbRangingParams(ajuste).build()
            val jeito = if (chamei) RawInitiatorRangingConfig.Builder().addRawRangingDevice(outro).build() else RawResponderRangingConfig.Builder().setRawRangingDevice(outro).build()
            val papel = if (chamei) RangingPreference.DEVICE_ROLE_INITIATOR else RangingPreference.DEVICE_ROLE_RESPONDER
            val nova = gerente!!.createRangingSession(fila, Resultados(aoMedir)) ?: return
            nova.start(RangingPreference.Builder(papel, jeito).setSessionConfig(SessionConfig.Builder().setAngleOfArrivalNeeded(true).build()).build())
            aberta = nova
        } catch (erro: RuntimeException) {
            // Dados do outro aparelho fora do padrão, ou rádio que recusa: sobra a aproximação por Bluetooth.
            Log.w(MARCA, "UWB não mediu", erro)
        }
    }

    @Synchronized override fun parar() {
        aberta?.let { runCatching { it.close() } }
        aberta = null
    }

    private class Resultados(private val aoMedir: (MedidaUwb) -> Unit) : RangingSession.Callback {
        override fun onOpened() = Unit
        override fun onOpenFailed(motivo: Int) { Log.w(MARCA, "UWB não abriu: $motivo") }
        override fun onStarted(outro: RangingDevice, tecnologia: Int) = Unit
        override fun onStopped(outro: RangingDevice, tecnologia: Int) = Unit
        override fun onClosed(motivo: Int) { Log.i(MARCA, "UWB fechou: $motivo") }
        override fun onResults(outro: RangingDevice, dados: RangingData) {
            val distancia = dados.distance ?: return
            aoMedir(MedidaUwb(distancia.measurement.coerceAtLeast(0.0), dados.azimuth?.measurement, SystemClock.elapsedRealtime()))
        }
    }

    private fun RadioUwb.endereco() = UwbAddress.fromBytes(endereco.emBytes())

    companion object {
        const val PERMISSAO = Manifest.permission.RANGING
        private const val MARCA = "BornalUwb"
        private const val TAMANHO_DA_CHAVE = 8
        private fun ByteArray.emTexto() = joinToString("") { "%02x".format(it) }
        private fun String.emBytes() = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}
