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
import io.github.victorchavespc.bornal.nucleo.Alcance
import io.github.victorchavespc.bornal.nucleo.BuscaDeTrechos
import io.github.victorchavespc.bornal.nucleo.Conferente
import io.github.victorchavespc.bornal.nucleo.Dito
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.LeitorLivre
import io.github.victorchavespc.bornal.nucleo.LinhaLivre
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.LivreAoVivo
import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.PedidoDaIa
import io.github.victorchavespc.bornal.nucleo.PedidoLivre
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

/** SEM_IA: a IA não está disponível agora, e a tela mostra os trechos achados. DO_GUIA: a IA em uso é das leves, e quem responde é o próprio guia. PAROU: a IA foi interrompida no meio. */
enum class Passo { BUSCANDO, LIGANDO, PENSANDO, PRONTA, SEM_IA, DO_GUIA, PAROU }

/**
 * Uma pergunta e a resposta dela. [emergencia] vem antes de qualquer resposta da IA. [resposta] só tem frases já conferidas nas fontes: é o que se
 * mostra numa emergência. [livre] é a conversa sobre qualquer assunto, com o que a IA sabe. [antes] são as perguntas anteriores da mesma conversa.
 */
data class Conversa(
    val numero: Int, val pergunta: String, val porVoz: Boolean = false, val passo: Passo = Passo.BUSCANDO, val emergencia: Guia? = null,
    val trechos: List<Passagem> = emptyList(), val resposta: RespostaConferida = RespostaConferida(emptyList()),
    val livre: List<LinhaLivre> = emptyList(), val solta: Boolean = false, val antes: List<Conversa> = emptyList(),
    /** O modelo que respondeu passou na avaliação para falar com as próprias palavras depois de um guia de emergência. */
    val falaDepoisDoGuia: Boolean = false,
    /** A IA em uso é das leves e o assunto é de saúde: nem insistindo ela responde. */
    val soOGuia: Boolean = false,
) {
    val fontes: List<FonteCitada> get() = (resposta.linhas.flatMap { it.fontes } + livre.flatMap { it.fontes }).distinct().sorted().mapNotNull { n -> trechos.getOrNull(n - 1)?.let { FonteCitada(n, it.de, it.titulo) } }
    val achou get() = resposta.achou || livre.isNotEmpty()
    /** Depois do guia, a pessoa pode querer também o que a IA sabe. Quem fala em morrer precisa é de gente, e em emergência a IA leve não opina. */
    val podeSoltar get() = terminou && !solta && (if (emergencia != null) falaDepoisDoGuia else passo == Passo.DO_GUIA && !soOGuia) && !BuscaDeTrechos.falaEmMorrer(pergunta)
    /** O que muda todo dia: a IA responde o que costuma valer, e a tela avisa. */
    val pedeInternet get() = emergencia == null && BuscaDeTrechos.mudaTodoDia(pergunta)
    val terminou get() = passo == Passo.PRONTA || passo == Passo.SEM_IA || passo == Passo.DO_GUIA || passo == Passo.PAROU
}

private typealias Mudar = ((Conversa) -> Conversa) -> Unit

/** Numa emergência, a IA só diz o que está escrito nos guias. No resto, conversa sobre qualquer assunto, com a biblioteca da pessoa à mão quando ela trata dele. */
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
        // "Perguntar de novo" troca a resposta, não continua a conversa.
        val antes = _conversa.value?.let { if ((it.achou || it.passo == Passo.DO_GUIA) && it.pergunta != pergunta) it.antes + it.copy(antes = emptyList()) else it.antes }.orEmpty().takeLast(MAIOR_CONVERSA)
        trabalhar(numero, Conversa(numero, pergunta, porVoz, antes = antes)) { mudar -> responder(pergunta, antes, mudar) }
    }

    /** Depois do guia e da resposta conferida, o que a IA sabe do assunto, sem apagar o que já está na tela. */
    fun soltar() {
        val atual = _conversa.value?.takeIf { it.podeSoltar } ?: return
        val numero = ++ultima
        trabalhar(numero, atual.copy(numero = numero, porVoz = false, solta = true, passo = Passo.BUSCANDO)) { mudar -> soltar(comContexto(atual.pergunta, atual.antes), atual.pergunta, atual.antes, atual.trechos, mudar) }
    }

    private fun trabalhar(numero: Int, nova: Conversa, tarefa: suspend (Mudar) -> Unit) {
        val anterior = trabalho
        _conversa.value = nova
        trabalho = escopo.launch {
            anterior?.cancelAndJoin()
            fun mudar(como: (Conversa) -> Conversa) = _conversa.update { if (it?.numero == numero) como(it) else it }
            try {
                tarefa(::mudar)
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

    private fun comContexto(pergunta: String, antes: List<Conversa>) = PedidoLivre.comContexto(pergunta, antes.lastOrNull()?.pergunta)

    private suspend fun responder(feita: String, antes: List<Conversa>, mudar: Mudar) {
        val busca = guias.filterNotNull().first().trechos
        val pergunta = comContexto(feita, antes)
        val emergencia = busca.emergencia(pergunta)
        // Avaliadas com os guias na mão, as IAs leves trocaram passos e números: sobre o que está neles, quem responde é o guia.
        val soConversa = ia.emUso?.let { ModelosDeIa.alcance(it.pacote) } == Alcance.CONVERSA
        if (emergencia == null) {
            val doAssunto = if (soConversa) withContext(Dispatchers.Default) { busca.relacionados(pergunta) } else emptyList()
            if (doAssunto.isNotEmpty()) mudar { it.copy(trechos = doAssunto, passo = Passo.DO_GUIA, soOGuia = busca.falaDeSaude(doAssunto)) } else { mudar { it.copy(solta = true) }; soltar(pergunta, feita, antes, emptyList(), mudar) }
            return
        }
        val dosGuias = withContext(Dispatchers.Default) { busca.trechosDosGuias(pergunta, semAjuda() || BuscaDeTrechos.dizQueEstaSo(pergunta)) }
        mudar { it.copy(emergencia = emergencia, trechos = dosGuias, passo = if (soConversa) Passo.DO_GUIA else it.passo) }
        if (soConversa) return

        mudar { it.copy(passo = Passo.LIGANDO) }
        if (!ia.esperar()) { mudar { it.copy(passo = Passo.SEM_IA) }; return }

        val modelo = (ia.estado.value as? EstadoDaIa.Pronta)?.modelo
        mudar { it.copy(passo = Passo.PENSANDO, falaDepoisDoGuia = ModelosDeIa.alcance(modelo?.pacote) == Alcance.TUDO) }
        // Em emergência médica só valem os guias, feitos de fonte oficial. Enciclopédia e memória da IA ficam de fora.
        val aoVivo = RespostaAoVivo(Conferente(dosGuias, pergunta))
        ia.responder(Tarefa(PedidoDaIa.REGRAS, PedidoDaIa.montar(pergunta, dosGuias))).collect { pedaco -> aoVivo.juntar(pedaco).let { conferida -> mudar { it.copy(resposta = conferida) } } }
        mudar { it.copy(resposta = aoVivo.terminar(), passo = Passo.PRONTA) }
    }

    /** [pergunta] leva o assunto da anterior, para a busca. [jaNaTela]: o que a resposta conferida citou continua com o mesmo número. */
    private suspend fun soltar(pergunta: String, feita: String, antes: List<Conversa>, jaNaTela: List<Passagem>, mudar: Mudar) {
        val busca = guias.filterNotNull().first().trechos
        val trechos = jaNaTela.ifEmpty {
            val doAssunto = withContext(Dispatchers.Default) { busca.relacionados(pergunta) }
            doAssunto + daBiblioteca(busca, pergunta, PedidoLivre.LETRAS_DOS_TRECHOS - doAssunto.sumOf { it.inteiro.length })
        }
        mudar { it.copy(trechos = trechos, passo = Passo.LIGANDO) }
        if (!ia.esperar()) {
            // Sem a IA, quem responde é a biblioteca: vale mostrar também o que só lembra a pergunta.
            val parecidos = trechos.ifEmpty { withContext(Dispatchers.Default) { busca.trechosDosGuias(pergunta) } }
            mudar { it.copy(trechos = parecidos, passo = Passo.SEM_IA) }
            return
        }
        mudar { it.copy(passo = Passo.PENSANDO) }
        val levados = PedidoLivre.queCabem(trechos)
        val ditos = antes.map { c -> Dito(c.pergunta, (c.resposta.linhas.map { it.texto } + c.livre.map { it.limpo }.filter(String::isNotEmpty)).joinToString("\n").ifEmpty { c.trechos.firstOrNull()?.titulo.orEmpty() }) }
        /** Nulo se a IA só disse que os trechos não falam do assunto, o que nem chega à tela. */
        suspend fun conversar(com: List<Passagem>, aceitaRecusa: Boolean): List<LinhaLivre>? {
            val aoVivo = LivreAoVivo(LeitorLivre(com, pergunta, busca.doses)); val escrito = StringBuilder()
            fun recusou() = !aceitaRecusa && PedidoLivre.recusou(escrito.toString())
            ia.responder(Tarefa(PedidoLivre.REGRAS, PedidoLivre.montar(feita, com, ditos), limite = PedidoLivre.LIMITE)).collect { pedaco -> escrito.append(pedaco); aoVivo.juntar(pedaco).let { linhas -> if (!recusou()) mudar { it.copy(livre = linhas) } } }
            return if (recusou()) null else aoVivo.terminar()
        }
        // Depois do guia de emergência não se pergunta de novo sem ele: ali a memória sozinha é arriscada.
        val linhas = conversar(levados, aceitaRecusa = levados.isEmpty() || jaNaTela.isNotEmpty()) ?: run { mudar { it.copy(livre = emptyList()) }; conversar(emptyList(), aceitaRecusa = true) }
        mudar { it.copy(livre = linhas.orEmpty(), passo = Passo.PRONTA) }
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
        pessoais().gravar(Tipo.PERGUNTA, PerguntaFeita(conversa.pergunta, conversa.emergencia?.id, conversa.resposta.linhas, conversa.fontes, conversa.livre))
    }.onFailure { if (it is CancellationException) throw it else Log.w("BornalIa", "Pergunta fora do histórico", it) }

    private companion object {
        const val MAIOR_PERGUNTA = 500
        const val MAIOR_CONVERSA = 12
        const val PRAZO_DA_BUSCA = 6_000L
        const val PAGINAS_POR_LIVRO = 3
        const val FOLHAS = 30
        const val TRECHOS_DA_BIBLIOTECA = 5
        const val MAIOR_PAGINA = 4L shl 20
    }
}
