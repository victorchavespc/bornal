package io.github.victorchavespc.bornal.nucleo.jogos

import kotlin.random.Random

/** Resolve e cria tabuleiros de 81 casas, da esquerda para a direita e de cima para baixo. 0 é casa vazia. */
object MesaDeSudoku {
    val VIZINHAS: List<IntArray> = List(81) { casa ->
        (0..80).filter { outra -> outra != casa && (outra / 9 == casa / 9 || outra % 9 == casa % 9 || quadro(outra) == quadro(casa)) }.toIntArray()
    }
    private val GRUPOS: List<List<Int>> = (0..8).flatMap { n -> listOf((0..80).filter { it / 9 == n }, (0..80).filter { it % 9 == n }, (0..80).filter { quadro(it) == n }) }

    fun quadro(casa: Int) = casa / 27 * 3 + casa % 9 / 3

    /** Bit n ligado: o número n ainda cabe na casa. */
    private fun cabem(mesa: IntArray, casa: Int): Int = VIZINHAS[casa].fold(0x3FE) { resta, vizinha -> resta and (1 shl mesa[vizinha]).inv() }

    /** Conta soluções até [limite] e guarda a primeira em [achada]. Começa sempre pela casa com menos saídas. */
    private fun contar(mesa: IntArray, limite: Int, sorte: Random?, achada: IntArray?): Int {
        var melhor = -1; var saidas = 0; var menos = 10
        for (casa in 0..80) if (mesa[casa] == 0) {
            val cabe = cabem(mesa, casa)
            if (cabe.countOneBits() < menos) { melhor = casa; saidas = cabe; menos = cabe.countOneBits() }
            if (menos <= 1) break
        }
        if (melhor < 0) { achada?.let { mesa.copyInto(it) }; return 1 }
        var total = 0
        for (n in (1..9).filter { saidas and (1 shl it) != 0 }.let { if (sorte == null) it else it.shuffled(sorte) }) {
            mesa[melhor] = n
            total += contar(mesa, limite - total, sorte, achada.takeIf { total == 0 })
            mesa[melhor] = 0
            if (total >= limite) break
        }
        return total
    }

    fun solucoes(mesa: IntArray, limite: Int = 2) = contar(mesa.copyOf(), limite, null, null)

    fun resolver(mesa: IntArray): IntArray? = IntArray(81).takeIf { contar(mesa.copyOf(), 1, null, it) == 1 }

    /** Verdadeiro se dá para terminar sem chutar: em cada passo há uma casa onde só cabe um número, ou um número que só cabe numa casa. */
    fun saiSemChutar(mesa: IntArray): Boolean {
        val atual = mesa.copyOf()
        while (atual.any { it == 0 }) if (!umPasso(atual)) return false
        return true
    }

    private fun umPasso(mesa: IntArray): Boolean {
        for (casa in 0..80) if (mesa[casa] == 0) cabem(mesa, casa).let { if (it.countOneBits() == 1) { mesa[casa] = it.countTrailingZeroBits(); return true } }
        for (grupo in GRUPOS) for (n in 1..9) grupo.filter { mesa[it] == 0 && cabem(mesa, it) and (1 shl n) != 0 }.singleOrNull()?.let { mesa[it] = n; return true }
        return false
    }

    /** Uma mesa com solução única. [pistas]: quantos números ficam à vista, pelo menos; [semChutar] descarta as que pedem tentativa. */
    fun criar(pistas: Int, semChutar: Boolean, sorte: Random = Random.Default): IntArray {
        val mesa = IntArray(81).also { contar(IntArray(81), 1, sorte, it) }
        var restam = 81
        for (casa in (0..80).shuffled(sorte)) {
            if (restam == pistas) break
            val era = mesa[casa]
            mesa[casa] = 0
            if (if (semChutar) saiSemChutar(mesa) else solucoes(mesa) == 1) restam-- else mesa[casa] = era
        }
        return mesa
    }
}

/** Uma partida de Sudoku. As notas são os números pequenos que a pessoa anota enquanto tem dúvida. */
data class Sudoku(val nivel: Nivel, val pistas: List<Int>, val postos: List<Int>, val notas: List<Set<Int>>, val dicas: Int = 0) {
    enum class Nivel(internal val pistas: Int, internal val semChutar: Boolean) { FACIL(40, true), MEDIO(31, true), DIFICIL(26, false) }

    private val solucao: List<Int> by lazy { MesaDeSudoku.resolver(pistas.toIntArray())!!.toList() }

    operator fun get(casa: Int): Int = pistas[casa].takeIf { it != 0 } ?: postos[casa]

    fun fixa(casa: Int) = pistas[casa] != 0

    val venceu: Boolean get() = (0..80).all { get(it) == solucao[it] }

    /** Falta um número: quantas vezes ele ainda pode ser posto. */
    fun faltam(numero: Int) = 9 - (0..80).count { get(it) == numero }

    /** Casas que repetem número na linha, na coluna ou no quadrado. É o que se vê no papel; não diz se o número está certo. */
    fun repetidas(): Set<Int> = (0..80).filter { casa -> get(casa) != 0 && MesaDeSudoku.VIZINHAS[casa].any { get(it) == get(casa) } }.toSet()

    /** O que a pessoa pôs e não é da solução. */
    fun erradas(): Set<Int> = (0..80).filter { get(it) != 0 && get(it) != solucao[it] }.toSet()

    val faltam: Int get() = (0..80).count { get(it) == 0 }

    /** O mesmo número de novo tira o que está lá. As notas da casa e as iguais nas vizinhas se apagam sozinhas. */
    fun por(casa: Int, numero: Int): Sudoku {
        if (fixa(casa)) return this
        if (postos[casa] == numero) return copy(postos = postos.trocar(casa, 0))
        val vizinhas = MesaDeSudoku.VIZINHAS[casa].toSet()
        return copy(postos = postos.trocar(casa, numero), notas = notas.mapIndexed { i, n -> if (i == casa) emptySet() else if (i in vizinhas) n - numero else n })
    }

    fun anotar(casa: Int, numero: Int): Sudoku =
        if (get(casa) != 0) this else copy(notas = notas.trocar(casa, notas[casa].let { if (numero in it) it - numero else it + numero }))

    fun apagar(casa: Int): Sudoku = if (fixa(casa)) this else copy(postos = postos.trocar(casa, 0), notas = notas.trocar(casa, emptySet()))

    /** Põe o número certo na casa escolhida ou, se ela já está certa, na primeira que falta. */
    fun dica(casa: Int?): Pair<Int, Sudoku>? {
        val alvo = casa?.takeIf { get(it) != solucao[it] } ?: (0..80).firstOrNull { get(it) != solucao[it] } ?: return null
        val limpo = if (postos[alvo] == 0) this else apagar(alvo)
        return alvo to limpo.por(alvo, solucao[alvo]).copy(dicas = dicas + 1)
    }

    fun paraTexto() = listOf(nivel.name, "$dicas", pistas.joinToString(""), postos.joinToString(""), notas.joinToString(",") { it.sorted().joinToString("") }).joinToString(";")

    companion object {
        private fun <T> List<T>.trocar(em: Int, por: T) = mapIndexed { i, x -> if (i == em) por else x }

        fun novo(nivel: Nivel, sorte: Random = Random.Default) = Sudoku(nivel, MesaDeSudoku.criar(nivel.pistas, nivel.semChutar, sorte).toList(), List(81) { 0 }, List(81) { emptySet() })

        fun ler(texto: String?): Sudoku? = runCatching {
            val (nivel, dicas, pistas, postos, notas) = texto.orEmpty().split(";")
            fun numeros(de: String) = de.map { it.digitToInt() }.also { require(it.size == 81) }
            val lidas = numeros(pistas)
            require(MesaDeSudoku.solucoes(lidas.toIntArray()) == 1)
            Sudoku(Nivel.valueOf(nivel), lidas, numeros(postos), notas.split(",").map { casa -> casa.map { it.digitToInt() }.toSet() }.also { require(it.size == 81) }, dicas.toInt())
        }.getOrNull()
    }
}
