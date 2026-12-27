package io.github.victorchavespc.bornal.ia

import android.util.Log
import io.github.victorchavespc.bornal.biblioteca.Biblioteca
import io.github.victorchavespc.bornal.biblioteca.Documentos
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.FonteCitada
import io.github.victorchavespc.bornal.dados.PerguntaFeita
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.BuscaDeTrechos
import io.github.victorchavespc.bornal.nucleo.Conferente
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.PedidoDaIa
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.RespostaAoVivo
import io.github.victorchavespc.bornal.nucleo.RespostaConferida
import io.github.victorchavespc.bornal.nucleo.TextoDaPagina
import io.github.victorchavespc.bornal.nucleo.TipoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** SEM_IA: a IA não está disponível agora, e a tela mostra os trechos achados. PAROU: a IA foi interrompida no meio. */
enum class Passo { BUSCANDO, LIGANDO, PENSANDO, PRONTA, SEM_IA, PAROU }

/** [emergencia] vem antes de qualquer resposta da IA. [resposta] só tem frases já conferidas nas fontes. */
data class Conversa(
    val numero: Int, val pergunta: String, val porVoz: Boolean = false, val passo: Passo = Passo.BUSCANDO, val emergencia: Guia? = null,
    val trechos: List<Passagem> = emptyList(), val resposta: RespostaConferida = RespostaConferida(emptyList()),
) {
    val fontes: List<FonteCitada> get() = resposta.linhas.flatMap { it.fontes }.distinct().sorted().mapNotNull { n -> trechos.getOrNull(n - 1)?.let { FonteCitada(n, it.de, it.titulo) } }
    /** Pergunta que nenhuma biblioteca guardada responde. */
    val pedeInternet get() = emergencia == null && BuscaDeTrechos.mudaTodoDia(pergunta)
    val terminou get() = passo == Passo.PRONTA || passo == Passo.SEM_IA || passo == Passo.PAROU
}

/** Busca nos guias, livros e documentos, manda os melhores trechos à IA e só deixa passar o que está escrito neles. */
class Perguntador(
    private val escopo: CoroutineScope, private val guias: StateFlow<GuiasDoApp?>, private val biblioteca: Biblioteca, private val documentos: Documentos,
    private val ia: Ia,
    /** Com o Modo Pane ligado, a IA lê também o que fazer se o socorro não vem. */
    private val semAjuda: () -> Boolean = { false },
    private val pessoais: () -> DadosPessoais,
) {
    private val _conversa = MutableStateFlow<Conversa?>(null)
    /** Continua valendo quando a pessoa sai para ler uma fonte e volta. */
    val conversa: StateFlow<Conversa?> = _conversa
    private var trabalho: Job? = null
    private var ultima = 0

    fun perguntar(texto: String, porVoz: Boolean = false) {
        val pergunta = texto.trim().replace(Regex("\\s+"), " ").take(MAIOR_PERGUNTA)
        if (pergunta.none(Char::isLetterOrDigit)) return
        val numero = ++ultima
        val anterior = trabalho
        _conversa.value = Conversa(numero, pergunta, porVoz)
        trabalho = escopo.launch {
            anterior?.cancelAndJoin()
            fun mudar(como: (Conversa) -> Conversa) = _conversa.update { if (it?.numero == numero) como(it) else it }
            try {
                responder(pergunta, ::mudar)
                _conversa.value?.takeIf { it.numero == numero && it.passo == Passo.PRONTA }?.let { guardar(it) }
            } catch (erro: IOException) {
                Log.w("BornalIa", "Resposta interrompida", erro)
                mudar { it.copy(passo = Passo.PAROU) }
            } catch (erro: CancellationException) {
                mudar { it.copy(passo = Passo.PAROU) }
                throw erro
            }
        }
    }

    fun parar() { trabalho?.cancel() }

    fun limpar() { parar(); ultima++; _conversa.value = null }

    private suspend fun responder(pergunta: String, mudar: ((Conversa) -> Conversa) -> Unit) {
        val busca = guias.filterNotNull().first().trechos
        val emergencia = busca.emergencia(pergunta)
        if (emergencia == null && BuscaDeTrechos.mudaTodoDia(pergunta)) { mudar { it.copy(passo = Passo.PRONTA) }; return }
        val dosGuias = withContext(Dispatchers.Default) { busca.trechosDosGuias(pergunta, semAjuda() || BuscaDeTrechos.dizQueEstaSo(pergunta)) }
        mudar { it.copy(emergencia = emergencia, trechos = dosGuias) }
        // Em emergência médica só valem os guias, feitos de fonte oficial. Enciclopédia fica de fora.
        val trechos = if (emergencia != null) dosGuias else dosGuias + daBiblioteca(busca, pergunta, (LETRAS_AO_TODO - dosGuias.sumOf { it.inteiro.length }))
        mudar { it.copy(trechos = trechos) }
        if (trechos.isEmpty()) { mudar { it.copy(passo = Passo.PRONTA) }; return }

        mudar { it.copy(passo = Passo.LIGANDO) }
        if (!ia.esperar()) { mudar { it.copy(passo = Passo.SEM_IA) }; return }

        mudar { it.copy(passo = Passo.PENSANDO) }
        val aoVivo = RespostaAoVivo(Conferente(trechos, pergunta))
        ia.responder(Tarefa(PedidoDaIa.REGRAS, PedidoDaIa.montar(pergunta, trechos))).collect { pedaco -> aoVivo.juntar(pedaco).let { conferida -> mudar { it.copy(resposta = conferida) } } }
        mudar { it.copy(resposta = aoVivo.terminar(), passo = Passo.PRONTA) }
    }

    private suspend fun daBiblioteca(busca: BuscaDeTrechos, pergunta: String, espaco: Int): List<Passagem> = withTimeoutOrNull(PRAZO_DA_BUSCA) {
        withContext(Dispatchers.IO) {
            val consulta = busca.consulta(pergunta)
            if (consulta.isBlank()) return@withContext emptyList()
            val livros = biblioteca.acervo.filterNotNull().first().filter { it.tipo == TipoItem.BIBLIOTECA && emPortugues(it) }
            val paginas = coroutineScope { livros.map { livro -> async { biblioteca.procurarNo(livro.caminho, consulta, PAGINAS_POR_LIVRO).mapNotNull { pagina(livro, it.caminho, it.titulo) } } }.awaitAll().flatten() }
            val folhas = documentos.paginasSobre(consulta, FOLHAS).map { Passagem(Procedencia.DeDocumento(it.caminho, it.pagina), it.nome, it.trecho) }
            var letras = 0
            busca.trechosDasPaginas(pergunta, paginas + folhas, TRECHOS_DA_BIBLIOTECA).takeWhile { letras += it.inteiro.length; letras <= espaco }
        }
    }.orEmpty()

    /** A conferência compara palavra por palavra: fonte em outro idioma não passaria. */
    private fun emPortugues(livro: Livro) = runCatching { biblioteca.abrir(livro.caminho).idioma }.getOrDefault("").let { it.isEmpty() || it.contains("por") || it.startsWith("pt") }

    private fun pagina(livro: Livro, caminho: String, titulo: String): Passagem? = runCatching {
        val achada = biblioteca.abrir(livro.caminho).let { aberto ->
            var resposta = aberto.responder(caminho)
            repeat(4) { (resposta as? Resposta.Desvio)?.let { resposta = aberto.responder(it.caminho) } }
            resposta as? Resposta.Pagina
        }?.takeIf { it.tipo.startsWith("text/html") && it.tamanho <= MAIOR_PAGINA } ?: return null
        Passagem(Procedencia.DeLivro(livro.caminho, caminho), "${livro.nome}: $titulo", TextoDaPagina.ler(achada.abrir().use { it.readBytes() }.toString(Charsets.UTF_8)))
    }.getOrNull()

    private suspend fun guardar(conversa: Conversa) = runCatching {
        pessoais().gravar(Tipo.PERGUNTA, PerguntaFeita(conversa.pergunta, conversa.emergencia?.id, conversa.resposta.linhas, conversa.fontes))
    }.onFailure { if (it is CancellationException) throw it else Log.w("BornalIa", "Pergunta fora do histórico", it) }

    private companion object {
        const val MAIOR_PERGUNTA = 500
        /** Com as regras, a pergunta e a resposta, cabe no que o modelo lê de uma vez. */
        const val LETRAS_AO_TODO = 8_500
        const val PRAZO_DA_BUSCA = 6_000L
        const val PAGINAS_POR_LIVRO = 3
        const val FOLHAS = 30
        const val TRECHOS_DA_BIBLIOTECA = 5
        const val MAIOR_PAGINA = 4L shl 20
    }
}
