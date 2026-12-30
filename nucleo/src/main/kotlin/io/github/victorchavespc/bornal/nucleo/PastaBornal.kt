package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.text.Normalizer
import java.util.Locale

/** Cartão de memória que a pessoa escolheu para guardar livros, mapas e IA. [raiz]: a pasta Bornal dele. */
data class CartaoSd(val id: String, val raiz: File)

/** A pasta única do Bornal: estrutura, índice e regras de entrega a outros aparelhos. Com [cartao], parte dela mora nele. */
class PastaBornal(raiz: File, val cartao: CartaoSd? = null) {
    val arquivos = RaizSegura(raiz, cartao?.raiz, NO_CARTAO)

    /** Cria o que faltar. Chamar de novo não altera o que já existe. */
    fun preparar(leiaMe: String) {
        if (!arquivos.raiz.isDirectory && !arquivos.raiz.mkdirs() && !arquivos.raiz.isDirectory) {
            throw java.io.IOException("Não foi possível criar a pasta Bornal")
        }
        SUBPASTAS.forEach { arquivos.criarPasta(it) }
        if (!arquivos.existe(SEM_GALERIA)) arquivos.gravarTexto(SEM_GALERIA, "")
        if (!arquivos.existe(LEIA_ME) || arquivos.abrir(LEIA_ME).use { it.readBytes() }.toString(Charsets.UTF_8) != leiaMe) {
            arquivos.gravarTexto(LEIA_ME, leiaMe)
        }
        if (!arquivos.existe(INDICE)) gravarIndice(Indice())
        cartao?.let { prepararCartao(it, leiaMe) }
    }

    /** No cartão só existem as pastas que podem ir para ele: nada pessoal passa perto. */
    private fun prepararCartao(cartao: CartaoSd, leiaMe: String) {
        if (!cartao.raiz.isDirectory && !cartao.raiz.mkdirs() && !cartao.raiz.isDirectory) throw java.io.IOException("Não foi possível criar a pasta Bornal no cartão")
        val la = PastaBornal(cartao.raiz)
        NO_CARTAO.forEach { la.arquivos.criarPasta(it) }
        if (!la.arquivos.existe(SEM_GALERIA)) la.arquivos.gravarTexto(SEM_GALERIA, "")
        if (!la.arquivos.existe(LEIA_ME)) la.arquivos.gravarTexto(LEIA_ME, leiaMe)
        // O que o cartão trouxe de outro celular, ou de antes, entra no índice daqui.
        mudarIndice { meu ->
            val meus = meu.itens.map { it.caminho.lowercase(Locale.ROOT) }.toSet()
            la.lerIndice().itens.filter { podeIrAoCartao(it.caminho) && it.caminho.lowercase(Locale.ROOT) !in meus && la.tem(it) }.fold(meu, Indice::com)
        }
    }

    /** Lê o índice. Arquivo ausente ou estragado vira índice vazio: o app nunca deixa de abrir por isso. */
    fun lerIndice(): Indice =
        if (!arquivos.existe(INDICE)) Indice()
        else runCatching { Indice.ler(arquivos.abrir(INDICE).use { it.readBytes() }.toString(Charsets.UTF_8)) }.getOrDefault(Indice())

    /** Grava o índice, com cada item marcado pelo lugar onde o arquivo está agora. O cartão leva a parte dele, para servir em outro celular. */
    fun gravarIndice(indice: Indice): Unit = synchronized(TRAVA_DO_INDICE) {
        val marcado = indice.copy(itens = indice.itens.map { item -> if (haArquivo(item.caminho)) item.copy(cartao = if (arquivos.noAnexo(item.caminho)) cartao!!.id else "") else item })
        arquivos.gravarTexto(INDICE, marcado.paraTexto())
        cartao?.let { atual ->
            // Cartão que saiu bem agora: o índice do celular já está certo, e é ele que vale.
            runCatching { PastaBornal(atual.raiz).guardarParte(marcado.itens.filter { it.cartao == atual.id }.map { it.copy(cartao = "") }) }
        }
    }

    /** O índice do cartão. O que já estava nele, como uma cópia inteira feita antes, continua listado enquanto o arquivo existir. */
    private fun guardarParte(itens: List<ItemIndice>) {
        if (!arquivos.raiz.isDirectory) return
        val antes = lerIndice()
        val depois = itens.fold(antes.copy(itens = antes.itens.filter { tem(it) }), Indice::com)
        if (depois != antes) arquivos.gravarTexto(INDICE, depois.paraTexto())
    }

    /** O índice pode vir de outro celular: um caminho proibido nele só conta como arquivo que não existe. */
    private fun haArquivo(caminho: String) = runCatching { arquivos.existe(caminho) }.getOrDefault(false)
    private fun tem(item: ItemIndice) = haArquivo(item.caminho) && arquivos.tamanho(item.caminho) == item.tamanho

    /** Lê, muda e grava de uma vez: duas mudanças ao mesmo tempo não se atropelam. */
    fun mudarIndice(troca: (Indice) -> Indice): Unit = synchronized(TRAVA_DO_INDICE) { lerIndice().let { antes -> gravarIndice(troca(antes)) } }

    /** Está num cartão que não é o de agora: não falta, nem se pode abrir. */
    fun fora(item: ItemIndice): Boolean = item.cartao.isNotEmpty() && item.cartao != cartao?.id && !haArquivo(item.caminho)

    /** O índice do que se pode abrir agora. */
    fun aoAlcance(): Indice = lerIndice().let { it.copy(itens = it.itens.filterNot(::fora)) }

    /**
     * Onde gravar um arquivo que vai chegar. Versão nova vai para o lugar da antiga, e um download continua onde começou.
     * [noCartao] é a vontade da pessoa; sem espaço, ou num cartão FAT32 que não aceita o tamanho, fica no celular.
     */
    fun destinoDe(caminho: String, tamanho: Long, noCartao: Boolean): RaizSegura {
        val la = arquivos.anexa ?: return arquivos
        val pedaco = "$caminho${RaizSegura.SUFIXO_PARCIAL}"
        if (arquivos.existe(caminho) || arquivos.existe(pedaco)) return if (arquivos.noAnexo(caminho)) la else arquivos
        val cabe = noCartao && podeIrAoCartao(caminho) && la.raiz.usableSpace > tamanho && (tamanho <= CopiaDePasta.LIMITE_FAT32 || runCatching { CopiaDePasta.aceitaArquivoGrande(la) }.getOrDefault(false))
        return if (cabe) la else arquivos
    }

    /** Passa um arquivo do celular para o cartão, ou de volta: copia, confere o que foi gravado e só então apaga o de antes. */
    fun mudarDeLugar(caminho: String, paraOCartao: Boolean, cancelar: () -> Boolean = { false }, progresso: (Float) -> Unit = {}) {
        val atual = cartao ?: throw java.io.IOException("O cartão não está no celular")
        if (!podeIrAoCartao(caminho)) throw CaminhoRecusado("Este arquivo não vai para o cartão")
        if (arquivos.noAnexo(caminho) == paraOCartao) return
        val aqui = PastaBornal(arquivos.raiz); val la = PastaBornal(atual.raiz)
        val (de, para) = if (paraOCartao) aqui to la else la to aqui
        // Vale o que o índice do celular diz do arquivo. Se não diz nada, é um que a pessoa pôs à mão, e assim continua.
        val item = lerIndice().itens.firstOrNull { it.caminho == caminho }?.copy(cartao = "")
        if (item != null) de.mudarIndice { it.com(item) }
        Mudanca(de, para).copiar(caminho, cancelar, progresso)
        de.arquivos.apagar(caminho)
        if (item == null) la.mudarIndice { it.sem(caminho) }
        // Reescreve os dois índices com o lugar novo.
        mudarIndice { if (item == null) it.sem(caminho) else it }
    }

    /** Deixa de usar o cartão: o que está nele sai do índice do celular, mas continua nele. */
    fun esquecerCartao(id: String) = mudarIndice { indice -> indice.copy(itens = indice.itens.filterNot { it.cartao == id }) }

    /** "Remover tudo": a pasta do celular inteira e, no cartão, só o que este celular guardava nele. */
    fun apagarTudo(): Boolean {
        arquivos.anexa?.let { la ->
            lerIndice().itens.filter { it.cartao == cartao?.id }.forEach { runCatching { la.apagar(it.caminho) } }
            val sobrou = NO_CARTAO.flatMap(la::listar).filter { caminho -> !caminho.endsWith(RaizSegura.SUFIXO_PARCIAL) || !la.apagar(caminho) } + la.listar().filter { '/' !in it && it !in setOf(INDICE, LEIA_ME, SEM_GALERIA) }
            if (sobrou.isEmpty() && la.listar().none { ehPessoal(it) }) la.apagarTudo()
        }
        return arquivos.apagarTudo()
    }

    /** Inclui ou troca um item, medindo o arquivo que está no disco. */
    fun registrar(caminho: String, tipo: TipoItem, versao: String, nome: String): ItemIndice {
        if (ehPessoal(caminho)) throw CaminhoRecusado("Dados pessoais não entram no índice")
        val item = ItemIndice(caminho, tipo, versao, nome, arquivos.tamanho(caminho), arquivos.sha256(caminho))
        mudarIndice { it.com(item) }
        return item
    }

    /** Confere os itens do índice contra o disco. Sem [completo], compara só presença e tamanho. */
    fun conferir(completo: Boolean): List<Problema> = aoAlcance().itens.mapNotNull { item ->
        when {
            !arquivos.existe(item.caminho) -> Problema(item, Defeito.AUSENTE)
            arquivos.tamanho(item.caminho) != item.tamanho -> Problema(item, Defeito.TAMANHO)
            completo && arquivos.sha256(item.caminho) != item.sha256 -> Problema(item, Defeito.CONTEUDO)
            else -> null
        }
    }

    /**
     * Único caminho para entregar um arquivo a outro aparelho (Farol, Passar adiante, cópia).
     * Só sai o que está no índice, e nunca a pasta pessoal.
     */
    fun paraEntregar(caminho: String): File {
        val item = lerIndice().itens.firstOrNull { it.caminho == caminho }
            ?: throw CaminhoRecusado("O arquivo não está no índice")
        if (ehPessoal(item.caminho)) throw CaminhoRecusado("Dados pessoais não são entregues")
        val arquivo = arquivos.resolver(item.caminho)
        val raiz = if (arquivos.noAnexo(item.caminho)) arquivos.anexa!!.raiz else arquivos.raiz
        val pessoal = File(raiz, PESSOAL).canonicalPath
        // Um atalho dentro da própria pasta também não pode levar aos dados pessoais.
        if (ehPessoal(arquivo.canonicalPath.removePrefix(raiz.path).trimStart('/')) ||
            arquivo.canonicalPath.startsWith("$pessoal/")
        ) throw CaminhoRecusado("Dados pessoais não são entregues")
        if (!arquivo.isFile) throw CaminhoRecusado("O arquivo não está disponível")
        return arquivo
    }

    companion object {
        const val NOME = "Bornal"
        const val INDICE = "indice.json"
        const val LEIA_ME = "LEIA-ME.txt"
        const val INSTALADOR = "Instalar-Bornal.apk"
        const val SEM_GALERIA = ".nomedia"
        const val PESSOAL = "pessoal"
        val SUBPASTAS = listOf("biblioteca", "mapas", "rotas", "ia", "exportados", PESSOAL)

        /** Só o que é grande e se baixa de novo. As rotas ficam: o cálculo do caminho lê a pasta inteira de uma vez. */
        val NO_CARTAO = setOf("biblioteca", "mapas", "ia")

        fun podeIrAoCartao(caminho: String) = caminho.substringBefore('/', "") in NO_CARTAO

        private val TRAVA_DO_INDICE = Any()

        /**
         * O armazenamento do Android ignora maiúsculas e minúsculas, então "Pessoal" e "pessoal" são a mesma pasta.
         */
        fun ehPessoal(caminho: String): Boolean {
            val primeira = Normalizer.normalize(caminho, Normalizer.Form.NFKC).trimStart('/').substringBefore('/')
            return primeira.trim().trimEnd('.').lowercase(Locale.ROOT) == PESSOAL
        }
    }
}
