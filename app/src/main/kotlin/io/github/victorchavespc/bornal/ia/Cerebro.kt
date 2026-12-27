package io.github.victorchavespc.bornal.ia

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import io.github.victorchavespc.bornal.nucleo.PedidoDaIa
import io.github.victorchavespc.bornal.BuildConfig
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Um pedido à IA. Cada um começa do zero: nada de uma pergunta passa para a outra. [foto] em JPEG, [som] em WAV. */
class Tarefa(val regras: String, val pedido: String, val foto: ByteArray? = null, val limite: Int = 700, val som: ByteArray? = null)

/** O modelo carregado na memória. */
interface Cerebro : AutoCloseable {
    /** Entende fala gravada. */
    val ouve: Boolean get() = false
    /** Os pedaços do texto, conforme a IA escreve. Cancelar a coleta para a IA. */
    fun responder(tarefa: Tarefa): Flow<String>
}

/** Do mais rápido ao mais garantido. */
enum class Modo { PLACA_COM_RASCUNHO, PLACA, PROCESSADOR }

/** Demora até uns 10 segundos e lança exceção se o aparelho não dá conta. */
fun interface LigaCerebro { fun ligar(modelo: File, modo: Modo, comFoto: Boolean, comSom: Boolean): Cerebro }

/** A IA do aparelho pela biblioteca LiteRT-LM. Nada sai do celular. */
class CerebroLiteRt private constructor(private val motor: Engine, override val ouve: Boolean) : Cerebro {
    override fun responder(tarefa: Tarefa): Flow<String> = flow {
        val conversa = motor.createConversation(
            // Sempre a palavra mais provável: a mesma pergunta dá a mesma resposta que passou na avaliação.
            ConversationConfig(systemInstruction = tarefa.regras.takeIf(String::isNotEmpty)?.let { Contents.of(it) }, samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1), maxOutputToken = tarefa.limite),
        )
        val pedacos = Channel<String>(Channel.UNLIMITED)
        val acabou = CompletableDeferred<Unit>()
        try {
            val conteudo = Contents.of(listOfNotNull(tarefa.foto?.let { Content.ImageBytes(it) }, tarefa.som?.let { Content.AudioBytes(it) }, Content.Text(tarefa.pedido)))
            conversa.sendMessageStream(conteudo, object : MessageCallback {
                override fun onMessage(message: Message) { pedacos.trySend(message.toString()) }
                override fun onDone() { pedacos.close(); acabou.complete(Unit) }
                override fun onError(throwable: Throwable) { pedacos.close(FalhaDaIa(throwable)); acabou.complete(Unit) }
            })
            for (pedaco in pedacos) emit(pedaco)
        } finally {
            withContext(NonCancellable) {
                // O código nativo não pode perder a conversa no meio de uma palavra: primeiro ele para, depois ela fecha.
                if (!acabou.isCompleted) { conversa.cancelProcess(); acabou.await() }
                conversa.close()
            }
        }
    }.flowOn(Dispatchers.IO)

    override fun close() = motor.close()

    companion object {
        /** Os rascunhos da compilação para a placa de vídeo ficam na área interna, que o Android limpa quando precisa. */
        fun ligador(contexto: Context) = LigaCerebro { modelo, modo, comFoto, comSom ->
            val memoria = File(RascunhosDaIa.pasta(contexto), RascunhosDaIa.nome(modelo)).apply { mkdirs() }
            fun motor() = if (modo == Modo.PROCESSADOR) Backend.CPU() else Backend.GPU()
            // Pedir ouvido a um modelo que não tem derruba qualquer pergunta. A parte do som só vai para a memória quando a pessoa fala, e sempre no processador.
            val ouve = comSom && temOuvido(modelo)
            val config = EngineConfig(
                modelPath = modelo.path, backend = motor(), visionBackend = if (comFoto) motor() else null, audioBackend = if (ouve) Backend.CPU() else null, maxNumTokens = PedidoDaIa.TOKENS, cacheDir = memoria.path,
                speculativeDecodingConfig = SpeculativeDecodingConfig(mode = if (modo == Modo.PLACA_COM_RASCUNHO) SpeculativeDecodingMode.ON else SpeculativeDecodingMode.OFF),
            )
            CerebroLiteRt(Engine(config).apply { initialize() }, ouve)
        }

        /** O começo do arquivo lista as partes do modelo. */
        fun temOuvido(modelo: File): Boolean = modelo.inputStream().use { it.readNBytes(LISTA_DE_PARTES) }.toString(Charsets.ISO_8859_1).contains(PARTE_DO_SOM)
        private const val LISTA_DE_PARTES = 64 shl 10
        private const val PARTE_DO_SOM = "tf_lite_audio_encoder"
    }
}

/**
 * O que o motor prepara de cada modelo para a placa de vídeo. Cada um tem a própria pasta, com nome tirado do arquivo e da versão
 * do motor: trocado qualquer um dos dois, o preparo antigo não serve mais, e a limpeza o apaga.
 */
object RascunhosDaIa {
    fun pasta(contexto: Context) = File(contexto.cacheDir, "ia")
    fun nome(modelo: File) = UUID.nameUUIDFromBytes("${modelo.name}|${modelo.length()}|${modelo.lastModified()}|${BuildConfig.MOTOR_DA_IA}".toByteArray()).toString()
}

class FalhaDaIa(causa: Throwable) : java.io.IOException("A IA parou", causa)
