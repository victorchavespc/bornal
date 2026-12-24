package io.github.victorchavespc.bornal.nucleo

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** [caminho] vem como foi escrito no pedido, ainda codificado. */
class Pedido(val metodo: String, val caminho: String, val consulta: Map<String, String>, val formulario: Map<String, String>, val de: InetAddress)

/** O que devolver. Com [abrir] a partir de um ponto e [tamanho] conhecido, quem baixa pode continuar de onde parou. */
class Entrega(val codigo: Int, val tipo: String, val tamanho: Long, val cabecalhos: Map<String, String> = emptyMap(), val continua: Boolean = false, val abrir: (desde: Long) -> InputStream) {
    companion object {
        fun texto(tipo: String, conteudo: String, codigo: Int = 200, cabecalhos: Map<String, String> = emptyMap()) =
            conteudo.toByteArray().let { bytes -> Entrega(codigo, tipo, bytes.size.toLong(), cabecalhos) { bytes.inputStream() } }

        fun desvio(para: String) = texto("text/plain", "", 303, mapOf("Location" to para))
    }
}

/**
 * Servidor HTTP pequeno, para o Farol e a cópia entre aparelhos.
 * [aceita] decide, pelo endereço deste aparelho em que o visitante bateu, se a rede é local: nada é servido pela rede do celular.
 */
class Servidor(private val aceita: (nosso: InetAddress) -> Boolean, private val responder: (Pedido) -> Entrega) {
    private var porta: ServerSocket? = null
    private val abertas = Collections.synchronizedSet(HashSet<Socket>())
    private var fila: ThreadPoolExecutor? = null
    private var escuta: Thread? = null

    /** Abre a primeira porta livre da lista e devolve qual foi. */
    fun ligar(portas: Iterable<Int>): Int {
        check(porta == null)
        var ultima: IOException? = null
        for (numero in portas) {
            val nova = ServerSocket()
            try {
                nova.reuseAddress = true
                nova.bind(InetSocketAddress(numero), 50)
            } catch (erro: IOException) {
                nova.close(); ultima = erro
                continue
            }
            val conta = AtomicInteger()
            val trabalhadores = ThreadPoolExecutor(0, MAIS_CONEXOES, 20, TimeUnit.SECONDS, SynchronousQueue()) { Thread(it, "farol-${conta.incrementAndGet()}").apply { isDaemon = true } }
            porta = nova; fila = trabalhadores
            escuta = Thread({ receber(nova, trabalhadores) }, "farol-porta").apply { isDaemon = true; start() }
            return nova.localPort
        }
        throw ultima ?: IOException("Sem porta livre")
    }

    fun desligar() {
        porta?.close(); porta = null
        // O sistema só solta a porta quando quem estava à espera nela sai: até lá ainda entraria gente.
        escuta?.join(2_000); escuta = null
        fila?.shutdownNow(); fila = null
        synchronized(abertas) { abertas.toList() }.forEach { runCatching { it.close() } }
    }

    private fun receber(porta: ServerSocket, trabalhadores: ThreadPoolExecutor) {
        while (!porta.isClosed) {
            val tomada = try {
                porta.accept()
            } catch (_: SocketException) {
                if (porta.isClosed) return
                // Falha passageira, como falta de descritores: espera um pouco em vez de girar em falso.
                Thread.sleep(200)
                continue
            }
            abertas += tomada
            try {
                trabalhadores.execute { atender(tomada) }
            } catch (_: RejectedExecutionException) {
                fechar(tomada)
            }
        }
    }

    private fun atender(tomada: Socket) {
        try {
            if (!tomada.inetAddress.ehVizinho() || !aceita(tomada.localAddress)) return
            tomada.soTimeout = ESPERA
            tomada.tcpNoDelay = true
            val entrada = BufferedInputStream(tomada.getInputStream())
            val saida = BufferedOutputStream(tomada.getOutputStream(), 1 shl 16)
            while (conversar(entrada, saida, tomada.inetAddress)) saida.flush()
            saida.flush()
        } catch (_: IOException) {
            // Quem visita fecha a página no meio a toda hora.
        } finally {
            fechar(tomada)
        }
    }

    private fun fechar(tomada: Socket) {
        abertas -= tomada
        runCatching { tomada.close() }
    }

    /** Um pedido e sua resposta. Devolve se a conexão continua aberta. */
    private fun conversar(entrada: InputStream, saida: OutputStream, de: InetAddress): Boolean {
        val primeira = entrada.lerLinha() ?: return false
        val partes = primeira.split(' ')
        if (partes.size != 3 || !partes[2].startsWith("HTTP/1.")) return recusar(saida, 400)
        val (metodo, alvo, versao) = partes
        val cabecalhos = entrada.lerCabecalhos()
        // Uma página da internet não pode usar o navegador do visitante para ler o Farol por um nome emprestado.
        if (!ENDERECO_NUMERICO.matches(cabecalhos["host"].orEmpty())) return recusar(saida, 403)
        if (metodo !in setOf("GET", "HEAD", "POST")) return recusar(saida, 405)
        if (!alvo.startsWith("/")) return recusar(saida, 400)
        if ("transfer-encoding" in cabecalhos) return recusar(saida, 411)
        val tamanho = cabecalhos["content-length"]?.let { it.toLongOrNull()?.takeIf { n -> n >= 0 } ?: return recusar(saida, 400) } ?: 0
        if (tamanho > MAIOR_CORPO) return recusar(saida, 413)
        // Formulário enviado por outra página, de outro endereço: ninguém escreve no mural sem querer.
        val origem = cabecalhos["origin"]
        if (metodo == "POST" && origem != null && origem != "null" && origem != "http://${cabecalhos["host"]}") return recusar(saida, 403)
        val corpo = ByteArray(tamanho.toInt()).also { destino -> var lidos = 0; while (lidos < destino.size) { val n = entrada.read(destino, lidos, destino.size - lidos); if (n < 0) return false; lidos += n } }
        val continua = versao == "HTTP/1.1" && !cabecalhos["connection"].orEmpty().contains("close", ignoreCase = true)
        val entrega = try {
            responder(Pedido(metodo, alvo.substringBefore('?'), campos(alvo.substringAfter('?', "")), campos(corpo.toString(Charsets.UTF_8)), de))
        } catch (_: SecurityException) {
            Entrega.texto("text/plain", "", 404)
        } catch (_: IOException) {
            Entrega.texto("text/plain", "", 404)
        }
        enviar(saida, entrega, cabecalhos["range"], metodo == "HEAD", continua)
        return continua
    }

    private fun enviar(saida: OutputStream, entrega: Entrega, pedida: String?, soCabecalho: Boolean, continua: Boolean) {
        val faixa = if (entrega.continua && entrega.codigo == 200 && pedida != null) FAIXA.matchEntire(pedida) else null
        val desde = faixa?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val ate = faixa?.groupValues?.get(2)?.toLongOrNull()?.coerceAtMost(entrega.tamanho - 1) ?: (entrega.tamanho - 1)
        if (faixa != null && (desde >= entrega.tamanho || ate < desde)) {
            cabecalho(saida, 416, mapOf("Content-Range" to "bytes */${entrega.tamanho}", "Content-Length" to "0"), continua)
            return
        }
        val quantos = ate - desde + 1
        val campos = linkedMapOf("Content-Type" to entrega.tipo, "Content-Length" to "$quantos")
        if (entrega.continua) campos["Accept-Ranges"] = "bytes"
        if (faixa != null) campos["Content-Range"] = "bytes $desde-$ate/${entrega.tamanho}"
        campos += entrega.cabecalhos
        // Abre antes de prometer: se falhar, o visitante recebe erro, e não um arquivo cortado.
        val conteudo = if (soCabecalho || quantos == 0L) null else entrega.abrir(desde)
        cabecalho(saida, if (faixa != null) 206 else entrega.codigo, campos, continua)
        conteudo?.use { fonte ->
            val bloco = ByteArray(1 shl 16)
            var falta = quantos
            while (falta > 0) {
                val lidos = fonte.read(bloco, 0, minOf(bloco.size.toLong(), falta).toInt())
                if (lidos < 0) throw IOException("O arquivo encolheu")
                saida.write(bloco, 0, lidos)
                falta -= lidos
            }
        }
    }

    private fun cabecalho(saida: OutputStream, codigo: Int, campos: Map<String, String>, continua: Boolean) {
        val texto = buildString {
            append("HTTP/1.1 $codigo ${MOTIVOS[codigo] ?: "OK"}\r\n")
            (PADRAO + campos).forEach { (nome, valor) -> append("$nome: ${valor.filter { it >= ' ' }}\r\n") }
            append("Connection: ${if (continua) "keep-alive" else "close"}\r\n\r\n")
        }
        saida.write(texto.toByteArray(Charsets.ISO_8859_1))
    }

    private fun recusar(saida: OutputStream, codigo: Int): Boolean {
        cabecalho(saida, codigo, mapOf("Content-Length" to "0"), false)
        return false
    }

    companion object {
        private const val ESPERA = 15_000
        private const val MAIS_CONEXOES = 64
        private const val MAIOR_CORPO = 64L shl 10
        private val FAIXA = Regex("bytes=(\\d{1,18})-(\\d{0,18})")
        private val ENDERECO_NUMERICO = Regex("(?:\\d{1,3}(?:\\.\\d{1,3}){3}|localhost)(?::\\d{1,5})?")
        private val PADRAO = mapOf("X-Content-Type-Options" to "nosniff", "Referrer-Policy" to "no-referrer", "Cache-Control" to "no-cache", "X-Frame-Options" to "SAMEORIGIN")
        private val MOTIVOS = mapOf(200 to "OK", 206 to "Partial Content", 303 to "See Other", 400 to "Bad Request", 403 to "Forbidden", 404 to "Not Found", 405 to "Method Not Allowed", 411 to "Length Required", 413 to "Content Too Large", 416 to "Range Not Satisfiable", 429 to "Too Many Requests")

        /** nome=valor&nome=valor. Campo malformado é ignorado. */
        fun campos(texto: String): Map<String, String> = texto.split('&').filter { it.isNotEmpty() }.take(20).mapNotNull { campo ->
            runCatching { URLDecoder.decode(campo.substringBefore('='), "UTF-8") to URLDecoder.decode(campo.substringAfter('=', ""), "UTF-8") }.getOrNull()
        }.toMap()
    }
}
