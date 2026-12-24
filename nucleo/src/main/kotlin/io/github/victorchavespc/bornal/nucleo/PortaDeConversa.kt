package io.github.victorchavespc.bornal.nucleo

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Collections
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Espera outros Bornais na rede local. Como no Farol, [aceita] recusa quem bate por um endereço que não é de rede local. */
class PortaDeConversa(private val aceita: (nosso: InetAddress) -> Boolean, private val atender: (Socket) -> Unit) {
    private var porta: ServerSocket? = null
    private var fila: ThreadPoolExecutor? = null
    private val abertas = Collections.synchronizedSet(HashSet<Socket>())

    /** Abre a primeira porta livre e devolve qual foi. */
    @Synchronized fun ligar(portas: Iterable<Int>): Int {
        check(porta == null)
        var ultima: IOException? = null
        for (numero in portas) {
            val nova = ServerSocket()
            try {
                nova.reuseAddress = true
                nova.bind(InetSocketAddress(numero), 20)
            } catch (erro: IOException) {
                nova.close(); ultima = erro
                continue
            }
            val trabalhadores = ThreadPoolExecutor(0, MAIS_CONEXOES, 20, TimeUnit.SECONDS, SynchronousQueue()) { Thread(it, "conversa").apply { isDaemon = true } }
            porta = nova; fila = trabalhadores
            Thread({ receber(nova, trabalhadores) }, "conversa-porta").apply { isDaemon = true; start() }
            return nova.localPort
        }
        throw ultima ?: IOException("Sem porta livre")
    }

    @Synchronized fun desligar() {
        porta?.close(); porta = null
        fila?.shutdownNow(); fila = null
        synchronized(abertas) { abertas.toList() }.forEach { runCatching { it.close() } }
    }

    private fun receber(porta: ServerSocket, trabalhadores: ThreadPoolExecutor) {
        while (!porta.isClosed) {
            val tomada = try {
                porta.accept()
            } catch (_: SocketException) {
                if (porta.isClosed) return
                Thread.sleep(200)
                continue
            }
            abertas += tomada
            try {
                trabalhadores.execute { usar(tomada) }
            } catch (_: RejectedExecutionException) {
                fechar(tomada)
            }
        }
    }

    private fun usar(tomada: Socket) {
        try {
            if (!tomada.inetAddress.ehVizinho() || !aceita(tomada.localAddress)) return
            tomada.soTimeout = ESPERA
            tomada.tcpNoDelay = true
            atender(tomada)
        } catch (_: IOException) {
            // Quem anda sai do alcance a toda hora: o próximo encontro continua.
        } finally {
            fechar(tomada)
        }
    }

    private fun fechar(tomada: Socket) {
        abertas -= tomada
        runCatching { tomada.close() }
    }

    companion object {
        val PORTAS = 8091..8096
        const val ESPERA = 15_000
        private const val MAIS_CONEXOES = 12
    }
}
