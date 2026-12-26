package io.github.victorchavespc.bornal.nucleo

import kotlin.math.abs

enum class SituacaoNaRota { NO_CAMINHO, FORA, CHEGOU }

/** O que dizer em voz alta. [metros] nulo é "agora"; com [siga], a próxima manobra está longe. [depois] vem logo em seguida. */
data class Aviso(val instrucao: Instrucao, val metros: Double?, val siga: Boolean = false, val depois: Instrucao? = null)

/** [lugar] e [rumo] são os da rota no ponto mais perto da pessoa. */
class Andamento(
    val situacao: SituacaoNaRota, val lugar: Lugar, val rumo: Double, val proxima: Instrucao, val metrosAteProxima: Double,
    val faltam: Double, val segundos: Float, val aviso: Aviso?,
    /** Metros por segundo ao longo da rota, e segundos desde a leitura. Zero quando não dá para prever. */
    private val passo: Double = 0.0, private val idade: Double = 0.0, private val rota: RotaPronta? = null,
) {
    /** Onde a pessoa deve estar daqui a tantos segundos, e virada para onde, se seguir a rota no mesmo passo. O mapa leva esse tempo para chegar: mirar onde ela está o deixaria sempre atrasado. */
    fun daquiA(segundos: Double): Pair<Lugar, Double> =
        rota?.takeIf { passo > 0 }?.let { it.lugarEm((it.total - faltam + passo * (idade + segundos)).coerceAtMost(it.total)) } ?: (lugar to rumo)
}

/** Acompanha a pessoa numa rota: onde ela está, a próxima manobra, quando avisar e quando refazer o caminho. */
class Navegacao(val rota: RotaPronta) {
    private val metrosDaInstrucao = DoubleArray(rota.instrucoes.size) { rota.metros[rota.instrucoes[it].ponto] }
    private val ditas = IntArray(rota.instrucoes.size)
    private val folga = when (rota.transporte) { Transporte.CARRO -> 40.0; Transporte.BICICLETA -> 30.0; Transporte.PE -> 25.0 }
    private val chegada = if (rota.transporte == Transporte.CARRO) 30.0 else 15.0
    private var andado = 0.0
    private var trecho = 0
    private var fora = 0
    private var contra = 0
    private var ultima = -1

    /** [precisao] em metros, [velocidade] em m/s e [rumo] como o GPS informa; [idade] em segundos desde a leitura. Nulo quando ela é ruim demais para decidir. */
    fun andar(lugar: Lugar, precisao: Double, velocidade: Double = 0.0, rumo: Double? = null, idade: Double = 0.0): Andamento? {
        if (precisao > PIOR_PRECISAO) return null
        val limite = folga + precisao.coerceAtMost(40.0)
        // Procura primeiro por perto: numa rota que passa duas vezes na mesma rua, vale a passagem certa.
        val achado = procurar(lugar, andado - 60, andado + 300 + velocidade * 15)?.takeIf { it.second.metros <= limite }
            ?: procurar(lugar, 0.0, rota.total)!!
        val (indice, ponto) = achado
        val perto = ponto.metros <= limite
        val rumoDaRota = rumoDoTrecho(indice)
        if (perto) {
            trecho = indice
            andado = rota.metros[indice] + ponto.parte * (rota.metros[indice + 1] - rota.metros[indice])
            fora = 0
        } else fora = if (ponto.metros > limite * 4) fora + 3 else fora + 1
        contra = if (rumo != null && velocidade > 1.5 && abs(viradaEntre(rumoDaRota, rumo)) > 130) contra + 1 else 0
        val faltam = rota.total - andado
        val situacao = when {
            lugar.metrosAte(rota.pontos.last()) <= chegada + precisao.coerceAtMost(20.0) && (faltam < 150) -> SituacaoNaRota.CHEGOU
            perto && faltam <= chegada -> SituacaoNaRota.CHEGOU
            fora >= 3 || contra >= 5 -> SituacaoNaRota.FORA
            else -> SituacaoNaRota.NO_CAMINHO
        }
        val qual = metrosDaInstrucao.indexOfFirst { it > andado + 3 }.let { if (it < 0) metrosDaInstrucao.lastIndex else it }
        val ate = (metrosDaInstrucao[qual] - andado).coerceAtLeast(0.0)
        return Andamento(
            situacao, if (perto) ponto.lugar else lugar, rumoDaRota, rota.instrucoes[qual], ate, faltam,
            rota.duracao - rota.segundos[trecho] - (rota.segundos[trecho + 1] - rota.segundos[trecho]) * ponto.parte.toFloat(),
            if (situacao == SituacaoNaRota.NO_CAMINHO && perto) aviso(qual, ate, velocidade) else null,
            if (situacao == SituacaoNaRota.NO_CAMINHO && perto && contra == 0 && idade < LEITURA_VELHA) velocidade else 0.0, idade, rota,
        )
    }

    private fun aviso(qual: Int, ate: Double, velocidade: Double): Aviso? {
        val instrucao = rota.instrucoes[qual]
        val carro = rota.transporte == Transporte.CARRO
        val jaPerto = maxOf(if (carro) 45.0 else 20.0, velocidade * 5)
        val antes = maxOf(if (carro) 250.0 else 80.0, velocidade * 20)
        val longe = if (velocidade > 18) 1_500.0 else antes
        val fase = when { ate <= jaPerto -> 3; ate <= antes -> 2; ate <= longe -> 1; else -> 0 }
        val nova = qual != ultima
        ultima = qual
        val seguinte = rota.instrucoes.getOrNull(qual + 1)?.takeIf { it.manobra != Manobra.CHEGADA && metrosDaInstrucao[qual + 1] - metrosDaInstrucao[qual] <= jaPerto * 1.5 }
        return when {
            fase > ditas[qual] -> { ditas[qual] = fase; Aviso(instrucao, if (fase == 3) null else ate, depois = if (fase >= 2) seguinte else null) }
            nova && fase == 0 && ate > longe * 2 -> Aviso(instrucao, ate, siga = true)
            else -> null
        }
    }

    private fun rumoDoTrecho(i: Int) = rota.pontos[i].rumoAte(rota.pontos[i + 1])

    private fun procurar(lugar: Lugar, de: Double, ate: Double): Pair<Int, NoTrecho>? {
        var melhor: Pair<Int, NoTrecho>? = null
        for (i in 0 until rota.pontos.lastIndex) {
            if (rota.metros[i + 1] < de) continue
            if (rota.metros[i] > ate) break
            val ponto = lugar.noTrecho(rota.pontos[i], rota.pontos[i + 1])
            if (melhor == null || ponto.metros < melhor.second.metros) melhor = i to ponto
        }
        return melhor
    }

    companion object {
        private const val PIOR_PRECISAO = 100.0
        /** Segundos a partir dos quais uma leitura já não diz para onde a pessoa vai. */
        const val LEITURA_VELHA = 3.0
    }
}
