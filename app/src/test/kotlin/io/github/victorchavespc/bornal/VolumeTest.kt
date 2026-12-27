package io.github.victorchavespc.bornal

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.som.Volume
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class VolumeTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val volume = Volume(contexto)
    private var agora: Int
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set(valor) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, valor, 0)
    private val alto = Math.round(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * 0.7f)

    @Test fun sobeParaFalarEDevolve() {
        agora = 2
        repeat(3) { volume.subir(0.7f); assertEquals(alto, agora); volume.devolver(); assertEquals(2, agora) }
    }

    /** A pessoa abaixa no meio da leitura: o passo seguinte não aumenta de novo. */
    @Test fun respeitaQuemAbaixaDuranteALeitura() {
        agora = 2
        volume.subir(0.7f); agora = 4; volume.devolver()
        assertEquals(4, agora)
        repeat(2) { volume.subir(0.7f); assertEquals(4, agora); volume.devolver(); assertEquals(4, agora) }
    }

    @Test fun respeitaQuemMudaEntreUmPassoEOutro() {
        agora = 5
        volume.subir(0.7f); volume.devolver(); agora = 3
        volume.subir(0.7f); assertEquals(3, agora); volume.devolver()
        assertEquals(3, agora)
    }

    /** Quem tinha o volume alto e abaixou também é respeitado. */
    @Test fun respeitaQuemAbaixaDoAlto() {
        agora = alto + 1
        volume.subir(0.7f); volume.devolver(); agora = 1
        volume.subir(0.7f); assertEquals(1, agora)
    }

    /** Horas depois, o celular calado não deixa mudo o socorro. */
    @Test fun outraHoraVoltaAoVolumeDeSocorro() {
        agora = 2
        volume.subir(0.7f); agora = 4; volume.devolver()
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + Volume.ESQUECE + 1_000)
        volume.subir(0.7f); assertEquals(alto, agora); volume.devolver(); assertEquals(4, agora)
    }
}
