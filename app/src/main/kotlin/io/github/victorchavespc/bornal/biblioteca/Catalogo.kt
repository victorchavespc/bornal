package io.github.victorchavespc.bornal.biblioteca

import android.content.Context
import android.util.Log
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.CatalogoKiwix
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.Kit
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

sealed interface EstadoCatalogo {
    data object Lendo : EstadoCatalogo
    data object SemInternet : EstadoCatalogo
    /** [consultadoEm] em milissegundos: a lista guardada continua servindo sem internet. */
    data class Pronto(val pacotes: List<Pacote>, val consultadoEm: Long) : EstadoCatalogo
}

/** A lista de livros gratuitos do Kiwix. É consultada só quando a pessoa abre a tela de livros para baixar. */
class Catalogo(private val contexto: Context) {
    @Serializable private data class Guardado(val consultadoEm: Long, val pacotes: List<Pacote>)

    /** Cópia da última consulta, na área interna: não é livro, é só a lista. */
    private val memoria = RaizSegura(File(contexto.filesDir, "catalogo"))
    private val _estado = MutableStateFlow<EstadoCatalogo>(EstadoCatalogo.Lendo)
    val estado: StateFlow<EstadoCatalogo> = _estado

    suspend fun consultar(obrigar: Boolean = false) = withContext(Dispatchers.IO) { consultando.withLock { irBuscar(obrigar) } }

    /** Tela e ronda do Guardião podem pedir juntas: a segunda espera e já acha a lista guardada. */
    private val consultando = Mutex()

    private fun irBuscar(obrigar: Boolean) {
        val guardado = guardado()
        if (guardado != null) _estado.value = EstadoCatalogo.Pronto(guardado.pacotes, guardado.consultadoEm)
        if (!obrigar && guardado != null && System.currentTimeMillis() - guardado.consultadoEm < VALE) return
        if (guardado == null) _estado.value = EstadoCatalogo.Lendo
        try {
            val conexao = Conexao()
            fun ler(endereco: String) = conexao.baixar(endereco, LIMITE).inputStream().use(CatalogoKiwix::ler)
            val pacotes = (ler(CatalogoKiwix.emPortugues()) + Kit.EM_INGLES.flatMap { ler(CatalogoKiwix.porNome(it)) }).distinctBy { it.id }.map(::emPortugues)
            if (pacotes.isEmpty()) throw IOException("Lista vazia")
            val novo = Guardado(System.currentTimeMillis(), pacotes)
            _estado.value = EstadoCatalogo.Pronto(pacotes, novo.consultadoEm)
            // Não conseguir guardar não apaga o que já está na tela: só faz perguntar de novo na próxima vez.
            memoria.raiz.mkdirs()
            runCatching { memoria.gravarTexto(ARQUIVO, Json.encodeToString(Guardado.serializer(), novo)) }.onFailure { Log.w("BornalCatalogo", "Lista não guardada", it) }
        } catch (erro: IOException) {
            Log.i("BornalCatalogo", "Sem acesso ao catálogo", erro)
            if (guardado == null) _estado.value = EstadoCatalogo.SemInternet
        } catch (erro: org.xml.sax.SAXException) {
            Log.w("BornalCatalogo", "Catálogo ilegível", erro)
            if (guardado == null) _estado.value = EstadoCatalogo.SemInternet
        }
    }

    /** Só a lista já guardada, sem ir à rede: serve para avisar de versão nova. */
    suspend fun lembrar() = withContext(Dispatchers.IO) {
        if (_estado.value !is EstadoCatalogo.Pronto) guardado()?.let { _estado.value = EstadoCatalogo.Pronto(it.pacotes, it.consultadoEm) }
    }

    private fun guardado(): Guardado? = runCatching {
        if (memoria.existe(ARQUIVO)) Json.decodeFromString(Guardado.serializer(), memoria.abrir(ARQUIVO).use { it.readBytes() }.toString(Charsets.UTF_8)) else null
    }.getOrNull()

    /** O catálogo traz alguns nomes em inglês. */
    private fun emPortugues(pacote: Pacote): Pacote = NOMES[pacote.id.substringBefore('/')]?.let { pacote.copy(nome = contexto.getString(it)) } ?: pacote

    companion object {
        private const val ARQUIVO = "kiwix.json"
        private const val LIMITE = 8 shl 20
        private const val VALE = 12 * 3_600_000L
        val NOMES = mapOf(
            "wikipedia_pt_all" to R.string.livro_wikipedia, "wikipedia_pt_medicine" to R.string.livro_medicina, "wiktionary_pt_all" to R.string.livro_dicionario,
            "wikivoyage_pt_all" to R.string.livro_viagens, "wikibooks_pt_all" to R.string.livro_wikilivros, "ifixit_pt_all" to R.string.livro_consertos,
            "gutenberg_pt_all" to R.string.livro_classicos, "zimgit-water_en" to R.string.livro_agua, "zimgit-medicine_en" to R.string.livro_campo,
            "zimgit-knots_en" to R.string.livro_nos, "zimgit-post-disaster_en" to R.string.livro_desastre,
        )
    }
}
