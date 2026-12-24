package io.github.victorchavespc.bornal.som

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlin.math.roundToInt

/** Som de socorro não pode sair baixo: sobe o volume de mídia enquanto toca e devolve como estava. */
class Volume(contexto: Context) {
    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(ATRIBUTOS).build()
    private var anterior: Int? = null
    private var posto = 0

    @Synchronized
    fun subir(parte: Float) {
        audio.requestAudioFocus(foco)
        if (anterior != null) return
        val atual = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val desejado = (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * parte).roundToInt()
        if (atual >= desejado) return
        anterior = atual
        posto = desejado
        mudar(desejado)
    }

    @Synchronized
    fun devolver() {
        audio.abandonAudioFocusRequest(foco)
        // Se a pessoa mexeu no volume no meio do caminho, vale a escolha dela.
        anterior?.let { if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == posto) mudar(it) }
        anterior = null
    }

    /** O modo Não perturbe de alguns aparelhos proíbe mudar o volume; o som sai mesmo assim, no volume que estiver. */
    private fun mudar(valor: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, valor, 0)
        } catch (_: SecurityException) {
            anterior = null
        }
    }

    companion object {
        val ATRIBUTOS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    }
}
