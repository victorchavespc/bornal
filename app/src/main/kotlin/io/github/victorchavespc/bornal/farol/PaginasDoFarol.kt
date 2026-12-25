package io.github.victorchavespc.bornal.farol

import android.content.Context
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Biblioteca
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Endereco
import io.github.victorchavespc.bornal.nucleo.Entrega
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.Pedido
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Vitrine
import io.github.victorchavespc.bornal.nucleo.noCelular
import io.github.victorchavespc.bornal.ui.nome
import io.github.victorchavespc.bornal.ui.tamanhoLegivel
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date

/** Tudo o que o Farol responde. Só existe caminho para guias, mural e itens do índice: não há como pedir outra coisa. */
class PaginasDoFarol(
    private val contexto: Context, private val pasta: () -> PastaBornal?, private val guias: () -> GuiasDoApp?, private val biblioteca: Biblioteca,
    private val mural: Mural, private val comDocumentos: () -> Boolean, private val agora: () -> Long = System::currentTimeMillis,
) {
    fun responder(pedido: Pedido): Entrega {
        val partes = pedido.caminho.trim('/').split('/', limit = 3)
        return when (partes[0]) {
            "" -> inicio()
            "tema" -> Tema.entries.firstOrNull { it.pasta == partes.getOrNull(1) }?.let(::tema)
            "guia" -> guias()?.guia(partes.getOrNull(1))?.let(::guia)
            "busca" -> busca(pedido.consulta["q"].orEmpty())
            "livro" -> item(partes.getOrNull(1), TipoItem.BIBLIOTECA)?.let { livro(it, pedido.caminho.trimStart('/').split('/', limit = 3).getOrElse(2) { "" }) }
            "mural" -> if (pedido.metodo == "POST") recado(pedido) else mural()
            "escrever" -> escrever(null)
            "instalar" -> instalar()
            "Bornal.apk" -> arquivo(PastaBornal.INSTALADOR, "application/vnd.android.package-archive", "Bornal.apk")
            "bornal.json" -> vitrine().let { Entrega.texto("application/json; charset=utf-8", it.paraTexto()) }
            "pacote" -> itens().firstOrNull { it.caminho == Endereco.decodificar(pedido.caminho.substringAfter("/pacote/", "")) }?.let { arquivo(it.caminho, "application/octet-stream", it.caminho.substringAfterLast('/')) }
            else -> null
        } ?: pagina(contexto.getString(R.string.pagina_nao_existe), "", 404)
    }

    private fun t(texto: Int, vararg dados: Any) = contexto.getString(texto, *dados).html()

    private fun vitrine() = Vitrine.de(pasta()?.lerIndice() ?: throw java.io.IOException("Sem pasta"), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong()) { it.tipo != TipoItem.DOCUMENTO || comDocumentos() }

    private fun itens(): List<ItemIndice> = vitrine().itens

    /** Um código curto no lugar do caminho: o endereço não revela nomes de pasta e nunca leva a outro arquivo. */
    private fun ItemIndice.codigo() = MessageDigest.getInstance("SHA-256").digest(caminho.toByteArray()).take(6).joinToString("") { "%02x".format(it) }

    private fun item(codigo: String?, tipo: TipoItem) = itens().firstOrNull { it.tipo == tipo && it.codigo() == codigo }

    private fun arquivo(caminho: String, tipo: String, nome: String): Entrega {
        val pasta = pasta()!!
        val arquivo = pasta.paraEntregar(caminho)
        val seguro = nome.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return Entrega(200, tipo, arquivo.length(), mapOf("Content-Disposition" to "attachment; filename=\"$seguro\"; filename*=UTF-8''${Endereco.codificar(nome)}"), continua = true) { desde ->
            pasta.arquivos.abrir(caminho, desde)
        }
    }

    private fun inicio(): Entrega {
        val itens = itens()
        val corpo = buildString {
            append("<p>${t(R.string.pagina_bem_vindo)}</p>${campoDeBusca("")}")
            append("<a class='cartao forte' href='/tema/${Tema.PRIMEIROS_SOCORROS.pasta}'><b>${t(Tema.PRIMEIROS_SOCORROS.nome())}</b></a>")
            append("<a class='cartao' href='/mural'><b>${t(R.string.mural_titulo)}</b><small>${t(R.string.mural_texto)}</small></a>")
            append("<h2>${t(R.string.pagina_guias)}</h2>")
            Tema.entries.filter { it != Tema.PRIMEIROS_SOCORROS }.forEach { append("<a class='cartao' href='/tema/${it.pasta}'><b>${t(it.nome())}</b></a>") }
            val livros = itens.filter { it.tipo == TipoItem.BIBLIOTECA }
            if (livros.isNotEmpty()) append("<h2>${t(R.string.pagina_livros)}</h2>")
            livros.forEach { append("<a class='cartao' href='/livro/${it.codigo()}/'><b>${it.nome.html()}</b></a>") }
            val outros = itens.filter { it.tipo != TipoItem.BIBLIOTECA }
            if (outros.isNotEmpty()) append("<h2>${t(R.string.pagina_arquivos)}</h2>")
            outros.forEach { append("<a class='cartao' href='/pacote/${Endereco.codificar(it.caminho)}'><b>${it.nome.html()}</b><small>${contexto.tamanhoLegivel(it.tamanho).html()}</small></a>") }
            append("<h2>${t(R.string.app_nome)}</h2><a class='cartao' href='/instalar'><b>${t(R.string.pagina_instalar)}</b></a>")
        }
        return pagina(contexto.getString(R.string.app_nome), corpo, inicio = true)
    }

    private fun tema(tema: Tema) = pagina(contexto.getString(tema.nome()), guias()?.doTema(tema).orEmpty().joinToString("") { cartao(it) })

    private fun cartao(guia: Guia) = "<a class='cartao' href='/guia/${guia.id}'><b>${guia.titulo.html()}</b><small>${guia.resumo.html()}</small></a>"

    private fun guia(guia: Guia) = pagina(guia.titulo, buildString {
        append("<p>${guia.resumo.html()}</p>")
        guia.ligar?.let { append("<a class='cartao forte' href='tel:${it.html()}'><b>${t(R.string.ligar_numero, it)}</b></a>") }
        append("<p class='nota'>${guia.revisor?.let { t(R.string.guia_revisado, it) } ?: t(R.string.guia_nao_revisado)}</p>")
        guia.secoes.forEach { secao ->
            append("<h2>${secao.titulo.html()}</h2>")
            secao.texto.forEach { append("<p>${it.html()}</p>") }
            if (secao.passos.isNotEmpty()) append(secao.passos.joinToString("", "<ol>", "</ol>") { "<li>${it.html()}</li>" })
            if (secao.itens.isNotEmpty()) append(secao.itens.joinToString("", "<ul>", "</ul>") { "<li>${it.html()}</li>" })
        }
        append("<h2>${t(R.string.guia_fontes)}</h2><ul>")
        guia.fontes.forEach { append("<li><a href='${it.endereco.html()}'>${it.nome.html()}</a></li>") }
        append("</ul>")
    })

    private fun campoDeBusca(consulta: String) =
        "<form action='/busca'><input name='q' type='search' value='${consulta.html()}' placeholder='${t(R.string.pagina_busca_dica)}' aria-label='${t(R.string.pagina_buscar)}'><button>${t(R.string.pagina_buscar)}</button></form>"

    private fun busca(consulta: String): Entrega {
        val procurado = consulta.trim().take(100)
        val achados = buildString {
            if (procurado.isEmpty()) return@buildString
            // Primeiros socorros continuam no topo: os guias vêm antes dos livros.
            guias()?.procurar(procurado).orEmpty().take(10).forEach { append(cartao(it)) }
            itens().filter { it.tipo == TipoItem.BIBLIOTECA }.forEach { livro ->
                val nele = runCatching { biblioteca.abrir(livro.caminho).procurar(procurado, 8) }.getOrDefault(emptyList())
                if (nele.isNotEmpty()) append("<h2>${livro.nome.html()}</h2>")
                nele.forEach { append("<a class='cartao' href='/livro/${livro.codigo()}/${Endereco.codificar(it.caminho)}'><b>${it.titulo.html()}</b></a>") }
            }
        }
        val corpo = campoDeBusca(procurado) + if (achados.isEmpty() && procurado.isNotEmpty()) "<p>${t(R.string.pagina_nada, procurado)}</p>" else achados
        return pagina(contexto.getString(R.string.pagina_buscar), corpo)
    }

    private fun livro(item: ItemIndice, codificado: String): Entrega {
        pasta()!!.paraEntregar(item.caminho)
        val livro = biblioteca.abrir(item.caminho)
        return when (val resposta = livro.responder(Endereco.decodificar(codificado))) {
            is Resposta.Desvio -> Entrega.desvio("/livro/${item.codigo()}/${Endereco.codificar(resposta.caminho)}")
            is Resposta.Pagina -> resposta.noCelular().let { pagina -> Entrega(200, pagina.tipo.let { if (it.startsWith("text/") && "charset" !in it) "$it; charset=utf-8" else it }, pagina.tamanho, mapOf("Content-Security-Policy" to SO_DAQUI)) { pagina.abrir() } }
            Resposta.NaoTem -> pagina(contexto.getString(R.string.leitor_sem_pagina), "", 404)
        }
    }

    private fun mural(): Entrega {
        val datas = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val recados = mural.todos()
        val corpo = "<p>${t(R.string.mural_texto)} ${t(R.string.mural_atualiza)}</p><a class='cartao forte' href='/escrever'><b>${t(R.string.mural_escrever)}</b></a>" +
            recados.joinToString("") { "<div class='cartao'><small>${it.quem.ifEmpty { contexto.getString(R.string.mural_sem_nome) }.html()}, ${datas.format(Date(it.quando)).html()}</small><p>${it.texto.html().replace("\n", "<br>")}</p></div>" }.ifEmpty { "<p>${t(R.string.mural_vazio)}</p>" }
        return pagina(contexto.getString(R.string.mural_titulo), corpo, cabeca = "<meta http-equiv='refresh' content='20'>")
    }

    private fun escrever(aviso: String?) = pagina(
        contexto.getString(R.string.mural_escrever),
        aviso?.let { "<p class='nota'>${it.html()}</p>" }.orEmpty() + "<form class='alto' method='post' action='/mural'><label>${t(R.string.mural_nome)}<input name='quem' maxlength='${Mural.MAIOR_NOME}' autocomplete='nickname'></label>" +
            "<label>${t(R.string.mural_recado)}<textarea name='texto' rows='5' maxlength='${Mural.MAIOR_TEXTO}' required></textarea></label><button>${t(R.string.mural_enviar)}</button></form>",
        if (aviso == null) 200 else 429,
    )

    private fun recado(pedido: Pedido): Entrega = when (mural.escrever(pedido.formulario["quem"].orEmpty(), pedido.formulario["texto"].orEmpty(), pedido.de.hostAddress.orEmpty(), agora())) {
        // Desvio depois de gravar: atualizar a página não envia de novo.
        Mural.Resultado.ESCRITO, Mural.Resultado.VAZIO -> Entrega.desvio("/mural")
        Mural.Resultado.DEPRESSA_DEMAIS -> escrever(contexto.getString(R.string.mural_cheio))
    }

    private fun instalar(): Entrega? {
        val instalador = pasta()?.lerIndice()?.itens?.firstOrNull { it.caminho == PastaBornal.INSTALADOR } ?: return null
        val passos = listOf(R.string.passar_permitir_1, R.string.passar_permitir_2, R.string.passar_permitir_3).joinToString("", "<ol>", "</ol>") { "<li>${t(it)}</li>" }
        return pagina(
            contexto.getString(R.string.pagina_instalar),
            "<a class='cartao forte' href='/Bornal.apk'><b>${t(R.string.pagina_baixar, instalador.versao.substringBefore(' '), contexto.tamanhoLegivel(instalador.tamanho))}</b></a>$passos" +
                "<h2>${t(R.string.passar_limite)}</h2><p>${t(R.string.passar_limite_texto)}</p><p>${t(R.string.pagina_ja_tem)}</p>",
        )
    }

    private fun pagina(titulo: String, corpo: String, codigo: Int = 200, inicio: Boolean = false, cabeca: String = ""): Entrega {
        val voltar = if (inicio) "" else "<a class='voltar' href='/'>${t(R.string.pagina_inicio)}</a>"
        val texto = "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>$cabeca<title>${titulo.html()}</title><style>$ESTILO</style></head>" +
            "<body><main>$voltar<h1>${titulo.html()}</h1>$corpo</main></body></html>"
        return Entrega.texto("text/html; charset=utf-8", texto, codigo, mapOf("Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"))
    }

    private companion object {
        const val SO_DAQUI = "default-src 'self' data: blob: 'unsafe-inline' 'unsafe-eval'; connect-src 'self' data: blob:; form-action 'self'; frame-ancestors 'self'"

        /** As cores do app, no claro e no escuro do aparelho de quem visita. */
        val ESTILO = """
            :root{--fundo:#faf6ee;--letra:#1c1a15;--cartao:#f1ebdf;--fraca:#4a4437;--marca:#1b5a41;--na-marca:#fff;--traco:#7b7363;color-scheme:light dark}
            @media(prefers-color-scheme:dark){:root{--fundo:#000;--letra:#f1ebdf;--cartao:#1d1a15;--fraca:#cec5b2;--marca:#e8b25e;--na-marca:#2b1a00;--traco:#968d7b}}
            *{box-sizing:border-box}body{margin:0;background:var(--fundo);color:var(--letra);font:18px/1.5 system-ui,sans-serif;overflow-wrap:anywhere}
            main{max-width:40rem;margin:auto;padding:1rem}h1{font-size:1.6rem;line-height:1.2;margin:.5rem 0 1rem}h2{font-size:1.2rem;margin:1.8rem 0 .6rem}a{color:var(--marca)}
            .cartao{display:block;background:var(--cartao);border-radius:12px;padding:.9rem 1rem;margin:.6rem 0;color:inherit;text-decoration:none}.cartao small{display:block;color:var(--fraca)}.cartao p{margin:.2rem 0 0}
            .forte,button{background:var(--marca);color:var(--na-marca)}.forte small{color:inherit}.nota{color:var(--fraca)}li{margin:.4rem 0}.voltar{display:inline-block;padding:.6rem 0}
            form{display:flex;gap:.5rem}form.alto{flex-direction:column}label{display:block}input,textarea,button{font:inherit;border-radius:12px;border:1px solid var(--traco);padding:.7rem .9rem;min-height:48px}
            input,textarea{width:100%;background:var(--fundo);color:inherit}button{border:0;font-weight:600}a:focus-visible,button:focus-visible,input:focus-visible,textarea:focus-visible{outline:3px solid var(--letra);outline-offset:2px}
        """.trimIndent().replace("\n", "")
    }
}

/** Todo texto passa por aqui antes de virar página: recado ou nome de livro nunca vira código. */
fun String.html(): String = buildString(length) {
    for (letra in this@html) when (letra) {
        '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); '\'' -> append("&#39;")
        else -> append(letra)
    }
}
