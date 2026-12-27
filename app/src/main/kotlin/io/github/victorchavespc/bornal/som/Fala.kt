package io.github.victorchavespc.bornal.som

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import io.github.victorchavespc.bornal.nucleo.Locucao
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
    private val principal = Handler(Looper.getMainLooper())
    private var motor: TextToSpeech? = null
    private var pendente: String? = null
    /** Fim do que está sendo dito agora: os trechos anteriores não encerram a fala. */
    @Volatile private var ultimo = ""
    private var vez = 0

    /** Liga o motor de voz só quando alguém precisa: ele leva até um segundo para acordar. */
    fun preparar() { if (motor == null) ligar(if (temMotor(GOOGLE)) GOOGLE else null) }

    /** [pacote] nulo: o motor que o aparelho usa. O do Google vem primeiro porque a voz dele em português soa mais natural que a dos fabricantes. */
    private fun ligar(pacote: String?) {
        lateinit var novo: TextToSpeech
        // Motor que nem abre responde ainda dentro do construtor: a resposta espera a vez, com [motor] já no lugar.
        novo = TextToSpeech(contexto.applicationContext, { resultado -> principal.post { if (motor === novo) ligou(novo, resultado == TextToSpeech.SUCCESS, pacote) } }, pacote)
        motor = novo
    }

    private fun ligou(novo: TextToSpeech, abriu: Boolean, pacote: String?) {
        val pronta = abriu && escolherVoz(PORTUGUES)
        if (!pronta && pacote != null) { novo.shutdown(); return ligar(null) }
        novo.setAudioAttributes(Volume.ATRIBUTOS)
        novo.setOnUtteranceProgressListener(Ouvinte())
        _estado.value = if (pronta) Estado.PRONTA else Estado.SEM_VOZ
        pendente?.let { if (pronta) falar(it) }
        pendente = null
    }

    private fun temMotor(pacote: String) = contexto.packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0).any { it.serviceInfo.packageName == pacote }

    fun falar(texto: String) {
        preparar()
        if (_estado.value == Estado.PREPARANDO) { pendente = texto; return }
        if (_estado.value == Estado.SEM_VOZ) return
        dizer(Locucao.de(texto), 0.7f)
    }

    /** Cada frase é um pedido, com silêncio entre elas: de uma vez só, a voz emenda tudo sem respirar. */
    private fun dizer(trechos: List<Locucao.Trecho>, parteDoVolume: Float) {
        val motor = motor ?: return
        if (trechos.isEmpty()) return calar()
        val esta = ++vez
        ultimo = "$esta.${trechos.lastIndex}"
        volume.subir(parteDoVolume)
        trechos.forEachIndexed { i, trecho ->
            motor.speak(trecho.texto, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$esta.$i")
            if (trecho.pausa > 0) motor.playSilentUtterance(trecho.pausa.toLong(), TextToSpeech.QUEUE_ADD, "$esta.$i.pausa")
        }
    }

    /** Fala em outro idioma, para as frases de emergência. Devolve falso se o aparelho não tem essa voz sem internet. */
    fun falarEm(idioma: Locale, texto: String): Boolean {
        if (_estado.value == Estado.PREPARANDO) return false
        if (!escolherVoz(idioma)) { escolherVoz(PORTUGUES); return false }
        dizer(listOf(Locucao.Trecho(texto, 0)), 0.9f)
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
        override fun onStart(id: String) { if (id.daVez()) _falando.value = true }
        override fun onDone(id: String) = fim(id)
        override fun onStop(id: String, interrompida: Boolean) { if (id.daVez()) _falando.value = false }
        override fun onError(id: String, codigo: Int) = fim(id)
        @Deprecated("Exigido pela classe do Android") override fun onError(id: String) = fim(id)
        private fun String.daVez() = substringBefore('.') == ultimo.substringBefore('.')
        private fun fim(id: String) { if (id == ultimo) { _falando.value = false; volume.devolver() } }
    }

    companion object {
        private const val GOOGLE = "com.google.android.tts"
        val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR")
    }
}
