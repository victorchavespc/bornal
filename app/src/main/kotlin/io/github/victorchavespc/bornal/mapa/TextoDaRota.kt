package io.github.victorchavespc.bornal.mapa

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Aviso
import io.github.victorchavespc.bornal.nucleo.Instrucao
import io.github.victorchavespc.bornal.nucleo.Manobra
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import java.util.Locale
import kotlin.math.roundToInt

@StringRes
fun Manobra.texto() = when (this) {
    Manobra.SEGUIR -> R.string.manobra_seguir
    Manobra.ESQUERDA -> R.string.manobra_esquerda
    Manobra.LEVE_ESQUERDA -> R.string.manobra_leve_esquerda
    Manobra.FORTE_ESQUERDA -> R.string.manobra_forte_esquerda
    Manobra.DIREITA -> R.string.manobra_direita
    Manobra.LEVE_DIREITA -> R.string.manobra_leve_direita
    Manobra.FORTE_DIREITA -> R.string.manobra_forte_direita
    Manobra.MANTER_ESQUERDA -> R.string.manobra_manter_esquerda
    Manobra.MANTER_DIREITA -> R.string.manobra_manter_direita
    Manobra.RETORNO -> R.string.manobra_retorno
    Manobra.ROTATORIA -> R.string.manobra_rotatoria
    Manobra.SAIDA_ESQUERDA -> R.string.manobra_saida_esquerda
    Manobra.SAIDA_DIREITA -> R.string.manobra_saida_direita
    Manobra.CHEGADA -> R.string.manobra_chegada
}

/** Setas desenhadas para cima, giradas na tela: [graus] é o quanto girar. */
class SetaDaManobra(@param:DrawableRes val desenho: Int, val graus: Float)

fun Manobra.seta() = when (this) {
    Manobra.SEGUIR -> SetaDaManobra(R.drawable.ic_seta, 0f)
    Manobra.ESQUERDA -> SetaDaManobra(R.drawable.ic_seta, -90f)
    Manobra.LEVE_ESQUERDA, Manobra.MANTER_ESQUERDA, Manobra.SAIDA_ESQUERDA -> SetaDaManobra(R.drawable.ic_seta, -40f)
    Manobra.FORTE_ESQUERDA -> SetaDaManobra(R.drawable.ic_seta, -135f)
    Manobra.DIREITA -> SetaDaManobra(R.drawable.ic_seta, 90f)
    Manobra.LEVE_DIREITA, Manobra.MANTER_DIREITA, Manobra.SAIDA_DIREITA -> SetaDaManobra(R.drawable.ic_seta, 40f)
    Manobra.FORTE_DIREITA -> SetaDaManobra(R.drawable.ic_seta, 135f)
    Manobra.RETORNO -> SetaDaManobra(R.drawable.ic_retorno, 0f)
    Manobra.ROTATORIA -> SetaDaManobra(R.drawable.ic_rotatoria, 0f)
    Manobra.CHEGADA -> SetaDaManobra(R.drawable.ic_chegada, 0f)
}

/** As frases da navegação, na tela e na voz. */
class TextoDaRota(private val textos: Resources) {
    fun instrucao(i: Instrucao): String {
        val base = if (i.manobra == Manobra.ROTATORIA && i.saida > 0) textos.getString(R.string.manobra_rotatoria_saida, i.saida) else textos.getString(i.manobra.texto())
        return if (i.rua.isEmpty() || i.manobra == Manobra.CHEGADA) base else textos.getString(R.string.manobra_na_rua, base, i.rua)
    }

    /** Cada curva com o quanto se anda até ela, para ler sem GPS. Seguir em frente na mesma rua não é notícia: a distância passa para a curva seguinte. */
    fun porEscrito(rota: RotaPronta): List<Triple<Instrucao, String, String>> {
        var antes = 0.0
        var rua: String? = null
        return rota.instrucoes.mapNotNull { i ->
            if (i.manobra == Manobra.SEGUIR && i.rua == rua) return@mapNotNull null
            val metros = rota.metros[i.ponto]
            Triple(i, instrucao(i), textos.getString(R.string.rota_escrita_depois, distancia(metros - antes))).also { antes = metros; rua = i.rua }
        }
    }

    fun falar(aviso: Aviso): String {
        val metros = aviso.metros
        val instrucao = instrucao(aviso.instrucao)
        val frase = when {
            aviso.siga -> textos.getString(R.string.voz_siga, distancia(metros!!))
            aviso.instrucao.manobra == Manobra.CHEGADA -> if (metros == null) textos.getString(R.string.voz_chegando) else textos.getString(R.string.voz_destino_em, distancia(metros))
            metros == null -> instrucao
            else -> textos.getString(R.string.voz_em, distancia(metros), instrucao.replaceFirstChar { it.lowercase() })
        }
        val depois = aviso.depois?.let { textos.getString(R.string.voz_depois, instrucao(it).replaceFirstChar { letra -> letra.lowercase() }) }.orEmpty()
        return "$frase$depois."
    }

    /** Por extenso, arredondada como a gente fala. */
    fun distancia(metros: Double): String = when {
        metros < 100 -> (metros / 10).roundToInt().coerceAtLeast(1).let { textos.getQuantityString(R.plurals.metros, it * 10, "${it * 10}") }
        metros < 950 -> (metros / 50).roundToInt().let { textos.getQuantityString(R.plurals.metros, it * 50, "${it * 50}") }
        metros < 9_950 -> {
            val decimos = (metros / 100).roundToInt()
            val numero = if (decimos % 10 == 0) "${decimos / 10}" else String.format(PORTUGUES, "%.1f", decimos / 10.0)
            textos.getQuantityString(R.plurals.quilometros, if (decimos < 20) 1 else 2, numero)
        }
        else -> (metros / 1_000).roundToInt().let { textos.getQuantityString(R.plurals.quilometros, it, "$it") }
    }

    fun chegou(nome: String): String = if (nome.isEmpty()) textos.getString(R.string.voz_chegou) else textos.getString(R.string.voz_chegou_a, nome)

    fun refazendo(): String = textos.getString(R.string.voz_refazendo)

    private companion object { val PORTUGUES: Locale = Locale.forLanguageTag("pt-BR") }
}
