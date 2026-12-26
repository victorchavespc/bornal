package io.github.victorchavespc.bornal.ferramentas

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import io.github.victorchavespc.bornal.nucleo.Atitude
import io.github.victorchavespc.bornal.nucleo.Lugar
import kotlin.math.sqrt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Sensores do aparelho como fluxos: ligam quando a tela observa e desligam quando ela sai. */
class Sensores(private val contexto: Context) {
    private val gerente = contexto.getSystemService(SensorManager::class.java)

    data class Leitura(val atitude: Atitude, val confiavel: Boolean)

    private val rotacao: Sensor? = gerente.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: gerente.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val gravidade: Sensor? = gerente.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: rotacao
    private val ima: Sensor? = gerente.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val pressao: Sensor? = gerente.getDefaultSensor(Sensor.TYPE_PRESSURE)

    val temBussola get() = rotacao != null && ima != null
    val temNivel get() = gravidade != null
    val temBarometro get() = pressao != null

    fun bussola(): Flow<Leitura> = atitude(rotacao)
    fun nivel(): Flow<Leitura> = atitude(gravidade)

    /** Força do campo magnético em microteslas. O da Terra fica entre 22 e 67: fora disso há ímã ou ferro por perto. */
    fun campo(): Flow<Float> = ler(ima, SensorManager.SENSOR_DELAY_UI) { evento, _ ->
        sqrt(evento.values[0] * evento.values[0] + evento.values[1] * evento.values[1] + evento.values[2] * evento.values[2])
    }

    fun pressao(): Flow<Float> = ler(pressao, SensorManager.SENSOR_DELAY_NORMAL) { evento, _ -> evento.values[0] }

    private fun atitude(sensor: Sensor?): Flow<Leitura> {
        val tela = contexto.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val bruta = FloatArray(9)
        return ler(sensor, SensorManager.SENSOR_DELAY_GAME) { evento, precisao ->
            SensorManager.getRotationMatrixFromVector(bruta, evento.values)
            // Os eixos do sensor são os do aparelho em pé; acerta para a tela deitada.
            val (x, y) = when (tela?.rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            val certa = FloatArray(9)
            SensorManager.remapCoordinateSystem(bruta, x, y, certa)
            Leitura(Atitude(certa), precisao >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        }
    }

    private fun <T> ler(sensor: Sensor?, ritmo: Int, converter: (SensorEvent, Int) -> T): Flow<T> = callbackFlow {
        if (sensor == null) { close(); return@callbackFlow }
        val ouvinte = object : SensorEventListener {
            private var precisao = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
            override fun onSensorChanged(evento: SensorEvent) { trySend(converter(evento, precisao)) }
            override fun onAccuracyChanged(sensor: Sensor, nova: Int) { precisao = nova }
        }
        gerente.registerListener(ouvinte, sensor, ritmo)
        awaitClose { gerente.unregisterListener(ouvinte) }
    }.conflate()
}

/** Posição pelo GPS do aparelho, sem serviço do Google nem internet. Fica só na memória. */
class Localizacao(private val contexto: Context) {
    private val gerente = contexto.getSystemService(LocationManager::class.java)

    data class Posicao(
        val lugar: Lugar, val altitude: Double?, val erro: Float, val instante: Long, /** m/s e graus, só quando em movimento. */ val velocidade: Float = 0f, val rumo: Float? = null,
        private val lidaEm: Long = SystemClock.elapsedRealtimeNanos(),
    ) {
        /** Segundos desde a leitura: ela demora um pouco para chegar ao app, e cada fonte demora um tanto. */
        val idade get() = ((SystemClock.elapsedRealtimeNanos() - lidaEm) / 1e9).coerceAtLeast(0.0)
    }

    fun permitida() = PERMISSOES.any { contexto.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Falso quando a localização está desligada nos ajustes rápidos do Android. */
    fun ligada() = LocationManagerCompat.isLocationEnabled(gerente)

    /** Começa pela última posição conhecida e melhora conforme os satélites respondem. [ritmo]: milissegundos entre uma leitura e outra; espaçar poupa bateria. */
    @SuppressLint("MissingPermission") // Conferida em [permitida], na primeira linha.
    fun acompanhar(ritmo: Long = 1_000): Flow<Posicao> = callbackFlow {
        if (!permitida()) { close(); return@callbackFlow }
        var melhor: Location? = null
        fun receber(nova: Location) {
            val atual = melhor
            val velha = atual == null || nova.elapsedRealtimeNanos - atual.elapsedRealtimeNanos > 20_000_000_000
            if (velha || nova.accuracy <= atual.accuracy * 1.5f) { melhor = nova; trySend(nova.posicao()) }
        }
        val ouvinte = LocationListenerCompat { receber(it) }
        val fontes = gerente.allProviders.filter { it != LocationManager.PASSIVE_PROVIDER }
        fontes.forEach { fonte ->
            try {
                gerente.getLastKnownLocation(fonte)?.let(::receber)
                gerente.requestLocationUpdates(fonte, ritmo, 0f, ouvinte, Looper.getMainLooper())
            } catch (_: SecurityException) {
                // Só a posição aproximada foi permitida: as outras fontes respondem.
            }
        }
        awaitClose { gerente.removeUpdates(ouvinte) }
    }.conflate()

    private fun Location.posicao() = Posicao(Lugar(latitude, longitude), altitude.takeIf { hasAltitude() }, accuracy, time, if (hasSpeed()) speed else 0f, bearing.takeIf { hasBearing() }, elapsedRealtimeNanos)

    companion object {
        val PERMISSOES = arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)

        /** Diferença entre o norte da bússola e o norte verdadeiro, pelo modelo magnético que vem no Android. */
        fun declinacao(posicao: Posicao): Float = GeomagneticField(
            posicao.lugar.latitude.toFloat(), posicao.lugar.longitude.toFloat(), (posicao.altitude ?: 0.0).toFloat(), System.currentTimeMillis(),
        ).declination
    }
}
