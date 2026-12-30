package io.github.victorchavespc.bornal.nucleo.jogos

import kotlin.random.Random

enum class Naipe(val letra: Char, val vermelho: Boolean) { ESPADAS('e', false), COPAS('c', true), PAUS('p', false), OUROS('o', true) }

/** [valor]: 1 é o ás; 11, 12 e 13, valete, dama e rei. */
data class CartaDeJogar(val naipe: Naipe, val valor: Int) {
    val sigla get() = when (valor) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$valor" }

    override fun toString() = "$valor${naipe.letra}"

    companion object {
        val BARALHO = Naipe.entries.flatMap { naipe -> (1..13).map { CartaDeJogar(naipe, it) } }

        fun ler(texto: String): CartaDeJogar? = BARALHO.firstOrNull { it.toString() == texto }
    }
}

/** De onde a carta sai e para onde vai. */
sealed interface Monte {
    data object Descarte : Monte
    data class Naipes(val qual: Int) : Monte
    data class Coluna(val qual: Int) : Monte
}

data class ColunaDeCartas(val fechadas: List<CartaDeJogar> = emptyList(), val abertas: List<CartaDeJogar> = emptyList())

/**
 * Paciência de sete colunas. O objetivo é subir os quatro naipes, do ás ao rei. Nas colunas, as cartas descem alternando
 * vermelho e preto, e só um rei ocupa coluna vazia.
 */
data class Paciencia(
    val monte: List<CartaDeJogar>, val descarte: List<CartaDeJogar>,
    /** A última carta de cada naipe que já subiu; 0 é nenhuma. Na ordem de [Naipe]. */
    val naipes: List<Int>, val colunas: List<ColunaDeCartas>,
    /** Quantas cartas o monte vira por vez: 1 ou, no difícil, 3. */
    val vira: Int = 1,
) {
    val venceu get() = naipes.all { it == 13 }

    /** Tudo à vista e nada no monte: o resto é só subir, uma por uma. */
    val soFaltaSubir get() = !venceu && monte.isEmpty() && descarte.isEmpty() && colunas.all { it.fechadas.isEmpty() }

    /** Vira do monte; quando ele acaba, o descarte volta a ser o monte. Nulo se não há carta em nenhum dos dois. */
    fun virar(): Paciencia? = when {
        monte.isNotEmpty() -> copy(monte = monte.drop(vira), descarte = descarte + monte.take(vira))
        descarte.isNotEmpty() -> copy(monte = descarte, descarte = emptyList())
        else -> null
    }

    /** As cartas que saem juntas de um monte quando a pessoa pega [quantas]. Vazio se não há tantas. */
    fun pegar(de: Monte, quantas: Int = 1): List<CartaDeJogar> = when (de) {
        Monte.Descarte -> descarte.takeLast(1)
        is Monte.Naipes -> naipes[de.qual].let { if (it == 0) emptyList() else listOf(CartaDeJogar(Naipe.entries[de.qual], it)) }
        is Monte.Coluna -> colunas[de.qual].abertas.let { if (quantas in 1..it.size) it.takeLast(quantas) else emptyList() }
    }

    private fun aceita(para: Monte, cartas: List<CartaDeJogar>): Boolean {
        val primeira = cartas.firstOrNull() ?: return false
        return when (para) {
            Monte.Descarte -> false
            is Monte.Naipes -> cartas.size == 1 && primeira.naipe.ordinal == para.qual && primeira.valor == naipes[para.qual] + 1
            is Monte.Coluna -> colunas[para.qual].let { coluna ->
                val ultima = coluna.abertas.lastOrNull()
                if (ultima == null) coluna.fechadas.isEmpty() && primeira.valor == 13 else ultima.valor == primeira.valor + 1 && ultima.naipe.vermelho != primeira.naipe.vermelho
            }
        }
    }

    /** Nulo se a regra não deixa. A carta fechada que ficou por cima se abre sozinha. */
    fun mover(de: Monte, para: Monte, quantas: Int = 1): Paciencia? {
        val cartas = pegar(de, quantas)
        if (de == para || !aceita(para, cartas)) return null
        val sem = when (de) {
            Monte.Descarte -> copy(descarte = descarte.dropLast(1))
            is Monte.Naipes -> copy(naipes = naipes.trocar(de.qual) { it - 1 })
            is Monte.Coluna -> copy(colunas = colunas.trocar(de.qual) { coluna ->
                val ficam = coluna.abertas.dropLast(cartas.size)
                if (ficam.isEmpty() && coluna.fechadas.isNotEmpty()) ColunaDeCartas(coluna.fechadas.dropLast(1), coluna.fechadas.takeLast(1)) else coluna.copy(abertas = ficam)
            })
        }
        return when (para) {
            Monte.Descarte -> null
            is Monte.Naipes -> sem.copy(naipes = sem.naipes.trocar(para.qual) { it + 1 })
            is Monte.Coluna -> sem.copy(colunas = sem.colunas.trocar(para.qual) { it.copy(abertas = it.abertas + cartas) })
        }
    }

    /** Para onde vai a carta em que a pessoa só tocou: primeiro o naipe, depois a coluna que já tem carta, por último a vazia. */
    fun destino(de: Monte, quantas: Int = 1): Monte? {
        val cartas = pegar(de, quantas)
        val alvos = (if (de is Monte.Naipes) emptyList() else naipes.indices.map(Monte::Naipes)) + colunas.indices.sortedBy { colunas[it].abertas.isEmpty() }.map(Monte::Coluna)
        // Levar o rei de uma coluna vazia para outra não muda nada.
        return alvos.firstOrNull { it != de && aceita(it, cartas) && !(it is Monte.Coluna && de is Monte.Coluna && colunas[it.qual].abertas.isEmpty() && colunas[de.qual].let { c -> c.fechadas.isEmpty() && c.abertas.size == quantas }) }
    }

    data class Dica(val de: Monte, val para: Monte, val quantas: Int)

    /** Um lance que adianta o jogo: sobe carta, abre carta fechada ou tira do descarte. Nulo: resta virar o monte. */
    fun dica(): Dica? {
        val deColuna = colunas.indices.filter { colunas[it].abertas.isNotEmpty() }
        (deColuna.map(Monte::Coluna) + Monte.Descarte).forEach { de -> pegar(de).firstOrNull()?.let { carta -> Monte.Naipes(carta.naipe.ordinal).takeIf { aceita(it, listOf(carta)) }?.let { return Dica(de, it, 1) } } }
        deColuna.filter { colunas[it].fechadas.isNotEmpty() }.sortedByDescending { colunas[it].fechadas.size }.forEach { i ->
            val todas = colunas[i].abertas.size
            colunas.indices.firstOrNull { it != i && aceita(Monte.Coluna(it), colunas[i].abertas) }?.let { return Dica(Monte.Coluna(i), Monte.Coluna(it), todas) }
        }
        return destino(Monte.Descarte)?.let { Dica(Monte.Descarte, it, 1) }
    }

    /** Falso quando nem dando a volta no monte inteiro aparece um lance que adiante. Ainda pode haver saída passando cartas entre colunas. */
    fun temSaida(): Boolean = generateSequence(this) { it.virar() }.take(2 * (monte.size + descarte.size) + 3).any { it.dica() != null }

    /** Para onde estas cartas podem ir, sem contar a coluna de onde saem. */
    fun destinos(de: Monte, quantas: Int = 1): List<Monte> = pegar(de, quantas).let { cartas -> (naipes.indices.map(Monte::Naipes) + colunas.indices.map(Monte::Coluna)).filter { it != de && aceita(it, cartas) } }

    /** Sobe uma carta qualquer que já possa subir. */
    fun subirUma(): Paciencia? = (colunas.indices.map(Monte::Coluna) + Monte.Descarte).firstNotNullOfOrNull { de -> pegar(de).firstOrNull()?.let { mover(de, Monte.Naipes(it.naipe.ordinal)) } }

    fun paraTexto(): String = listOf(
        "$vira", naipes.joinToString(","), monte.joinToString(","), descarte.joinToString(","), *colunas.map { "${it.fechadas.joinToString(",")}/${it.abertas.joinToString(",")}" }.toTypedArray(),
    ).joinToString(";")

    companion object {
        private fun <T> List<T>.trocar(em: Int, por: (T) -> T) = mapIndexed { i, x -> if (i == em) por(x) else x }

        fun nova(vira: Int = 1, sorte: Random = Random.Default): Paciencia {
            val cartas = CartaDeJogar.BARALHO.shuffled(sorte)
            var usadas = 0
            val colunas = (0..6).map { i -> cartas.subList(usadas, usadas + i + 1).let { usadas += i + 1; ColunaDeCartas(it.dropLast(1), it.takeLast(1)) } }
            return Paciencia(cartas.drop(usadas), emptyList(), List(4) { 0 }, colunas, vira)
        }

        /** Nulo se o texto não traz um jogo inteiro: cada carta tem de aparecer uma vez só. */
        fun ler(texto: String?): Paciencia? = runCatching {
            val partes = texto.orEmpty().split(";")
            fun cartas(de: String) = if (de.isEmpty()) emptyList() else de.split(",").map { requireNotNull(CartaDeJogar.ler(it)) }
            val jogo = Paciencia(cartas(partes[2]), cartas(partes[3]), partes[1].split(",").map(String::toInt), partes.drop(4).map { coluna -> coluna.split("/").let { (f, a) -> ColunaDeCartas(cartas(f), cartas(a)) } }, partes[0].toInt())
            val todas = jogo.monte + jogo.descarte + jogo.colunas.flatMap { it.fechadas + it.abertas } + jogo.naipes.flatMapIndexed { i, ate -> (1..ate).map { CartaDeJogar(Naipe.entries[i], it) } }
            require(jogo.vira in setOf(1, 3) && jogo.naipes.size == 4 && jogo.colunas.size == 7 && todas.size == 52 && todas.toSet().size == 52)
            jogo
        }.getOrNull()
    }
}
