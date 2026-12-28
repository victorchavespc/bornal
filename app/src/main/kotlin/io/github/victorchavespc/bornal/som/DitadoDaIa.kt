package io.github.victorchavespc.bornal.som

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import io.github.victorchavespc.bornal.ia.Tarefa
import io.github.victorchavespc.bornal.nucleo.CorteDeFala
import io.github.victorchavespc.bornal.nucleo.FalaEscrita
import io.github.victorchavespc.bornal.nucleo.Transcricao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** De onde vem o som. Trocado nos testes. */
interface FonteDeSom : AutoCloseable {
    /** Espera um quadro inteiro. Falso quando o microfone parou. */
    suspend fun ler(quadro: ShortArray): Boolean
}

/** O microfone do celular. O som passa só pela memória: nada é gravado em arquivo. */
class MicrofoneDoCelular : FonteDeSom {
    @SuppressLint("MissingPermission") // Quem abre já conferiu a permissão.
    private val gravador = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, CorteDeFala.TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(AudioRecord.getMinBufferSize(CorteDeFala.TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), CorteDeFala.TAXA * 2),
    ).also {
        if (it.state != AudioRecord.STATE_INITIALIZED) { it.release(); error("O microfone não abriu") }
        it.startRecording()
        if (it.recordingState != AudioRecord.RECORDSTATE_RECORDING) { it.release(); error("O microfone está ocupado") }
    }

    override suspend fun ler(quadro: ShortArray): Boolean {
        var lidas = 0
        while (lidas < quadro.size) { val n = gravador.read(quadro, lidas, quadro.size - lidas); if (n <= 0) return false; lidas += n }
        return true
    }

    override fun close() { runCatching { gravador.stop() }; gravador.release() }
}

/**
 * Ditado escrito pela IA que já está no celular. O microfone fica aberto do começo ao fim, então pausa nenhuma perde palavra;
 * a cada pausa a IA escreve tudo o que foi dito até ali, e o texto se corrige sozinho conforme a frase se completa.
 */
class DitadoDaIa(
    private val escopo: CoroutineScope, private val ouvinte: Ditado.Ouvinte, private val responder: (Tarefa) -> Flow<String>,
    private val leitura: CoroutineDispatcher = Dispatchers.IO, private val abrir: () -> FonteDeSom = ::MicrofoneDoCelular,
) : QuemEscreve {
    /** [fecha]: não vem mais nada depois neste bloco, e o próximo texto continua dele. */
    private class Bloco(val som: ShortArray, val milesimos: Int, val fecha: Boolean)

    private var trabalho: Job? = null
    @Volatile private var parando = false

    override fun comecar(idioma: String, antes: String) {
        desligar()
        parando = false
        ouvinte.mudou(Ditado.Estado.PREPARANDO)
        trabalho = escopo.launch {
            val fala = Transcricao(antes)
            try {
                coroutineScope {
                    val blocos = Channel<Bloco>(Channel.UNLIMITED)
                    launch { try { gravar(blocos) } finally { blocos.close() } }
                    escrever(blocos, fala, FalaEscrita.pedido(idioma))
                }
            } catch (saiu: CancellationException) {
                // Quem fechou a tela não espera resposta. Mas se foi a IA que saiu da memória, a pessoa precisa saber.
                currentCoroutineContext().ensureActive()
                return@launch falhar(saiu)
            } catch (erro: Exception) {
                return@launch falhar(erro)
            }
            trabalho = null
            if (fala.firme.isEmpty() || fala.firme == antes.trim()) ouvinte.falhou(Ditado.Motivo.NAO_OUVI) else ouvinte.terminou(fala.firme, parando)
        }
    }

    private fun falhar(erro: Exception) {
        Log.w(MARCA, "Ditado pela IA", erro)
        trabalho = null
        ouvinte.falhou(Ditado.Motivo.FALHOU)
    }

    private suspend fun gravar(blocos: Channel<Bloco>) = withContext(leitura) {
        val corte = CorteDeFala()
        abrir().use { fonte ->
            val quadro = ShortArray(CorteDeFala.QUADRO)
            var quadros = 0
            var escrito = 0
            fun mandar(fecha: Boolean) { val som = corte.som(); if (som.isNotEmpty()) blocos.trySend(Bloco(som, corte.duracao, fecha)); escrito = corte.comVoz }
            while (!parando) {
                currentCoroutineContext().ensureActive()
                check(fonte.ler(quadro)) { "O microfone parou" }
                val fato = corte.ouvir(quadro.copyOf())
                if (quadros++ == 0) escopo.launch { if (!parando) ouvinte.mudou(Ditado.Estado.OUVINDO) }
                if (quadros % 3 == 0) { val forca = corte.forca; escopo.launch { ouvinte.som(forca) } }
                when (fato) {
                    CorteDeFala.Fato.PAUSA -> mandar(fecha = false)
                    CorteDeFala.Fato.CHEIO -> { mandar(fecha = true); corte.novoBloco(); escrito = 0 }
                    CorteDeFala.Fato.NADA -> Unit
                }
                if (corte.calada >= if (corte.falou) CALOU_MS else NAO_FALOU_MS) break
            }
            // O que foi dito depois da última pausa ainda não foi escrito.
            if (corte.comVoz > escrito) mandar(fecha = true)
        }
        escopo.launch { if (trabalho?.isActive == true) ouvinte.mudou(Ditado.Estado.TERMINANDO) }
        Unit
    }

    private suspend fun escrever(blocos: Channel<Bloco>, fala: Transcricao, pedido: String) {
        for (primeiro in blocos) {
            // Se a pessoa falou mais enquanto a IA escrevia, o pedaço antigo já está dentro do novo.
            var bloco = primeiro
            while (!bloco.fecha) bloco = blocos.tryReceive().getOrNull() ?: break
            val escrito = StringBuilder()
            responder(Tarefa("", pedido, som = CorteDeFala.wav(bloco.som), limite = FalaEscrita.limite(bloco.milesimos))).collect { escrito.append(it) }
            val texto = FalaEscrita.conferir(escrito.toString(), bloco.milesimos)
            if (texto == null) Log.i(MARCA, "A IA não entendeu ${bloco.milesimos} ms de fala")
            if (bloco.fecha) fala.firmar(texto.orEmpty()) else fala.ouvir(texto.orEmpty())
            ouvinte.ouviu(fala.texto)
        }
        fala.firmar()
    }

    override fun parar() { if (trabalho?.isActive == true && !parando) { parando = true; ouvinte.mudou(Ditado.Estado.TERMINANDO) } }

    override fun desligar() { trabalho?.cancel(); trabalho = null }

    private companion object {
        const val MARCA = "Ditado"
        /** Calada por tanto tempo, a pessoa já terminou. */
        const val CALOU_MS = 5_000
        const val NAO_FALOU_MS = 8_000
    }
}
