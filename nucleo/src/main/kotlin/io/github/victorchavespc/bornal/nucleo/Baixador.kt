package io.github.victorchavespc.bornal.nucleo

import java.io.IOException

enum class FalhaDeDownload { SEM_ESPACO, NAO_CONFERE, NAO_EXISTE, INSEGURO }

/** Falha que tentar de novo não resolve. Queda de rede é [IOException] comum. */
class DownloadRecusado(val falha: FalhaDeDownload) : Exception(falha.name)

/** Interrompido pela pessoa ou pelo sistema: o que já veio fica guardado para continuar depois. */
class DownloadParado : Exception()

/**
 * Baixa um pacote para a pasta: guarda o que chegou, continua de onde parou e só entrega o arquivo depois de conferir o SHA-256.
 */
class Baixador(private val destino: RaizSegura, private val conexao: Conexao = Conexao(), private val livre: () -> Long = { destino.raiz.usableSpace }) {

    fun baixar(pacote: Pacote, parar: () -> Boolean, aoAndar: (feito: Long, total: Long) -> Unit): Gravado = try {
        baixarEConferir(pacote, parar, aoAndar)
    } catch (_: EnderecoInseguro) {
        throw DownloadRecusado(FalhaDeDownload.INSEGURO)
    }

    private fun baixarEConferir(pacote: Pacote, parar: () -> Boolean, aoAndar: (Long, Long) -> Unit): Gravado {
        val sha256 = pacote.sha256 ?: pacote.urlDoSha256?.let(::buscarSha256)
        if (destino.existe(pacote.caminho) && sha256 != null && destino.sha256(pacote.caminho) == sha256) return Gravado(destino.tamanho(pacote.caminho), sha256)
        var total = pacote.tamanho
        // Um servidor que ignora o pedido de continuar manda tudo de novo; por isso a segunda volta.
        for (tentativa in 1..2) {
            val tenho = destino.tamanhoParcial(pacote.caminho)
            if (total > 0 && tenho == total) break
            if (total > 0 && tenho > total) { destino.apagarParcial(pacote.caminho); continue }
            if (total > 0 && livre() < total - tenho + FOLGA) throw DownloadRecusado(FalhaDeDownload.SEM_ESPACO)
            total = receber(pacote, tenho, total, parar, aoAndar) ?: continue
            break
        }
        val feito = destino.sha256Parcial(pacote.caminho) { if (parar()) throw DownloadParado() }
        if (sha256 != null && feito != sha256 || total > 0 && destino.tamanhoParcial(pacote.caminho) != total) {
            destino.apagarParcial(pacote.caminho)
            throw DownloadRecusado(FalhaDeDownload.NAO_CONFERE)
        }
        destino.concluirParcial(pacote.caminho)
        return Gravado(destino.tamanho(pacote.caminho), feito)
    }

    /** Devolve o tamanho total, ou nulo se for preciso recomeçar do zero. */
    private fun receber(pacote: Pacote, tenho: Long, esperado: Long, parar: () -> Boolean, aoAndar: (Long, Long) -> Unit): Long? = conexao.pedir(pacote.url, tenho) { resposta ->
        val inicio: Long
        val total: Long
        when (resposta.responseCode) {
            206 -> {
                val faixa = FAIXA.find(resposta.getHeaderField("Content-Range").orEmpty()) ?: throw IOException("Resposta sem faixa")
                inicio = faixa.groupValues[1].toLong(); total = faixa.groupValues[2].toLong()
                if (inicio != tenho || esperado in 1..<total || esperado > total) { destino.apagarParcial(pacote.caminho); return@pedir null }
            }
            200 -> { inicio = 0; total = resposta.contentLengthLong.takeIf { it > 0 } ?: esperado }
            416 -> { destino.apagarParcial(pacote.caminho); return@pedir null }
            404, 410 -> throw DownloadRecusado(FalhaDeDownload.NAO_EXISTE)
            else -> throw IOException("Resposta ${resposta.responseCode}")
        }
        if (esperado > 0 && total != esperado) throw DownloadRecusado(FalhaDeDownload.NAO_CONFERE)
        if (total > 0 && livre() < total - inicio + FOLGA) throw DownloadRecusado(FalhaDeDownload.SEM_ESPACO)
        var feito = inicio
        destino.acrescentar(pacote.caminho, desdeOComeco = inicio == 0L).use { saida ->
            resposta.inputStream.use { entrada ->
                val bloco = ByteArray(1 shl 16)
                while (true) {
                    if (parar()) throw DownloadParado()
                    val lidos = entrada.read(bloco)
                    if (lidos < 0) break
                    feito += lidos
                    if (total in 1..<feito) throw DownloadRecusado(FalhaDeDownload.NAO_CONFERE)
                    // Sem tamanho anunciado, o espaço é conferido no caminho.
                    if (total <= 0 && feito % (64 shl 20) < lidos && livre() < FOLGA) throw DownloadRecusado(FalhaDeDownload.SEM_ESPACO)
                    saida.write(bloco, 0, lidos)
                    aoAndar(feito, total)
                }
            }
        }
        if (total in (feito + 1)..Long.MAX_VALUE) throw IOException("A conexão caiu antes do fim")
        if (total > 0) total else feito
    }

    private fun buscarSha256(url: String): String =
        conexao.baixar(url, 4096).toString(Charsets.UTF_8).trim().substringBefore(' ').lowercase().takeIf { it.ehSha256() } ?: throw DownloadRecusado(FalhaDeDownload.NAO_CONFERE)

    companion object {
        /** Espaço que sempre sobra no aparelho depois de um download. */
        const val FOLGA = 200L shl 20
        private val FAIXA = Regex("bytes (\\d+)-\\d+/(\\d+)")
    }
}
