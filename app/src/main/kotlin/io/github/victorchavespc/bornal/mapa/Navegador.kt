package io.github.victorchavespc.bornal.mapa

import android.app.ActivityManager
import android.app.Application
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Andamento
import io.github.victorchavespc.bornal.nucleo.FalhaDeRota
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Navegacao
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.RotaImpossivel
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import io.github.victorchavespc.bornal.nucleo.Roteirista
import io.github.victorchavespc.bornal.nucleo.SituacaoNaRota
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Uma ida a algum lugar: primeiro a pessoa vê o caminho; quando toca em começar, passa a ser guiada. */
data class Viagem(
    val destino: Lugar, val nome: String, val transporte: Transporte,
    val rota: RotaPronta? = null, val calculando: Boolean = false, val falha: RotaImpossivel? = null,
    val andando: Boolean = false, val andamento: Andamento? = null, val chegou: Boolean = false,
    /** Volta por uma trilha gravada: não há outro caminho para calcular. */
    val pelaTrilha: Boolean = false,
    val saida: Lugar? = null,
    /** O nome do lugar que a pessoa escolheu para sair. Nulo: sai de onde ela está. */
    val deOnde: String? = null,
) {
    /** O que a pessoa precisa ver antes de sair: o caminho e o lugar, que pode ficar um pouco além do fim da rua. */
    val aVista: List<Lugar> get() = rota?.let { it.pontos + destino }.orEmpty()

    /** Só dá para guiar quem está no começo do caminho. */
    fun naSaida(posicao: Lugar?): Boolean = deOnde == null || saida == null || posicao != null && posicao.metrosAte(saida) < PERTO_DA_SAIDA

    private companion object { const val PERTO_DA_SAIDA = 200.0 }
}

/** Calcula o caminho e guia a pessoa, com voz, tudo no aparelho. Continua com a tela apagada. */
class Navegador(
    private val app: Application, private val escopo: CoroutineScope, private val mapas: Mapas, private val localizacao: Localizacao,
    private val fala: Fala, private val presenca: Presenca, private val ajustes: Ajustes,
) {
    private val _viagem = MutableStateFlow<Viagem?>(null)
    val viagem: StateFlow<Viagem?> = _viagem
    private var calculo: Job? = null
    private var acompanhamento: Job? = null
    @Volatile private var roteirista: Roteirista? = null
    private val perfis = RaizSegura(File(app.filesDir, "perfis-de-rota"))
    private val textos = TextoDaRota(app.resources)

    fun mudarVoz(ligada: Boolean) {
        ajustes.rotaSemVoz = !ligada
        if (!ligada) fala.calar()
    }

    /** Mostra o caminho de [de] até [ate], sem começar. */
    fun planejar(de: Lugar, ate: Lugar, nome: String, transporte: Transporte, deOnde: String? = null) {
        parar()
        _viagem.value = Viagem(ate, nome, transporte, calculando = true, saida = de, deOnde = deOnde)
        calcular(de, null)
    }

    /** Volta pelo caminho gravado, sem precisar de mapa. */
    fun seguirTrilha(rota: RotaPronta, nome: String) {
        parar()
        _viagem.value = Viagem(rota.pontos.last(), nome, Transporte.PE, rota, pelaTrilha = true)
    }

    private fun calcular(de: Lugar, rumo: Double?) {
        val pedido = _viagem.value ?: return
        roteirista?.cancelar()
        calculo?.cancel()
        calculo = escopo.launch(Dispatchers.IO) {
            val resultado = try {
                Result.success(rota(de, pedido.destino, pedido.transporte, rumo))
            } catch (erro: RotaImpossivel) {
                Log.i(MARCA, "Sem rota: ${erro.falha}", erro)
                if (erro.falha == FalhaDeRota.CANCELADA) return@launch
                Result.failure(erro)
            } catch (erro: IOException) {
                Log.w(MARCA, "Sem rota: arquivo ilegível", erro)
                Result.failure(RotaImpossivel(FalhaDeRota.ERRO, detalhe = erro.toString()))
            }
            _viagem.update { atual ->
                if (atual == null || atual.destino != pedido.destino || atual.saida != pedido.saida || atual.transporte != pedido.transporte) atual
                else atual.copy(rota = resultado.getOrNull() ?: atual.rota, falha = resultado.exceptionOrNull() as? RotaImpossivel, calculando = false)
            }
        }
    }

    /** Só a conta, com nome de rua nas instruções. */
    suspend fun rota(de: Lugar, ate: Lugar, transporte: Transporte, rumo: Double? = null): RotaPronta = withContext(Dispatchers.IO) {
        val atual = mapas.prontos()
        prepararPerfis()
        val memoria = app.getSystemService(ActivityManager::class.java).memoryClass
        val novo = Roteirista(perfis.raiz, atual.pasta.arquivos.resolver(Mapas.ROTAS), (memoria / 3).coerceIn(48, 192))
        roteirista = novo
        novo.calcular(de, ate, transporte, rumo).comNomes { lugar, direcao ->
            // Mapa de ruas danificado tira o nome da rua, e não o caminho.
            try { mapas.rua(atual, lugar, direcao) } catch (erro: IOException) { Log.w(MARCA, "Rua sem nome", erro); null }
        }
    }

    /** O roteador só lê arquivo comum: as regras saem do APK para a área interna. */
    private fun prepararPerfis() = synchronized(perfis) {
        perfis.raiz.mkdirs()
        for (nome in app.assets.list(PERFIS).orEmpty()) {
            val conteudo = app.assets.open("$PERFIS/$nome").use { it.readBytes() }
            if (!perfis.existe(nome) || !perfis.abrir(nome).use { it.readBytes() }.contentEquals(conteudo)) perfis.gravar(nome) { it.write(conteudo) }
        }
    }

    fun comecar() {
        val inicio = _viagem.value?.takeIf { it.rota != null } ?: return
        _viagem.value = inicio.copy(andando = true, chegou = false, andamento = null)
        presenca.ocupar(Ocupacao.NAVEGACAO)
        ServicoAtivo.ligar(app, NOME, TarefaAtiva(R.string.navegando, comSom = true, comPosicao = true, parar = ::parar))
        if (!ajustes.rotaSemVoz) fala.preparar()
        acompanhamento = escopo.launch(Dispatchers.Default) {
            var navegacao = Navegacao(inicio.rota!!)
            var refeitaEm = 0L
            localizacao.acompanhar().collect { posicao ->
                val atual = _viagem.value ?: return@collect
                val rota = atual.rota ?: return@collect
                if (rota !== navegacao.rota) navegacao = Navegacao(rota)
                val passo = navegacao.andar(posicao.lugar, posicao.erro.toDouble(), posicao.velocidade.toDouble(), posicao.rumo?.toDouble(), posicao.idade) ?: return@collect
                val agora = System.nanoTime()
                when (passo.situacao) {
                    SituacaoNaRota.CHEGOU -> {
                        _viagem.update { it?.copy(andamento = passo, chegou = true, andando = false) }
                        dizer(textos.chegou(atual.nome))
                        encerrarTarefa()
                    }
                    SituacaoNaRota.FORA -> {
                        _viagem.update { it?.copy(andamento = passo) }
                        if (!atual.pelaTrilha && !atual.calculando && agora - refeitaEm > ESPERA) {
                            refeitaEm = agora
                            if (atual.falha == null) dizer(textos.refazendo())
                            _viagem.update { it?.copy(calculando = true) }
                            calcular(posicao.lugar, posicao.rumo?.toDouble()?.takeIf { posicao.velocidade > 2 })
                        }
                    }
                    SituacaoNaRota.NO_CAMINHO -> {
                        _viagem.update { it?.copy(andamento = passo) }
                        passo.aviso?.let { dizer(textos.falar(it)) }
                    }
                }
            }
        }
    }

    private fun dizer(texto: String) { if (!ajustes.rotaSemVoz) fala.falar(texto) }

    private fun encerrarTarefa() {
        presenca.liberar(Ocupacao.NAVEGACAO)
        ServicoAtivo.desligar(app, NOME)
        acompanhamento?.cancel()
        acompanhamento = null
    }

    /** Encerra e tira o caminho do mapa. */
    fun parar() {
        roteirista?.cancelar()
        calculo?.cancel()
        if (_viagem.value?.andando == true) fala.calar()
        encerrarTarefa()
        _viagem.value = null
    }

    private companion object {
        const val MARCA = "BornalRota"
        const val NOME = "navegacao"
        const val PERFIS = "rotas/perfis"
        const val ESPERA = 8_000_000_000L
    }
}
