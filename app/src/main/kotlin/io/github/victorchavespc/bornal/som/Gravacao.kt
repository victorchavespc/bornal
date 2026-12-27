package io.github.victorchavespc.bornal.som

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.victorchavespc.bornal.nucleo.Locucao
import io.github.victorchavespc.bornal.nucleo.VozGravada
import java.io.FileInputStream
import java.io.IOException

/** Toca em fila as frases de um pacote de voz. A seguinte fica pronta enquanto a atual toca, para a pausa ser a do texto e não a do aparelho. */
class Gravacao(private val aoAcabar: () -> Unit) {
    private val principal = Handler(Looper.getMainLooper())
    private var arquivo: FileInputStream? = null
    private var fila: List<Pair<VozGravada.Som, Int>> = emptyList()
    private var velocidade = 1f
    private var atual: MediaPlayer? = null
    private var seguinte: MediaPlayer? = null
    /** Aumenta a cada fala: aviso atrasado da anterior não mexe na nova. */
    private var vez = 0

    /** Falso se falta alguma frase ou se o som não abre: quem chama usa a voz do aparelho. */
    fun tocar(voz: VozNatural.Estado.Pronta, trechos: List<Locucao.Trecho>, velocidade: Float): Boolean {
        calar()
        fila = voz.lista.sons(trechos) ?: return false
        this.velocidade = velocidade
        try { arquivo = FileInputStream(voz.arquivo) } catch (erro: IOException) { Log.w(MARCA, "Pacote de voz sumiu", erro); return false }
        atual = preparar(0) ?: run { calar(); return false }
        comecar(0, vez)
        return true
    }

    fun calar() {
        vez++
        principal.removeCallbacksAndMessages(null)
        atual?.release(); atual = null
        seguinte?.release(); seguinte = null
        arquivo?.close(); arquivo = null
    }

    private fun preparar(i: Int): MediaPlayer? {
        val som = fila[i].first
        val novo = MediaPlayer()
        val falha: Exception = try {
            novo.setAudioAttributes(ATRIBUTOS)
            novo.setDataSource((arquivo ?: throw IOException("Fechado")).fd, som.comeco, som.tamanho.toLong())
            novo.prepare()
            return novo
        } catch (erro: IOException) { erro } catch (erro: RuntimeException) { erro }
        Log.w(MARCA, "Frase que não toca", falha)
        novo.release()
        return null
    }

    private fun comecar(i: Int, daVez: Int) {
        val som = atual ?: return
        som.setOnCompletionListener { if (daVez == vez) acabou(i, daVez) }
        som.setOnErrorListener { _, o, extra -> Log.w(MARCA, "Parou no meio: $o $extra"); if (daVez == vez) parar(); true }
        if (velocidade != 1f) som.playbackParams = PlaybackParams().setSpeed(velocidade).setPitch(1f)
        som.start()
        if (i < fila.lastIndex) principal.post { if (daVez == vez) seguinte = preparar(i + 1) }
    }

    private fun acabou(i: Int, daVez: Int) {
        atual?.release(); atual = null
        if (i == fila.lastIndex) return parar()
        principal.postDelayed({
            if (daVez == vez) {
                atual = seguinte ?: preparar(i + 1); seguinte = null
                if (atual == null) parar() else comecar(i + 1, daVez)
            }
        }, fila[i].second.toLong())
    }

    private fun parar() { calar(); aoAcabar() }

    private companion object {
        const val MARCA = "BornalVoz"
        val ATRIBUTOS: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    }
}
