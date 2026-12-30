package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.net.URI
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

/** Algo que se baixa para a pasta: livro, mapa, rota, modelo de IA ou código. */
@Serializable
data class Pacote(
    /** O mesmo em todas as versões, como "wikipedia_pt_all/nopic". */
    val id: String,
    val nome: String,
    val tipo: TipoItem,
    val versao: String,
    val url: String,
    /** Zero quando o servidor não informa antes. */
    val tamanho: Long,
    /** Onde fica na pasta Bornal. */
    val caminho: String,
    val resumo: String = "",
    val idioma: String = "",
    val sha256: String? = null,
    /** Endereço de um arquivo só com o SHA-256, quando ele não veio na lista. */
    val urlDoSha256: String? = null,
    /** Só nos mapas: "base", "rotas" ou "satelite". */
    val parte: String = "",
    /** Ids dos pacotes antigos que este veio substituir: quem tem um deles recebe este, e o antigo sai quando este chegar. */
    val substitui: List<String> = emptyList(),
)

/** Lê o catálogo público do Kiwix (formato OPDS). */
object CatalogoKiwix {
    const val ENDERECO = "https://opds.library.kiwix.org/catalog/v2/entries"
    fun emPortugues() = "$ENDERECO?lang=por&count=1000"
    fun emIngles() = "$ENDERECO?lang=eng&count=5000"

    fun ler(entrada: InputStream): List<Pacote> {
        val fabrica = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        // O catálogo vem da rede: nada de entidades externas.
        for (recurso in listOf("http://xml.org/sax/features/external-general-entities", "http://xml.org/sax/features/external-parameter-entities")) runCatching { fabrica.setFeature(recurso, false) }
        val pacotes = mutableListOf<Pacote>()
        fabrica.newSAXParser().parse(InputSource(entrada), object : DefaultHandler() {
            private var campos: MutableMap<String, String>? = null
            private val texto = StringBuilder()

            override fun startElement(uri: String?, local: String, nome: String, atributos: Attributes) {
                texto.setLength(0)
                if (local == "entry") campos = mutableMapOf()
                if (local == "link" && atributos.getValue("rel") == "http://opds-spec.org/acquisition/open-access") campos?.let {
                    it["url"] = atributos.getValue("href").orEmpty().removeSuffix(".meta4")
                    it["tamanho"] = atributos.getValue("length").orEmpty()
                }
            }

            override fun characters(letras: CharArray, inicio: Int, quantas: Int) { texto.append(letras, inicio, quantas) }

            override fun endElement(uri: String?, local: String, nome: String) {
                val atuais = campos ?: return
                if (local == "entry") { montar(atuais)?.let { pacotes += it }; campos = null } else if (local !in atuais && local != "link") atuais[local] = texto.toString().trim()
            }

            override fun resolveEntity(publico: String?, sistema: String?) = InputSource(java.io.StringReader(""))
        })
        return pacotes
    }

    private fun montar(campos: Map<String, String>): Pacote? {
        val url = campos["url"].orEmpty()
        val arquivo = url.substringAfterLast('/')
        val nome = campos["name"].orEmpty()
        val tamanho = campos["tamanho"]?.toLongOrNull() ?: 0
        if (!url.startsWith("https://") || !NOME_DE_ARQUIVO.matches(arquivo) || nome.isEmpty() || tamanho <= 0) return null
        val variante = campos["flavour"].orEmpty()
        return Pacote(
            id = if (variante.isEmpty()) nome else "$nome/$variante", nome = campos["title"].orEmpty().ifEmpty { nome }, tipo = TipoItem.BIBLIOTECA,
            versao = VERSAO.find(arquivo)?.groupValues?.get(1) ?: campos["issued"].orEmpty().take(10), url = url, tamanho = tamanho, caminho = "biblioteca/$arquivo",
            resumo = campos["summary"].orEmpty(), idioma = campos["language"].orEmpty(), urlDoSha256 = "$url.sha256",
        )
    }

    private val NOME_DE_ARQUIVO = Regex("[A-Za-z0-9][A-Za-z0-9._@+-]{0,200}\\.zim")
    private val VERSAO = Regex("_(\\d{4}-\\d{2}[a-z]?)\\.zim$")
}

/** Escolhe o que baixar pelo espaço que a pessoa quer usar, do mais útil numa emergência para o menos. */
object Kit {
    /** Cada linha é uma necessidade, com as versões da mais completa para a mais leve. */
    private val PRIORIDADE = listOf(
        listOf("wikipedia_pt_medicine/maxi", "wikipedia_pt_medicine/nopic"),
        listOf("wikipedia_pt_all/nopic", "wikipedia_pt_all/mini"),
        listOf("wikivoyage_pt_all/maxi", "wikivoyage_pt_all/nopic"),
        listOf("wikibooks_pt_all/maxi", "wikibooks_pt_all/nopic"),
        listOf("wiktionary_pt_all/nopic"),
        listOf("ifixit_pt_all"),
        listOf("gutenberg_pt_all"),
    )

    /** Manuais práticos que não existem em português, do mais urgente ao mais demorado: oferecidos à parte, nunca escolhidos sozinhos. */
    val MANUAIS = listOf(
        "zimgit-post-disaster_en", "zimgit-water_en", "zimgit-medicine_en", "irp.fas.org_en_military-medicine", "mdwiki_en_all/maxi", "nhs.uk_en_medicines",
        "zimgit-food-preparation_en", "usda-2015_en", "gardenology.org_en_all/full", "wikivet.net_en_all/maxi", "cd3wdproject.org_en_all", "appropedia_en_all/maxi",
        "energypedia_en_all/nopic", "ham.stackexchange.com_en_all", "outdoors.stackexchange.com_en_all", "zimgit-knots_en", "woodworking.stackexchange.com_en_all", "wikiciv_en_all/maxi",
    )

    /** [mapas]: o que falta dos mapas escolhidos, sempre junto. Vêm logo depois da enciclopédia de medicina: onde há água, hospital e caminho vale mais que o resto.
     * [voz]: a primeira, por ser pequena e servir a todos os guias. [extras], o ditado e as plantas: só onde ocupam pouco, porque livro e mapa vêm antes. */
    fun montar(disponiveis: List<Pacote>, espaco: Long, mapas: List<Pacote> = emptyList(), voz: Pacote? = null, extras: List<Pacote> = emptyList()): List<Pacote> {
        val porId = disponiveis.groupBy { it.id }.mapValues { (_, versoes) -> versoes.maxBy { it.versao } }
        var resta = espaco
        fun escolher(versoes: List<String>) = listOfNotNull(versoes.mapNotNull(porId::get).firstOrNull { it.tamanho <= resta }?.also { resta -= it.tamanho })
        val fala = listOfNotNull(voz?.takeIf { it.tamanho <= resta }?.also { resta -= it.tamanho })
        val primeiro = escolher(PRIORIDADE.first())
        val cabem = mapas.takeIf { todos -> todos.sumOf { it.tamanho } <= resta }.orEmpty().also { todos -> resta -= todos.sumOf { it.tamanho } }
        val escrita = extras.filter { it.tamanho * 8 <= espaco && it.tamanho <= resta }.onEach { resta -= it.tamanho }
        return fala + primeiro + cabem + escrita + PRIORIDADE.drop(1).flatMap(::escolher)
    }
}

/** Projeto público do GitHub, a partir do que a pessoa digitar: "torvalds/linux" ou o endereço da página. */
object Projeto {
    val SUGERIDOS = listOf("torvalds/linux", "git/git", "python/cpython", "victorchavespc/bornal")

    fun ler(digitado: String): String? {
        val texto = digitado.trim().removeSuffix("/")
        val caminho = when {
            "://" in texto -> runCatching { URI(texto) }.getOrNull()?.takeIf { it.host?.lowercase(Locale.ROOT)?.removePrefix("www.") == "github.com" }?.path ?: return null
            texto.startsWith("github.com/") -> texto.removePrefix("github.com")
            else -> "/$texto"
        }
        val partes = caminho.trim('/').split('/')
        if (partes.size < 2) return null
        val dono = partes[0]
        val nome = partes[1].removeSuffix(".git")
        return "$dono/$nome".takeIf { DONO.matches(dono) && NOME.matches(nome) && nome.any { it != '.' } }
    }

    fun pacote(projeto: String, hoje: String): Pacote {
        val arquivo = projeto.replace('/', '-').lowercase(Locale.ROOT)
        // HEAD é o ramo principal, tenha ele o nome que tiver.
        return Pacote("codigo/$arquivo", projeto, TipoItem.CODIGO, hoje, "https://codeload.github.com/$projeto/zip/HEAD", 0, "biblioteca/codigo/$arquivo.zip")
    }

    private val DONO = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})")
    private val NOME = Regex("[A-Za-z0-9._-]{1,100}")
}
