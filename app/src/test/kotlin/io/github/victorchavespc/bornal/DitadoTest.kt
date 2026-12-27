package io.github.victorchavespc.bornal

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.som.Ditado
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

/** O ditado com um reconhecimento de mentira, que faz o que o do aparelho faz: para a cada pausa, engasga e às vezes falha. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class DitadoTest {
    private val fatos = mutableListOf<String>()
    private var texto = ""
    private val ditado = Ditado(ApplicationProvider.getApplicationContext<Context>(), object : Ditado.Ouvinte {
        override fun mudou(estado: Ditado.Estado) { fatos += estado.name }
        override fun ouviu(texto: String) { this@DitadoTest.texto = texto }
        override fun terminou(texto: String, pelaPessoa: Boolean) { this@DitadoTest.texto = texto; fatos += if (pelaPessoa) "PAROU" else "CALOU" }
        override fun falhou(motivo: Ditado.Motivo) { fatos += motivo.name }
    })
    private val aparelho: ShadowSpeechRecognizer get() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    private fun palavras(texto: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(texto)) }
    private fun andar(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Before fun comecar() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        ditado.comecar(); andar()
    }

    /** Antes de o microfone abrir, a tela não pode mandar falar: era aí que se perdiam as primeiras palavras. */
    @Test fun soMandaFalarComOMicrofoneAberto() {
        assertEquals(listOf("PREPARANDO"), fatos)
        aparelho.triggerOnReadyForSpeech(Bundle())
        assertEquals(listOf("PREPARANDO", "OUVINDO"), fatos)
    }

    @Test fun pausaNaoEncerraNemEnvia() {
        aparelho.triggerOnReadyForSpeech(Bundle())
        aparelho.triggerOnPartialResults(palavras("quanta água"))
        aparelho.triggerOnResults(palavras("quanta água guardar")); andar()
        assertEquals("Quanta água guardar", texto)
        aparelho.triggerOnReadyForSpeech(Bundle())
        aparelho.triggerOnPartialResults(palavras("para quatro pessoas"))
        assertEquals("Quanta água guardar para quatro pessoas", texto)
        assertTrue("$fatos", "CALOU" !in fatos && "PAROU" !in fatos)
        ditado.parar(); aparelho.triggerOnResults(palavras("para quatro pessoas"))
        assertEquals("Quanta água guardar para quatro pessoas", texto)
        assertEquals(listOf("TERMINANDO", "PAROU"), fatos.takeLast(2))
    }

    /** O aparelho que sabe ouvir em pedaços não fecha o microfone entre as frases. */
    @Test fun pedacosSeguidos() {
        assertEquals(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, aparelho.lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION))
        aparelho.triggerOnSegmentResults(palavras("a luz acabou.")); aparelho.triggerOnSegmentResults(palavras("o que faço com a comida"))
        assertEquals("A luz acabou. O que faço com a comida", texto)
    }

    @Test fun muitoSilencioEncerraSozinho() {
        aparelho.triggerOnPartialResults(palavras("como achar o sul"))
        aparelho.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH); andar()
        assertTrue("$fatos", "CALOU" !in fatos)
        aparelho.triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT); andar()
        assertEquals("CALOU", fatos.last()); assertEquals("Como achar o sul", texto)
    }

    @Test fun semOuvirNadaAvisa() {
        repeat(Ditado.MUITO_SILENCIO) { aparelho.triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT); andar() }
        assertEquals("NAO_OUVI", fatos.last())
    }

    /** Falha passageira no meio da frase: o que já foi dito fica, e o app tenta de novo com outro reconhecimento. */
    @Test fun falhaPassageiraNaoPerdeOTexto() {
        val primeiro = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        aparelho.triggerOnPartialResults(palavras("tem cheiro de gás"))
        aparelho.triggerOnError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY); andar(1_000)
        assertTrue(ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== primeiro)
        aparelho.triggerOnPartialResults(palavras("na cozinha"))
        assertEquals("Tem cheiro de gás na cozinha", texto)
    }

    @Test fun falhaRepetidaDesiste() {
        repeat(5) { if ("FALHOU" !in fatos) { aparelho.triggerOnError(SpeechRecognizer.ERROR_CLIENT); andar(1_000) } }
        assertEquals("FALHOU", fatos.last())
    }

    /** O aparelho que não responde ao "parar" não deixa a tela presa. */
    @Test fun pararNaoEsperaParaSempre() {
        aparelho.triggerOnPartialResults(palavras("quero saber")); ditado.parar()
        andar(Ditado.ESPERA_DO_FIM + 100)
        assertEquals("PAROU", fatos.last()); assertEquals("Quero saber", texto)
    }

    @Test fun faltaOIdioma() {
        aparelho.triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        assertEquals("SEM_IDIOMA", fatos.last())
    }
}
