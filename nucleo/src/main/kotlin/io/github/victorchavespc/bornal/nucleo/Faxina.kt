package io.github.victorchavespc.bornal.nucleo

import java.io.File

/**
 * O que sobrou na pasta de versões antigas do app e dos pacotes.
 *
 * Só aponta o que o próprio Bornal baixou e não usa mais. Arquivo que a pessoa pôs na pasta, o que ela exportou e os dados
 * pessoais nunca entram, nem que um índice vindo de outro aparelho diga o contrário.
 */
object Faxina {
    /**
     * O que uma versão deixou de usar sem pôr outra coisa no lugar: id de pacote, ou final de nome de arquivo, como ".antigo".
     * O que tem substituto vai em [Pacote.substitui]: assim o antigo só sai quando o novo já está na pasta.
     */
    val APOSENTADOS: Set<String> = emptySet()

    /** Um download fora da fila e parado há mais tempo que isso não vai continuar. */
    const val ABANDONADO = 2 * 86_400_000L

    data class Sobras(val itens: List<ItemIndice> = emptyList(), val pedacos: List<String> = emptyList())

    /** Por que um pacote que funciona pode não fazer falta. Esse quem apaga é a pessoa. */
    enum class Parado { OUTRO_MODELO_EM_USO, SAIU_DA_LISTA }

    /** [conhecidos]: os pacotes que esta versão oferece hoje. [esperados]: caminhos com download em andamento ou na fila. */
    fun sobras(pasta: PastaBornal, conhecidos: List<Pacote>, esperados: Set<String>, agora: Long, aposentados: Set<String> = APOSENTADOS): Sobras {
        val indice = pasta.lerIndice().itens
        val baixados = indice.filter { it.pacote.isNotEmpty() && ehDeDownload(it.caminho) && semAtalho(pasta, it.caminho) }
        val (velhos, atuais) = baixados.partition { item -> aposentados.any { if (it.startsWith(".")) item.caminho.endsWith(it) else item.pacote == it } }
        val inteiros = atuais.filter { pasta.arquivos.existe(it.caminho) && pasta.arquivos.tamanho(it.caminho) == it.tamanho }
        // O antigo só sai se o que entrou no lugar dele está na pasta, e inteiro.
        val substituidos = conhecidos.filter { novo -> inteiros.any { it.pacote == novo.id } }.flatMap { it.substitui }.toSet()
        val fica = inteiros.groupBy { it.pacote }.mapValues { (_, iguais) -> iguais.maxWith(compareBy({ it.versao }, { data(pasta, it.caminho) })) }
        val trocados = atuais.filter { item -> item.pacote in substituidos || fica[item.pacote].let { it != null && it != item } }
        val saem = (velhos + trocados).toSet()
        // O armazenamento do Android não distingue maiúsculas: dois nomes no índice podem ser o mesmo arquivo.
        val ficam = indice.filter { it !in saem }.map { it.caminho.lowercase() }.toSet()
        val pedacos = PASTAS.flatMap(pasta.arquivos::listar).filter { caminho ->
            caminho.endsWith(RaizSegura.SUFIXO_PARCIAL) && caminho.removeSuffix(RaizSegura.SUFIXO_PARCIAL) !in esperados && semAtalho(pasta, caminho) && agora - data(pasta, caminho) > ABANDONADO
        }
        return Sobras(saem.filter { it.caminho.lowercase() !in ficam }, pedacos)
    }

    /** [emUso]: o modelo que responde. [mapas]: o que a lista de mapas oferece; vazia, nada se sabe. */
    fun parados(indice: Indice, emUso: String?, mapas: List<Pacote>): Map<String, Parado> = indice.itens.filter { it.pacote.isNotEmpty() }.mapNotNull { item ->
        when (item.tipo) {
            TipoItem.IA -> Parado.OUTRO_MODELO_EM_USO.takeIf { item.caminho.endsWith(ModelosDeIa.EXTENSAO) && emUso != null && emUso != item.caminho }
            TipoItem.MAPA, TipoItem.ROTA -> Parado.SAIU_DA_LISTA.takeIf { mapas.isNotEmpty() && mapas.none { it.id == item.pacote } }
            else -> null
        }?.let { item.caminho to it }
    }.toMap()

    private fun data(pasta: PastaBornal, caminho: String) = pasta.arquivos.resolver(caminho).lastModified()

    /** Só os lugares onde os downloads do app são gravados. */
    private fun ehDeDownload(caminho: String) = LUGARES.matches(caminho)

    /** Um atalho no meio do caminho poderia levar aos dados pessoais. */
    private fun semAtalho(pasta: PastaBornal, caminho: String): Boolean =
        runCatching { pasta.arquivos.resolver(caminho).canonicalFile == File(pasta.arquivos.raiz, caminho) }.getOrDefault(false)

    private val PASTAS = PastaBornal.SUBPASTAS - setOf("exportados", PastaBornal.PESSOAL)
    private val LUGARES = Regex("biblioteca/[^/]+\\.zim|biblioteca/codigo/[^/]+\\.zip|(mapas|rotas|ia)/[^/]+")
}
