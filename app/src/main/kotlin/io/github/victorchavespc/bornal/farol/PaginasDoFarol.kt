package io.github.victorchavespc.bornal.farol

import android.content.Context
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Biblioteca
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Endereco
import io.github.victorchavespc.bornal.nucleo.Entrega
import io.github.victorchavespc.bornal.nucleo.Figura
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.Pedido
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.Tabela
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Vitrine
import io.github.victorchavespc.bornal.nucleo.noCelular
import io.github.victorchavespc.bornal.nucleo.semRepetir
import io.github.victorchavespc.bornal.ui.NA_FRENTE
import io.github.victorchavespc.bornal.ui.PONTO
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.ParteDaPolitica
import io.github.victorchavespc.bornal.ui.RISCOS
import io.github.victorchavespc.bornal.ui.lembrete
import io.github.victorchavespc.bornal.ui.nome
import io.github.victorchavespc.bornal.ui.tamanhoLegivel
import java.security.MessageDigest
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** Tudo o que o Farol responde. Só existe caminho para guias, mural e itens do índice: não há como pedir outra coisa. */
class PaginasDoFarol(
    private val contexto: Context, private val pasta: () -> PastaBornal?, private val guias: () -> GuiasDoApp?, private val biblioteca: Biblioteca,
    private val mural: Mural, private val comDocumentos: () -> Boolean, private val agora: () -> Long = System::currentTimeMillis,
) {
    private val roupa = RoupaDaPagina(contexto)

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
            "riscos" -> riscos()
            "letras" -> roupa.letra(partes.getOrNull(1))
            "marca.svg" -> roupa.marca
            "Bornal.apk" -> arquivo(PastaBornal.INSTALADOR, "application/vnd.android.package-archive", "Bornal.apk")
            "bornal.json" -> vitrine().let { Entrega.texto("application/json; charset=utf-8", it.paraTexto()) }
            "pacote" -> itens().firstOrNull { it.caminho == Endereco.decodificar(pedido.caminho.substringAfter("/pacote/", "")) }?.let { arquivo(it.caminho, "application/octet-stream", it.caminho.substringAfterLast('/')) }
            else -> null
        } ?: pagina(contexto.getString(R.string.pagina_nao_existe), vazio(R.drawable.gravura_livros), 404)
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
            append("<p>${t(R.string.pagina_bem_vindo)}</p>${campoDeBusca("")}${NA_FRENTE.joinToString("") { cartao(it, " largo") }}")
            append("<a class='folheto largo ${Papel.RIO.classe}' href='/mural'><span><b>${t(R.string.mural_titulo)}</b><small>${t(R.string.mural_texto)}</small></span>${roupa.desenho(R.drawable.gravura_pombo)}</a>")
            append("<h2>${t(R.string.pagina_guias)}</h2><div class='grade'>${(Tema.entries - NA_FRENTE).joinToString("") { cartao(it) }}</div>")
            val (livros, outros) = itens.partition { it.tipo == TipoItem.BIBLIOTECA }
            append(lista(t(R.string.pagina_livros), livros.map { linha("/livro/${it.codigo()}/", it.nome) }))
            append(lista(t(R.string.pagina_arquivos), outros.map { linha("/pacote/${Endereco.codificar(it.caminho)}", it.nome, contexto.tamanhoLegivel(it.tamanho)) }))
            append("<h2>${t(R.string.app_nome)}</h2><a class='folheto largo ${Papel.MANDACARU.classe}' href='/instalar'><span><b>${t(R.string.pagina_instalar)}</b></span>${roupa.desenho(R.drawable.gravura_bornal)}</a>")
            append("<p class='nota'><a href='/riscos'>${t(R.string.riscos_titulo)}</a></p>")
        }
        val hora = Instant.ofEpochMilli(agora()).atZone(ZoneId.systemDefault()).hour
        val nome = contexto.getString(R.string.app_nome)
        return pagina(nome, corpo, ceu = "<header class='ceu'>${roupa.ceu(noite = hora < 6 || hora >= 18)}<h1>${nome.html()}</h1></header>", alto = "", voltar = null)
    }

    private fun quantos(tema: Tema) = guias()?.doTema(tema).orEmpty().size.let { contexto.resources.getQuantityString(R.plurals.guias_quantos, it, it).html() }

    private fun cartao(tema: Tema, jeito: String = "") =
        "<a class='folheto$jeito ${tema.classe}' href='/tema/${tema.pasta}' ${roupa.nomeDaPassagem(tema)}><span><b>${t(tema.nome())}</b><small>${quantos(tema)}</small></span>${roupa.gravura(tema)}</a>"

    private fun linha(para: String, nome: String, texto: String? = null) = "<a class='linha' href='$para'><span><b>${nome.html()}</b>${texto?.let { "<small>${it.html()}</small>" }.orEmpty()}</span></a>"

    private fun linha(guia: Guia) = linha("/guia/${guia.id}", guia.titulo, guia.resumo)

    /** Linhas coladas, de cantos redondos só nas pontas, como no app. Sem linhas, nem o título aparece. */
    private fun lista(titulo: String, linhas: List<String>) = if (linhas.isEmpty()) "" else (if (titulo.isEmpty()) "" else "<h2>$titulo</h2>") + "<div class='lista'>${linhas.joinToString("")}</div>"

    private fun capa(classe: String, titulo: String, texto: String, desenho: String, passagem: String = "") =
        "<header class='folheto capa $classe' $passagem><div><h1>${titulo.html()}</h1>${if (texto.isEmpty()) "" else "<p>$texto</p>"}</div>$desenho</header>"

    private fun vazio(desenho: Int, texto: String = "") = "<div class='vazio'>${roupa.desenho(desenho)}$texto</div>"

    private fun tema(tema: Tema) = contexto.getString(tema.nome()).let { nome ->
        pagina(nome, lista("", guias()?.doTema(tema).orEmpty().map(::linha)), alto = capa(tema.classe, nome, quantos(tema), roupa.gravura(tema), roupa.nomeDaPassagem(tema)))
    }

    private fun guia(guia: Guia) = pagina(guia.titulo, voltar = "/tema/${guia.tema.pasta}" to contexto.getString(guia.tema.nome()), corpo = buildString {
        append("<p class='resumo'>${guia.resumo.html()}</p><p class='nota'>${t(guia.lembrete)} <a href='/riscos'>${t(R.string.riscos_titulo)}</a></p>")
        guia.ligar?.let { append("<a class='botao socorro' href='tel:${it.html()}'>${roupa.desenho(R.drawable.ic_ligar)}${t(R.string.ligar_numero, it)}</a>") }
        guia.secoes.forEach { secao ->
            append(if (secao.sozinho) "<section class='sozinho'><h2>${secao.titulo.html()}</h2>" else "<h2>${secao.titulo.html()}</h2>")
            secao.texto.forEach { append("<p>${it.html()}</p>") }
            if (secao.passos.isNotEmpty()) append(linhas("ol", secao.passos, secao.explicaPassos, secao.dosPassos, guia.tema))
            if (secao.itens.isNotEmpty()) append(linhas("ul", secao.itens, secao.explicaItens, secao.dosItens, guia.tema))
            secao.tabela?.let { append(tabela(it)) }
            if (secao.sozinho) append("</section>")
        }
        append(lista(t(R.string.guia_veja), guias()?.ligados(guia).orEmpty().map(::linha)))
        append("<h2>${t(R.string.guia_fontes)}</h2><ul>")
        guia.fontes.forEach { append("<li><a href='${it.endereco.html()}'>${it.nome.html()}</a></li>") }
        append("</ul>")
    })

    private fun riscos() = pagina(contexto.getString(R.string.riscos_titulo), buildString {
        ParteDaPolitica.ler(contexto.assets.open(RISCOS).bufferedReader().use { it.readText() }).forEach { parte ->
            if (parte.titulo.isNotEmpty()) append("<h2>${parte.titulo.html()}</h2>")
            val (itens, texto) = parte.linhas.partition { it.startsWith(PONTO) }
            if (itens.isNotEmpty()) append(itens.joinToString("", "<ul>", "</ul>") { "<li>${it.removePrefix(PONTO).html()}</li>" })
            texto.forEach { append("<p>${it.html()}</p>") }
        }
    })

    private fun linhas(marca: String, textos: List<String>, explicacoes: Map<Int, String>, figuras: Map<Int, Figura>, tema: Tema) =
        textos.withIndex().joinToString("", "<$marca>", "</$marca>") { (i, texto) -> "<li>${texto.html()}${explicacoes[i]?.let { "<small class='porque'>${it.html()}</small>" }.orEmpty()}${figuras.semRepetir(i)?.let { roupa.quadro(it, tema) }.orEmpty()}</li>" }

    private fun tabela(tabela: Tabela) = tabela.linhas.joinToString("", "<table><thead><tr>${tabela.cabecalho.joinToString("") { "<th>${it.html()}</th>" }}</tr></thead><tbody>", "</tbody></table>") { linha -> "<tr>${linha.joinToString("") { "<td>${it.html()}</td>" }}</tr>" }

    private fun campoDeBusca(consulta: String) =
        "<form class='busca' action='/busca' role='search'>${roupa.desenho(R.drawable.ic_buscar)}<input name='q' type='search' value='${consulta.html()}' placeholder='${t(R.string.pagina_busca_dica)}' aria-label='${t(R.string.pagina_buscar)}'><button>${t(R.string.pagina_buscar)}</button></form>"

    private fun busca(consulta: String): Entrega {
        val procurado = consulta.trim().take(100)
        val achados = buildString {
            if (procurado.isEmpty()) return@buildString
            // Primeiros socorros continuam no topo: os guias vêm antes dos livros.
            append(lista("", guias()?.procurar(procurado).orEmpty().take(10).map(::linha)))
            itens().filter { it.tipo == TipoItem.BIBLIOTECA }.forEach { livro ->
                val nele = runCatching { biblioteca.abrir(livro.caminho).procurar(procurado, 8) }.getOrDefault(emptyList())
                append(lista(livro.nome.html(), nele.map { linha("/livro/${livro.codigo()}/${Endereco.codificar(it.caminho)}", it.titulo) }))
            }
        }
        val corpo = campoDeBusca(procurado) + if (achados.isEmpty() && procurado.isNotEmpty()) vazio(R.drawable.gravura_livros, t(R.string.pagina_nada, procurado)) else achados
        return pagina(contexto.getString(R.string.pagina_buscar), corpo)
    }

    private fun livro(item: ItemIndice, codificado: String): Entrega {
        pasta()!!.paraEntregar(item.caminho)
        val livro = biblioteca.abrir(item.caminho)
        return when (val resposta = livro.responder(Endereco.decodificar(codificado))) {
            is Resposta.Desvio -> Entrega.desvio("/livro/${item.codigo()}/${Endereco.codificar(resposta.caminho)}")
            is Resposta.Pagina -> resposta.noCelular().let { pagina -> Entrega(200, pagina.tipo.let { if (it.startsWith("text/") && "charset" !in it) "$it; charset=utf-8" else it }, pagina.tamanho, mapOf("Content-Security-Policy" to SO_DAQUI)) { pagina.abrir() } }
            Resposta.NaoTem -> pagina(contexto.getString(R.string.leitor_sem_pagina), vazio(R.drawable.gravura_livros), 404)
        }
    }

    private fun mural(): Entrega {
        val datas = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val titulo = contexto.getString(R.string.mural_titulo)
        val corpo = "<a class='botao' href='/escrever'>${roupa.desenho(R.drawable.ic_editar)}${t(R.string.mural_escrever)}</a>" +
            mural.todos().joinToString("") { "<div class='recado'><small>${it.quem.ifEmpty { contexto.getString(R.string.mural_sem_nome) }.html()}, ${datas.format(Date(it.quando)).html()}</small><p>${it.texto.html().replace("\n", "<br>")}</p></div>" }.ifEmpty { "<p>${t(R.string.mural_vazio)}</p>" }
        return pagina(titulo, corpo, cabeca = "<meta http-equiv='refresh' content='20'>", alto = capa(Papel.RIO.classe, titulo, "${t(R.string.mural_texto)} ${t(R.string.mural_atualiza)}", roupa.desenho(R.drawable.gravura_pombo)))
    }

    private fun escrever(aviso: String?) = pagina(
        contexto.getString(R.string.mural_escrever),
        aviso?.let { "<p class='nota'>${it.html()}</p>" }.orEmpty() + "<form class='alto' method='post' action='/mural'><label>${t(R.string.mural_nome)}<input name='quem' maxlength='${Mural.MAIOR_NOME}' autocomplete='nickname'></label>" +
            "<label>${t(R.string.mural_recado)}<textarea name='texto' rows='5' maxlength='${Mural.MAIOR_TEXTO}' required></textarea></label><button>${t(R.string.mural_enviar)}</button></form>",
        if (aviso == null) 200 else 429, voltar = "/mural" to contexto.getString(R.string.mural_titulo),
    )

    private fun recado(pedido: Pedido): Entrega = when (mural.escrever(pedido.formulario["quem"].orEmpty(), pedido.formulario["texto"].orEmpty(), pedido.de.hostAddress.orEmpty(), agora())) {
        // Desvio depois de gravar: atualizar a página não envia de novo.
        Mural.Resultado.ESCRITO, Mural.Resultado.VAZIO -> Entrega.desvio("/mural")
        Mural.Resultado.DEPRESSA_DEMAIS -> escrever(contexto.getString(R.string.mural_cheio))
    }

    private fun instalar(): Entrega? {
        val instalador = pasta()?.lerIndice()?.itens?.firstOrNull { it.caminho == PastaBornal.INSTALADOR } ?: return null
        val passos = listOf(R.string.passar_permitir_1, R.string.passar_permitir_2, R.string.passar_permitir_3).joinToString("", "<ol>", "</ol>") { "<li>${t(it)}</li>" }
        val titulo = contexto.getString(R.string.pagina_instalar)
        return pagina(
            titulo, alto = capa(Papel.MANDACARU.classe, titulo, "", roupa.desenho(R.drawable.gravura_bornal)),
            corpo = "<a class='botao' href='/Bornal.apk'>${roupa.desenho(R.drawable.ic_baixar)}${t(R.string.pagina_baixar, instalador.versao.substringBefore(' '), contexto.tamanhoLegivel(instalador.tamanho))}</a>" +
                "<h2>${t(R.string.passar_permitir)}</h2>$passos<h2>${t(R.string.passar_limite)}</h2><p>${t(R.string.passar_limite_texto)}</p><p>${t(R.string.pagina_ja_tem)}</p>",
        )
    }

    /** [ceu] ocupa a largura toda, por fora do corpo; [alto] traz o título; [voltar] é o endereço e o nome da página de cima. */
    private fun pagina(
        titulo: String, corpo: String, codigo: Int = 200, cabeca: String = "", ceu: String = "", alto: String = "<h1>${titulo.html()}</h1>",
        voltar: Pair<String, String>? = "/" to contexto.getString(R.string.pagina_inicio),
    ): Entrega {
        val seta = voltar?.let { (para, nome) -> "<a class='voltar' href='$para'>${roupa.desenho(R.drawable.ic_voltar)}${nome.html()}</a>" }.orEmpty()
        val texto = "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>$cabeca<title>${titulo.html()}</title>${roupa.cabeca}</head>" +
            "<body>$ceu<main>$seta$alto$corpo</main></body></html>"
        return Entrega.texto("text/html; charset=utf-8", texto, codigo, mapOf("Content-Security-Policy" to SO_VER))
    }

    private companion object {
        /** Página nossa: nenhum código, e só as letras e o desenho da aba vêm de fora dela. */
        const val SO_VER = "default-src 'none'; style-src 'unsafe-inline'; font-src 'self'; img-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"
        const val SO_DAQUI = "default-src 'self' data: blob: 'unsafe-inline' 'unsafe-eval'; connect-src 'self' data: blob:; form-action 'self'; frame-ancestors 'self'"
    }
}

/** Todo texto passa por aqui antes de virar página: recado ou nome de livro nunca vira código. */
fun String.html(): String = buildString(length) {
    for (letra in this@html) when (letra) {
        '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); '\'' -> append("&#39;")
        else -> append(letra)
    }
}
