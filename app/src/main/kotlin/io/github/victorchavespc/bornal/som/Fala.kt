package io.github.victorchavespc.bornal.som

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Locucao
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** O ritmo da leitura, que a pessoa escolhe em Ajustes. */
enum class Ritmo(val velocidade: Float, @param:StringRes val nome: Int) { DEVAGAR(0.82f, R.string.voz_devagar), NORMAL(1f, R.string.voz_normal), RAPIDO(1.2f, R.string.voz_rapido) }

/**
 * Leitura em voz alta, sem internet. O que está no pacote de voz natural toca de lá; o resto, e tudo quando a pessoa
 * escolheu outra voz ou não baixou o pacote, sai pela voz do aparelho.
 */
class Fala(private val contexto: Context, private val ajustes: Ajustes, private val escopo: CoroutineScope, private val natural: StateFlow<VozNatural.Estado>) {
    enum class Estado { PREPARANDO, PRONTA, SEM_VOZ }

    private val _estado = MutableStateFlow(Estado.PREPARANDO)
    val estado: StateFlow<Estado> = _estado
    private val _falando = MutableStateFlow(false)
    val falando: StateFlow<Boolean> = _falando

    private val volume = Volume(contexto)
    private val principal = Handler(Looper.getMainLooper())
    private var motor: TextToSpeech? = null
    private var pendente: String? = null
    private val gravacao = Gravacao { _falando.value = false; volume.devolver() }
    private var espera: Job? = null
    /** Fim do que está sendo dito agora: os trechos anteriores não encerram a fala. */
    @Volatile private var ultimo = ""
    private var vez = 0

    /** Liga o motor de voz só quando alguém precisa: ele leva até um segundo para acordar. */
    fun preparar() { if (motor == null) ligar(escolhida()?.first?.takeIf(::temMotor) ?: if (temMotor(GOOGLE)) GOOGLE else null) }

    /** O motor e a voz que a pessoa escolheu de ouvido. */
    private fun escolhida(): Pair<String, String>? = ajustes.vozEscolhida?.let { it.substringBefore('|') to it.substringAfter('|') }

    /** Voz ou ritmo mudou: vale já na próxima fala. */
    fun recomecar() = desligar()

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

    /** A navegação chama de outra linha de execução; o tocador e o motor de voz são só da principal. */
    private fun naPrincipal(fazer: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) fazer() else principal.post(fazer) }

    fun falar(texto: String) = naPrincipal {
        espera?.cancel()
        // Logo ao abrir o app, a pasta ainda está sendo lida: um instante de espera evita começar com uma voz e seguir com outra.
        if (ajustes.vozEscolhida == null && natural.value == VozNatural.Estado.Procurando) {
            preparar()
            espera = escopo.launch(Dispatchers.Main) { withTimeoutOrNull(ESPERA) { natural.first { it != VozNatural.Estado.Procurando } }; ler(texto) }
        } else ler(texto)
    }

    private fun ler(texto: String) {
        if (tocarGravada(Locucao.de(texto))) return
        gravacao.calar()
        preparar()
        if (_estado.value == Estado.PREPARANDO) { pendente = texto; return }
        if (_estado.value == Estado.SEM_VOZ) return
        dizer(Locucao.de(texto), 0.7f)
    }

    private fun tocarGravada(trechos: List<Locucao.Trecho>): Boolean {
        val voz = natural.value as? VozNatural.Estado.Pronta
        if (voz == null || ajustes.vozEscolhida != null || voz.lista.sons(trechos) == null) return false
        pendente = null
        motor?.stop()
        volume.subir(0.7f)
        if (!gravacao.tocar(voz, trechos, ajustes.ritmoDaVoz.velocidade)) { volume.devolver(); return false }
        _falando.value = true
        return true
    }

    /** Cada frase é um pedido, com silêncio entre elas: de uma vez só, a voz emenda tudo sem respirar. */
    private fun dizer(trechos: List<Locucao.Trecho>, parteDoVolume: Float) {
        val motor = motor ?: return
        if (trechos.isEmpty()) return calar()
        val esta = ++vez
        ultimo = "$esta.${trechos.lastIndex}"
        volume.subir(parteDoVolume)
        motor.setSpeechRate(ajustes.ritmoDaVoz.velocidade)
        trechos.forEachIndexed { i, trecho ->
            motor.speak(trecho.texto, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$esta.$i")
            if (trecho.pausa > 0) motor.playSilentUtterance(trecho.pausa.toLong(), TextToSpeech.QUEUE_ADD, "$esta.$i.pausa")
        }
    }

    /** Fala em outro idioma, para as frases de emergência. Devolve falso se o aparelho não tem essa voz sem internet. */
    fun falarEm(idioma: Locale, texto: String): Boolean {
        if (_estado.value == Estado.PREPARANDO) return false
        if (!escolherVoz(idioma)) { escolherVoz(PORTUGUES); return false }
        gravacao.calar()
        dizer(listOf(Locucao.Trecho(texto, 0)), 0.9f)
        escolherVoz(PORTUGUES)
        return true
    }

    fun calar() = naPrincipal {
        pendente = null
        espera?.cancel()
        gravacao.calar()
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
        val vozes = motor?.noIdioma(idioma).orEmpty()
        val melhor = vozes.firstOrNull { idioma == PORTUGUES && it.name == escolhida()?.second } ?: vozes.firstOrNull()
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
        private const val ESPERA = 700L
        internal const val GOOGLE = "com.google.android.tts"
        val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR")
    }
}
