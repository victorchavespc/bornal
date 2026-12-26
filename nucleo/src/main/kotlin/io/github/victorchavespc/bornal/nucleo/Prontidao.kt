package io.github.victorchavespc.bornal.nucleo

/** O que faz um kit estar pronto, com o peso de cada coisa na nota. */
enum class Preparo(val peso: Int) {
    AGUA(12), COMIDA(10), MAPA(12), MEDICINA(10), FICHA(10), PLANO(10), PASTA(8), INTEGRIDADE(8), COPIA(5), ENSAIO(5), VALIDADE(5), ENCICLOPEDIA(4), IA(4), DOCUMENTOS(4), VOZ(3),
}

/** [parte] vai de 0 (falta) a 1 (pronto). */
data class ItemDePreparo(val preparo: Preparo, val parte: Double)

data class Prontidao(val nota: Int, val itens: List<ItemDePreparo>) {
    /** O que falta, do que mais pesa para o que menos pesa. */
    val falta: List<ItemDePreparo> get() = itens.filter { it.parte < 1 }.sortedByDescending { it.preparo.peso * (1 - it.parte) }

    companion object {
        /** Três dias por conta própria é o mínimo do guia "Primeiras 72 horas". */
        const val DIAS = 3

        /** [partes] só com o que existe neste aparelho: o que não se aplica não tira nota. Só chega a 100 com tudo pronto. */
        fun avaliar(partes: Map<Preparo, Double>): Prontidao {
            val itens = partes.map { (preparo, parte) -> ItemDePreparo(preparo, parte.coerceIn(0.0, 1.0)) }
            val total = itens.sumOf { it.preparo.peso }
            val nota = if (total == 0) 0 else (itens.sumOf { it.preparo.peso * it.parte } * 100 / total + 1e-9).toInt()
            return Prontidao(nota, itens)
        }
    }
}

/** O que o Guardião do kit confere e troca. */
object Guarda {
    private const val DIA = 86_400_000L

    /** Um arquivo grande só é relido por inteiro uma vez por mês: reler tudo todo dia gastaria o armazenamento e a bateria. */
    const val RELER = 30 * DIA

    /** Código de programa não tem número de versão: depois deste prazo, vale buscar de novo. */
    const val CODIGO_VELHO = 90L

    /** O que já está na hora de reler, do que está há mais tempo sem conferir. [conferidos] vai de caminho para instante. */
    fun paraReler(indice: Indice, conferidos: Map<String, Long>, agora: Long): List<ItemIndice> = indice.itens
        .filter { agora - (conferidos[it.caminho] ?: 0) !in 0 until RELER }
        .sortedBy { conferidos[it.caminho] ?: 0 }

    /**
     * Versão nova do que já está na pasta. [disponiveis] junta livros, mapas e modelos oferecidos hoje.
     * Nada que a pessoa não tenha escolhido antes entra aqui.
     */
    fun paraAtualizar(indice: Indice, disponiveis: List<Pacote>, hoje: Long): List<Pacote> {
        val porId = disponiveis.groupBy { it.id }.mapValues { (_, versoes) -> versoes.maxBy { it.versao } }
        val porAntigo = porId.values.flatMap { novo -> novo.substitui.map { it to novo } }.toMap()
        return indice.itens.filter { it.pacote.isNotEmpty() }.mapNotNull { item ->
            val novo = porId[item.pacote] ?: porAntigo[item.pacote]?.takeIf { substituto -> indice.itens.none { it.pacote == substituto.id } }
            when {
                item.tipo == TipoItem.CODIGO -> runCatching { java.time.LocalDate.parse(item.versao).toEpochDay() }.getOrNull()?.takeIf { hoje - it >= CODIGO_VELHO }
                    ?.let { Projeto.pacote(item.nome, java.time.LocalDate.ofEpochDay(hoje).toString()) }
                novo == null -> null
                novo.id != item.pacote -> novo
                // A versão de um modelo de IA é um código, sem ordem: vale a que o app foi testado para usar.
                item.tipo == TipoItem.IA -> novo.takeIf { it.versao != item.versao }
                else -> novo.takeIf { it.versao > item.versao }
            }
        }
    }

    /** De onde buscar outra vez o que sumiu ou se estragou. Sem pacote conhecido, só a pessoa pode repor. */
    fun paraRepor(problemas: List<Problema>, disponiveis: List<Pacote>): List<Pacote> = problemas.mapNotNull { problema ->
        val item = problema.item
        if (item.pacote.isEmpty()) null
        else if (item.tipo == TipoItem.CODIGO) Projeto.pacote(item.nome, item.versao)
        else disponiveis.filter { it.id == item.pacote }.maxByOrNull { it.versao }
    }
}
