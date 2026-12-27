package io.github.victorchavespc.bornal.som

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import kotlin.math.roundToInt

/** Som de socorro não pode sair baixo: sobe o volume de mídia enquanto toca e devolve como estava. Mas quem manda é a pessoa: se ela mexer no volume, o app para de subir. A escolha vale até [ESQUECE] sem som. */
class Volume(contexto: Context) {
    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(ATRIBUTOS).build()
    private var anterior: Int? = null
    private var posto = 0
    /** O volume que o app viu ou deixou por último. Outro valor na vez seguinte: foi a pessoa que mudou. */
    private var ultimo: Int? = null
    private var escolhido: Int? = null

    private var visto = 0L

    @Synchronized
    fun subir(parte: Float) {
        audio.requestAudioFocus(foco)
        if (anterior != null) return
        val atual = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (SystemClock.elapsedRealtime() - visto > ESQUECE) { ultimo = null; escolhido = null }
        visto = SystemClock.elapsedRealtime()
        if (ultimo != null && atual != ultimo) escolhido = atual
        ultimo = atual
        if (atual == escolhido) return
        val desejado = (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * parte).roundToInt()
        if (atual >= desejado) return
        anterior = atual
        posto = desejado
        mudar(desejado)
    }

    @Synchronized
    fun devolver() {
        audio.abandonAudioFocusRequest(foco)
        visto = SystemClock.elapsedRealtime()
        val antes = anterior ?: return
        anterior = null
        val agora = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (agora == posto) { ultimo = antes; mudar(antes) } else { ultimo = agora; escolhido = agora }
    }

    /** O modo Não perturbe de alguns aparelhos proíbe mudar o volume; o som sai mesmo assim, no volume que estiver. */
    private fun mudar(valor: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, valor, 0)
        } catch (_: SecurityException) {
            anterior = null
            ultimo = null
        }
    }

    companion object {
        /** Um celular calado de madrugada não pode deixar mudo o socorro da manhã. */
        const val ESQUECE = 10 * 60_000L
        val ATRIBUTOS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    }
}
