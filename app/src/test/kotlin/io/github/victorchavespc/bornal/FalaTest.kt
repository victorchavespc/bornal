package io.github.victorchavespc.bornal

import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.nucleo.BytesDeArquivo
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.som.Ritmo
import io.github.victorchavespc.bornal.som.VozNatural
import io.github.victorchavespc.bornal.som.VozesDoAparelho
import java.io.File
import java.io.FileInputStream
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = android.app.Application::class)
class FalaTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val ajustes = Ajustes(contexto)
    private val escopo = CoroutineScope(Dispatchers.Unconfined)
    private val natural = MutableStateFlow<VozNatural.Estado>(VozNatural.Estado.Ausente)
    private val fala = Fala(contexto, ajustes, escopo, natural)
    private fun passar(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Um pacote de voz com estas frases, cada uma com 1 segundo de som. */
    private fun gravar(vararg frases: String): VozNatural.Estado {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(1_000, 0) }
        val arquivo = File(contexto.cacheDir, "v.voz").apply { writeBytes(VozGravada.montar(frases.withIndex().associate { (i, f) -> f to ByteArray(10 + i) })) }
        return VozNatural.Estado.Pronta(arquivo, BytesDeArquivo(FileInputStream(arquivo).channel).use(VozGravada::abrir))
    }
    private val motor get() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
    private fun voz(nome: String, idioma: String, qualidade: Int, rede: Boolean = false) = Voice(nome, Locale.forLanguageTag(idioma), qualidade, Voice.LATENCY_NORMAL, rede, emptySet())
    private fun responder(resultado: Int = TextToSpeech.SUCCESS) { shadowOf(Looper.getMainLooper()).idle(); motor.onInitListener.onInit(resultado); shadowOf(Looper.getMainLooper()).idle() }

    private fun instalar(pacote: String) = shadowOf(contexto.packageManager).run {
        val servico = ComponentName(pacote, "$pacote.Servico")
        addServiceIfNotPresent(servico); addIntentFilterForService(servico, IntentFilter(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE))
    }

    @After fun limpar() { ShadowTextToSpeech.reset(); escopo.cancel() }

    /** Com tudo gravado, o motor do Android nem liga: a primeira frase, a pausa e a segunda. */
    @Test fun tocaAGravacaoQuandoTemTodasAsFrases() {
        natural.value = gravar("Passo 1. Deite a pessoa.", "Ligue um nove dois.")
        fala.falar("1. Deite a pessoa. Ligue 192.")
        assertTrue(fala.falando.value); assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance())
        passar(1_050); assertTrue(fala.falando.value)
        passar(1_000); assertTrue(fala.falando.value)
        passar(400); assertFalse(fala.falando.value)
    }

    @Test fun calarParaAGravacaoNoMeio() {
        natural.value = gravar("Passo 1. Deite a pessoa.", "Ligue um nove dois.")
        fala.falar("1. Deite a pessoa. Ligue 192."); passar(1_100); fala.calar()
        assertFalse(fala.falando.value); passar(5_000); assertFalse(fala.falando.value)
    }

    /** Falta uma frase: o texto inteiro vai para a voz do aparelho, sem trocar de voz no meio. */
    @Test fun semUmaFraseAVozEhADoAparelho() {
        natural.value = gravar("Passo 1. Deite a pessoa.")
        ShadowTextToSpeech.addVoice(voz("boa", "pt-BR", Voice.QUALITY_HIGH))
        fala.falar("1. Deite a pessoa. Ligue 192."); responder()
        assertEquals(listOf("Passo 1. Deite a pessoa.", "Ligue um nove dois."), motor.spokenTextList)
    }

    @Test fun quemEscolheuOutraVozOuveEla() {
        natural.value = gravar("Oi"); ajustes.vozEscolhida = "m|boa"
        ShadowTextToSpeech.addVoice(voz("boa", "pt-BR", Voice.QUALITY_HIGH))
        fala.falar("Oi"); responder()
        assertEquals(listOf("Oi"), motor.spokenTextList)
    }

    /** Recém-aberto, o app ainda lê a pasta: espera um instante pela gravação, mas não para sempre. */
    @Test fun esperaAPastaSoUmInstante() {
        ShadowTextToSpeech.addVoice(voz("boa", "pt-BR", Voice.QUALITY_HIGH))
        natural.value = VozNatural.Estado.Procurando
        fala.falar("Oi"); responder(); assertEquals(emptyList<String>(), motor.spokenTextList)
        natural.value = gravar("Oi"); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(fala.falando.value); assertEquals(emptyList<String>(), motor.spokenTextList)
        fala.calar(); natural.value = VozNatural.Estado.Procurando
        fala.falar("Oi"); passar(800)
        assertEquals(listOf("Oi"), motor.spokenTextList)
    }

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

    /** A voz escolhida de ouvido ganha da que o Android diz ser melhor, e o ritmo vale para ela. */
    @Test fun usaAVozEORitmoEscolhidos() {
        ShadowTextToSpeech.addVoice(voz("clara", "pt-BR", Voice.QUALITY_NORMAL)); ShadowTextToSpeech.addVoice(voz("boa", "pt-BR", Voice.QUALITY_HIGH))
        ajustes.vozEscolhida = "com.outro.motor|clara"; ajustes.ritmoDaVoz = Ritmo.DEVAGAR
        fala.falar("Oi"); responder()
        assertEquals("clara", motor.currentVoice.name); assertEquals(listOf("Oi"), motor.spokenTextList)
        ajustes.vozEscolhida = "com.outro.motor|sumiu"; fala.recomecar(); fala.falar("Oi"); responder()
        assertEquals("boa", motor.currentVoice.name)
    }

    @Test fun listaSoVozesBrasileirasQueFalamSemInternet() = runBlocking {
        instalar("com.google.android.tts")
        listOf(voz("simples", "pt-BR", Voice.QUALITY_LOW), voz("boa", "pt-BR", Voice.QUALITY_HIGH), voz("nuvem", "pt-BR", Voice.QUALITY_VERY_HIGH, rede = true), voz("lisboa", "pt-PT", Voice.QUALITY_VERY_HIGH), voz("fora", "en-US", Voice.QUALITY_HIGH)).forEach(ShadowTextToSpeech::addVoice)
        val lista = async(Dispatchers.Default) { VozesDoAparelho(contexto).listar() }
        while (!lista.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).onInitListener?.onInit(TextToSpeech.SUCCESS) }; delay(5) }
        assertEquals(listOf("com.google.android.tts|boa", "com.google.android.tts|simples"), lista.await().map { it.codigo })
    }

    @Test fun semVozEmPortuguesDizQueNaoTem() {
        fala.falar("Oi"); responder(TextToSpeech.ERROR)
        assertEquals(Fala.Estado.SEM_VOZ, fala.estado.value)
    }
}
