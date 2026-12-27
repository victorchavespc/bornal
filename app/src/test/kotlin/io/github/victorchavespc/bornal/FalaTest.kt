package io.github.victorchavespc.bornal

import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.som.Fala
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class FalaTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val fala = Fala(contexto)
    private val motor get() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
    private fun voz(nome: String, idioma: String, qualidade: Int, rede: Boolean = false) = Voice(nome, Locale.forLanguageTag(idioma), qualidade, Voice.LATENCY_NORMAL, rede, emptySet())
    private fun responder(resultado: Int = TextToSpeech.SUCCESS) { shadowOf(Looper.getMainLooper()).idle(); motor.onInitListener.onInit(resultado); shadowOf(Looper.getMainLooper()).idle() }

    private fun instalar(pacote: String) = shadowOf(contexto.packageManager).run {
        val servico = ComponentName(pacote, "$pacote.Servico")
        addServiceIfNotPresent(servico); addIntentFilterForService(servico, IntentFilter(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE))
    }

    @After fun limpar() = ShadowTextToSpeech.reset()

    @Test fun falaFrasePorFraseComTelefoneDitoPorExtenso() {
        ShadowTextToSpeech.addVoice(voz("simples", "pt-BR", Voice.QUALITY_LOW)); ShadowTextToSpeech.addVoice(voz("boa", "pt-BR", Voice.QUALITY_HIGH))
        ShadowTextToSpeech.addVoice(voz("nuvem", "pt-BR", Voice.QUALITY_VERY_HIGH, rede = true)); ShadowTextToSpeech.addVoice(voz("fora", "en-US", Voice.QUALITY_VERY_HIGH))
        fala.falar("1. Deite a pessoa. Ligue 192."); responder()
        assertEquals("boa", motor.currentVoice.name)
        assertEquals(listOf("Passo 1. Deite a pessoa.", "Ligue um nove dois."), motor.spokenTextList)
        assertFalse(fala.falando.value)
    }

    /** O motor do Google vem primeiro; sem voz em português nele, vale o do aparelho. */
    @Test fun escolheOMotorEVoltaAoDoAparelho() {
        instalar("com.google.android.tts"); fala.preparar()
        val primeiro = ShadowTextToSpeech.getLastTextToSpeechInstance()
        responder()
        assertEquals(false, primeiro === ShadowTextToSpeech.getLastTextToSpeechInstance())
        ShadowTextToSpeech.addVoice(voz("do aparelho", "pt-BR", Voice.QUALITY_NORMAL)); responder()
        assertEquals(Fala.Estado.PRONTA, fala.estado.value)
    }

    @Test fun semVozEmPortuguesDizQueNaoTem() {
        fala.falar("Oi"); responder(TextToSpeech.ERROR)
        assertEquals(Fala.Estado.SEM_VOZ, fala.estado.value)
    }
}
