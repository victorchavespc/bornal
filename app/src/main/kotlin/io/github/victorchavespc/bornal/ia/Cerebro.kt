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

/** Um pedido à IA. Cada um começa do zero: nada de uma pergunta passa para a outra. [foto] em JPEG. */
class Tarefa(val regras: String, val pedido: String, val foto: ByteArray? = null, val limite: Int = 700)

/** O modelo carregado na memória. */
interface Cerebro : AutoCloseable {
    /** Os pedaços do texto, conforme a IA escreve. Cancelar a coleta para a IA. */
    fun responder(tarefa: Tarefa): Flow<String>
}

/** Do mais rápido ao mais garantido. */
enum class Modo { PLACA_COM_RASCUNHO, PLACA, PROCESSADOR }

/** Demora até uns 10 segundos e lança exceção se o aparelho não dá conta. */
fun interface LigaCerebro { fun ligar(modelo: File, modo: Modo, comFoto: Boolean): Cerebro }

/** A IA do aparelho pela biblioteca LiteRT-LM. Nada sai do celular. */
class CerebroLiteRt private constructor(private val motor: Engine) : Cerebro {
    override fun responder(tarefa: Tarefa): Flow<String> = flow {
        val conversa = motor.createConversation(
            // Sempre a palavra mais provável: a mesma pergunta dá a mesma resposta que passou na avaliação.
            ConversationConfig(systemInstruction = Contents.of(tarefa.regras), samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1), maxOutputToken = tarefa.limite),
        )
        val pedacos = Channel<String>(Channel.UNLIMITED)
        val acabou = CompletableDeferred<Unit>()
        try {
            val conteudo = tarefa.foto?.let { Contents.of(Content.ImageBytes(it), Content.Text(tarefa.pedido)) } ?: Contents.of(tarefa.pedido)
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
        fun ligador(contexto: Context) = LigaCerebro { modelo, modo, comFoto ->
            val memoria = File(RascunhosDaIa.pasta(contexto), RascunhosDaIa.nome(modelo)).apply { mkdirs() }
            fun motor() = if (modo == Modo.PROCESSADOR) Backend.CPU() else Backend.GPU()
            val config = EngineConfig(
                modelPath = modelo.path, backend = motor(), visionBackend = if (comFoto) motor() else null, maxNumTokens = PedidoDaIa.TOKENS, cacheDir = memoria.path,
                speculativeDecodingConfig = SpeculativeDecodingConfig(mode = if (modo == Modo.PLACA_COM_RASCUNHO) SpeculativeDecodingMode.ON else SpeculativeDecodingMode.OFF),
            )
            CerebroLiteRt(Engine(config).apply { initialize() })
        }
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
