package io.github.victorchavespc.bornal.som

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.victorchavespc.bornal.nucleo.Transcricao

/** Quem escreve o que a pessoa fala: o reconhecimento do aparelho ou a IA do Bornal. */
interface QuemEscreve {
    /** [antes]: o que já está escrito, para continuar dali. */
    fun comecar(idioma: String = "pt-BR", antes: String = "")
    /** A pessoa acabou de falar: escreve o que falta e termina. */
    fun parar()
    /** Larga tudo, sem entregar nada. */
    fun desligar()
}

/**
 * Escreve o que a pessoa fala, com o reconhecimento do próprio aparelho. Nada sai do celular.
 * Pausa para pensar não encerra: o reconhecimento recomeça sozinho e os pedaços se juntam, até a pessoa parar ou ficar calada por muito tempo.
 */
class Ditado @RequiresApi(Build.VERSION_CODES.S) constructor(private val contexto: Context, private val ouvinte: Ouvinte) : QuemEscreve {
    enum class Estado { PREPARANDO, OUVINDO, TERMINANDO }
    enum class Motivo { NAO_OUVI, SEM_IDIOMA, FALHOU }

    interface Ouvinte {
        /** Só em [Estado.OUVINDO] o microfone já está aberto. */
        fun mudou(estado: Estado) = Unit
        fun ouviu(texto: String) = Unit
        /** Força do som, de 0 a 1. */
        fun som(forca: Float) = Unit
        /** Acabou, com tudo o que foi dito. [pelaPessoa]: foi ela que mandou parar. */
        fun terminou(texto: String, pelaPessoa: Boolean) = Unit
        fun falhou(motivo: Motivo) = Unit
    }

    private val relogio = Handler(Looper.getMainLooper())
    private var motor: SpeechRecognizer? = null
    private var fala = Transcricao()
    private var idioma = ""
    private var parando = false
    private var caladas = 0
    private var falhas = 0

    override fun comecar(idioma: String, antes: String) {
        desligar()
        this.idioma = idioma
        fala = Transcricao(antes)
        parando = false; caladas = 0; falhas = 0
        ouvinte.mudou(Estado.PREPARANDO)
        ouvir()
    }

    /** Acabou de falar. O fim da última palavra ainda está sendo escrito: espera por ele, mas não para sempre. */
    override fun parar() {
        val atual = motor ?: return
        if (parando) return
        parando = true
        ouvinte.mudou(Estado.TERMINANDO)
        atual.stopListening()
        relogio.removeCallbacksAndMessages(null)
        relogio.postDelayed(::encerrar, ESPERA_DO_FIM)
    }

    override fun desligar() {
        relogio.removeCallbacksAndMessages(null)
        motor?.destroy()
        motor = null
    }

    @SuppressLint("NewApi", "InlinedApi") // Só se cria um [Ditado] do Android 12 em diante, e pedido que o aparelho não conhece ele ignora.
    private fun ouvir() {
        val atual = motor ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto).also { motor = it; it.setRecognitionListener(Respostas(it)) }
        atual.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
                // Um pedaço atrás do outro, sem fechar o microfone entre as frases. O aparelho que não sabe fazer isso ignora, e o app recomeça por ele.
                .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCIO)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCIO),
        )
    }

    /** O reconhecimento parou por conta dele. Se a pessoa ainda não terminou, abre de novo. */
    private fun seguir(demora: Long, novo: Boolean = false) {
        if (parando || caladas >= MUITO_SILENCIO) return encerrar()
        if (novo) { motor?.destroy(); motor = null }
        relogio.removeCallbacksAndMessages(null)
        relogio.postDelayed(::ouvir, demora)
    }

    private fun encerrar() {
        val pelaPessoa = parando
        desligar()
        fala.firmar()
        if (fala.firme.isEmpty()) ouvinte.falhou(Motivo.NAO_OUVI) else ouvinte.terminou(fala.firme, pelaPessoa)
    }

    /** [dono]: o que chega de um reconhecimento já trocado não vale mais. */
    private inner class Respostas(private val dono: SpeechRecognizer) : RecognitionListener {
        private val vale get() = motor === dono
        private fun texto(dados: Bundle?) = dados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

        private fun firmar(dados: Bundle?) {
            val antes = fala.firme
            fala.firmar(texto(dados))
            if (fala.firme != antes) { caladas = 0; falhas = 0; ouvinte.ouviu(fala.texto) }
        }

        override fun onReadyForSpeech(dados: Bundle?) { if (vale && !parando) ouvinte.mudou(Estado.OUVINDO) }
        override fun onRmsChanged(decibeis: Float) { if (vale) ouvinte.som(((decibeis + 2f) / 12f).coerceIn(0f, 1f)) }
        override fun onPartialResults(dados: Bundle?) { if (vale && texto(dados).isNotEmpty()) { fala.ouvir(texto(dados)); caladas = 0; falhas = 0; ouvinte.ouviu(fala.texto) } }
        override fun onSegmentResults(dados: Bundle) { if (vale) firmar(dados) }
        override fun onEndOfSegmentedSession() { if (vale) { firmar(null); caladas++; seguir(0) } }
        override fun onResults(dados: Bundle?) { if (vale) { val antes = fala.firme; firmar(dados); if (fala.firme == antes) caladas++; seguir(0) } }

        override fun onError(erro: Int) {
            if (!vale) return
            firmar(null)
            when (erro) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { caladas++; seguir(0) }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> desistir(Motivo.SEM_IDIOMA)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> desistir(Motivo.FALHOU)
                // Ocupado, desligado pelo sistema ou recém-aberto: tenta de novo com outro, mas não para sempre.
                else -> {
                    Log.w(MARCA, "Reconhecimento de voz: erro $erro")
                    if (++falhas > TENTATIVAS) { if (fala.firme.isEmpty()) desistir(Motivo.FALHOU) else encerrar() } else seguir(DESCANSO, novo = true)
                }
            }
        }

        private fun desistir(motivo: Motivo) { desligar(); ouvinte.falhou(motivo) }
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(trecho: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(tipo: Int, dados: Bundle?) = Unit
    }

    companion object {
        /** Quanto uma pausa pode durar sem o aparelho dar a frase por encerrada. */
        const val SILENCIO = 4_000
        /** Vezes seguidas sem ouvir nada: a pessoa já terminou. */
        const val MUITO_SILENCIO = 2
        const val ESPERA_DO_FIM = 2_500L
        private const val TENTATIVAS = 3
        private const val DESCANSO = 400L
        private const val MARCA = "Ditado"
    }
}
