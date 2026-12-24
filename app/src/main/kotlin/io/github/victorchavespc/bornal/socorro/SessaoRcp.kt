package io.github.victorchavespc.bornal.socorro

import android.content.Context
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.RitmoRcp
import io.github.victorchavespc.bornal.nucleo.Sons
import io.github.victorchavespc.bornal.som.Tocador
import io.github.victorchavespc.bornal.som.Vibracao
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** O ritmo da RCP. Vive fora da tela para continuar enquanto a pessoa liga 192 no viva-voz. */
class SessaoRcp(private val contexto: Context, private val escopo: CoroutineScope, private val presenca: Presenca) {
    private val tocador = Tocador(contexto)
    private val vibracao = Vibracao(contexto)
    private var batidas: Job? = null

    private val _ritmo = MutableStateFlow<RitmoRcp?>(null)
    /** O ritmo em andamento, ou nulo se está parado. */
    val ritmo: StateFlow<RitmoRcp?> = _ritmo

    fun tempo(): Long = tocador.tempo()

    fun comecar(comRespiracoes: Boolean) {
        parar()
        val ritmo = RitmoRcp(comRespiracoes)
        presenca.ocupar(Ocupacao.RCP)
        tocador.tocar(Sons.rcp(ritmo), repetir = true)
        _ritmo.value = ritmo
        batidas = escopo.launch { vibrar(ritmo) }
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(R.string.rcp_titulo, comSom = true, parar = ::parar))
    }

    fun parar() {
        if (_ritmo.value == null) return
        batidas?.cancel()
        tocador.parar()
        _ritmo.value = null
        presenca.liberar(Ocupacao.RCP)
        ServicoAtivo.desligar(contexto, NOME)
    }

    /** Segue o relógio do som, para a mão sentir a batida junto com o ouvido. */
    private suspend fun vibrar(ritmo: RitmoRcp) {
        var ultimo: RitmoRcp.Momento? = null
        while (true) {
            val agora = ritmo.em(tempo())
            if (agora != ultimo && tempo() > 0) when (agora) {
                is RitmoRcp.Momento.Comprimir -> vibracao.vibrar(60)
                is RitmoRcp.Momento.Respirar -> vibracao.vibrar(700, 80)
            }
            ultimo = agora
            delay(12)
        }
    }

    private companion object { const val NOME = "rcp" }
}
