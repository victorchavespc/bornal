package io.github.victorchavespc.bornal.mapa

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.dados.TrilhaGuardada
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Gravacao
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Trilha
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.UUID

class TrilhaEmCurso(val id: String, val nome: String, val comecou: Long, val trilha: Trilha, val emPausa: Boolean)

/** Grava por onde a pessoa anda, com a tela apagada também. Guarda a cada meio minuto: se a bateria acabar, perde-se pouco. */
class Gravador(private val app: Application, private val escopo: CoroutineScope, private val localizacao: Localizacao, private val presenca: Presenca, private val pessoais: () -> DadosPessoais) {
    private val _emCurso = MutableStateFlow<TrilhaEmCurso?>(null)
    val emCurso: StateFlow<TrilhaEmCurso?> = _emCurso
    private var gravacao = Gravacao()
    private var trabalho: Job? = null

    fun comecar() {
        if (_emCurso.value != null) return
        gravacao = Gravacao()
        val agora = System.currentTimeMillis()
        val nome = app.getString(R.string.trilha_nome, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(agora)))
        _emCurso.value = TrilhaEmCurso(UUID.randomUUID().toString(), nome, agora, Trilha(emptyList()), false)
        presenca.ocupar(Ocupacao.TRILHA)
        ServicoAtivo.ligar(app, NOME, TarefaAtiva(R.string.trilha_gravando, comSom = false, comPosicao = true, parar = { terminar() }))
        ouvir()
    }

    private fun ouvir() {
        trabalho = escopo.launch(Dispatchers.Default) {
            var guardada = 0L
            localizacao.acompanhar(if (Ocupacao.MODO_PANE in presenca.ocupacoes.value) RITMO_NA_PANE else 1_000).collect { p ->
                val atual = _emCurso.value ?: return@collect
                // A primeira leitura pode ser a última posição conhecida, de horas atrás.
                if (p.instante < atual.comecou - 5_000 || !gravacao.chegou(p.lugar, p.altitude, p.erro.toDouble(), p.instante)) return@collect
                val nova = TrilhaEmCurso(atual.id, atual.nome, atual.comecou, gravacao.trilha, false)
                _emCurso.value = nova
                if (System.nanoTime() - guardada > INTERVALO) { guardada = System.nanoTime(); guardar(nova) }
            }
        }
    }

    fun pausar() {
        val atual = _emCurso.value ?: return
        trabalho?.cancel()
        gravacao.pausar()
        _emCurso.value = TrilhaEmCurso(atual.id, atual.nome, atual.comecou, atual.trilha, true)
        escopo.launch { guardar(atual) }
    }

    fun continuar() {
        val atual = _emCurso.value?.takeIf { it.emPausa } ?: return
        _emCurso.value = TrilhaEmCurso(atual.id, atual.nome, atual.comecou, atual.trilha, false)
        ouvir()
    }

    /** Guarda e devolve o id da trilha, ou nulo se nada foi gravado. */
    fun terminar(): String? {
        val atual = _emCurso.value ?: return null
        trabalho?.cancel()
        trabalho = null
        _emCurso.value = null
        presenca.liberar(Ocupacao.TRILHA)
        ServicoAtivo.desligar(app, NOME)
        if (atual.trilha.partes.sumOf { it.size } < 2) return null
        escopo.launch { guardar(atual) }
        return atual.id
    }

    private suspend fun guardar(t: TrilhaEmCurso) {
        if (t.trilha.partes.sumOf { it.size } < 2) return
        try {
            pessoais().gravar(Tipo.TRILHA, t.trilha.guardada(t.nome, t.comecou), t.id)
        } catch (erro: SQLiteException) {
            // Sem espaço, por exemplo: a gravação segue na memória e tenta guardar de novo em meio minuto.
            Log.w("BornalTrilha", "Trilha não guardada", erro)
        }
    }

    private companion object {
        const val NOME = "trilha"
        const val INTERVALO = 30_000_000_000L
        const val RITMO_NA_PANE = 5_000L
    }
}

fun Trilha.guardada(nome: String, comecou: Long) = TrilhaGuardada(nome, comecou, metros, milissegundos, subida, compactar())
