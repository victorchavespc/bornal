package io.github.victorchavespc.bornal.ferramentas

import android.content.Context
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Apito
import io.github.victorchavespc.bornal.nucleo.Morse
import io.github.victorchavespc.bornal.nucleo.Sons
import io.github.victorchavespc.bornal.som.Tocador
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Apito e Morse por som, que continuam com a tela apagada. */
class Sirene(private val contexto: Context) {
    sealed interface Toque {
        data class DoApito(val tipo: Apito) : Toque
        data object DoMorse : Toque
    }

    private val tocador = Tocador(contexto)
    private val _toque = MutableStateFlow<Toque?>(null)
    val toque: StateFlow<Toque?> = _toque

    fun apitar(tipo: Apito) = tocar(Toque.DoApito(tipo), Sons.apito(tipo), repetir = true)

    fun morse(texto: String, unidade: Long, repetir: Boolean) {
        val pulsos = Morse.pulsos(texto) + if (repetir) listOf(Morse.Pulso(false, 7)) else emptyList()
        tocar(Toque.DoMorse, Sons.morse(pulsos, unidade.toInt()), repetir)
    }

    fun parar() {
        if (_toque.value == null) return
        _toque.value = null
        tocador.parar()
        ServicoAtivo.desligar(contexto, NOME)
    }

    private fun tocar(toque: Toque, som: ShortArray, repetir: Boolean) {
        tocador.tocar(som, repetir) { parar() }
        _toque.value = toque
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(R.string.apito_titulo, comSom = true, parar = ::parar))
    }

    private companion object { const val NOME = "sirene" }
}
