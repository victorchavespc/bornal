package io.github.victorchavespc.bornal.impressao

import android.content.Context
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.farol.RoupaDaPagina
import io.github.victorchavespc.bornal.farol.html
import io.github.victorchavespc.bornal.farol.secoes
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.ui.lembrete

/** Uma página pronta para o papel. [nome] é o que aparece na fila da impressora e no arquivo PDF. */
class Impresso(val nome: String, val pagina: String)

/** Uma parte de um formulário. Vazia, sai com tantas [linhas] para escrever à mão. */
data class Campo(val nome: String, val valor: String, val linhas: Int = 2)

/**
 * O que o Bornal põe no papel: guia, assunto inteiro, plano de família, ficha médica e caminho.
 * Preto no branco e sem fundo pintado: gasta pouca tinta, e a cópia da cópia continua legível.
 */
internal class Impressos(private val contexto: Context) {
    private val roupa = RoupaDaPagina(contexto)

    fun guia(guia: Guia) = folha(guia.titulo, umGuia(guia))

    /** Todos os guias de um assunto, cada um a partir de uma folha nova, com a lista deles na primeira. */
    fun guias(titulo: String, guias: List<Guia>) = folha(titulo, "<h1>${titulo.html()}</h1><ul>${guias.joinToString("") { "<li>${it.titulo.html()}</li>" }}</ul>" + guias.joinToString("") { "<article>${umGuia(it)}</article>" })

    /** Um formulário: o que está preenchido sai escrito, e o que falta sai com linhas, para completar à caneta. */
    fun formulario(titulo: String, campos: List<Campo>, nota: String? = null) = folha(
        titulo, "<h1>${titulo.html()}</h1>" + nota?.let { "<p class='nota'>${it.html()}</p>" }.orEmpty() +
            campos.joinToString("") { (nome, valor, linhas) -> "<div class='campo'><h2>${nome.html()}</h2>${if (valor.isBlank()) "<div class='linha'></div>".repeat(linhas) else "<p>${valor.comLinhas()}</p>"}</div>" },
    )

    /** Uma lista em ordem, como as curvas de um caminho. */
    fun passos(titulo: String, texto: String, passos: List<String>) =
        folha(titulo, "<h1>${titulo.html()}</h1><p>${texto.html()}</p><ol>${passos.joinToString("") { "<li>${it.html()}</li>" }}</ol>")

    private fun umGuia(guia: Guia) = buildString {
        append("<h1>${guia.titulo.html()}</h1><p class='resumo'>${guia.resumo.html()}</p>")
        guia.ligar?.let { append("<p class='ligar'>${contexto.getString(R.string.ligar_numero, it).html()}</p>") }
        append(roupa.secoes(guia))
        append("<footer><p>${contexto.getString(guia.lembrete).html()}</p>")
        guia.pratica?.let { append("<p>${contexto.getString(R.string.guia_pratica, it).html()}</p>") }
        append("<p>${contexto.getString(R.string.impresso_fontes, guia.consulta.split("-").reversed().joinToString("/")).html()}</p><ul>")
        guia.fontes.forEach { append("<li>${it.nome.html()}: ${it.endereco.html()}</li>") }
        append("</ul></footer>")
    }

    private fun folha(nome: String, corpo: String) = Impresso(
        nome,
        "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'><title>${nome.html()}</title><style>$LETRAS$FOLHA</style></head><body>$corpo<p class='assinatura'>${contexto.getString(R.string.impresso_assinatura).html()}</p></body></html>",
    )

    private fun String.comLinhas() = trim().lines().joinToString("<br>") { it.html() }

    private companion object {
        val LETRAS = listOf(Triple("cartaz.ttf", "Cartaz", "800"), Triple("titulo.ttf", "Titulo", "700"), Triple("texto.ttf", "Texto", "400 700"))
            .joinToString("") { (arquivo, familia, peso) -> "@font-face{font-family:$familia;font-weight:$peso;src:url(/letras/$arquivo)}" }

        /** A margem da folha é da impressão, em [Impressora]. Passo, figura e linha de tabela não se partem entre duas folhas, e título não fica sozinho no pé. */
        val FOLHA = """
            *{box-sizing:border-box}html{background:#fff}body{margin:0;color:#000;font:11pt/1.4 Texto,sans-serif;overflow-wrap:break-word}
            h1{font:800 25pt/1.08 Cartaz,sans-serif;margin:0 0 8pt}h2{font:700 13.5pt/1.25 Titulo,sans-serif;margin:16pt 0 5pt;break-after:avoid;page-break-after:avoid}
            p{margin:0 0 6pt;orphans:3;widows:3}small{display:block;font-size:9.5pt;line-height:1.35}
            .resumo{font:700 12.5pt/1.3 Titulo,sans-serif}.ligar{display:inline-block;margin:2pt 0 4pt;padding:4pt 12pt;border:1.5pt solid #000;border-radius:8pt;font-weight:700;font-size:13pt}
            ol,ul{list-style:none;margin:0 0 4pt;padding:0}li{position:relative;margin:0 0 6pt;break-inside:avoid;page-break-inside:avoid}
            ol{counter-reset:passo}ol li{counter-increment:passo;min-height:17pt;padding-left:26pt}ol li::before{content:counter(passo);position:absolute;left:0;top:0;width:17pt;height:17pt;border:1.2pt solid #000;border-radius:5pt;font-weight:700;font-size:10pt;line-height:14.6pt;text-align:center}
            ul li{padding-left:14pt}ul li::before{content:'';position:absolute;left:0;top:7pt;width:7pt;height:0;border-top:2pt solid #000}
            .quadro{width:200pt;max-width:100%;margin:5pt 0 2pt;border:.8pt solid #000;border-radius:8pt;overflow:hidden}.quadro svg{display:block;width:100%;height:auto;fill:#000}
            table{width:100%;margin:5pt 0 8pt;border-collapse:collapse;line-height:1.3}thead{display:table-header-group}tr{break-inside:avoid;page-break-inside:avoid}th,td{padding:4pt 7pt;border:.6pt solid #000;text-align:left;vertical-align:top}th{font-size:9.5pt}td:first-child{font-weight:700}
            .sozinho{margin:14pt 0 8pt;padding:0 0 0 10pt;border-left:3pt solid #000}.sozinho h2{margin-top:0}
            footer{margin-top:16pt;padding-top:6pt;border-top:.6pt solid #000;font-size:8.5pt;line-height:1.35;overflow-wrap:anywhere}footer li{margin:0 0 2pt}footer ul li::before{top:5pt;border-top-width:1.2pt}
            .nota,.assinatura{font-size:9pt}.assinatura{margin-top:12pt}article{break-before:page;page-break-before:always}
            .campo{break-inside:avoid;page-break-inside:avoid}.campo h2{margin:9pt 0 0}.campo p{font-size:13pt}.linha{height:22pt;border-bottom:.6pt solid #000}
        """.replace(Regex("\n\\s*"), "")
    }
}
