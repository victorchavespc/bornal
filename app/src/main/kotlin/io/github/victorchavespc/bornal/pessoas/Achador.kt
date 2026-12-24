package io.github.victorchavespc.bornal.pessoas

import android.app.Application
import android.os.SystemClock
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.nucleo.Aproximacao
import io.github.victorchavespc.bornal.nucleo.Busca
import io.github.victorchavespc.bornal.nucleo.Carta
import io.github.victorchavespc.bornal.nucleo.Especie
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.RadioUwb
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [angulo] em graus: negativo à esquerda, positivo à direita. Nulo quando o aparelho só mede distância. */
data class MedidaUwb(val metros: Double, val angulo: Double?, val quando: Long)

/** O rádio de curto alcance que mede distância em centímetros. Existe em poucos aparelhos. */
interface MedidorUwb {
    /** Nulo se este aparelho não tem o rádio, se ele está desligado ou sem permissão. */
    suspend fun preparar(): RadioUwb?
    fun medir(meu: RadioUwb, dele: RadioUwb, sessao: Int, chamei: Boolean, aoMedir: (MedidaUwb) -> Unit)
    fun parar()
}

sealed interface EstadoDaBusca {
    data object Parada : EstadoDaBusca
    /** Pedi e espero a outra pessoa responder. */
    data class Pedindo(val pessoa: String) : EstadoDaBusca
    /** [leitura] nula: ainda não ouvi o aparelho dela. */
    data class Achando(val pessoa: String, val leitura: Aproximacao.Leitura? = null, val ouvidoEm: Long = 0, val uwb: MedidaUwb? = null, val temUwb: Boolean = false) : EstadoDaBusca
    /** A outra pessoa está me procurando, com a minha permissão. */
    data class SendoAchado(val pessoa: String) : EstadoDaBusca
}

/** Leva uma pessoa até a outra pelo rádio. Só com contato aceito, e só se ela permitir ou se for da família. */
class Achador(private val app: Application, private val escopo: CoroutineScope, private val conversas: Conversas, private val presenca: Presenca, private val uwb: MedidorUwb?) {
    private val _estado = MutableStateFlow<EstadoDaBusca>(EstadoDaBusca.Parada)
    val estado: StateFlow<EstadoDaBusca> = _estado

    /** Quem me procura e ainda não respondi. */
    private val _pedido = MutableStateFlow<Pair<String, Busca>?>(null)
    val pedido: StateFlow<Pair<String, Busca>?> = _pedido
    private val radio get() = conversas.radio
    private var sessao = 0
    private var meuUwb: RadioUwb? = null
    private var trabalho: Job? = null

    fun procurar(id: String) {
        encerrar(avisar = true)
        comecar()
        _estado.value = EstadoDaBusca.Pedindo(id)
        sessao = Random.nextInt(1, Int.MAX_VALUE)
        radio.escutar(RadioBluetooth.Motivo.BUSCA, true)
        trabalho = escopo.launch {
            meuUwb = uwb?.preparar()
            mandar(id, Busca.Passo.PEDIR, sessao)
        }
    }

    /** A pessoa que é procurada deixou. */
    fun permitir() { _pedido.value?.let { (id, busca) -> _pedido.value = null; aceitar(id, busca) } }

    fun recusar() { _pedido.value?.let { (id, busca) -> _pedido.value = null; escopo.launch { mandar(id, Busca.Passo.PARAR, busca.sessao) } } }

    fun parar() = encerrar(avisar = true)

    private suspend fun mandar(id: String, passo: Busca.Passo, qual: Int) {
        conversas.mandar(id, Carta(Especie.BUSCA, System.currentTimeMillis(), busca = Busca(passo, qual, conversas.numero, meuUwb)), horas = 1)
    }

    private fun comecar() { conversas.numeroPreso = true; presenca.ocupar(Ocupacao.BUSCA) }

    private fun encerrar(avisar: Boolean) {
        val pessoa = when (val e = _estado.value) {
            is EstadoDaBusca.Pedindo -> e.pessoa
            is EstadoDaBusca.Achando -> e.pessoa
            is EstadoDaBusca.SendoAchado -> e.pessoa
            EstadoDaBusca.Parada -> return
        }
        val qual = sessao
        trabalho?.cancel(); trabalho = null
        uwb?.parar(); meuUwb = null
        radio.escutar(RadioBluetooth.Motivo.BUSCA, false)
        conversas.numeroPreso = false
        presenca.liberar(Ocupacao.BUSCA)
        _estado.value = EstadoDaBusca.Parada
        if (avisar) escopo.launch { mandar(pessoa, Busca.Passo.PARAR, qual) }
    }

    /** Pedido, resposta ou fim, vindos de um contato aceito. */
    suspend fun chegou(id: String, pessoa: Pessoa, busca: Busca) {
        when (busca.passo) {
            // Os dois tocaram em Encontrar ao mesmo tempo: vale a busca de número menor, e ninguém precisa responder.
            Busca.Passo.PEDIR -> if ((_estado.value as? EstadoDaBusca.Pedindo)?.pessoa == id) {
                if (busca.sessao < sessao) { encerrar(avisar = false); aceitar(id, busca) }
            } else if (pessoa.daFamilia) aceitar(id, busca) else {
                _pedido.value = id to busca
                Avisos.mensagem(app, id, app.getString(R.string.achar_pedido, pessoa.nome), app.getString(R.string.achar_pedido_texto))
            }
            Busca.Passo.ACEITAR -> if ((_estado.value as? EstadoDaBusca.Pedindo)?.pessoa == id && busca.sessao == sessao) seguir(id, busca)
            Busca.Passo.PARAR -> {
                if (_pedido.value?.second?.sessao == busca.sessao) _pedido.value = null
                if (busca.sessao == sessao) encerrar(avisar = false)
            }
        }
    }

    private fun aceitar(id: String, busca: Busca) {
        encerrar(avisar = true)
        comecar()
        sessao = busca.sessao
        _estado.value = EstadoDaBusca.SendoAchado(id)
        trabalho = escopo.launch {
            // Só vale a pena ligar o rádio se os dois tiverem.
            meuUwb = busca.uwb?.let { dele -> uwb?.preparar()?.copy(canal = dele.canal, preambulo = dele.preambulo, chave = dele.chave) }
            mandar(id, Busca.Passo.ACEITAR, busca.sessao)
            val meu = meuUwb
            if (meu != null) uwb?.medir(meu, busca.uwb!!, busca.sessao, chamei = false) {}
            delay(MAIOR_BUSCA)
            encerrar(avisar = true)
        }
    }

    private fun seguir(id: String, busca: Busca) {
        val meu = meuUwb
        val dele = busca.uwb
        _estado.value = EstadoDaBusca.Achando(id, temUwb = meu != null && dele != null)
        val chegando = Aproximacao()
        trabalho = escopo.launch {
            if (meu != null && dele != null) uwb?.medir(meu, dele, busca.sessao, chamei = true) { medida -> _estado.update { if (it is EstadoDaBusca.Achando) it.copy(uwb = medida) else it } }
            launch { delay(MAIOR_BUSCA); encerrar(avisar = true) }
            radio.vizinhos.map { it[busca.anuncio] }.filterNotNull().distinctUntilChangedBy { it.visto }.collect { vizinho ->
                val leitura = chegando.medir(vizinho.forca, vizinho.visto)
                _estado.update { if (it is EstadoDaBusca.Achando) it.copy(leitura = leitura, ouvidoEm = SystemClock.elapsedRealtime()) else it }
            }
        }
    }

    companion object {
        /** Sem ouvir por este tempo, o sinal se perdeu. */
        const val SUMIU = 8_000L
        private const val MAIOR_BUSCA = 30 * 60_000L
    }
}
