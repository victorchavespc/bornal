package io.github.victorchavespc.bornal.nucleo

import kotlin.math.ln
import kotlin.math.pow

/** O quadrado que a pessoa vê de uma foto, medido em pontos dela. Nunca sai da foto nem chega mais perto do que ela tem de detalhe. */
class Quadro private constructor(val largura: Int, val altura: Int, val x: Float, val y: Float, val lado: Float) {
    private val maior = minOf(largura, altura).toFloat()
    private val menor = minOf(MENOR_LADO, maior)

    private fun em(x: Float, y: Float, lado: Float) = lado.coerceIn(menor, maior).let { l -> Quadro(largura, altura, x.coerceIn(0f, largura - l), y.coerceIn(0f, altura - l), l) }

    /** Em partes do lado: 0,5 anda meio quadro. */
    fun mover(paraX: Float, paraY: Float): Quadro = em(x + paraX * lado, y + paraY * lado, lado)

    /** [quanto] maior que 1 chega mais perto. O ponto da foto sob os dedos, em partes do lado, fica onde está. */
    fun aproximar(quanto: Float, emX: Float = 0.5f, emY: Float = 0.5f): Quadro {
        val novo = (lado / quanto).coerceIn(menor, maior)
        return em(x + emX * (lado - novo), y + emY * (lado - novo), novo)
    }

    /** De 0, o mais longe, a 1, o mais perto. */
    val perto: Float get() = if (menor == maior) 0f else (ln(lado / maior) / ln(menor / maior)).coerceIn(0f, 1f)
    fun comPerto(valor: Float): Quadro = aproximar(lado / (maior * (menor / maior).pow(valor)))

    fun recortar(pontos: IntArray): FotoDePlanta {
        val l = lado.toInt().coerceIn(1, minOf(largura, altura))
        return FotoDePlanta(pontos, largura, altura, x.toInt().coerceIn(0, largura - l), y.toInt().coerceIn(0, altura - l), l)
    }

    companion object {
        /** Menos que isto, o modelo receberia um borrão: ele olha 224 pontos de lado. */
        private const val MENOR_LADO = 160f
        /** O maior quadro que cabe, no meio. */
        fun doMeio(largura: Int, altura: Int): Quadro { require(largura > 0 && altura > 0); val l = minOf(largura, altura).toFloat(); return Quadro(largura, altura, (largura - l) / 2, (altura - l) / 2, l) }
    }
}
