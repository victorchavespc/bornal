package io.github.victorchavespc.bornal.farol

import io.github.victorchavespc.bornal.nucleo.Figura
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Tabela
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.semRepetir

/** As partes de um guia escritas como página: a mesma coisa no Farol e no papel, cada um com a sua folha de estilo. */
internal fun RoupaDaPagina.secoes(guia: Guia): String = buildString {
    guia.secoes.forEach { secao ->
        append(if (secao.sozinho) "<section class='sozinho'><h2>${secao.titulo.html()}</h2>" else "<h2>${secao.titulo.html()}</h2>")
        secao.texto.forEach { append("<p>${it.html()}</p>") }
        if (secao.passos.isNotEmpty()) append(linhas("ol", secao.passos, secao.explicaPassos, secao.dosPassos, guia.tema))
        if (secao.itens.isNotEmpty()) append(linhas("ul", secao.itens, secao.explicaItens, secao.dosItens, guia.tema))
        secao.tabela?.let { append(tabela(it)) }
        if (secao.sozinho) append("</section>")
    }
}

private fun RoupaDaPagina.linhas(marca: String, textos: List<String>, explicacoes: Map<Int, String>, figuras: Map<Int, Figura>, tema: Tema) =
    textos.withIndex().joinToString("", "<$marca>", "</$marca>") { (i, texto) -> "<li>${texto.html()}${explicacoes[i]?.let { "<small class='porque'>${it.html()}</small>" }.orEmpty()}${figuras.semRepetir(i)?.let { quadro(it, tema) }.orEmpty()}</li>" }

private fun tabela(tabela: Tabela) = tabela.linhas.joinToString("", "<table><thead><tr>${tabela.cabecalho.joinToString("") { "<th>${it.html()}</th>" }}</tr></thead><tbody>", "</tbody></table>") { linha -> "<tr>${linha.joinToString("") { "<td>${it.html()}</td>" }}</tr>" }
