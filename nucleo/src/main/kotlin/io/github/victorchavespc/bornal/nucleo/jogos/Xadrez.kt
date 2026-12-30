package io.github.victorchavespc.bornal.nucleo.jogos

import kotlin.math.abs

/** Casa de um tabuleiro de 8 por 8: 0 é a1, no canto de baixo à esquerda de quem joga com as brancas; 63 é h8. */
typealias Casa = Int

val Casa.coluna get() = this and 7
val Casa.fila get() = this shr 3
val Casa.nome get() = "${'a' + coluna}${fila + 1}"

internal fun casa(coluna: Int, fila: Int): Casa? = if (coluna in 0..7 && fila in 0..7) fila * 8 + coluna else null

private fun String.casa(em: Int): Casa? = if (length < em + 2) null else casa(this[em] - 'a', this[em + 1] - '1')

enum class Figura(val letra: Char) { PEAO('p'), CAVALO('n'), BISPO('b'), TORRE('r'), DAMA('q'), REI('k') }

data class PecaDeXadrez(val figura: Figura, val branca: Boolean)

/** [promove]: o que o peão vira ao chegar à última fila. */
data class LanceDeXadrez(val de: Casa, val para: Casa, val promove: Figura? = null) {
    override fun toString() = de.nome + para.nome + (promove?.letra ?: "")

    companion object {
        fun ler(texto: String): LanceDeXadrez? {
            val de = texto.casa(0) ?: return null
            val para = texto.casa(2) ?: return null
            return LanceDeXadrez(de, para, texto.getOrNull(4)?.let { letra -> Figura.entries.firstOrNull { it.letra == letra } ?: return null })
        }
    }
}

/** Uma posição: onde está cada peça, de quem é a vez, e o que o passado ainda permite (roque e tomada de passagem). */
class PosicaoDeXadrez private constructor(
    private val casas: Array<PecaDeXadrez?>, val vezDasBrancas: Boolean, private val roques: String, private val passagem: Casa?,
    /** Lances seguidos sem captura nem avanço de peão, contando os dois lados. */
    val semProgresso: Int,
) {
    operator fun get(casa: Casa): PecaDeXadrez? = casas[casa]

    /** Igual em duas posições quando a regra da repetição as conta como a mesma. */
    val chave: String by lazy {
        buildString {
            casas.forEach { append(it?.let { p -> if (p.branca) p.figura.letra.uppercaseChar() else p.figura.letra } ?: '.') }
            append(if (vezDasBrancas) 'w' else 'b').append(roques)
            // Só conta a passagem que algum peão pode mesmo tomar.
            if (passagem != null && lances().any { it.para == passagem && casas[it.de]?.figura == Figura.PEAO }) append(passagem.nome)
        }
    }

    private fun rei(branco: Boolean): Casa = casas.indexOfFirst { it?.figura == Figura.REI && it.branca == branco }

    val emXeque: Boolean by lazy { atacada(rei(vezDasBrancas), !vezDasBrancas) }

    private val todos: List<LanceDeXadrez> by lazy { possiveis().filter { lance -> depois(lance).let { !it.atacada(it.rei(vezDasBrancas), !vezDasBrancas) } } }

    /** Os lances que a regra permite, já sem os que deixariam o próprio rei em xeque. */
    fun lances(): List<LanceDeXadrez> = todos

    fun lancesDe(casa: Casa): List<LanceDeXadrez> = todos.filter { it.de == casa }

    private fun possiveis(): List<LanceDeXadrez> = buildList {
        for (de in 0..63) {
            val peca = casas[de]?.takeIf { it.branca == vezDasBrancas } ?: continue
            when (peca.figura) {
                Figura.PEAO -> peao(de, peca.branca)
                Figura.CAVALO -> SALTOS.forEach { (c, f) -> ir(de, c, f, 1) }
                Figura.BISPO -> DIAGONAIS.forEach { (c, f) -> ir(de, c, f) }
                Figura.TORRE -> RETAS.forEach { (c, f) -> ir(de, c, f) }
                Figura.DAMA -> (RETAS + DIAGONAIS).forEach { (c, f) -> ir(de, c, f) }
                Figura.REI -> { (RETAS + DIAGONAIS).forEach { (c, f) -> ir(de, c, f, 1) }; roque(de, peca.branca) }
            }
        }
    }

    private fun MutableList<LanceDeXadrez>.ir(de: Casa, c: Int, f: Int, ate: Int = 7) {
        for (n in 1..ate) {
            val para = casa(de.coluna + c * n, de.fila + f * n) ?: return
            val la = casas[para]
            if (la == null || la.branca != vezDasBrancas) add(LanceDeXadrez(de, para))
            if (la != null) return
        }
    }

    private fun MutableList<LanceDeXadrez>.peao(de: Casa, branco: Boolean) {
        val passo = if (branco) 1 else -1
        fun chegar(para: Casa) = if (para.fila == 0 || para.fila == 7) PROMOCOES.forEach { add(LanceDeXadrez(de, para, it)) } else add(LanceDeXadrez(de, para))
        casa(de.coluna, de.fila + passo)?.takeIf { casas[it] == null }?.let { um ->
            chegar(um)
            if (de.fila == (if (branco) 1 else 6)) casa(de.coluna, de.fila + 2 * passo)?.takeIf { casas[it] == null }?.let(::chegar)
        }
        for (lado in intArrayOf(-1, 1)) casa(de.coluna + lado, de.fila + passo)?.let { para -> if (casas[para]?.let { it.branca != branco } ?: (para == passagem)) chegar(para) }
    }

    /** O rei não sai de xeque, não passa por casa atacada, e o caminho até a torre está livre. */
    private fun MutableList<LanceDeXadrez>.roque(de: Casa, branco: Boolean) {
        if (atacada(de, !branco)) return
        fun livre(vararg casas: Int) = casas.all { this@PosicaoDeXadrez.casas[it] == null }
        if ((if (branco) 'K' else 'k') in roques && livre(de + 1, de + 2) && !atacada(de + 1, !branco)) add(LanceDeXadrez(de, de + 2))
        if ((if (branco) 'Q' else 'q') in roques && livre(de - 1, de - 2, de - 3) && !atacada(de - 1, !branco)) add(LanceDeXadrez(de, de - 2))
    }

    private fun atacada(alvo: Casa, porBrancas: Boolean): Boolean {
        fun ha(c: Int, f: Int, vararg figuras: Figura) = casa(alvo.coluna + c, alvo.fila + f)?.let { casas[it] }?.let { it.branca == porBrancas && it.figura in figuras } == true
        val passo = if (porBrancas) -1 else 1
        if (ha(-1, passo, Figura.PEAO) || ha(1, passo, Figura.PEAO)) return true
        if (SALTOS.any { (c, f) -> ha(c, f, Figura.CAVALO) } || (RETAS + DIAGONAIS).any { (c, f) -> ha(c, f, Figura.REI) }) return true
        fun aoLonge(direcoes: List<Pair<Int, Int>>, figura: Figura) = direcoes.any { (c, f) ->
            val primeira = (1..7).firstNotNullOfOrNull { n -> casa(alvo.coluna + c * n, alvo.fila + f * n)?.let { casas[it] } }
            primeira != null && primeira.branca == porBrancas && (primeira.figura == figura || primeira.figura == Figura.DAMA)
        }
        return aoLonge(RETAS, Figura.TORRE) || aoLonge(DIAGONAIS, Figura.BISPO)
    }

    /** A posição depois do lance. Não confere a regra: para isso, [lances]. */
    fun depois(lance: LanceDeXadrez): PosicaoDeXadrez {
        val novas = casas.copyOf()
        val peca = requireNotNull(novas[lance.de])
        val dePassagem = peca.figura == Figura.PEAO && lance.para == passagem && novas[lance.para] == null
        val captura = dePassagem || novas[lance.para] != null
        novas[lance.de] = null
        novas[lance.para] = lance.promove?.let { PecaDeXadrez(it, peca.branca) } ?: peca
        if (dePassagem) novas[lance.de.fila * 8 + lance.para.coluna] = null
        if (peca.figura == Figura.REI && abs(lance.para - lance.de) == 2) {
            val (torre, ate) = if (lance.para > lance.de) lance.de + 3 to lance.de + 1 else lance.de - 4 to lance.de - 1
            novas[ate] = novas[torre]
            novas[torre] = null
        }
        // Mexeu o rei ou a torre, ou a torre foi tomada: aquele roque acabou.
        val perdidos = CANTOS.filterKeys { it == lance.de || it == lance.para }.values.joinToString("")
        val dois = peca.figura == Figura.PEAO && abs(lance.para - lance.de) == 16
        return PosicaoDeXadrez(
            novas, !vezDasBrancas, roques.filterNot { it in perdidos }, if (dois) (lance.de + lance.para) / 2 else null,
            if (captura || peca.figura == Figura.PEAO) 0 else semProgresso + 1,
        )
    }

    /** Rei contra rei, com no máximo um cavalo ou bispo sobrando, ou só bispos na mesma cor: ninguém consegue dar mate. */
    val semMaterial: Boolean
        get() {
            val outras = casas.withIndex().filter { (_, p) -> p != null && p.figura != Figura.REI }
            if (outras.size <= 1) return outras.all { (_, p) -> p!!.figura == Figura.CAVALO || p.figura == Figura.BISPO }
            return outras.all { (_, p) -> p!!.figura == Figura.BISPO } && outras.map { (i, _) -> (i.coluna + i.fila) % 2 }.toSet().size == 1
        }

    companion object {
        private val RETAS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val DIAGONAIS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val SALTOS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
        val PROMOCOES = listOf(Figura.DAMA, Figura.TORRE, Figura.BISPO, Figura.CAVALO)
        private val CANTOS = mapOf(0 to "Q", 4 to "KQ", 7 to "K", 56 to "q", 60 to "kq", 63 to "k")

        val INICIAL = daFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -")

        /** A escrita comum de posições, usada nos testes. */
        fun daFen(fen: String): PosicaoDeXadrez {
            val (tabuleiro, vez, roques, passagem) = fen.split(" ")
            val casas = arrayOfNulls<PecaDeXadrez>(64)
            tabuleiro.split("/").forEachIndexed { linha, texto ->
                var coluna = 0
                for (letra in texto) {
                    if (letra.isDigit()) coluna += letra.digitToInt()
                    else casas[(7 - linha) * 8 + coluna++] = PecaDeXadrez(Figura.entries.first { it.letra == letra.lowercaseChar() }, letra.isUpperCase())
                }
            }
            return PosicaoDeXadrez(casas, vez == "w", roques.replace("-", ""), passagem.casa(0), 0)
        }
    }
}

/** Uma partida entre duas pessoas no mesmo aparelho. Guarda só os lances: a posição se refaz a partir deles. */
class Xadrez private constructor(val lances: List<LanceDeXadrez>, private val posicoes: List<PosicaoDeXadrez>) {
    enum class Situacao { EM_JOGO, XEQUE, MATE, AFOGADO, REPETIU, CINQUENTA, SEM_MATERIAL }

    val posicao get() = posicoes.last()

    val situacao: Situacao by lazy {
        when {
            posicao.lances().isEmpty() -> if (posicao.emXeque) Situacao.MATE else Situacao.AFOGADO
            posicao.semMaterial -> Situacao.SEM_MATERIAL
            posicao.semProgresso >= 100 -> Situacao.CINQUENTA
            posicoes.count { it.chave == posicao.chave } >= 3 -> Situacao.REPETIU
            posicao.emXeque -> Situacao.XEQUE
            else -> Situacao.EM_JOGO
        }
    }

    val acabou get() = situacao != Situacao.EM_JOGO && situacao != Situacao.XEQUE

    /** Nulo se o lance não vale. */
    fun jogar(lance: LanceDeXadrez): Xadrez? = if (acabou || lance !in posicao.lances()) null else Xadrez(lances + lance, posicoes + posicao.depois(lance))

    fun desfazer(): Xadrez = if (lances.isEmpty()) this else Xadrez(lances.dropLast(1), posicoes.dropLast(1))

    /** O que cada lado já perdeu, da mais valiosa à menos. */
    fun tomadas(brancas: Boolean): List<Figura> {
        val perdidas = (1 until posicoes.size).mapNotNull { i ->
            val lance = lances[i - 1]
            val antes = posicoes[i - 1]
            antes[lance.para] ?: PecaDeXadrez(Figura.PEAO, posicoes[i].vezDasBrancas).takeIf { antes[lance.de]?.figura == Figura.PEAO && lance.de.coluna != lance.para.coluna }
        }
        return perdidas.filter { it.branca == brancas }.map { it.figura }.sortedDescending()
    }

    fun paraTexto() = lances.joinToString(" ")

    companion object {
        val NOVO = Xadrez(emptyList(), listOf(PosicaoDeXadrez.INICIAL))

        /** Texto estragado devolve a partida até o último lance que vale. */
        fun ler(texto: String?): Xadrez = texto.orEmpty().split(" ").filter { it.isNotEmpty() }
            .fold(NOVO) { jogo, escrito -> LanceDeXadrez.ler(escrito)?.let(jogo::jogar) ?: return jogo }
    }
}
