package io.github.victorchavespc.bornal.mapa

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.CoresDoMapa
import io.github.victorchavespc.bornal.nucleo.EstiloDoMapa
import io.github.victorchavespc.bornal.nucleo.FonteDeMapa
import io.github.victorchavespc.bornal.nucleo.ListaDeMapas
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.NomesDeRua
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.Pmtiles
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.EstadoPasta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Um arquivo de ruas ou de satélite da pasta. [caixa]: oeste, sul, leste e norte. */
data class ArquivoDeMapa(val caminho: String, val endereco: String, val caixa: List<Double>, val tamanho: Long) {
    fun fonte() = FonteDeMapa(caminho.substringAfterLast('/').substringBeforeLast('.').filter { it.isLetterOrDigit() || it == '-' }, endereco, caixa)
    fun cobre(lugar: Lugar) = lugar.longitude in caixa[0]..caixa[2] && lugar.latitude in caixa[1]..caixa[3]
}

/** O que há em mapas/ e rotas/. [rotas] traz os quadros, como "W45_S15". */
data class MapasNaPasta(val pasta: PastaBornal, val ruas: List<ArquivoDeMapa> = emptyList(), val satelites: List<ArquivoDeMapa> = emptyList(), val lugares: List<String> = emptyList(), val rotas: Set<String> = emptySet()) {
    val vazia get() = ruas.isEmpty() && lugares.isEmpty()
}

sealed interface EstadoDaLista {
    data object Lendo : EstadoDaLista
    data object SemInternet : EstadoDaLista
    data class Pronta(val lista: ListaDeMapas) : EstadoDaLista
}

class Mapas(contexto: Context, armazenamento: Armazenamento, escopo: CoroutineScope) {
    private val memoria = RaizSegura(File(contexto.filesDir, "catalogo"))
    private val _lista = MutableStateFlow<EstadoDaLista>(EstadoDaLista.Lendo)
    /** Os mapas que se podem baixar. */
    val lista: StateFlow<EstadoDaLista> = _lista

    /** Nulo enquanto a pasta ainda não foi lida. */
    val naPasta: StateFlow<MapasNaPasta?> = armazenamento.estado.filterNotNull().map(::listar).distinctUntilChanged().flowOn(Dispatchers.IO).stateIn(escopo, SharingStarted.Lazily, null)

    private var nomes: Pair<MapasNaPasta, List<NomesDeRua>>? = null

    private fun listar(estado: EstadoPasta): MapasNaPasta {
        val arquivos = estado.pasta.arquivos
        val ruas = mutableListOf<ArquivoDeMapa>(); val satelites = mutableListOf<ArquivoDeMapa>()
        val mapas = arquivos.listar(PASTA).filterNot { it.endsWith(RaizSegura.SUFIXO_PARCIAL) }
        for (caminho in mapas.filter { it.endsWith(".pmtiles") }) try {
            Pmtiles(arquivos.abrirBytes(caminho)).use { mapa ->
                val achado = ArquivoDeMapa(caminho, "pmtiles://file://" + Uri.encode(arquivos.resolver(caminho).path, "/"), listOf(mapa.oeste, mapa.sul, mapa.leste, mapa.norte), arquivos.tamanho(caminho))
                if (mapa.ehImagem) satelites += achado else ruas += achado
            }
        } catch (erro: IOException) {
            Log.w(MARCA, "Mapa ilegível: $caminho", erro)
        }
        return MapasNaPasta(
            estado.pasta, ruas, satelites, mapas.filter { it.endsWith(".db") },
            arquivos.listar(ROTAS).filter { it.endsWith(".rd5") }.map { it.substringAfterLast('/').removeSuffix(".rd5") }.toSet(),
        )
    }

    suspend fun prontos(): MapasNaPasta = naPasta.filterNotNull().first()

    fun estilo(mapas: MapasNaPasta?, comSatelite: Boolean, cores: CoresDoMapa): String = EstiloDoMapa.montar(
        MUNDO, mapas?.ruas.orEmpty().map { it.fonte() }, if (comSatelite) mapas?.satelites.orEmpty().map { it.fonte() } else emptyList(), cores, LETRAS,
    )

    /** Nome da rua no lugar, seguindo na direção [rumo]. Vai ao disco: chame fora da tela. */
    @Synchronized
    fun rua(mapas: MapasNaPasta, lugar: Lugar, rumo: Double?): String? {
        val leitores = nomes?.takeIf { it.first == mapas }?.second
            ?: mapas.ruas.mapNotNull { runCatching { NomesDeRua(Pmtiles(mapas.pasta.arquivos.abrirBytes(it.caminho))) }.getOrNull() }.also { nomes = mapas to it }
        return leitores.firstNotNullOfOrNull { it.em(lugar, rumo) }
    }

    /** Vai à rede só quando a pessoa abre a tela de baixar mapas. */
    suspend fun consultar(obrigar: Boolean = false) = withContext(Dispatchers.IO) { consultando.withLock { irBuscar(obrigar) } }

    /** Tela e ronda do Guardião podem pedir juntas: a segunda espera e já acha a lista guardada. */
    private val consultando = Mutex()

    private fun irBuscar(obrigar: Boolean) {
        val guardada = guardada()
        if (guardada != null) _lista.value = EstadoDaLista.Pronta(guardada) else _lista.value = EstadoDaLista.Lendo
        if (!obrigar && guardada != null && System.currentTimeMillis() - memoria.resolver(ARQUIVO).lastModified() < VALE) return
        try {
            val nova = ListaDeMapas.ler(Conexao().baixar(ListaDeMapas.ENDERECO, 1 shl 20).toString(Charsets.UTF_8))
            if (nova.estados.isEmpty()) throw IOException("Lista vazia")
            _lista.value = EstadoDaLista.Pronta(nova)
            // Não conseguir guardar não apaga o que já está na tela: só faz perguntar de novo na próxima vez.
            memoria.raiz.mkdirs()
            runCatching { memoria.gravarTexto(ARQUIVO, nova.paraTexto()) }.onFailure { Log.w(MARCA, "Lista não guardada", it) }
        } catch (erro: IOException) {
            semLista(guardada, erro)
        } catch (erro: kotlinx.serialization.SerializationException) {
            semLista(guardada, erro)
        }
    }

    /** Só a lista já guardada, sem ir à rede: serve para avisar de versão nova. */
    suspend fun lembrar() = withContext(Dispatchers.IO) {
        if (_lista.value !is EstadoDaLista.Pronta) guardada()?.let { _lista.value = EstadoDaLista.Pronta(it) }
    }

    /** Os pacotes da última lista guardada; vazio se nunca houve uma. */
    suspend fun oferecidos(): List<Pacote> { lembrar(); return (_lista.value as? EstadoDaLista.Pronta)?.lista?.pacotes.orEmpty() }

    private fun semLista(guardada: ListaDeMapas?, erro: Exception) {
        Log.i(MARCA, "Sem a lista de mapas", erro)
        if (guardada == null) _lista.value = EstadoDaLista.SemInternet
    }

    private fun guardada(): ListaDeMapas? = runCatching {
        if (memoria.existe(ARQUIVO)) ListaDeMapas.ler(memoria.abrir(ARQUIVO).use { it.readBytes() }.toString(Charsets.UTF_8)) else null
    }.getOrNull()

    companion object {
        const val PASTA = "mapas"
        const val ROTAS = "rotas"
        const val MUNDO = "pmtiles://asset://mundo.pmtiles"
        private const val LETRAS = "asset://fontes/{fontstack}/{range}.pbf"
        private const val MARCA = "BornalMapas"
        private const val ARQUIVO = "mapas.json"
        private const val VALE = 12 * 3_600_000L
    }
}
