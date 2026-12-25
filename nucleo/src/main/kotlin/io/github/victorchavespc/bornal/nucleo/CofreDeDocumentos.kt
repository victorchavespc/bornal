package io.github.victorchavespc.bornal.nucleo

import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.AesGcmHkdfStreamingKey
import com.google.crypto.tink.streamingaead.AesGcmHkdfStreamingParameters
import com.google.crypto.tink.util.SecretBytes
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** [quando] em milissegundos. [tamanho] é o do arquivo guardado, uns poucos bytes maior que o original. */
data class DocumentoGuardado(val id: String, val nome: String, val tipo: String, val tamanho: Long, val quando: Long, /** O arquivo foi mexido por fora e não abre mais. */ val estragado: Boolean = false)

/**
 * Documentos cifrados em pessoal/cofre-XXXXXXXX. Cada documento é um arquivo que se basta: nome, tipo e conteúdo vão juntos, cifrados aos pedaços
 * pela Tink (AES-256-GCM com HKDF), e nenhum abre com o nome do outro. A chave é sorteada e fica em chave.bornal, que só abre com a senha da pessoa.
 */
class CofreDeDocumentos private constructor(private val raiz: RaizSegura, val pasta: String, val chave: ByteArray) {
    @Serializable
    private data class Cabecalho(val nome: String, val tipo: String, val quando: Long)

    private val cifra: StreamingAead = Tink.pronta(AesGcmHkdfStreamingKey.create(PARAMETROS, SecretBytes.copyFrom(chave, InsecureSecretKeyAccess.get())), StreamingAead::class.java)

    fun listar(): List<DocumentoGuardado> = ids().map { id ->
        val tamanho = raiz.tamanho(caminho(id))
        try {
            raiz.abrir(caminho(id)).use { val (cabecalho, _) = decifrar(it, id); DocumentoGuardado(id, cabecalho.nome, cabecalho.tipo, tamanho, cabecalho.quando) }
        } catch (_: IOException) {
            DocumentoGuardado(id, "", "", tamanho, 0, estragado = true)
        }
    }.sortedWith(compareBy({ it.nome.semAcento() }, { it.id }))

    fun guardar(nome: String, tipo: String, quando: Long, conteudo: InputStream): DocumentoGuardado = gravar(sorteado(16).paraHex(), Cabecalho(nome.limpo(), tipo, quando), conteudo)

    /** O conteúdo, decifrado conforme se lê. Pedaço mexido ou cortado vira IOException antes de chegar a quem lê. */
    fun abrir(id: String): InputStream {
        val arquivo = raiz.abrir(caminho(id))
        try {
            return decifrar(arquivo, id).second
        } catch (erro: Throwable) {
            arquivo.close()
            throw erro
        }
    }

    fun renomear(id: String, nome: String) {
        raiz.abrir(caminho(id)).use { arquivo ->
            val (cabecalho, conteudo) = decifrar(arquivo, id)
            // Fecha o antigo antes de o novo tomar o lugar dele.
            gravar(id, cabecalho.copy(nome = nome.limpo()), conteudo, aoLerTudo = arquivo::close)
        }
    }

    fun apagar(id: String) = raiz.apagar(caminho(id))

    fun trocarSenha(senha: CharArray) = gravarChave(raiz, pasta, chave, senha)

    /**
     * Cópia de segurança num arquivo só: um ZIP com os mesmos arquivos cifrados e a chave protegida pela senha. Nada sai aberto.
     * [aoAndar] recebe de 0 a 1.
     */
    fun copiar(saida: OutputStream, leiaMe: String, aoAndar: (Float) -> Unit = {}): Int {
        val ids = ids()
        val total = ids.sumOf { raiz.tamanho(caminho(it)) }.coerceAtLeast(1)
        var feito = 0L
        ZipOutputStream(saida).apply { setLevel(Deflater.NO_COMPRESSION) }.use { zip ->
            zip.putNextEntry(ZipEntry(LEIA_ME)); zip.write(leiaMe.toByteArray()); zip.closeEntry()
            // A chave vem antes dos documentos: na volta, o arquivo é lido uma vez só, do começo ao fim.
            zip.putNextEntry(ZipEntry(CHAVE)); raiz.abrir("$pasta/$CHAVE").use { it.copyTo(zip) }; zip.closeEntry()
            for (id in ids) {
                zip.putNextEntry(ZipEntry(id + SUFIXO))
                raiz.abrir(caminho(id)).use { entrada -> entrada.emBlocos { bloco, lidos -> zip.write(bloco, 0, lidos); feito += lidos; aoAndar(feito.toFloat() / total) } }
                zip.closeEntry()
            }
        }
        return ids.size
    }

    /** Lê a cópia inteira e devolve quantos documentos abrem até o fim. */
    fun conferirCopia(copia: InputStream): Int {
        var quantos = 0
        percorrer(copia) { nome, entrada ->
            idDe(nome)?.let { id -> decifrar(entrada, id).second.emBlocos { _, _ -> }; quantos++ }
        }
        return quantos
    }

    /** Junta os documentos de uma cópia de segurança. Devolve quantos eram novos. Lança [SenhaOuArquivoInvalido] se a senha não abrir. */
    fun trazer(copia: InputStream, senha: CharArray): Int {
        var outro: CofreDeDocumentos? = null
        var novos = 0
        percorrer(copia) { nome, entrada ->
            if (nome == CHAVE) outro = CofreDeDocumentos(raiz, pasta, abrirChave(entrada, senha))
            idDe(nome)?.let { id -> if (receber(outro ?: throw SenhaOuArquivoInvalido(), id, entrada)) novos++ }
        }
        if (outro == null) throw SenhaOuArquivoInvalido()
        return novos
    }

    /** Junta os documentos de outro cofre da pasta e só então apaga o outro. */
    fun trazer(outro: CofreDeDocumentos): Int {
        require(outro.pasta != pasta)
        val novos = outro.ids().count { id -> raiz.abrir(outro.caminho(id)).use { receber(outro, id, it) } }
        raiz.apagar(outro.pasta)
        return novos
    }

    private fun receber(outro: CofreDeDocumentos, id: String, entrada: InputStream): Boolean {
        if (raiz.existe(caminho(id))) return false
        val (cabecalho, conteudo) = outro.decifrar(entrada, id)
        gravar(id, cabecalho, conteudo)
        return true
    }

    private fun ids(): List<String> = if (raiz.existe(pasta)) raiz.listar(pasta).mapNotNull { idDe(it.substringAfterLast('/')) } else emptyList()
    private fun caminho(id: String): String { if (!ID.matches(id)) throw CaminhoRecusado("Documento inválido"); return "$pasta/$id$SUFIXO" }
    private fun idDe(nome: String) = nome.removeSuffix(SUFIXO).takeIf { nome.endsWith(SUFIXO) && ID.matches(it) }
    private fun dadosDe(id: String) = "bornal-cofre-1:$id".toByteArray()

    private fun gravar(id: String, cabecalho: Cabecalho, conteudo: InputStream, aoLerTudo: () -> Unit = {}): DocumentoGuardado {
        val gravado = raiz.gravar(caminho(id)) { arquivo ->
            // Fechar é o que escreve o último pedaço; o arquivo de baixo é fechado por quem o abriu.
            val cifrado = cifra.newEncryptingStream(SemFechar(arquivo), dadosDe(id))
            DataOutputStream(cifrado).use { saida ->
                val topo = FORMATO.encodeToString(Cabecalho.serializer(), cabecalho).toByteArray()
                saida.writeInt(topo.size); saida.write(topo)
                conteudo.emBlocos { bloco, lidos -> saida.write(bloco, 0, lidos) }
            }
            aoLerTudo()
        }
        return DocumentoGuardado(id, cabecalho.nome, cabecalho.tipo, gravado.tamanho, cabecalho.quando)
    }

    private fun decifrar(entrada: InputStream, id: String): Pair<Cabecalho, InputStream> {
        val aberto = DataInputStream(cifra.newDecryptingStream(entrada, dadosDe(id)))
        val tamanho = aberto.readInt()
        if (tamanho !in 2..MAIOR_CABECALHO) throw IOException("Documento ilegível")
        val topo = ByteArray(tamanho).also(aberto::readFully)
        val cabecalho = try {
            FORMATO.decodeFromString(Cabecalho.serializer(), topo.toString(Charsets.UTF_8))
        } catch (erro: IllegalArgumentException) {
            throw IOException("Documento ilegível", erro)
        }
        return cabecalho to aberto
    }

    private class SemFechar(private val dentro: OutputStream) : OutputStream() {
        override fun write(b: Int) = dentro.write(b)
        override fun write(b: ByteArray, de: Int, quantos: Int) = dentro.write(b, de, quantos)
        override fun flush() = dentro.flush()
        override fun close() = dentro.flush()
    }

    companion object {
        private const val CHAVE = "chave.bornal"
        private const val LEIA_ME = "LEIA-ME.txt"
        private const val SUFIXO = ".doc.bornal"
        private const val TAMANHO_DA_CHAVE = 32
        private const val MAIOR_CABECALHO = 4096
        private const val MAIOR_NOME = 200
        private val ID = Regex("[0-9a-f]{32}")
        private val PASTA = Regex("${PastaBornal.PESSOAL}/cofre-[0-9a-f]{8}")
        private val FORMATO = Json { ignoreUnknownKeys = true }
        private val PARAMETROS = AesGcmHkdfStreamingParameters.builder().setKeySizeBytes(TAMANHO_DA_CHAVE).setDerivedAesGcmKeySizeBytes(32)
            .setHkdfHashType(AesGcmHkdfStreamingParameters.HashType.SHA256).setCiphertextSegmentSizeBytes(1 shl 16).build()

        fun criar(raiz: RaizSegura, senha: CharArray): CofreDeDocumentos {
            val pasta = "${PastaBornal.PESSOAL}/cofre-${sorteado(4).paraHex()}"
            val chave = sorteado(TAMANHO_DA_CHAVE)
            gravarChave(raiz, pasta, chave, senha)
            return CofreDeDocumentos(raiz, pasta, chave)
        }

        /** Os cofres que há na pasta: o normal é um só, mas uma cópia trazida de outro celular pode somar outro. */
        fun achar(raiz: RaizSegura): List<String> = if (!raiz.existe(PastaBornal.PESSOAL)) emptyList()
        else raiz.listar(PastaBornal.PESSOAL).filter { it.endsWith("/$CHAVE") }.map { it.removeSuffix("/$CHAVE") }.filter(PASTA::matches)

        /** Quantos documentos há nos cofres da pasta. Não precisa abrir nenhum. */
        fun quantos(raiz: RaizSegura): Int = achar(raiz).sumOf { cofre -> raiz.listar(cofre).count { it.endsWith(SUFIXO) } }

        /** Lança [SenhaOuArquivoInvalido] se a senha não abrir. */
        fun comSenha(raiz: RaizSegura, pasta: String, senha: CharArray): CofreDeDocumentos = CofreDeDocumentos(raiz, conferida(pasta), raiz.abrir("$pasta/$CHAVE").use { abrirChave(it, senha) })

        /** [chave] guardada pelo aparelho, que só a entrega depois da digital ou do rosto. */
        fun comChave(raiz: RaizSegura, pasta: String, chave: ByteArray): CofreDeDocumentos = CofreDeDocumentos(raiz, conferida(pasta), chave)

        private fun conferida(pasta: String) = pasta.also { if (!PASTA.matches(it)) throw CaminhoRecusado("Cofre inválido") }

        private fun gravarChave(raiz: RaizSegura, pasta: String, chave: ByteArray, senha: CharArray) {
            val fechada = CopiaCifrada.cifrar(CopiaCifrada.derivar(senha), chave)
            raiz.gravar("$pasta/$CHAVE") { it.write(fechada) }
        }

        private fun abrirChave(entrada: InputStream, senha: CharArray): ByteArray =
            CopiaCifrada.decifrar(senha, entrada.lerAte(1024)).also { if (it.size != TAMANHO_DA_CHAVE) throw SenhaOuArquivoInvalido() }

        private fun sorteado(quantos: Int) = ByteArray(quantos).also(SecureRandom()::nextBytes)
        private fun String.limpo() = filterNot(Char::isISOControl).trim().take(MAIOR_NOME)

        /** A cópia vem de fora: só se olha o nome de cada parte, que nunca vira caminho sem passar pelo molde do id. */
        private fun percorrer(copia: InputStream, visitar: (nome: String, entrada: InputStream) -> Unit) = ZipInputStream(copia.buffered(1 shl 16)).use { zip ->
            try {
                while (true) {
                    val parte = zip.nextEntry ?: break
                    visitar(parte.name, object : FilterInputStream(zip) { override fun close() = Unit })
                }
            } catch (erro: EOFException) {
                throw IOException("Cópia pela metade", erro)
            } catch (erro: IllegalArgumentException) {
                throw IOException("Cópia ilegível", erro)
            }
        }

        private inline fun InputStream.emBlocos(usar: (ByteArray, Int) -> Unit) {
            val bloco = ByteArray(1 shl 16)
            while (true) {
                val lidos = read(bloco)
                if (lidos < 0) break
                usar(bloco, lidos)
            }
        }
    }
}
