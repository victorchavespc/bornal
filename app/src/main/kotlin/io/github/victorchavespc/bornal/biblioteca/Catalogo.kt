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
    @Serializable private data class Guardado(val consultadoEm: Long, val pacotes: List<Pacote>, val edicao: Int = 0)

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
        if (!obrigar && guardado?.edicao == EDICAO && System.currentTimeMillis() - guardado.consultadoEm < VALE) return
        if (guardado == null) _estado.value = EstadoCatalogo.Lendo
        try {
            val conexao = Conexao()
            fun ler(endereco: String) = conexao.baixar(endereco, LIMITE).inputStream().use(CatalogoKiwix::ler)
            val pacotes = (ler(CatalogoKiwix.emPortugues()) + ler(CatalogoKiwix.emIngles()).filter { it.id in Kit.MANUAIS }).distinctBy { it.id }.map(::emPortugues)
            if (pacotes.isEmpty()) throw IOException("Lista vazia")
            val novo = Guardado(System.currentTimeMillis(), pacotes, EDICAO)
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

    /** O catálogo traz nomes e resumos em inglês: os dos livros que o app indica são nossos. */
    private fun emPortugues(pacote: Pacote): Pacote =
        indicados[pacote.id.substringBefore('/')]?.let { (nome, resumo) -> pacote.copy(nome = nome, resumo = resumo) } ?: pacote

    private val indicados by lazy { indicados(contexto) }

    companion object {
        private const val ARQUIVO = "kiwix.json"
        private const val LIMITE = 8 shl 20
        private const val VALE = 12 * 3_600_000L
        /** Sobe quando muda o que se pede ao catálogo ou os nomes: a lista guardada por uma versão antiga é refeita na hora. */
        private const val EDICAO = 1

        /** Nome e resumo de cada livro indicado, pelo começo do id. */
        fun indicados(contexto: Context): Map<String, Pair<String, String>> =
            contexto.resources.getStringArray(R.array.livros_indicados).associate { linha -> linha.split('|').let { (id, nome, resumo) -> id to (nome to resumo) } }
    }
}
