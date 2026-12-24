package io.github.victorchavespc.bornal.farol

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Biblioteca
import io.github.victorchavespc.bornal.dados.Cofre
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.Recado
import io.github.victorchavespc.bornal.nucleo.Servidor
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

data class EstadoFarol(
    val ligado: Boolean = false,
    val porta: Int = 0,
    /** http://192.168.0.5:8080, o melhor primeiro. */
    val enderecos: List<String> = emptyList(),
    val rede: RedePropria? = null,
    val criandoRede: Boolean = false,
    val visitas: Int = 0,
    @param:StringRes val falha: Int? = null,
)

/** Liga e desliga o servidor na rede local. Segue ligado com a tela apagada, com aviso fixo e botão Parar. */
class Farol(
    private val contexto: Context, private val escopo: CoroutineScope, private val ajustes: Ajustes, private val presenca: Presenca,
    private val armazenamento: Armazenamento, private val guias: () -> GuiasDoApp?, private val biblioteca: Biblioteca, private val cofre: Cofre,
    private val portas: Iterable<Int> = PORTAS,
) {
    private val _estado = MutableStateFlow(EstadoFarol())
    val estado: StateFlow<EstadoFarol> = _estado
    private val rede = RedeLocal(contexto)
    private val pontoDeAcesso by lazy { PontoDeAcesso(contexto) }
    private val visitantes = ConcurrentHashMap<InetAddress, Long>()

    /** Recados ficam na área interna, cifrados: podem trazer nome e lugar de quem escreveu. */
    private val guardados = RaizSegura(File(contexto.noBackupFilesDir, "farol"))
    private val _recados = MutableStateFlow<List<Recado>>(emptyList())
    val recados: StateFlow<List<Recado>> = _recados
    val mural: Mural by lazy {
        val antigos = runCatching { if (guardados.existe(MURAL)) Mural.ler(cofre.decifrar(guardados.abrir(MURAL).use { it.readBytes() }).toString(Charsets.UTF_8)) else emptyList() }.getOrDefault(emptyList())
        Mural(antigos) { recados ->
            _recados.value = recados.asReversed()
            runCatching { guardados.raiz.mkdirs(); guardados.gravar(MURAL) { it.write(cofre.cifrar(Mural.paraTexto(recados).toByteArray())) } }.onFailure { Log.w(MARCA, "Mural não gravado", it) }
        }.also { _recados.value = it.todos() }
    }

    @Volatile private var locais: Set<InetAddress> = emptySet()
    private var servidor: Servidor? = null
    private var vigia: Job? = null
    private var travaDoWifi: WifiManager.WifiLock? = null
    private var anuncio: NsdManager.RegistrationListener? = null

    /** Ler o mural pede o cofre do aparelho, que é lento: fora da tela. */
    fun abrirMural() { escopo.launch(Dispatchers.IO) { mural } }

    @Synchronized fun ligar() {
        if (servidor != null) return
        val paginas = PaginasDoFarol(contexto, { armazenamento.estado.value?.pasta }, guias, biblioteca, mural, { ajustes.farolDocumentos.value })
        locais = rede.enderecos().toSet()
        val novo = Servidor({ nosso -> nosso.isLoopbackAddress || nosso in locais || nosso in rede.enderecos().toSet().also { locais = it } }) { pedido ->
            if (!pedido.de.isLoopbackAddress) visitantes[pedido.de] = System.currentTimeMillis()
            paginas.responder(pedido)
        }
        val porta = try {
            novo.ligar(portas)
        } catch (erro: IOException) {
            Log.w(MARCA, "Sem porta livre", erro)
            _estado.update { it.copy(falha = R.string.farol_sem_porta) }
            return
        }
        servidor = novo
        presenca.ocupar(Ocupacao.FAROL)
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(R.string.farol_ligado, comSom = false, parar = ::desligar))
        segurarWifi()
        anunciar(porta)
        _estado.update { it.copy(ligado = true, porta = porta, falha = null, enderecos = enderecosDaPagina(porta)) }
        vigia = escopo.launch(Dispatchers.IO) {
            var voltas = 0
            while (isActive) {
                delay(INTERVALO)
                locais = rede.enderecos().toSet()
                val limite = System.currentTimeMillis() - RECENTE
                visitantes.values.removeIf { it < limite }
                _estado.update { it.copy(enderecos = enderecosDaPagina(porta), visitas = visitantes.size) }
                // O bloqueio de sono tem prazo: renova bem antes do fim.
                if (++voltas % RENOVAR == 0) ServicoAtivo.renovar(contexto)
            }
        }
    }

    fun ligarComRedePropria() {
        if (_estado.value.rede != null || _estado.value.criandoRede) return
        _estado.update { it.copy(criandoRede = true, falha = null) }
        pontoDeAcesso.criar(
            aoPronta = { nova -> _estado.update { it.copy(rede = nova, criandoRede = false) }; escopo.launch(Dispatchers.IO) { ligar() } },
            aoFalhar = { falha ->
                val texto = when (falha) {
                    PontoDeAcesso.Falha.RECUSADA -> R.string.farol_rede_recusada
                    PontoDeAcesso.Falha.SEM_PERMISSAO -> R.string.farol_sem_permissao_local
                    PontoDeAcesso.Falha.CAIU -> R.string.farol_rede_caiu
                }
                _estado.update { it.copy(rede = null, criandoRede = false, falha = texto) }
            },
        )
    }

    @Synchronized fun desligar() {
        vigia?.cancel(); vigia = null
        servidor?.desligar(); servidor = null
        pontoDeAcesso.desligar()
        travaDoWifi?.takeIf { it.isHeld }?.release(); travaDoWifi = null
        anuncio?.let { runCatching { contexto.getSystemService(NsdManager::class.java).unregisterService(it) } }; anuncio = null
        visitantes.clear()
        presenca.liberar(Ocupacao.FAROL)
        ServicoAtivo.desligar(contexto, NOME)
        _estado.value = EstadoFarol()
    }

    private fun enderecosDaPagina(porta: Int) = rede.enderecos().map { "http://${it.hostAddress}:$porta" }

    /** Sem isto o Wi-Fi cochila com a tela apagada e a página demora a abrir. */
    private fun segurarWifi() {
        @Suppress("DEPRECATION")
        travaDoWifi = runCatching { contexto.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bornal:farol").apply { setReferenceCounted(false); acquire() } }.getOrNull()
    }

    /** Diz aos outros Bornais da rede onde estamos. Se falhar, sobra digitar o endereço. */
    private fun anunciar(porta: Int) {
        val escuta = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, erro: Int) { Log.i(MARCA, "Sem anúncio na rede: $erro") }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, erro: Int) = Unit
        }
        runCatching {
            contexto.getSystemService(NsdManager::class.java).registerService(NsdServiceInfo().apply { serviceName = "Bornal"; serviceType = TIPO; port = porta }, NsdManager.PROTOCOL_DNS_SD, escuta)
            anuncio = escuta
        }.onFailure { Log.i(MARCA, "Sem anúncio na rede", it) }
    }

    companion object {
        const val TIPO = "_bornal._tcp."
        val PORTAS = 8080..8089
        private const val MARCA = "BornalFarol"
        private const val NOME = "farol"
        private const val MURAL = "mural"
        private const val INTERVALO = 3_000L
        private const val RENOVAR = 2_400
        private const val RECENTE = 5 * 60_000L
    }
}
