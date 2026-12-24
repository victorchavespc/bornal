package io.github.victorchavespc.bornal.nucleo

enum class TipoDeMantimento { AGUA, COMIDA, REMEDIO, OUTRO }

/** Quilocalorias em 100 gramas, da Tabela Brasileira de Composição de Alimentos (TACO, Unicamp, 4ª edição). */
enum class Alimento(val nome: String, val kcal: Int) {
    ACUCAR("Açúcar", 387), AMENDOIM("Amendoim", 544), ARROZ("Arroz", 358), ATUM("Atum em lata, no óleo", 166), AVEIA("Aveia", 394),
    BISCOITO_DOCE("Biscoito maisena", 443), BISCOITO_SALGADO("Biscoito cream cracker", 432), CASTANHA_DE_CAJU("Castanha de caju", 570),
    CASTANHA_DO_PARA("Castanha-do-pará", 643), CHARQUE("Charque", 249), FARINHA_DE_MANDIOCA("Farinha de mandioca", 365), FARINHA_DE_MILHO("Farinha de milho", 351),
    FARINHA_DE_TRIGO("Farinha de trigo", 360), FEIJAO("Feijão", 329), FUBA("Fubá", 353), GOIABADA("Goiabada", 269), GRAO_DE_BICO("Grão-de-bico", 355),
    LEITE_CONDENSADO("Leite condensado", 313), LEITE_EM_PO("Leite em pó integral", 497), LENTILHA("Lentilha", 339), MACARRAO("Macarrão", 371), MEL("Mel", 309),
    MILHO_EM_LATA("Milho em lata, sem a água", 98), OLEO("Óleo de soja", 884), RAPADURA("Rapadura", 352), SARDINHA("Sardinha em lata, no óleo", 285),
}

object Estoque {
    /** Mínimo para beber, cozinhar e higiene básica (CDC e Ready.gov; ver o guia "Quanta água guardar"). */
    const val LITROS_POR_DIA = 4.0

    /** Valor de referência dos rótulos brasileiros (Anvisa, Instrução Normativa 75 de 2020). */
    const val KCAL_POR_DIA = 2_000.0

    /** [quantidade] em litros para água, em quilos para comida. */
    data class Item(val tipo: TipoDeMantimento, val quantidade: Double, val kcal: Int?, val validade: Long?)

    /** Dias inteiros que o que ainda não venceu dá para [pessoas]. [hoje] e a validade são dias desde 1970. */
    fun diasDeAgua(itens: List<Item>, pessoas: Int, hoje: Long): Int =
        dias(itens.filter { it.tipo == TipoDeMantimento.AGUA && !vencido(it, hoje) }.sumOf { it.quantidade }, LITROS_POR_DIA, pessoas)

    fun diasDeComida(itens: List<Item>, pessoas: Int, hoje: Long): Int =
        dias(itens.filter { it.tipo == TipoDeMantimento.COMIDA && !vencido(it, hoje) }.sumOf { it.quantidade * 10 * (it.kcal ?: 0) }, KCAL_POR_DIA, pessoas)

    fun vencido(item: Item, hoje: Long) = item.validade != null && item.validade < hoje

    private fun dias(total: Double, porPessoa: Double, pessoas: Int) = (total / (porPessoa * pessoas.coerceAtLeast(1)) + 1e-9).toInt()

    /** Quantos dias antes de vencer o Bornal avisa. */
    val AVISOS = listOf(30, 7, 0)

    /** O aviso que cabe hoje para quem vence em [validade], ou nulo se ainda falta muito. */
    fun aviso(validade: Long, hoje: Long): Int? = AVISOS.filter { validade - hoje <= it }.minOrNull()
}
