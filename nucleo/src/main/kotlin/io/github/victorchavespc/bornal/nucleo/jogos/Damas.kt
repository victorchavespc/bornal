package io.github.victorchavespc.bornal.nucleo.jogos

data class Pedra(val branca: Boolean, val dama: Boolean = false)

/** O caminho inteiro de uma vez: de onde sai, onde pisa e o que toma. */
data class LanceDeDamas(val caminho: List<Casa>, val tomadas: List<Casa> = emptyList()) {
    val de get() = caminho.first()
    val para get() = caminho.last()

    override fun toString() = caminho.joinToString("-") { it.nome }
}

/**
 * Damas pela regra oficial brasileira, no tabuleiro de 64 casas: tomar é obrigatório, a pedra também toma para trás, a dama anda
 * quantas casas quiser, e entre várias tomadas vale a que leva mais pedras.
 */
class PosicaoDeDamas(private val casas: List<Pedra?>, val vezDasBrancas: Boolean,
    /** Lances seguidos só de dama, sem tomada, contando os dois lados. */
    val semProgresso: Int = 0,
    /** Lances desde que sobrou um final em que ninguém vence. */
    val noFinal: Int = 0,
) {
    operator fun get(casa: Casa): Pedra? = casas[casa]

    val chave: String get() = casas.joinToString("") { p -> if (p == null) "." else (if (p.branca) "b" else "p").let { if (p.dama) it.uppercase() else it } } + vezDasBrancas

    private val todos: List<LanceDeDamas> by lazy {
        val minhas = (0..63).filter { casas[it]?.branca == vezDasBrancas }
        val tomadas = minhas.flatMap(::tomadasDe)
        if (tomadas.isEmpty()) minhas.flatMap(::andar) else tomadas.maxOf { it.tomadas.size }.let { mais -> tomadas.filter { it.tomadas.size == mais } }
    }

    fun lances(): List<LanceDeDamas> = todos

    /** Uma ou duas damas contra dama, ou contra dama e pedra: se o outro lado souber jogar, ninguém vence. */
    val finalIgual: Boolean by lazy {
        val (um, outro) = listOf(true, false).map { lado -> casas.filterNotNull().filter { it.branca == lado }.let { pedras -> pedras.count { it.dama } to pedras.count { !it.dama } } }
        listOf(um to outro, outro to um).any { (forte, fraco) -> (forte == 2 to 0 && fraco in setOf(2 to 0, 1 to 0, 1 to 1)) || (forte == 1 to 0 && fraco in setOf(1 to 0, 1 to 1)) }
    }

    val deveTomar get() = todos.firstOrNull()?.tomadas?.isNotEmpty() == true

    private fun andar(de: Casa): List<LanceDeDamas> {
        val pedra = casas[de]!!
        val frente = if (pedra.branca) 1 else -1
        return DIAGONAIS.filter { (_, f) -> pedra.dama || f == frente }.flatMap { (c, f) ->
            (1..if (pedra.dama) 7 else 1).asSequence().map { casa(de.coluna + c * it, de.fila + f * it) }.takeWhile { it != null && casas[it] == null }.map { LanceDeDamas(listOf(de, it!!)) }.toList()
        }
    }

    private fun tomadasDe(de: Casa): List<LanceDeDamas> {
        val pedra = casas[de]!!
        val achados = mutableListOf<LanceDeDamas>()
        fun seguir(caminho: List<Casa>, tomadas: List<Casa>) {
            val aqui = caminho.last()
            // A casa de onde a pedra saiu conta como vazia; as tomadas só saem do tabuleiro no fim, e a mesma não é pulada duas vezes.
            fun vazia(casa: Casa) = casas[casa] == null || casa == de
            var continua = false
            for ((c, f) in DIAGONAIS) {
                val longe = if (pedra.dama) 7 else 1
                val alvo = (1..longe).firstNotNullOfOrNull { n -> casa(aqui.coluna + c * n, aqui.fila + f * n)?.takeIf { !vazia(it) } } ?: continue
                if (alvo in tomadas || casas[alvo]!!.branca == pedra.branca) continue
                for (n in 1..longe) {
                    val pouso = casa(alvo.coluna + c * n, alvo.fila + f * n)?.takeIf(::vazia) ?: break
                    continua = true
                    seguir(caminho + pouso, tomadas + alvo)
                }
            }
            if (!continua && tomadas.isNotEmpty()) achados += LanceDeDamas(caminho, tomadas)
        }
        seguir(listOf(de), emptyList())
        return achados
    }

    fun depois(lance: LanceDeDamas): PosicaoDeDamas {
        val novas = casas.toMutableList()
        val pedra = novas[lance.de]!!
        novas[lance.de] = null
        lance.tomadas.forEach { novas[it] = null }
        // Só vira dama a pedra que termina o lance na última fila; a que passa por ela tomando continua pedra.
        novas[lance.para] = if (lance.para.fila == (if (pedra.branca) 7 else 0)) pedra.copy(dama = true) else pedra
        val passeio = lance.tomadas.isEmpty()
        return PosicaoDeDamas(novas, !vezDasBrancas, if (pedra.dama && passeio) semProgresso + 1 else 0, if (finalIgual && passeio) noFinal + 1 else 0)
    }

    companion object {
        private val DIAGONAIS = listOf(1 to 1, -1 to 1, 1 to -1, -1 to -1)

        /** Joga-se nas casas escuras; a1, no canto esquerdo de quem joga, é uma delas. */
        fun escura(casa: Casa) = (casa.coluna + casa.fila) % 2 == 0

        val INICIAL = PosicaoDeDamas(List(64) { casa -> if (!escura(casa) || casa.fila in 3..4) null else Pedra(casa.fila < 3) }, true)
    }
}

class Damas private constructor(val lances: List<LanceDeDamas>, private val posicoes: List<PosicaoDeDamas>) {
    enum class Situacao { EM_JOGO, VENCEU, REPETIU, VINTE, FINAL }

    val posicao get() = posicoes.last()

    /** Quem fica sem lance, por não ter pedra ou por estar preso, perde. */
    val situacao: Situacao by lazy {
        when {
            posicao.lances().isEmpty() -> Situacao.VENCEU
            posicao.semProgresso >= 40 -> Situacao.VINTE
            posicao.finalIgual && posicao.noFinal >= 10 -> Situacao.FINAL
            posicoes.count { it.chave == posicao.chave } >= 3 -> Situacao.REPETIU
            else -> Situacao.EM_JOGO
        }
    }

    val acabou get() = situacao != Situacao.EM_JOGO

    fun jogar(lance: LanceDeDamas): Damas? = if (acabou || lance !in posicao.lances()) null else Damas(lances + lance, posicoes + posicao.depois(lance))

    fun desfazer(): Damas = if (lances.isEmpty()) this else Damas(lances.dropLast(1), posicoes.dropLast(1))

    fun restam(brancas: Boolean) = (0..63).count { posicao[it]?.branca == brancas }

    fun paraTexto() = lances.joinToString(" ")

    companion object {
        val NOVO = Damas(emptyList(), listOf(PosicaoDeDamas.INICIAL))

        fun ler(texto: String?): Damas = texto.orEmpty().split(" ").filter { it.isNotEmpty() }
            .fold(NOVO) { jogo, escrito -> jogo.posicao.lances().firstOrNull { it.toString() == escrito }?.let(jogo::jogar) ?: return jogo }
    }
}
