package io.github.victorchavespc.bornal.mapa

import androidx.compose.ui.graphics.ImageBitmap
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Trilha
import kotlinx.coroutines.flow.MutableStateFlow
import org.maplibre.android.camera.CameraPosition

/** Onde a câmera está. [caixa]: oeste, sul, leste e norte do que aparece. */
data class Vista(val centro: Lugar, val zoom: Double, val rumo: Double = 0.0, val caixa: List<Double> = emptyList()) {
    fun paraTexto() = "${centro.latitude},${centro.longitude},$zoom"

    companion object {
        /** O Brasil inteiro. */
        val BRASIL = Vista(Lugar(-14.5, -52.0), 3.2)
        fun ler(texto: String?): Vista? = runCatching { texto!!.split(',').map { it.toDouble() }.let { (a, o, z) -> Vista(Lugar(a, o), z.coerceIn(0.0, 20.0)) } }.getOrNull()
    }
}

/** O mapa como estava na última vez que parou: a [figura], a [camera] que a refaz igual e as marcas do desenho e do conteúdo que ela mostra. */
class RetratoDoMapa(val figura: ImageBitmap, val camera: CameraPosition, val estilo: Int, val conteudo: Int)

/** O que está aberto no mapa. Fica fora da tela para continuar lá quando a pessoa vai a outra aba e volta. */
class MesaDoMapa(@Volatile var vista: Vista) {
    /** Só na memória, porque mostra por onde a pessoa anda. */
    @Volatile var retrato: RetratoDoMapa? = null
    val filtros = MutableStateFlow<Set<TipoDeLugar>>(emptySet())
    val soro = MutableStateFlow(false)
    val escolhido = MutableStateFlow<LugarNoMapa?>(null)

    /** Destino à espera da posição da pessoa. */
    val destino = MutableStateFlow<LugarNoMapa?>(null)
    val trilha = MutableStateFlow<Trilha?>(null)

    /** Pontos que a câmera deve mostrar assim que o mapa abrir. */
    val olhar = MutableStateFlow<List<Lugar>>(emptyList())

    /**
     * Os dois cantos dos mapas que acabaram de chegar, para a câmera ir até eles em vez de deixar a pessoa procurar no Brasil inteiro.
     * Vazia quando não há mapa novo, quando a pessoa já olha de perto ou quando há outra coisa para mostrar.
     */
    fun cantosDoQueChegou(ruas: List<ArquivoDeMapa>, mostrados: Set<String>): List<Lugar> {
        val novos = ruas.filter { it.caminho !in mostrados }
        if (novos.isEmpty() || vista.zoom > DE_LONGE || destino.value != null || escolhido.value != null || olhar.value.isNotEmpty()) return emptyList()
        return listOf(Lugar(novos.minOf { it.caixa[1] }, novos.minOf { it.caixa[0] }), Lugar(novos.maxOf { it.caixa[3] }, novos.maxOf { it.caixa[2] }))
    }

    fun mostrar(lugar: LugarNoMapa) {
        destino.value = null
        escolhido.value = lugar
        olhar(listOf(lugar.lugar))
    }

    fun irAte(lugar: LugarNoMapa) {
        escolhido.value = null
        destino.value = lugar
    }

    fun mostrar(nova: Trilha) {
        trilha.value = nova
        olhar(nova.partes.flatten().map { it.lugar })
    }

    /** Quem vem de outra tela para ver um lugar não deve ver antes o de há pouco. */
    private fun olhar(pontos: List<Lugar>) { retrato = null; olhar.value = pontos }

    /** Até aqui cabe um estado grande inteiro na tela. */
    private companion object { const val DE_LONGE = 5.0 }
}
