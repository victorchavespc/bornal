package io.github.victorchavespc.bornal.som

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import io.github.victorchavespc.bornal.nucleo.Sons
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * Toca amostras calculadas, uma vez ou em repetição sem emenda. O ritmo é o do relógio de som do aparelho,
 * que não atrasa quando o processador está ocupado ou a tela apaga.
 */
class Tocador(contexto: Context) {
    private val volume = Volume(contexto)
    @Volatile private var atual: Sessao? = null

    val tocando: Boolean get() = atual != null

    /** Milissegundos já ouvidos desde o começo. */
    fun tempo(): Long = atual?.tempo() ?: 0

    fun tocar(amostras: ShortArray, repetir: Boolean, parteDoVolume: Float = 1f, aoTerminar: () -> Unit = {}) {
        parar()
        if (amostras.isEmpty()) return aoTerminar()
        volume.subir(parteDoVolume)
        atual = Sessao(amostras, repetir, aoTerminar)
    }

    fun parar() {
        val sessao = atual ?: return
        atual = null
        sessao.ativa = false
        volume.devolver()
    }

    private inner class Sessao(amostras: ShortArray, repetir: Boolean, aoTerminar: () -> Unit) {
        @Volatile var ativa = true
        private var solta = false
        private var ultimo = -1L
        private var parado = 0
        private val faixa: AudioTrack = AudioTrack.Builder()
            .setAudioAttributes(Volume.ATRIBUTOS)
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(Sons.TAXA).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(Sons.TAXA, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), Sons.TAXA / 2))
            .build()

        init {
            thread(name = "som", priority = Thread.MAX_PRIORITY) {
                try {
                    faixa.play()
                    do {
                        var i = 0
                        while (ativa && i < amostras.size) {
                            val escritas = faixa.write(amostras, i, min(BLOCO, amostras.size - i))
                            if (escritas < 0) { ativa = false; break }
                            i += escritas
                        }
                    } while (repetir && ativa)
                    if (ativa) {
                        faixa.stop()
                        // stop() deixa tocar o que já foi entregue; espera o fim antes de soltar.
                        while (ativa && quadros() < amostras.size) if (!esperar()) break
                    } else {
                        faixa.pause()
                    }
                } finally {
                    synchronized(this) { faixa.release(); solta = true }
                    if (ativa && atual === this) { parar(); aoTerminar() }
                }
            }
        }

        /** Falso se o aparelho parou de avançar, para nunca ficar preso aqui. */
        private fun esperar(): Boolean {
            Thread.sleep(20)
            val agora = quadros()
            parado = if (agora == ultimo) parado + 1 else 0
            ultimo = agora
            return parado < 25
        }

        private fun quadros(): Long = synchronized(this) { if (solta) 0 else faixa.playbackHeadPosition.toLong() and 0xFFFFFFFFL }

        fun tempo(): Long = quadros() * 1000 / Sons.TAXA
    }

    private companion object {
        const val BLOCO = 2_048
    }
}
