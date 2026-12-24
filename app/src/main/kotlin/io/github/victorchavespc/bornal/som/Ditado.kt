package io.github.victorchavespc.bornal.som

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi

/** Escreve o que a pessoa fala, uma frase por vez, com o reconhecimento do próprio aparelho. Nada sai do celular. */
@RequiresApi(Build.VERSION_CODES.S)
class Ditado(private val contexto: Context, private val aoOuvir: (texto: String, pronto: Boolean) -> Unit, private val aoFalhar: (Motivo) -> Unit) {
    enum class Motivo { NAO_OUVI, SEM_IDIOMA, FALHOU }

    private var ouvinte: SpeechRecognizer? = null

    fun comecar(idioma: String = "pt-BR") {
        desligar()
        ouvinte = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto).apply {
            setRecognitionListener(Respostas())
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
            )
        }
    }

    /** Acabou de falar: aproveita o que já foi ouvido. */
    fun parar() { ouvinte?.stopListening() }

    fun desligar() { ouvinte?.destroy(); ouvinte = null }

    private inner class Respostas : RecognitionListener {
        private var parcial = ""
        private fun texto(dados: Bundle?) = dados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

        override fun onPartialResults(dados: Bundle?) { texto(dados).let { if (it.isNotEmpty()) { parcial = it; aoOuvir(it, false) } } }
        override fun onResults(dados: Bundle?) { val final = texto(dados).ifEmpty { parcial }; desligar(); if (final.isEmpty()) aoFalhar(Motivo.NAO_OUVI) else aoOuvir(final, true) }
        override fun onError(erro: Int) {
            desligar()
            aoFalhar(
                when (erro) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Motivo.NAO_OUVI
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> Motivo.SEM_IDIOMA
                    else -> Motivo.FALHOU
                },
            )
        }

        override fun onReadyForSpeech(dados: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(volume: Float) = Unit
        override fun onBufferReceived(trecho: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(tipo: Int, dados: Bundle?) = Unit
    }
}
