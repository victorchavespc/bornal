package io.github.victorchavespc.bornal.som

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import io.github.victorchavespc.bornal.nucleo.Comando

/** Ouve "próximo", "voltar" e "repetir" com o reconhecimento do próprio aparelho. Nada sai do celular. */
@RequiresApi(Build.VERSION_CODES.S)
class Escuta(private val contexto: Context, private val aoOuvir: (Comando) -> Unit, private val aoFalhar: () -> Unit) {
    private val espera = Handler(Looper.getMainLooper())
    private var ouvinte: SpeechRecognizer? = null
    private var ligada = false
    private var falhas = 0

    fun ligar() {
        if (ligada) return
        ligada = true
        falhas = 0
        ouvir()
    }

    fun desligar() {
        ligada = false
        espera.removeCallbacksAndMessages(null)
        ouvinte?.destroy()
        ouvinte = null
    }

    private fun ouvir() {
        if (!ligada) return
        ouvinte?.destroy()
        ouvinte = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto).apply {
            setRecognitionListener(Respostas())
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
            )
        }
    }

    private fun recomecar(demora: Long) {
        espera.removeCallbacksAndMessages(null)
        espera.postDelayed(::ouvir, demora)
    }

    private inner class Respostas : RecognitionListener {
        private var atendido = false

        private fun conferir(dados: Bundle?): Boolean {
            if (atendido || !ligada) return atendido
            val comando = dados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().firstNotNullOfOrNull(Comando::de) ?: return false
            atendido = true
            aoOuvir(comando)
            // Recomeça do zero, para a mesma palavra não valer duas vezes.
            recomecar(400)
            return true
        }

        override fun onPartialResults(dados: Bundle?) { falhas = 0; conferir(dados) }
        override fun onResults(dados: Bundle?) { falhas = 0; if (!conferir(dados)) recomecar(100) }

        override fun onError(erro: Int) {
            if (!ligada || atendido) return
            when (erro) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> recomecar(200)
                // Ocupado ou recém-destruído: tenta de novo, mas não para sempre.
                else -> if (++falhas > 4 || erro == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { desligar(); aoFalhar() } else recomecar(600)
            }
        }

        override fun onReadyForSpeech(dados: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(volume: Float) = Unit
        override fun onBufferReceived(trecho: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(tipo: Int, dados: Bundle?) = Unit
    }
}

/** Verdadeiro quando o aparelho reconhece fala sem mandar nada para a internet. */
fun podeEscutarSemInternet(contexto: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(contexto)
