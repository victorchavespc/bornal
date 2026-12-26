package io.github.victorchavespc.bornal.nucleo

import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.InputStream
import java.io.SequenceInputStream
import java.net.URLDecoder
import java.net.URLEncoder

/** O que um leitor recebe ao pedir um endereço de dentro de um livro. */
sealed interface Resposta {
    class Pagina(val tipo: String, val tamanho: Long, val abrir: () -> InputStream) : Resposta
    /** O endereço é só um apelido de outro. */
    data class Desvio(val caminho: String) : Resposta
    data object NaoTem : Resposta
}

/** De onde o leitor de páginas tira o que mostra: um livro, um ZIP ou um arquivo só. */
interface Paginas {
    /** Falso deixa a página sem código nenhum. */
    val precisaDeCodigo: Boolean
    fun responder(caminho: String): Resposta
    fun tituloDe(caminho: String): String?
}

/** Segue os apelidos até o endereço da página de verdade. Apelido que leva a si mesmo não prende ninguém: para depois de alguns. */
fun Paginas.destino(caminho: String): String {
    var onde = caminho
    repeat(4) { onde = (responder(onde) as? Resposta.Desvio ?: return onde).caminho }
    return onde
}

private const val LARGURA_DO_CELULAR = "<meta name=\"viewport\" content=\"width=device-width\">"
/** Dá para o cabeçalho inteiro, mesmo com os estilos que alguns livros escrevem dentro dele. */
private const val COMECO_DA_PAGINA = 262_144L

/**
 * Página feita só para computador não diz a largura da tela, e o navegador do celular a encolhe até a letra sumir: ganha esse aviso. Quem já traz o seu fica sem outro.
 * O [estilo] entra junto, no fim do cabeçalho: depois dos estilos do livro, para valer mais que eles, e antes do texto, para a página já nascer vestida.
 * Sem cabeçalho, os dois vão no fim, para não mudar o modo como o resto é lido.
 */
fun Resposta.Pagina.noCelular(estilo: String = ""): Resposta.Pagina {
    if (!tipo.startsWith("text/html")) return this
    val comeco = abrir().use { it.readNBytes(minOf(tamanho, COMECO_DA_PAGINA).toInt()) }
    val texto = String(comeco, Charsets.ISO_8859_1)
    val corte = texto.indexOf("</head>", ignoreCase = true)
    val temLargura = (if (corte < 0) texto else texto.substring(0, corte)).contains("viewport", ignoreCase = true)
    val acrescimo = ((if (temLargura) "" else LARGURA_DO_CELULAR) + estilo).toByteArray()
    if (acrescimo.isEmpty()) return this
    return Resposta.Pagina(tipo, tamanho + acrescimo.size) {
        if (corte < 0) SequenceInputStream(abrir(), acrescimo.inputStream())
        else SequenceInputStream(SequenceInputStream(ByteArrayInputStream(comeco, 0, corte), acrescimo.inputStream()), abrir().apply { skipNBytes(corte.toLong()) })
    }
}

/** Páginas guardadas dentro de um ZIP, com as figuras e os estilos que elas citam. */
class PaginasDoZip(private val zip: Zip) : Paginas {
    override val precisaDeCodigo get() = true
    override fun responder(caminho: String): Resposta = zip.entrada(caminho)?.takeUnless { it.ehPasta }?.let { Resposta.Pagina(tipoPeloNome(caminho), it.tamanho) { zip.abrir(it) } } ?: Resposta.NaoTem
    override fun tituloDe(caminho: String) = caminho.substringAfterLast('/')
}

class PaginaSozinha(private val nome: String, private val conteudo: ByteArray) : Paginas {
    override val precisaDeCodigo get() = true
    override fun responder(caminho: String): Resposta = if (caminho == nome) Resposta.Pagina(tipoPeloNome(nome), conteudo.size.toLong()) { ByteArrayInputStream(conteudo) } else Resposta.NaoTem
    override fun tituloDe(caminho: String) = nome
}

/** Tipo de conteúdo pela extensão, para o que não traz essa informação. */
fun tipoPeloNome(nome: String): String = when (nome.substringAfterLast('.').lowercase()) {
    "html", "htm" -> "text/html"
    "xhtml" -> "application/xhtml+xml"
    "css" -> "text/css"
    "js", "mjs" -> "text/javascript"
    "json" -> "application/json"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "svg" -> "image/svg+xml"
    "pdf" -> "application/pdf"
    "apk" -> "application/vnd.android.package-archive"
    "zip" -> "application/zip"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "ttf" -> "font/ttf"
    "mp3" -> "audio/mpeg"
    "mp4" -> "video/mp4"
    "webm" -> "video/webm"
    "txt", "md", "c", "h", "py", "java", "kt", "sh", "rst" -> "text/plain"
    else -> "application/octet-stream"
}

data class ResultadoDeLivro(val caminho: String, val titulo: String)

/** Um livro ZIM pronto para ler e procurar. O caminho de um artigo é o que aparece no endereço da página. */
class LivroAberto(dados: Bytes) : Closeable, Paginas {
    private val zim = Zim(dados)
    private val indice: IndiceDoLivro? by lazy { runCatching { zim.indiceDeBusca()?.let(::IndiceDoLivro) }.getOrNull() }

    val titulo: String get() = zim.metadado("Title").orEmpty()
    val idioma: String get() = zim.metadado("Language").orEmpty()
    val data: String get() = zim.metadado("Date").orEmpty()
    val artigos: Int get() = zim.artigos
    val buscaNoTexto: Boolean get() = indice != null

    /** As enciclopédias são lidas sem código nenhum; só livro que depende dele para abrir pode usar. */
    override val precisaDeCodigo: Boolean by lazy { !zim.metadado("Scraper").orEmpty().contains("mwoffliner", ignoreCase = true) }

    fun inicio(): String? = zim.paginaInicial()?.let(::externo)

    fun capa(): ByteArray? = runCatching { zim.capa() }.getOrNull()

    override fun responder(caminho: String): Resposta {
        val item = zim.procurar(interno(caminho)) ?: return if (caminho.isEmpty()) inicio()?.let(Resposta::Desvio) ?: Resposta.NaoTem else Resposta.NaoTem
        val destino = zim.destino(item)
        if (destino.numero != item.numero) return Resposta.Desvio(externo(destino))
        val tipo = destino.tipo?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val direto = zim.trecho(destino)
        if (direto != null) return Resposta.Pagina(tipo, direto.tamanho) { Corrente(direto) }
        val conteudo = zim.conteudo(destino)
        return Resposta.Pagina(tipo, conteudo.size.toLong()) { ByteArrayInputStream(conteudo) }
    }

    override fun tituloDe(caminho: String): String? = zim.procurar(interno(caminho))?.let(zim::destino)?.titulo?.ifEmpty { null }

    /** Primeiro o artigo com o nome procurado, depois os melhores pelo texto, depois os que começam igual. */
    fun procurar(consulta: String, maximo: Int = 20): List<ResultadoDeLivro> {
        val texto = consulta.trim()
        if (texto.isEmpty()) return emptyList()
        val porTitulo = zim.porTitulo(texto, maximo)
        val procurado = texto.semAcento()
        val (iguais, parecidos) = porTitulo.partition { it.titulo.semAcento() == procurado }
        // "de" e "como" estão em quase todo artigo: só atrasam a busca.
        val uteis = texto.palavras().filter { it !in BuscaDeGuias.VAZIAS }.joinToString(" ")
        val noTexto = indice?.procurar(uteis, maximo)?.mapNotNull { achado -> zim.procurar(achado.caminho) ?: zim.procurar("${zim.espacoDosArtigos}/${achado.caminho}") }.orEmpty()
        return (iguais + noTexto + parecidos).map { it to zim.destino(it) }.distinctBy { it.second.numero }.take(maximo)
            .map { (item, destino) -> ResultadoDeLivro(externo(destino), item.titulo.ifEmpty { destino.titulo }) }
    }

    fun artigo(ordem: Int): ResultadoDeLivro = zim.artigo(ordem).let { ResultadoDeLivro(externo(zim.destino(it)), it.titulo) }

    fun integro(aoLer: (Long) -> Unit = {}): Boolean = zim.integro(aoLer)

    // Nos livros novos o espaço "C" fica fora do endereço; nos antigos, artigos e imagens se citam por "../I/figura.png".
    private fun interno(caminho: String) = if (zim.espacoDosArtigos == 'C') "C/$caminho" else caminho
    private fun externo(item: ItemDoLivro) = if (zim.espacoDosArtigos == 'C') item.caminho.removePrefix("C/") else item.caminho

    override fun close() = zim.close()
}

/** Troca entre caminho de artigo e endereço, sem deixar que "?" ou "#" do título virem outra coisa. */
object Endereco {
    fun codificar(caminho: String): String = caminho.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    /** [endereco] sem a parte do servidor. O "+" é um "+" mesmo: só em formulário ele vira espaço. */
    fun decodificar(endereco: String): String =
        runCatching { URLDecoder.decode(endereco.substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8") }.getOrDefault("").trimStart('/')
}
