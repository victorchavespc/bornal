package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** [caixa]: oeste, sul, leste e norte. [pacotes]: ids do que cobre o estado. */
@Serializable
data class EstadoNoMapa(val sigla: String, val nome: String, val caixa: List<Double>, val pacotes: List<String>)

/** Os mapas que se podem baixar, gerados todo mês pelo próprio projeto. */
@Serializable
data class ListaDeMapas(val formato: Int = 1, val estados: List<EstadoNoMapa> = emptyList(), val pacotes: List<Pacote> = emptyList()) {
    fun de(estado: EstadoNoMapa, parte: String) = pacotes.filter { it.id in estado.pacotes && it.parte == parte }

    /** Ruas, lugares e caminhos: o que faz o mapa servir para alguma coisa. */
    fun essencial(estado: EstadoNoMapa) = de(estado, BASE) + de(estado, ROTAS)

    /** Os estados onde o lugar pode estar, do mais provável para o menos: perto da divisa, os retângulos se cruzam. */
    fun perto(lugar: Lugar): List<EstadoNoMapa> = estados.mapNotNull { e ->
        val (oeste, sul, leste, norte) = e.caixa
        if (lugar.longitude !in oeste..leste || lugar.latitude !in sul..norte) return@mapNotNull null
        e to maxOf(abs(lugar.longitude - (oeste + leste) / 2) / (leste - oeste), abs(lugar.latitude - (sul + norte) / 2) / (norte - sul))
    }.sortedBy { it.second }.take(3).map { it.first }

    fun paraTexto(): String = FORMATO.encodeToString(serializer(), this)

    companion object {
        const val ENDERECO = "https://github.com/victorchavespc/bornal/releases/download/mapas/mapas.json"
        const val BASE = "base"
        const val ROTAS = "rotas"
        const val SATELITE = "satelite"
        private const val PASTA = "https://github.com/victorchavespc/bornal/releases/download/mapas/"
        private val CAMINHO = Regex("(mapas|rotas)/[A-Za-z0-9][A-Za-z0-9._-]{0,80}\\.(pmtiles|db|rd5)")
        private val FORMATO = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** Descarta o que não veio deste projeto ou sairia das pastas de mapa. */
        fun ler(texto: String): ListaDeMapas {
            val lista = FORMATO.decodeFromString(serializer(), texto)
            val bons = lista.pacotes.filter { p -> p.url.startsWith(PASTA) && CAMINHO.matches(p.caminho) && p.tamanho > 0 && p.sha256?.ehSha256() == true && (p.tipo == TipoItem.MAPA || p.tipo == TipoItem.ROTA) }
            val ids = bons.map { it.id }.toSet()
            return lista.copy(pacotes = bons, estados = lista.estados.filter { it.caixa.size == 4 }.map { e -> e.copy(pacotes = e.pacotes.filter { it in ids }) }.filter { it.pacotes.isNotEmpty() })
        }
    }
}
