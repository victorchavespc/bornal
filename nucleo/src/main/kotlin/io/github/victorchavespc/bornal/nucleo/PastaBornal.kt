package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.text.Normalizer
import java.util.Locale

/** A pasta única do Bornal: estrutura, índice e regras de entrega a outros aparelhos. */
class PastaBornal(raiz: File) {
    val arquivos = RaizSegura(raiz)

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
    }

    /** Lê o índice. Arquivo ausente ou estragado vira índice vazio: o app nunca deixa de abrir por isso. */
    fun lerIndice(): Indice =
        if (!arquivos.existe(INDICE)) Indice()
        else runCatching { Indice.ler(arquivos.abrir(INDICE).use { it.readBytes() }.toString(Charsets.UTF_8)) }.getOrDefault(Indice())

    fun gravarIndice(indice: Indice) {
        arquivos.gravarTexto(INDICE, indice.paraTexto())
    }

    /** Inclui ou troca um item, medindo o arquivo que está no disco. */
    fun registrar(caminho: String, tipo: TipoItem, versao: String, nome: String): ItemIndice {
        if (ehPessoal(caminho)) throw CaminhoRecusado("Dados pessoais não entram no índice")
        val item = ItemIndice(caminho, tipo, versao, nome, arquivos.tamanho(caminho), arquivos.sha256(caminho))
        gravarIndice(lerIndice().com(item))
        return item
    }

    /** Confere os itens do índice contra o disco. Sem [completo], compara só presença e tamanho. */
    fun conferir(completo: Boolean): List<Problema> = lerIndice().itens.mapNotNull { item ->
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
        val pessoal = File(arquivos.raiz, PESSOAL).canonicalPath
        // Um atalho dentro da própria pasta também não pode levar aos dados pessoais.
        if (ehPessoal(arquivo.canonicalPath.removePrefix(arquivos.raiz.path).trimStart('/')) ||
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

        /**
         * O armazenamento do Android ignora maiúsculas e minúsculas, então "Pessoal" e "pessoal" são a mesma pasta.
         */
        fun ehPessoal(caminho: String): Boolean {
            val primeira = Normalizer.normalize(caminho, Normalizer.Form.NFKC).trimStart('/').substringBefore('/')
            return primeira.trim().trimEnd('.').lowercase(Locale.ROOT) == PESSOAL
        }
    }
}
