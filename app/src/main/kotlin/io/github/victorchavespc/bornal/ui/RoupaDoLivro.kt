package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceResponse
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.webkit.WebViewCompat
import io.github.victorchavespc.bornal.R

/** As letras do app, para as páginas que pedem pelo nome do arquivo: as dos livros e as do Farol. */
internal val LETRAS_DO_APP = mapOf("cartaz.ttf" to R.font.cartaz, "titulo.ttf" to R.font.titulo, "texto.ttf" to R.font.texto)

internal fun Color.css() = "#%06x".format(toArgb() and 0xFFFFFF)

/**
 * A cor depois de trocada pelo filtro que escurece a página: `invert(1) hue-rotate(180deg)`, com a conta que o navegador faz.
 * A troca desfaz a si mesma. Por isso serve também para achar a cor que, trocada, sai como esta.
 */
internal fun Color.trocada(): Color {
    val r = 1 - red; val g = 1 - green; val b = 1 - blue
    fun parte(valor: Float) = valor.coerceIn(0f, 1f)
    return Color(parte(-0.574f * r + 1.430f * g + 0.144f * b), parte(0.426f * r + 0.430f * g + 0.144f * b), parte(0.426f * r + 1.430f * g - 0.856f * b))
}

/**
 * A roupa das páginas dos livros. As de wiki (Wikipédia, Wikivoyage, Wikilivros e outras) ganham a letra, o papel e as cores do app,
 * figura do tamanho da tela e tabela larga que rola sozinha, sem encolher o resto. Livro de outro tipo tem desenho próprio e fica como é.
 * À noite, toda página escurece do mesmo jeito, sem depender do livro: as cores trocam, e as figuras voltam às delas.
 */
internal object RoupaDoLivro {
    /** Endereço das letras dentro do livro. Nome que nenhum livro usa. */
    const val PASTA = ".bornal/"

    /** O navegador embutido se atualiza pela loja. No celular que ficou anos na gaveta ele é o de fábrica: no Android 10, de 2019. */
    fun navegadorAntigo(contexto: Context): Boolean = (WebViewCompat.getCurrentWebViewPackage(contexto)?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0) < PRIMEIRO_COM_HAS

    /** [antigo]: a mesma roupa, só com o que todo navegador entende. Para ele, uma palavra desconhecida anula a regra inteira. */
    fun estilo(paleta: Paleta, antigo: Boolean = false): String = buildString {
        // A luz vermelha é um filtro do app por cima da página pronta: por baixo dele, a página é a escura.
        val cores = (if (paleta == Paleta.LUZ_VERMELHA) Paleta.ESCURA else paleta).esquema
        val escuro = cores.background.luminance() < 0.5f
        fun Color.naPagina() = (if (escuro) trocada() else this).css()
        append("<style>")
        for ((nome, familia, peso) in listOf(Triple("cartaz.ttf", "BornalCartaz", "800"), Triple("titulo.ttf", "BornalTitulo", "700"), Triple("texto.ttf", "BornalTexto", "400 700")))
            append("@font-face{font-family:$familia;font-weight:$peso;font-display:block;src:url(/$PASTA$nome)}")
        cores.run {
            append(":root{--b-papel:${background.naPagina()};--b-tinta:${onBackground.naPagina()};--b-fraca:${onSurfaceVariant.naPagina()};--b-cartao:${surfaceContainer.naPagina()};")
            append("--b-campo:${surfaceContainerHigh.naPagina()};--b-traco:${outlineVariant.naPagina()};--b-marca:${primary.naPagina()}}")
        }
        append(if (antigo) semNovidades(WIKI) + WIKI_ANTIGA else WIKI)
        // Vai à parte: a troca para o navegador antigo não entende uma regra dentro da outra.
        append("@media(min-width:44rem){${if (antigo) semNovidades(WIKI_LARGA) else WIKI_LARGA}}")
        if (escuro) append(if (antigo) "html{background:${cores.background.css()}!important}" + semNovidades(NOITE_ANTIGA) else NOITE)
        append("</style>")
    }.replace(Regex("\n\\s*"), "")

    /** Abre cada `:is(a,b)` em duas regras e deixa de fora a escolha que pede `:has()` ou um `:not()` com mais de uma peça. */
    private fun semNovidades(folha: String): String = Regex("([^{}]+)(\\{[^}]*\\})").findAll(folha).joinToString("") { regra ->
        val escolhas = separar(regra.groupValues[1].trim()).flatMap(::abrirEscolhas).filterNot { ":has(" in it || Regex(":not\\([^)]*[ ,]").containsMatchIn(it) }
        if (escolhas.isEmpty()) "" else escolhas.joinToString(",") + regra.groupValues[2]
    }

    private fun abrirEscolhas(escolha: String): List<String> {
        val comeco = escolha.indexOf(":is(")
        if (comeco < 0) return listOf(escolha)
        var abertos = 0
        val fim = (comeco + 3 until escolha.length).first { i -> when (escolha[i]) { '(' -> abertos++; ')' -> abertos-- }; abertos == 0 }
        return separar(escolha.substring(comeco + 4, fim)).flatMap { abrirEscolhas(escolha.take(comeco) + it + escolha.substring(fim + 1)) }
    }

    /** Pelas vírgulas de fora dos parênteses. */
    private fun separar(lista: String): List<String> {
        var abertos = 0
        val cortes = lista.indices.filter { i -> when (lista[i]) { '(' -> abertos++; ')' -> abertos-- }; lista[i] == ',' && abertos == 0 }
        return (listOf(-1) + cortes).zip(cortes + lista.length) { de, ate -> lista.substring(de + 1, ate).trim() }
    }

    /** Nulo quando o pedido não é de uma letra do app. */
    @SuppressLint("ResourceType") // Letra é um arquivo como outro qualquer, mas a anotação do Android só espera "raw".
    fun letra(contexto: Context, caminho: String): WebResourceResponse? {
        val arquivo = LETRAS_DO_APP[caminho.takeIf { it.startsWith(PASTA) }?.removePrefix(PASTA)] ?: return null
        return WebResourceResponse("font/ttf", null, contexto.resources.openRawResource(arquivo))
    }

    /** O Chromium em que chegou o `:has()`, a mais nova das escolhas usadas aqui. */
    private const val PRIMEIRO_COM_HAS = 105

    /** Figura de fundo transparente e traço preto, como fórmula química, sumiria no escuro: ganha um papel por trás. */
    private const val NOITE = """
        html{filter:invert(1) hue-rotate(180deg);background:#fff}
        img,video,svg image,.mwe-math-element{filter:invert(1) hue-rotate(180deg)}
        body.mediawiki :is(figure,.infobox,.thumb,.gallerybox) img{background:#ece5d4}
    """

    /** Antes, o filtro da raiz não alcançava o papel atrás da página: em volta do texto, a noite ficava branca. Aqui só o corpo é trocado, e a raiz já nasce escura. */
    private const val NOITE_ANTIGA = """
        body,img,video,svg image,.mwe-math-element{filter:invert(1) hue-rotate(180deg)}
        body.mediawiki :is(figure,.infobox,.thumb,.gallerybox) img{background:#ece5d4}
    """

    /**
     * As páginas de wiki trazem as cores em nomes (`--color-base` e outros), e basta trocar o valor deles.
     * O resto vence as regras do livro por ser mais específico. As edições sem figuras guardam o lugar delas em branco: ele sai.
     * `#content` e `#titleHeading` são do modelo antigo de página, que alguns livros ainda usam.
     * A folga do fim é maior que qualquer barra de navegação do Android: a página passa por trás dela.
     */
    private const val WIKI = """
        html:root:root:root{--color-base:var(--b-tinta);--color-emphasized:var(--b-tinta);--color-subtle:var(--b-fraca);--color-progressive:var(--b-marca);--color-progressive--hover:var(--b-marca);
        --color-progressive--active:var(--b-marca);--color-visited:var(--b-marca);--background-color-base:var(--b-papel);--background-color-neutral-subtle:var(--b-cartao);--background-color-neutral:var(--b-campo);
        --background-color-interactive-subtle:var(--b-cartao);--border-color-base:var(--b-traco);--border-color-subtle:var(--b-traco);--border-color-muted:var(--b-traco)}
        html body.mediawiki{margin:0;border:0;background:var(--b-papel);color:var(--b-tinta);font-family:BornalTexto,sans-serif;overflow-wrap:break-word}
        body.mediawiki:not(:has(.mw-page-container,#content)){padding:4px 16px 72px}
        body.mediawiki #content{border:0;padding-bottom:64px!important;background:none!important}
        body.mediawiki .mw-page-container{max-width:46rem;padding:4px 16px 72px;background:none}
        body.mediawiki .mw-body-header::after{display:none}
        body.mediawiki .vector-body{font-size:1.0625rem;line-height:1.55}
        body.mediawiki :is(h1.firstHeading,#titleHeading){margin:12px 0 14px!important;padding:0;border:0;background:none!important;font:800 2.1rem/1.08 BornalCartaz,sans-serif;text-wrap:balance}
        body.mediawiki .mw-parser-output [style*=font-family]{font-family:inherit!important}
        body.mediawiki .mw-parser-output .mw-heading{margin:0;padding:0;border:0}
        body.mediawiki .mw-parser-output :is(h2,h3,h4,h5,h6){margin:1.6em 0 .5em;padding:0;border:0;font-family:BornalTitulo,sans-serif;font-weight:700;line-height:1.22;text-wrap:balance}
        body.mediawiki .mw-parser-output h2{font-size:1.5rem}
        body.mediawiki .mw-parser-output h3{font-size:1.22rem}
        body.mediawiki .mw-parser-output :is(h4,h5,h6){font-size:1.06rem}
        body.mediawiki .mw-parser-output p{margin:0 0 .9em}
        body.mediawiki :is(.mw-parser-output,.catlinks,.zim-footer) a:not(.new){color:var(--b-marca);text-decoration:underline;text-decoration-thickness:1px;text-underline-offset:.2em;text-decoration-color:color-mix(in srgb,currentColor 45%,transparent)}
        body.mediawiki .mw-parser-output .reference a{text-decoration:none}
        body.mediawiki a.external.external{padding-right:0!important;background-image:none!important}
        body.mediawiki a.external:not(.plainlinks a,:has(img))::after{content:"\2060\2197";font-size:.85em}
        body.mediawiki .mw-parser-output pre{overflow-x:auto;margin:0 0 1em;padding:14px 16px;border:0;border-radius:18px;background:var(--b-cartao)}
        body.mediawiki .mw-parser-output .mwe-math-element{display:inline-block;max-width:100%;overflow:auto hidden;vertical-align:middle}
        body.mediawiki .mw-parser-output img{border-radius:12px}
        body.mediawiki .mw-parser-output img:not(table img,[class*=mwe-math]){max-width:100%;height:auto}
        body.mediawiki .mw-parser-output img[src*=alt-text-clip]{display:none!important}
        body.mediawiki .mw-parser-output figure:is([typeof~='mw:File/Thumb'],[typeof~='mw:File/Frame']){float:none;width:auto!important;max-width:100%;margin:0 0 20px;padding:0;border:0;background:none;text-align:center}
        body.mediawiki .mw-parser-output figure:is([typeof~='mw:File/Thumb'],[typeof~='mw:File/Frame']) :is(img,video){display:block;width:auto;width:min(100%,attr(width px,100%)*1.7);max-width:100%;height:auto;margin:auto;border:0;border-radius:18px}
        body.mediawiki .mw-parser-output figure:is([typeof~='mw:File/Thumb'],[typeof~='mw:File/Frame']) figcaption{display:block;padding:8px 4px 0;border:0;background:none;color:var(--b-fraca);font-size:.92rem;line-height:1.4;text-align:start}
        body.mediawiki .mw-parser-output .thumb{float:none;width:auto!important;max-width:100%;margin:0 0 20px;border:0}
        body.mediawiki .mw-parser-output .thumb .thumbinner{width:auto!important;max-width:100%!important;padding:0;border:0;background:none}
        body.mediawiki .mw-parser-output .thumb .thumbcaption{padding:8px 4px 0;color:var(--b-fraca);font-size:.92rem;line-height:1.4}
        body.mediawiki .mw-parser-output table{max-width:100%}
        body.mediawiki .mw-parser-output :is(.infobox,.toccolours){float:none!important;box-sizing:border-box;width:100%!important;margin:0 0 20px!important;padding:12px;border:0!important;border-radius:24px!important;background:var(--b-cartao)!important;color:inherit;font-size:.95rem!important;line-height:1.45;overflow-wrap:anywhere}
        body.mediawiki .mw-parser-output :is(.infobox,.toccolours) table{max-width:100%;margin-left:0!important;margin-right:0!important}
        body.mediawiki .mw-parser-output :is(.infobox,.toccolours) :is(th,td:first-child){overflow-wrap:break-word}
        body.mediawiki .mw-parser-output .toccolours img{max-width:100%!important;height:auto}
        body.mediawiki .mw-parser-output .wikitable{display:block;width:fit-content;overflow-x:auto;border:0;border-radius:18px;background:var(--b-cartao);font-size:.9rem;line-height:1.4}
        body.mediawiki .mw-parser-output .wikitable :is(td,th){padding:.45em .6em;border-color:var(--b-traco)}
        body.mediawiki .mw-parser-output .ambox{box-sizing:border-box;width:100%!important;margin:0 0 16px!important;border-width:0 0 0 6px;border-radius:14px;background:var(--b-cartao);font-size:.95rem;line-height:1.45}
        body.mediawiki .mw-parser-output .navbox,body.mediawiki .mw-parser-output .navbox :is(table,tbody,tr,th,td){display:block;box-sizing:border-box;width:auto!important;max-width:100%;padding:0!important;border:0!important;background:none!important;text-align:start}
        body.mediawiki .mw-parser-output .navbox{margin:20px 0 0;padding:14px 16px!important;border-radius:18px;background:var(--b-cartao)!important;font-size:.95rem;line-height:1.5}
        body.mediawiki .mw-parser-output .navbox .navbox{margin:0;padding:0!important}
        body.mediawiki .mw-parser-output .navbox th{margin:.7em 0 .15em;font-weight:700}
        body.mediawiki .catlinks{margin:20px 0 0;padding:12px 16px;border:0;border-radius:18px;background:var(--b-cartao);font-size:.95rem;line-height:1.5}
        body.mediawiki .zim-footer{margin-top:28px;padding:16px 0 0;border-top:2px dashed var(--b-traco);color:var(--b-fraca);font-size:.92rem}
    """

    /** No tablet, a página fica no meio, com linha de tamanho bom de ler, e o quadro de resumo volta para o lado do texto. */
    private const val WIKI_LARGA = """
        body.mediawiki :is(#content,.mw-page-container){max-width:48rem;margin:0 auto!important}
        body.mediawiki .mw-parser-output :is(.infobox,.toccolours[style*=float],.toccolours.float-right){float:right!important;width:20rem!important;margin:4px 0 20px 28px!important}
    """

    /** O que as regras de fora faziam, sem olhar o que há dentro da página: a folga é sempre do corpo, e as molduras de dentro ficam sem a delas. */
    private const val WIKI_ANTIGA = """
        body.mediawiki{padding:4px 16px 72px}
        body.mediawiki .mw-page-container{padding:0}
        body.mediawiki #content{margin:0;padding:0!important}
        body.mediawiki .mw-parser-output img:not([class*=mwe-math]){max-width:100%;height:auto}
        body.mediawiki .mw-parser-output table img{max-width:none}
    """
}
