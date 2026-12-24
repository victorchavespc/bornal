package io.github.victorchavespc.bornal.pessoas

import android.app.Application
import android.os.BatteryManager
import android.os.SystemClock
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.SinalDeSocorro
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Repete por Bluetooth um pedido de socorro com posição e bateria, até a pessoa parar. Com a conversa ligada, pede também na sala aberta. */
class PedidoPorRadio(
    private val app: Application, private val escopo: CoroutineScope, private val radio: RadioBluetooth, private val localizacao: Localizacao, private val presenca: Presenca,
    private val conversas: () -> Conversas,
) {
    /** O que está sendo mandado agora; nulo se nada. */
    private val _mandando = MutableStateFlow<SinalDeSocorro?>(null)
    val mandando: StateFlow<SinalDeSocorro?> = _mandando
    private var trabalho: Job? = null
    private var naSala = false

    @Synchronized fun ligar() {
        if (trabalho != null) return
        val numero = Random.nextInt(1, 0xFFFFFF)
        val comPosicao = localizacao.permitida()
        presenca.ocupar(Ocupacao.SINAL)
        ServicoAtivo.ligar(app, NOME, TarefaAtiva(R.string.sinal_ligado, comSom = false, comPosicao = comPosicao, parar = ::desligar))
        mandar(SinalDeSocorro(numero, bateria()))
        trabalho = escopo.launch(Dispatchers.Default) {
            var ultimo: Localizacao.Posicao? = null
            if (comPosicao) launch { localizacao.acompanhar().collect { ultimo = it } }
            val comecou = SystemClock.elapsedRealtime()
            var proximoAviso = comecou
            while (true) {
                val p = ultimo
                val sinal = if (p == null) SinalDeSocorro(numero, bateria())
                    else SinalDeSocorro(numero, bateria(), p.lugar.latitude, p.lugar.longitude, p.erro.roundToInt(), ((System.currentTimeMillis() - p.instante) / 60_000).toInt().coerceAtLeast(0))
                // Depois de desligado, nem um pedido a mais.
                synchronized(this@PedidoPorRadio) { ensureActive(); mandar(sinal) }
                val agora = SystemClock.elapsedRealtime()
                // Espera um pouco pela posição antes do primeiro pedido escrito; depois repete de hora em hora.
                val esperando = comPosicao && p == null && agora - comecou < ESPERAR_POSICAO
                if (agora >= proximoAviso && !esperando && conversas().estado.value.ligada) {
                    proximoAviso = agora + AVISAR_NA_SALA
                    naSala = true
                    conversas().escreverNaSala(app.getString(R.string.sinal_na_sala), p?.let { Ponto(it.lugar.latitude, it.lugar.longitude, it.erro.roundToInt(), it.instante) })
                }
                delay(ATUALIZAR)
            }
        }
    }

    @Synchronized fun desligar() {
        trabalho?.cancel(); trabalho = null
        // O pedido escrito corre de celular em celular por 3 dias: quem o leu precisa saber que acabou.
        if (naSala) { naSala = false; if (conversas().estado.value.ligada) escopo.launch(Dispatchers.Default) { conversas().escreverNaSala(app.getString(R.string.sinal_acabou)) } }
        mandar(null)
        presenca.liberar(Ocupacao.SINAL)
        ServicoAtivo.desligar(app, NOME)
    }

    private fun mandar(sinal: SinalDeSocorro?) { _mandando.value = sinal; radio.anunciarSocorro(sinal); if (sinal != null) radio.revisar() }

    private fun bateria(): Int? = app.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }

    private companion object {
        const val NOME = "sinal"
        const val ATUALIZAR = 10_000L
        const val AVISAR_NA_SALA = 3_600_000L
        const val ESPERAR_POSICAO = 30_000L
    }
}
