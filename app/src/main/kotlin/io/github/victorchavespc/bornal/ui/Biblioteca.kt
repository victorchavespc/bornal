package io.github.victorchavespc.bornal.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Arquivos
import io.github.victorchavespc.bornal.biblioteca.EstadoCatalogo
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.biblioteca.Origem
import io.github.victorchavespc.bornal.dados.MarcaDePagina
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.mapa.EstadoDaLista
import io.github.victorchavespc.bornal.nucleo.LinhaAchada
import io.github.victorchavespc.bornal.nucleo.PaginaSozinha
import io.github.victorchavespc.bornal.nucleo.Paginas
import io.github.victorchavespc.bornal.nucleo.PaginasDoZip
import io.github.victorchavespc.bornal.nucleo.Projeto
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.TipoDeArquivo
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.nucleo.PacoteDePlantas
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.nucleo.Zip
import io.github.victorchavespc.bornal.servicos
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun rotaDoLivro(caminho: String) = "${Rota.LIVRO}?livro=${Uri.encode(caminho)}"
fun rotaDaPagina(livro: String, pagina: String) = "${Rota.LEITOR}?livro=${Uri.encode(livro)}&pagina=${Uri.encode(pagina)}"

/** [lugar] é a linha de um texto ou a página de um PDF, contando de 1; zero para o começo. */
fun rotaDoArquivo(arquivo: String, dentro: String = "", lugar: Int = 0) = "${Rota.ARQUIVO}?arquivo=${Uri.encode(arquivo)}&dentro=${Uri.encode(dentro)}&lugar=$lugar"

/** Cada coisa da biblioteca na tela certa. */
fun Livro.rota() = if (tipo == TipoItem.BIBLIOTECA) rotaDoLivro(caminho) else rotaDoArquivo(caminho)

fun NavGraphBuilder.telasDaBiblioteca(voltar: () -> Unit, abrir: (String) -> Unit) {
    aba(Aba.BIBLIOTECA) { UsarBiblioteca(abrir) }
    tela(Rota.KIT) { UsarKit(voltar) }
    tela(Rota.CATALOGO) { UsarCatalogo(voltar) }
    tela(Rota.ESPACO) { UsarEspaco(voltar) }
    tela(Rota.CODIGO) { UsarCodigo(voltar) }
    tela("${Rota.LIVRO}?livro={livro}") { entrada -> UsarLivro(entrada.arguments?.getString("livro").orEmpty(), voltar, abrir) }
    tela("${Rota.LEITOR}?livro={livro}&pagina={pagina}") { entrada -> UsarLeitor(entrada.arguments?.getString("livro").orEmpty(), entrada.arguments?.getString("pagina").orEmpty(), voltar, abrir) }
    tela("${Rota.ARQUIVO}?arquivo={arquivo}&dentro={dentro}&lugar={lugar}") { entrada ->
        val dados = entrada.arguments
        UsarArquivo(Origem(dados?.getString("arquivo").orEmpty(), dados?.getString("dentro").orEmpty()), dados?.getString("lugar")?.toIntOrNull() ?: 0, voltar, abrir)
    }
}

@Composable
private fun UsarBiblioteca(abrir: (String) -> Unit) {
    val servicos = LocalContext.current.servicos
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val catalogo by servicos.catalogo.estado.collectAsStateWithLifecycle()
    val novas = remember(acervo, catalogo, fila) {
        (catalogo as? EstadoCatalogo.Pronto)?.pacotes.orEmpty().filter { novo -> acervo.orEmpty().any { it.pacote == novo.id && it.versao < novo.versao } && fila.none { it.pacote.id == novo.id } }
    }
    val escopo = rememberCoroutineScope()
    LaunchedEffect(Unit) { servicos.catalogo.lembrar() }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { servicos.arquivos.lembrar(uri); abrir(rotaDoArquivo(uri.toString())) }
    }
    val avisos = lembrarPedidoDeAvisos()
    TelaBiblioteca(
        DadosBiblioteca(acervo, fila, soWifi, novas),
        AcoesBiblioteca(
            abrirLivro = { abrir(it.rota()) }, montarKit = { abrir(Rota.KIT) }, verCatalogo = { abrir(Rota.CATALOGO) }, verEspaco = { abrir(Rota.ESPACO) }, abrirArquivo = { escolher.launch(arrayOf("*/*")) }, baixarCodigo = { abrir(Rota.CODIGO) },
            pausar = servicos.downloads::pausar, continuar = servicos.downloads::continuar, desistir = { escopo.launch { servicos.downloads.cancelar(it) } },
            baixar = { servicos.downloads.pedir(it); avisos() }, mudarSoWifi = servicos.downloads::mudarSoWifi,
        ),
    )
}

@Composable
private fun UsarKit(voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val catalogo by servicos.catalogo.estado.collectAsStateWithLifecycle()
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val livre by produceState(0L) { value = servicos.armazenamento.livre() }
    val escopo = rememberCoroutineScope()
    val mapas by servicos.mapas.lista.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val (local, _) = lembrarLocal()
    LaunchedEffect(Unit) { servicos.catalogo.consultar() }
    LaunchedEffect(Unit) { servicos.mapas.consultar() }
    val avisos = lembrarPedidoDeAvisos()
    val jaTem = acervo.orEmpty().map { it.pacote }.toSet() + pasta?.indice?.itens.orEmpty().mapNotNull { it.pacote } + fila.map { it.pacote.id }
    if (livre > 0) TelaKit(catalogo, livre, jaTem, voltar, { escopo.launch { servicos.catalogo.consultar(obrigar = true) } }, (mapas as? EstadoDaLista.Pronta)?.lista, local.posicao?.lugar, VozGravada.ATUAL, listOf(PacoteDeDitado.ATUAL, PacoteDePlantas.ATUAL)) { servicos.downloads.pedir(it); avisos(); voltar() }
}

@Composable
private fun UsarCatalogo(voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val catalogo by servicos.catalogo.estado.collectAsStateWithLifecycle()
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    LaunchedEffect(Unit) { servicos.catalogo.consultar() }
    val avisos = lembrarPedidoDeAvisos()
    TelaCatalogo(catalogo, acervo.orEmpty().map { it.pacote }.toSet(), fila.map { it.pacote.id }.toSet(), voltar, { escopo.launch { servicos.catalogo.consultar(obrigar = true) } }) { servicos.downloads.pedir(listOf(it)); avisos() }
}

@Composable
private fun UsarCodigo(voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val avisos = lembrarPedidoDeAvisos()
    TelaBaixarCodigo(voltar) { projeto ->
        servicos.downloads.pedir(listOf(Projeto.pacote(projeto, SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()))))
        avisos()
        voltar()
    }
}

@Composable
private fun lembrarLivro(caminho: String): Livro? {
    val biblioteca = LocalContext.current.servicos.biblioteca
    val acervo by biblioteca.acervo.collectAsStateWithLifecycle()
    val livro by produceState<Livro?>(null, caminho, acervo) { value = biblioteca.achar(caminho) }
    return livro
}

@Composable
private fun UsarLivro(caminho: String, voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    // Quem está na capa do livro vai abrir uma página: o leitor já fica ligado, depois que esta tela acabar de entrar.
    LaunchedEffect(Unit) { delay(400); ligarLeitor(contexto) }
    val biblioteca = servicos.biblioteca
    val livro = lembrarLivro(caminho) ?: return
    val marcas by remember { servicos.pessoais.observar(Tipo.MARCA) }.collectAsStateWithLifecycle(emptyList())
    var consulta by rememberSaveable { mutableStateOf("") }
    val achados by produceState<List<ResultadoDeLivro>?>(null, consulta) {
        value = null
        if (consulta.isNotBlank()) { delay(ESPERA_DA_DIGITACAO); value = biblioteca.procurarNo(caminho, consulta) }
    }
    val frente by produceState(DadosLivro(livro), livro) {
        value = withContext(Dispatchers.IO) {
            try {
                biblioteca.abrir(caminho).let { DadosLivro(livro, it.artigos, it.buscaNoTexto) }
            } catch (_: IOException) {
                DadosLivro(livro, estragado = true)
            }
        }
    }
    val escopo = rememberCoroutineScope()
    TelaLivro(
        frente.copy(achados = achados, marcadas = marcas.map { it.valor }.filter { it.livro == livro.marca() }.map { ResultadoDeLivro(it.pagina, it.titulo) }),
        consulta, voltar, { consulta = it }, { pagina -> abrir(rotaDaPagina(caminho, pagina.orEmpty())) },
        aoAcaso = {
            escopo.launch {
                val sorteado = withContext(Dispatchers.IO) { runCatching { biblioteca.abrir(caminho).let { it.artigo(kotlin.random.Random.nextInt(it.artigos)) } }.getOrNull() }
                if (sorteado != null) abrir(rotaDaPagina(caminho, sorteado.caminho))
            }
        },
        aoApagar = if (Arquivos.ehDeFora(caminho)) null else ({ servicos.escopo.launch { servicos.armazenamento.apagar(caminho) }; voltar() }),
        acoes = { BotaoGuardar(caminho) },
    )
}

/** A marca segue o livro quando ele é trocado por uma versão nova. */
private fun Livro.marca() = if (pacote.isEmpty()) caminho else pacote.substringBefore('/')

@Composable
private fun UsarLeitor(caminho: String, pagina: String, voltar: () -> Unit, abrir: (String) -> Unit) {
    val servicos = LocalContext.current.servicos
    val livro = lembrarLivro(caminho) ?: return
    val marcas by remember { servicos.pessoais.observar(Tipo.MARCA) }.collectAsStateWithLifecycle(emptyList())
    Leitor(
        livro.nome, pagina, { servicos.biblioteca.abrir(caminho) }, voltar, { abrir(rotaDoArquivo(caminho, it)) },
        marcas.filter { it.valor.livro == livro.marca() }.map { it.valor.pagina }.toSet(),
    ) { aberta ->
        val ja = marcas.filter { it.valor.livro == livro.marca() && it.valor.pagina == aberta.caminho }
        servicos.escopo.launch {
            if (ja.isEmpty()) servicos.pessoais.gravar(Tipo.MARCA, MarcaDePagina(livro.marca(), aberta.caminho, aberta.titulo.ifEmpty { livro.nome }))
            else ja.forEach { servicos.pessoais.apagar(it.id) }
        }
    }
}

@Composable
private fun Leitor(nome: String, pagina: String, paginas: () -> Paginas, voltar: () -> Unit, abrirArquivo: (String) -> Unit, marcadas: Set<String> = emptySet(), aoMarcar: ((PaginaAberta) -> Unit)? = null) {
    val contexto = LocalContext.current
    val ajustes = contexto.servicos.ajustes
    var letra by remember { mutableStateOf(ajustes.letra()) }
    TelaLeitor(
        nomeDoLivro = nome, primeira = pagina, letra = letra, marcadas = marcadas, abrirLivro = paginas, aoVoltar = voltar,
        aoMudarLetra = { letra = it; ajustes.letraDosLivros = it.toLong() }, aoMarcar = aoMarcar,
        aoAbrirFora = { contexto.abrir(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }, aoAbrirArquivo = abrirArquivo,
    )
}

private fun io.github.victorchavespc.bornal.Ajustes.letra() = letraDosLivros.toInt().takeIf { it > 0 } ?: LETRA_NORMAL

/** O que o arquivo é, já lido, para a tela certa. */
private sealed interface Aberto {
    data object Falhou : Aberto
    data object Desconhecido : Aberto
    data object Livro : Aberto
    class Pdf(val pdf: PdfAberto) : Aberto
    class Pasta(val zip: Zip, val pasta: String) : Aberto
    class Texto(val texto: String, val tamanho: Long, val codigo: Boolean) : Aberto
    class Imagem(val conteudo: ByteArray) : Aberto
    class Pagina(val paginas: Paginas, val primeira: String) : Aberto
}

private fun abrirArquivo(arquivos: Arquivos, origem: Origem): Aberto {
    if (origem.dentro.endsWith("/")) return Aberto.Pasta(arquivos.zip(origem.arquivo), origem.dentro)
    val nome = origem.nome.ifEmpty { arquivos.nome(origem.arquivo) }
    return when (arquivos.tipo(origem)) {
        TipoDeArquivo.ZIM -> if (origem.dentro.isEmpty()) Aberto.Livro else Aberto.Desconhecido
        TipoDeArquivo.PDF -> Aberto.Pdf(PdfAberto(arquivos.descritor(origem)))
        TipoDeArquivo.ZIP -> if (origem.dentro.isEmpty()) arquivos.zip(origem.arquivo).let { Aberto.Pasta(it, it.raiz()) } else Aberto.Desconhecido
        TipoDeArquivo.IMAGEM -> Aberto.Imagem(arquivos.conteudo(origem, MAIOR_IMAGEM))
        TipoDeArquivo.PAGINA -> if (origem.dentro.isEmpty()) Aberto.Pagina(PaginaSozinha(nome, arquivos.conteudo(origem, MAIOR_IMAGEM)), nome) else Aberto.Pagina(PaginasDoZip(arquivos.zip(origem.arquivo)), origem.dentro)
        TipoDeArquivo.TEXTO -> {
            val (comeco, tamanho) = arquivos.comeco(origem, MAIOR_TEXTO)
            Aberto.Texto(comeco.toString(Charsets.UTF_8), tamanho, codigo = nome.substringAfterLast('.', "").lowercase() !in setOf("txt", "md", ""))
        }
        TipoDeArquivo.DESCONHECIDO -> Aberto.Desconhecido
    }
}

@Composable
private fun UsarArquivo(origem: Origem, lugar: Int, voltar: () -> Unit, abrir: (String) -> Unit) {
    val servicos = LocalContext.current.servicos
    val arquivos = servicos.arquivos
    val nome by produceState(origem.nome) { if (origem.dentro.isEmpty()) value = withContext(Dispatchers.IO) { arquivos.nome(origem.arquivo) } }
    val aberto by produceState<Aberto?>(null) {
        // Espera a pasta: na volta de um app encerrado pelo sistema, esta tela pode vir antes dela.
        if (!Arquivos.ehDeFora(origem.arquivo)) servicos.armazenamento.pasta()
        value = withContext(Dispatchers.IO) {
            try {
                abrirArquivo(arquivos, origem)
            } catch (erro: CancellationException) {
                throw erro
            } catch (_: IOException) {
                Aberto.Falhou
            } catch (_: SecurityException) {
                // O leitor de PDF do Android responde assim a arquivo com senha.
                Aberto.Falhou
            } catch (_: IllegalArgumentException) {
                Aberto.Falhou
            }
        }
    }
    val deAgora = aberto
    // O valor guardado aqui é o que fecha: ler [aberto] na saída fecharia o PDF que acabou de abrir.
    DisposableEffect(deAgora) { onDispose { (deAgora as? Aberto.Pdf)?.pdf?.close() } }
    val guardar: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = { if (origem.dentro.isEmpty()) BotaoGuardar(origem.arquivo) }
    when (val atual = aberto) {
        null -> TelaLivre(nome, voltar) { Abrindo() }
        Aberto.Falhou -> TelaLivre(nome, voltar) { SemConteudo(stringResource(R.string.arquivo_falhou)) }
        Aberto.Desconhecido -> TelaLivre(nome, voltar, guardar) { SemConteudo(stringResource(R.string.arquivo_desconhecido)) }
        Aberto.Livro -> UsarLivro(origem.arquivo, voltar, abrir)
        is Aberto.Pdf -> {
            // Quem vem de uma busca ou de uma resposta vai à página dela; quem só abre o arquivo volta à que estava lendo.
            val chave = "${origem.arquivo}\n${origem.dentro}"
            TelaPdf(nome, atual.pdf, (if (lugar > 0) lugar else remember { servicos.ajustes.paginaDoPdf(chave) }) - 1, voltar, { servicos.ajustes.pararNoPdf(chave, it) }, guardar)
        }
        is Aberto.Imagem -> TelaImagem(nome, atual.conteudo, voltar, guardar)
        is Aberto.Pagina -> Leitor(nome, atual.primeira, { atual.paginas }, voltar, { abrir(rotaDoArquivo(origem.arquivo, it)) })
        is Aberto.Texto -> TelaTexto(
            nome, atual.texto, if (atual.tamanho > MAIOR_TEXTO) stringResource(R.string.texto_grande, LocalContext.current.tamanhoLegivel(atual.tamanho)) else null,
            lugar, atual.codigo, servicos.ajustes.letra(), voltar, guardar,
        )
        is Aberto.Pasta -> UsarZip(nome, origem, atual, voltar, abrir, guardar)
    }
}

@Composable
private fun UsarZip(nome: String, origem: Origem, aberto: Aberto.Pasta, voltar: () -> Unit, abrir: (String) -> Unit, acoes: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    var consulta by rememberSaveable { mutableStateOf("") }
    val nos = remember(aberto) { aberto.zip.listar(aberto.pasta) }
    val base = DadosZip(nome, nos, raiz = aberto.zip.raiz())
    val dados by produceState(base, consulta) {
        value = base.copy(consulta = consulta)
        if (consulta.isBlank()) return@produceState
        delay(ESPERA_DA_DIGITACAO)
        val porNome = withContext(Dispatchers.IO) { aberto.zip.porNome(consulta, 30) }
        value = value.copy(porNome = porNome, procurando = consulta.trim().length > 2)
        if (consulta.trim().length <= 2) return@produceState
        val achadas = Collections.synchronizedList(mutableListOf<LinhaAchada>())
        withContext(Dispatchers.IO) {
            val escopo = this
            aberto.zip.procurarTexto(consulta.trim(), MAIS_LINHAS, parar = { !escopo.isActive }) { achadas += it }
        }
        value = value.copy(noTexto = achadas.sortedWith(compareBy({ it.arquivo }, { it.linha })), procurando = false, haMais = achadas.size >= MAIS_LINHAS)
    }
    TelaZip(dados.copy(consulta = consulta), voltar, { consulta = it }, { caminho, linha -> abrir(rotaDoArquivo(origem.arquivo, caminho, linha)) }, acoes)
}

/** Só aparece para arquivo de fora da pasta. */
@Composable
private fun BotaoGuardar(arquivo: String) {
    if (!Arquivos.ehDeFora(arquivo)) return
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val situacao by servicos.guardador.estado.collectAsStateWithLifecycle()
    val desta = situacao?.takeIf { it.chave == arquivo }
    when {
        desta?.parte != null -> Text("${(desta.parte * 100).toInt()}%", Modifier.padding(horizontal = 12.dp))
        desta?.pronto == true -> Icon(painterResource(R.drawable.ic_pronto), stringResource(R.string.arquivo_guardado), Modifier.padding(horizontal = 12.dp))
        else -> BotaoRedondo(R.drawable.ic_baixar, stringResource(R.string.arquivo_guardar)) { servicos.guardador.guardar(arquivo) }
    }
    LaunchedEffect(desta?.erro) { desta?.erro?.let { android.widget.Toast.makeText(contexto, it, android.widget.Toast.LENGTH_LONG).show() } }
}

const val ESPERA_DA_DIGITACAO = 250L
private const val LETRA_NORMAL = 100
private const val MAIOR_IMAGEM = 64 shl 20
private const val MAIOR_TEXTO = 2 shl 20
private const val MAIS_LINHAS = 200
