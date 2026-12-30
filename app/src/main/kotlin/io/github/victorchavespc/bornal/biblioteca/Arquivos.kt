package io.github.victorchavespc.bornal.biblioteca

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import io.github.victorchavespc.bornal.nucleo.Bytes
import io.github.victorchavespc.bornal.nucleo.BytesDeArquivo
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.TipoDeArquivo
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Zip
import io.github.victorchavespc.bornal.nucleo.lerAte
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** [arquivo] é um caminho da pasta Bornal ou um endereço "content://" que a pessoa escolheu; [dentro], algo dentro de um ZIP ou livro. */
data class Origem(val arquivo: String, val dentro: String = "") {
    val nome: String get() = dentro.trimEnd('/').substringAfterLast('/')
}

/** Abre arquivo da pasta, do celular ou de disco USB-C do mesmo jeito, sem copiar. */
class Arquivos(private val contexto: Context, private val armazenamento: Armazenamento, private val livros: () -> Biblioteca) {
    private val zips = LinkedHashMap<String, Zip>()

    /** O que precisa virar arquivo por um instante, como um PDF de dentro de um ZIP. */
    private val passagem = RaizSegura(File(contexto.cacheDir, "aberto"))

    private fun raiz(): RaizSegura = armazenamento.estado.value?.pasta?.arquivos ?: throw IOException("Pasta ainda não lida")

    fun bytes(arquivo: String): Bytes = if (!ehDeFora(arquivo)) raiz().abrirBytes(arquivo) else {
        val descritor = descritorDeFora(arquivo)
        BytesDeArquivo(FileInputStream(descritor.fileDescriptor).channel, descritor)
    }

    private fun descritorDeFora(arquivo: String): ParcelFileDescriptor = try {
        contexto.contentResolver.openFileDescriptor(Uri.parse(arquivo), "r") ?: throw IOException("Arquivo indisponível")
    } catch (erro: SecurityException) {
        throw IOException("Sem acesso ao arquivo", erro)
    }

    fun nome(arquivo: String): String {
        if (!ehDeFora(arquivo)) return arquivo.substringAfterLast('/')
        val uri = Uri.parse(arquivo)
        val nome = runCatching { contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
        return nome ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    /** Lembra a escolha: o arquivo continua abrindo depois de fechar o app. */
    fun lembrar(uri: Uri) {
        runCatching { contexto.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    fun zip(arquivo: String): Zip = synchronized(zips) {
        zips[arquivo] ?: Zip(bytes(arquivo)).also {
            zips[arquivo] = it
            // A lista do Linux ocupa muita memória: só os dois últimos ficam abertos.
            if (zips.size > 2) zips.remove(zips.keys.first())?.close()
        }
    }

    fun esquecerZip(arquivo: String) = synchronized(zips) { zips.remove(arquivo)?.close() }

    fun tipo(origem: Origem): TipoDeArquivo = if (origem.dentro.isEmpty()) bytes(origem.arquivo).use { TipoDeArquivo.de(it, nome(origem.arquivo)) } else {
        val comeco = abrir(origem).use { entrada -> ByteArray(4096).let { b -> var n = 0; while (n < b.size) { val lidos = entrada.read(b, n, b.size - n); if (lidos < 0) break; n += lidos }; b.copyOf(n) } }
        TipoDeArquivo.de(Curtos(comeco), origem.nome)
    }

    private class Curtos(private val conteudo: ByteArray) : Bytes {
        override val tamanho get() = conteudo.size.toLong()
        override fun ler(posicao: Long, destino: ByteArray, inicio: Int, quantos: Int) { conteudo.copyInto(destino, inicio, posicao.toInt(), posicao.toInt() + quantos) }
        override fun close() = Unit
    }

    private fun abrir(origem: Origem): InputStream {
        if (origem.dentro.isEmpty()) return if (ehDeFora(origem.arquivo)) ParcelFileDescriptor.AutoCloseInputStream(descritorDeFora(origem.arquivo)) else raiz().abrir(origem.arquivo)
        if (bytes(origem.arquivo).use { TipoDeArquivo.de(it) } == TipoDeArquivo.ZIM) {
            return (livros().abrir(origem.arquivo).responder(origem.dentro) as? Resposta.Pagina)?.abrir?.invoke() ?: throw IOException("Não está no livro")
        }
        val zip = zip(origem.arquivo)
        return zip.abrir(zip.entrada(origem.dentro) ?: throw IOException("Não está no arquivo"))
    }

    fun conteudo(origem: Origem, limite: Int): ByteArray = abrir(origem).use { it.lerAte(limite) }

    /** Até [limite] bytes do começo e o tamanho total. */
    fun comeco(origem: Origem, limite: Int): Pair<ByteArray, Long> {
        val lido = abrir(origem).use { entrada ->
            val saida = java.io.ByteArrayOutputStream()
            val bloco = ByteArray(1 shl 16)
            while (saida.size() < limite) {
                val lidos = entrada.read(bloco, 0, minOf(bloco.size, limite - saida.size()))
                if (lidos < 0) break
                saida.write(bloco, 0, lidos)
            }
            saida.toByteArray()
        }
        val total = if (lido.size < limite) lido.size.toLong() else if (origem.dentro.isEmpty()) bytes(origem.arquivo).use { it.tamanho } else zip(origem.arquivo).entrada(origem.dentro)?.tamanho ?: lido.size.toLong()
        return lido to total
    }

    /** Para o leitor de PDF do Android, que só aceita arquivo de verdade. */
    fun descritor(origem: Origem): ParcelFileDescriptor {
        if (origem.dentro.isEmpty()) return if (ehDeFora(origem.arquivo)) descritorDeFora(origem.arquivo) else ParcelFileDescriptor.open(raiz().resolver(origem.arquivo), ParcelFileDescriptor.MODE_READ_ONLY)
        passagem.raiz.mkdirs()
        passagem.listar().forEach(passagem::apagar)
        val nome = "arquivo-${System.nanoTime()}"
        abrir(origem).use { entrada -> passagem.gravar(nome) { saida -> entrada.copyTo(saida) } }
        return ParcelFileDescriptor.open(passagem.resolver(nome), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** Copia para a pasta Bornal um arquivo de fora: passa a valer na busca, na cópia e no Farol. Devolve o caminho novo. */
    suspend fun guardar(arquivo: String, aoAndar: (Float) -> Unit): String = withContext(Dispatchers.IO) {
        val nome = nome(arquivo)
        val total = bytes(arquivo).use { it.tamanho }
        if (bytes(arquivo).use(ModelosDeIa::ehModelo)) return@withContext trazer(arquivo, ModelosDeIa.PASTA, nome.removeSuffix(ModelosDeIa.EXTENSAO) + ModelosDeIa.EXTENSAO, total, TipoItem.IA, aoAndar)
        val tipo = bytes(arquivo).use { TipoDeArquivo.de(it, nome) }
        val livro = tipo == TipoDeArquivo.ZIM
        trazer(arquivo, if (livro) Biblioteca.PASTA else Biblioteca.DOCUMENTOS, if (livro && !nome.endsWith(".zim", true)) "$nome.zim" else nome, total, if (livro) TipoItem.BIBLIOTECA else TipoItem.DOCUMENTO, aoAndar)
    }

    private suspend fun trazer(arquivo: String, pasta: String, nome: String, total: Long, tipo: TipoItem, aoAndar: (Float) -> Unit): String {
        val raiz = raiz()
        val limpo = nome.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim('.', ' ').ifEmpty { "arquivo" }.takeLast(120)
        val destino = (0..999).map { n -> if (n == 0) "$pasta/$limpo" else "$pasta/$n-$limpo" }.first { !raiz.existe(it) }
        val lugar = armazenamento.destinoDe(destino, total + FOLGA)
        if (lugar.raiz.usableSpace < total + FOLGA) throw SemEspaco()
        val gravado = abrir(Origem(arquivo)).use { entrada ->
            lugar.gravar(destino) { saida ->
                val bloco = ByteArray(1 shl 20)
                var feito = 0L
                while (true) {
                    val lidos = entrada.read(bloco)
                    if (lidos < 0) break
                    saida.write(bloco, 0, lidos)
                    feito += lidos
                    if (total > 0) aoAndar(feito.toFloat() / total)
                }
            }
        }
        val hoje = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        armazenamento.incluir(ItemIndice(destino, tipo, hoje, limpo, gravado.tamanho, gravado.sha256))
        return destino
    }

    suspend fun trazerModelo(arquivo: String, aoAndar: (Float) -> Unit): String = withContext(Dispatchers.IO) {
        if (!bytes(arquivo).use(ModelosDeIa::ehModelo)) throw NaoEhModelo()
        guardar(arquivo, aoAndar)
    }

    class NaoEhModelo : IOException("Não é um modelo .litertlm")
    class SemEspaco : IOException("Falta espaço")

    companion object {
        private const val FOLGA = 200L shl 20
        fun ehDeFora(arquivo: String) = arquivo.startsWith("content:")
    }
}
