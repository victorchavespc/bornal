package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.security.DigestOutputStream
import java.security.MessageDigest

/** Lançada quando um caminho sairia da pasta permitida. */
class CaminhoRecusado(motivo: String) : SecurityException(motivo)

/** Resultado de uma gravação: o que de fato foi para o disco. */
data class Gravado(val tamanho: Long, val sha256: String)

/**
 * Único ponto de acesso a arquivos do Bornal.
 *
 * Toda leitura, gravação e exclusão recebe um caminho relativo e é recusada se sair de [raiz],
 * seja por "..", caminho absoluto ou atalho (link simbólico). A pasta Bornal é uma instância;
 * um arquivo ou disco que a pessoa escolheu é outra, com a própria raiz.
 *
 * Com [anexa], parte dos arquivos mora num segundo lugar, o cartão de memória: só o que está dentro das pastas [anexaveis].
 * Para quem lê, os dois lugares são um só; o que existe nos dois vale o da [raiz], e o que ainda não existe nasce nela.
 */
class RaizSegura(raiz: File, anexa: File? = null, private val anexaveis: Set<String> = emptySet()) {
    val raiz: File = raiz.canonicalFile

    /** O segundo lugar, sozinho. */
    val anexa: RaizSegura? = anexa?.let { RaizSegura(it) }

    /**
     * O Android 17 devolve erro ao fechar, na pasta comum, um arquivo que foi trocado ou apagado enquanto era lido.
     * O que se leu está certo e não havia nada a gravar: o aviso não pode virar falha de quem leu.
     */
    private class Leitura(arquivo: File) : FileInputStream(arquivo) {
        override fun close() { try { super.close() } catch (_: java.io.IOException) { } }
    }

    /** Converte um caminho relativo em arquivo, ou lança [CaminhoRecusado]. */
    fun resolver(relativo: String): File = lar(relativo).daqui(relativo)

    /** Verdadeiro quando o arquivo está no segundo lugar. */
    fun noAnexo(relativo: String): Boolean = lar(relativo) !== this

    /** Verdadeiro se nenhum trecho do caminho é um atalho. */
    fun semAtalho(relativo: String): Boolean = runCatching { lar(relativo).let { it.daqui(relativo).canonicalFile == File(it.raiz, relativo) } }.getOrDefault(false)

    private fun anexavel(relativo: String) = anexa != null && validar(relativo).let { it.size > 1 && it[0] in anexaveis }

    /** O pedaço de um download e o arquivo pronto ficam sempre no mesmo lugar: um vira o outro só trocando de nome. */
    private fun lar(relativo: String): RaizSegura {
        val outra = anexa
        if (outra == null || !anexavel(relativo)) return this
        val pronto = relativo.removeSuffix(SUFIXO_PARCIAL).takeIf { !it.endsWith("/") } ?: relativo
        return listOf(pronto, "$pronto$SUFIXO_PARCIAL").firstNotNullOfOrNull { nome -> listOf(this, outra).firstOrNull { it.daqui(nome).exists() } } ?: this
    }

    private fun daqui(relativo: String): File {
        val partes = validar(relativo)
        val arquivo = File(raiz, partes.joinToString("/"))
        val real = arquivo.canonicalFile
        // O caminho real segue atalhos: se algum levar para fora, a comparação falha aqui.
        if (!real.path.startsWith(raiz.path.trimEnd('/') + "/")) {
            throw CaminhoRecusado("O caminho sai da pasta permitida")
        }
        return arquivo
    }

    fun existe(relativo: String): Boolean = resolver(relativo).exists()

    fun abrir(relativo: String, desde: Long = 0): InputStream = Leitura(resolver(relativo)).also { if (desde > 0) it.channel.position(desde) }

    /** Para ler um arquivo grande aos pedaços, sem percorrer do começo. */
    fun abrirBytes(relativo: String): Bytes = Leitura(resolver(relativo)).let { BytesDeArquivo(it.channel, it) }

    fun criarPasta(relativo: String): File {
        val pasta = resolver(relativo)
        if (!pasta.isDirectory && !pasta.mkdirs() && !pasta.isDirectory) {
            throw java.io.IOException("Não foi possível criar a pasta $relativo")
        }
        return pasta
    }

    /** Grava em arquivo temporário e só troca no fim: queda de energia nunca deixa arquivo pela metade. */
    fun gravar(relativo: String, escrever: (OutputStream) -> Unit): Gravado {
        val destino = resolver(relativo)
        val temporario = resolver("$relativo$SUFIXO_PARCIAL")
        // Um de cada vez no mesmo arquivo: os dois usam o mesmo temporário, e quem terminasse primeiro o tiraria do outro.
        return synchronized(gravando.computeIfAbsent(destino.path) { Any() }) { gravar(temporario, destino, escrever) }
    }

    private fun gravar(temporario: File, destino: File, escrever: (OutputStream) -> Unit): Gravado {
        destino.parentFile?.let { if (!it.isDirectory && !it.mkdirs() && !it.isDirectory) throw java.io.IOException("Pasta indisponível") }
        val resumo = MessageDigest.getInstance("SHA-256")
        try {
            FileOutputStream(temporario).use { saida ->
                DigestOutputStream(saida.buffered(TAMANHO_BLOCO), resumo).also {
                    escrever(it)
                    it.flush()
                }
                saida.fd.sync()
            }
            promover(temporario, destino)
        } catch (erro: Throwable) {
            temporario.delete()
            throw erro
        }
        return Gravado(destino.length(), resumo.digest().paraHex())
    }

    // Download em partes: o que chegou fica em arquivo temporário, que só vira o definitivo depois de conferido.

    fun tamanhoParcial(relativo: String): Long = resolver("$relativo$SUFIXO_PARCIAL").length()

    fun acrescentar(relativo: String, desdeOComeco: Boolean): OutputStream {
        resolver(relativo)
        val temporario = resolver("$relativo$SUFIXO_PARCIAL")
        temporario.parentFile?.let { if (!it.isDirectory && !it.mkdirs() && !it.isDirectory) throw java.io.IOException("Pasta indisponível") }
        return FileOutputStream(temporario, !desdeOComeco)
    }

    fun sha256Parcial(relativo: String, aoLer: (Long) -> Unit = {}): String = sha256("$relativo$SUFIXO_PARCIAL", aoLer)

    fun apagarParcial(relativo: String): Boolean = apagar("$relativo$SUFIXO_PARCIAL")

    fun concluirParcial(relativo: String) {
        // Garante que tudo foi para o disco antes da troca.
        java.io.RandomAccessFile(resolver("$relativo$SUFIXO_PARCIAL"), "rw").use { it.fd.sync() }
        promover("$relativo$SUFIXO_PARCIAL", relativo)
    }

    fun gravarTexto(relativo: String, texto: String): Gravado =
        gravar(relativo) { it.write(texto.toByteArray(Charsets.UTF_8)) }

    /** Troca o arquivo definitivo pelo temporário já conferido. */
    fun promover(deRelativo: String, paraRelativo: String) = promover(resolver(deRelativo), resolver(paraRelativo))

    private fun promover(de: File, para: File) {
        // rename substitui o destino de uma vez só no Android e no Linux.
        if (!de.renameTo(para)) throw java.io.IOException("Não foi possível concluir a gravação de ${para.name}")
    }

    /** Apaga arquivo ou pasta, esteja onde estiver. Um atalho é apagado, mas o que está do outro lado dele não. */
    fun apagar(relativo: String): Boolean {
        val aqui = apagarSemSeguirAtalho(resolverSemSeguir(relativo))
        return (if (anexavel(relativo)) anexa!!.apagar(relativo) else false) || aqui
    }

    /** Apaga a raiz inteira, sem tocar no segundo lugar. Usado só por "Remover tudo". */
    fun apagarTudo(): Boolean = apagarSemSeguirAtalho(raiz)

    fun tamanho(relativo: String): Long = medir(resolver(relativo))

    /** Sem contar o que está no segundo lugar. */
    fun tamanhoTotal(): Long = medir(raiz)

    /** Caminhos relativos de todos os arquivos, dos dois lugares, sem seguir atalhos. */
    fun listar(relativo: String? = null): List<String> {
        val outra = anexa ?: return listarAqui(relativo)
        val pastas = if (relativo == null) anexaveis else setOf(relativo).filter { validar(it)[0] in anexaveis }
        return (listarAqui(relativo) + pastas.flatMap(outra::listarAqui)).distinct().sorted()
    }

    private fun listarAqui(relativo: String?): List<String> {
        val inicio = if (relativo == null) raiz else daqui(relativo)
        val achados = mutableListOf<String>()
        percorrer(inicio) { achados += it.path.removePrefix(raiz.path).trimStart('/') }
        return achados.sorted()
    }

    fun sha256(relativo: String, aoLer: (Long) -> Unit = {}): String {
        val resumo = MessageDigest.getInstance("SHA-256")
        abrir(relativo).use { entrada ->
            val bloco = ByteArray(TAMANHO_BLOCO)
            var total = 0L
            while (true) {
                val lidos = entrada.read(bloco)
                if (lidos < 0) break
                resumo.update(bloco, 0, lidos)
                total += lidos
                aoLer(total)
            }
        }
        return resumo.digest().paraHex()
    }

    private fun resolverSemSeguir(relativo: String): File {
        val partes = validar(relativo)
        // A pasta que contém o item precisa estar dentro; o próprio item pode ser um atalho a apagar.
        if (partes.size > 1) daqui(partes.dropLast(1).joinToString("/"))
        return File(raiz, partes.joinToString("/"))
    }

    private fun validar(relativo: String): List<String> {
        if (relativo.isEmpty()) throw CaminhoRecusado("Caminho vazio")
        if (relativo.length > 1024) throw CaminhoRecusado("Caminho longo demais")
        if (relativo.any { it == '\\' || it.isISOControl() }) throw CaminhoRecusado("Caractere não permitido no caminho")
        if (relativo.startsWith("/")) throw CaminhoRecusado("Caminho absoluto não é permitido")
        val partes = relativo.split("/")
        if (partes.any { it.isEmpty() || it == "." || it == ".." }) throw CaminhoRecusado("Trecho não permitido no caminho")
        return partes
    }

    private fun medir(arquivo: File): Long {
        var total = 0L
        percorrer(arquivo) { total += it.length() }
        return total
    }

    private fun percorrer(arquivo: File, visitar: (File) -> Unit) {
        if (Files.isSymbolicLink(arquivo.toPath())) return
        if (arquivo.isDirectory) arquivo.listFiles()?.forEach { percorrer(it, visitar) }
        else if (arquivo.isFile) visitar(arquivo)
    }

    private fun apagarSemSeguirAtalho(arquivo: File): Boolean {
        if (!Files.isSymbolicLink(arquivo.toPath()) && arquivo.isDirectory) {
            arquivo.listFiles()?.forEach { apagarSemSeguirAtalho(it) }
        }
        return Files.deleteIfExists(arquivo.toPath())
    }

    companion object {
        /** Vale para o app inteiro: a mesma pasta pode ter mais de uma [RaizSegura]. */
        private val gravando = java.util.concurrent.ConcurrentHashMap<String, Any>()

        const val SUFIXO_PARCIAL = ".parcial"
        private const val TAMANHO_BLOCO = 1 shl 17
    }
}

fun ByteArray.paraHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

private val HEX_SHA256 = Regex("[0-9a-f]{64}")

fun String.ehSha256(): Boolean = HEX_SHA256.matches(this)
