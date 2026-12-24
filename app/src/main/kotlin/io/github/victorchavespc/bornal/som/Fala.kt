package io.github.victorchavespc.bornal.som

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Leitura em voz alta com a voz do próprio aparelho, só com vozes que funcionam sem internet. */
class Fala(private val contexto: Context) {
    enum class Estado { PREPARANDO, PRONTA, SEM_VOZ }

    private val _estado = MutableStateFlow(Estado.PREPARANDO)
    val estado: StateFlow<Estado> = _estado
    private val _falando = MutableStateFlow(false)
    val falando: StateFlow<Boolean> = _falando

    private val volume = Volume(contexto)
    private var motor: TextToSpeech? = null
    private var pendente: String? = null

    /** Liga o motor de voz só quando alguém precisa: ele leva até um segundo para acordar. */
    fun preparar() {
        if (motor != null) return
        motor = TextToSpeech(contexto.applicationContext) { resultado ->
            val pronta = resultado == TextToSpeech.SUCCESS && escolherVoz(PORTUGUES)
            motor?.setAudioAttributes(Volume.ATRIBUTOS)
            motor?.setOnUtteranceProgressListener(Ouvinte())
            _estado.value = if (pronta) Estado.PRONTA else Estado.SEM_VOZ
            pendente?.let { if (pronta) falar(it) }
            pendente = null
        }
    }

    fun falar(texto: String) {
        preparar()
        if (_estado.value == Estado.PREPARANDO) { pendente = texto; return }
        if (_estado.value == Estado.SEM_VOZ) return
        volume.subir(0.7f)
        motor?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, texto.hashCode().toString())
    }

    /** Fala em outro idioma, para as frases de emergência. Devolve falso se o aparelho não tem essa voz sem internet. */
    fun falarEm(idioma: Locale, texto: String): Boolean {
        if (_estado.value == Estado.PREPARANDO) return false
        if (!escolherVoz(idioma)) { escolherVoz(PORTUGUES); return false }
        volume.subir(0.9f)
        motor?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, texto.hashCode().toString())
        escolherVoz(PORTUGUES)
        return true
    }

    fun calar() {
        pendente = null
        motor?.stop()
        _falando.value = false
        volume.devolver()
    }

    fun desligar() {
        calar()
        motor?.shutdown()
        motor = null
        _estado.value = Estado.PREPARANDO
    }

    private fun escolherVoz(idioma: Locale): Boolean {
        val vozes = runCatching { motor?.voices }.getOrNull().orEmpty().filter { voz ->
            voz.locale.language == idioma.language && !voz.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voz.features
        }
        val melhor = vozes.maxWithOrNull(compareBy<Voice> { idioma.country.isEmpty() || it.locale.country == idioma.country }.thenBy { it.quality })
        return melhor != null && motor?.setVoice(melhor) == TextToSpeech.SUCCESS
    }

    private inner class Ouvinte : UtteranceProgressListener() {
        override fun onStart(id: String) { _falando.value = true }
        override fun onDone(id: String) = fim()
        override fun onStop(id: String, interrompida: Boolean) { _falando.value = false }
        override fun onError(id: String, codigo: Int) = fim()
        @Deprecated("Exigido pela classe do Android") override fun onError(id: String) = fim()
        private fun fim() { _falando.value = false; volume.devolver() }
    }

    companion object {
        val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR")
    }
}
