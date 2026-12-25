package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.autonomia.CofreDoApp
import io.github.victorchavespc.bornal.autonomia.Ensaio
import io.github.victorchavespc.bornal.autonomia.Preparacao
import io.github.victorchavespc.bornal.autonomia.pedirDigital
import io.github.victorchavespc.bornal.nucleo.Preparo
import io.github.victorchavespc.bornal.nucleo.DocumentoGuardado
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

fun NavGraphBuilder.telasDaAutonomia(voltar: () -> Unit, abrir: (String) -> Unit) {
    composable(Ferramenta.PANE.rota) { UsarPane(voltar, abrir) }
    composable(Ferramenta.GUARDIAO.rota) { UsarGuardiao(voltar, abrir) }
    composable(Ferramenta.ENSAIO.rota) { UsarEnsaio(voltar, abrir) }
    composable(Ferramenta.COFRE.rota) { UsarCofre(voltar) { abrir("${Rota.DOCUMENTO}?id=$it") } }
    composable("${Rota.DOCUMENTO}?id={id}") { entrada -> UsarDocumento(entrada.arguments?.getString("id").orEmpty(), voltar) }
}

private fun escrita(instante: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(instante))

// Modo Pane

@Composable
private fun UsarPane(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val pane = contexto.servicos.pane
    val estado by pane.estado.collectAsStateWithLifecycle()
    val avisar by pane.avisar.collectAsStateWithLifecycle()
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val pedirAvisos = lembrarPedidoDeAvisos()
    LaunchedEffect(Unit) { while (true) { agora = System.currentTimeMillis(); pane.medirBateria(); delay(ENTRE_MEDIDAS) } }
    val bateria by produceState<Double?>(null, estado.medidas) { value = withContext(Dispatchers.Default) { pane.horasDeBateria(estado.medidas) } }
    TelaPane(
        DadosPane(estado, pane.etapas, maxOf(agora, estado.ligadoEm), bateria, avisar),
        AcoesPane(
            voltar, { pane.ligar(); pedirAvisos() }, pane::desligar, pane::dispensar, { pane.mudarAvisar(it); if (it) pedirAvisos() }, pane::marcar, { abrir("${Rota.GUIA}/$it") },
            { contexto.abrir(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }, { contexto.abrir(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }, { abrir(Ferramenta.ENSAIO.rota) },
        ),
    )
}

private const val ENTRE_MEDIDAS = 5 * 60_000L

// Guardião do kit

/** Preparada fora da tela, e só enquanto alguém olha. */
@Composable
fun lembrarPreparacao(): Preparacao? {
    val servicos = LocalContext.current.servicos
    val preparacao by remember { Preparacao.acompanhar(servicos) }.collectAsStateWithLifecycle(null)
    return preparacao
}

@Composable
private fun UsarGuardiao(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val guardiao = servicos.guardiao
    val estado by guardiao.estado.collectAsStateWithLifecycle()
    val andamento by guardiao.andamento.collectAsStateWithLifecycle()
    val troca by guardiao.troca.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) { servicos.fala.preparar(); onStopOrDispose { } }
    val preparacao = lembrarPreparacao() ?: return
    val problemas by produceState(emptyList(), pasta, estado) { pasta?.let { p -> value = withContext(Dispatchers.IO) { guardiao.problemas(p, estado) } } }
    val consertos by produceState(emptyList(), problemas, fila) {
        value = pasta?.takeIf { problemas.isNotEmpty() }?.let { guardiao.consertos(it) }.orEmpty().filter { novo -> fila.none { it.pacote.id == novo.id } }
    }
    val hoje = LocalDate.now().toEpochDay()
    TelaGuardiao(
        DadosGuardiao(
            preparacao, preparacao.nota(hoje), preparacao.diasDeAgua(hoje), preparacao.diasDeComida(hoje), problemas, consertos.size, andamento,
            estado.feitaEm.takeIf { it > 0 }?.let(::escrita), estado.trocando.takeIf { fila.any { it.soSemCobranca } }.orEmpty(), estado.semEspaco, troca,
        ),
        AcoesGuardiao(voltar, { contexto.resolver(it, abrir) }, guardiao::conferirTudo, { servicos.downloads.pedir(consertos) }, guardiao::mudarTroca),
    )
}

private fun Context.resolver(preparo: Preparo, abrir: (String) -> Unit) = when (preparo) {
    Preparo.AGUA, Preparo.COMIDA, Preparo.VALIDADE -> abrir(Ferramenta.MANTIMENTOS.rota)
    Preparo.MAPA -> abrir(Rota.BAIXAR_MAPAS)
    Preparo.MEDICINA, Preparo.ENCICLOPEDIA -> abrir(Rota.CATALOGO)
    Preparo.FICHA -> abrir(Ferramenta.FICHA.rota)
    Preparo.PLANO -> abrir(Ferramenta.PLANO.rota)
    Preparo.PASTA -> abrir(Rota.PREPARAR)
    Preparo.INTEGRIDADE -> servicos.guardiao.conferirTudo()
    Preparo.COPIA -> abrir(Rota.AJUSTES)
    Preparo.ENSAIO -> abrir(Ferramenta.ENSAIO.rota)
    Preparo.IA -> abrir(Rota.MODELOS)
    Preparo.DOCUMENTOS -> abrir(Ferramenta.COFRE.rota)
    Preparo.VOZ -> abrir(Intent(CONFIGURAR_VOZ))
}

/** Não há nome público no Android para a tela de vozes, mas ela é a mesma desde o começo. */
private const val CONFIGURAR_VOZ = "com.android.settings.TTS_SETTINGS"

// Ensaio de pane

@Composable
private fun UsarEnsaio(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val ensaio = contexto.servicos.ensaio
    val estado by ensaio.estado.collectAsStateWithLifecycle()
    if (estado.agora != null) TelaAcesa()
    TelaEnsaio(estado, estado.ultimo?.feitoEm?.let(::escrita), { contexto.solucao(it, abrir) != null }, AcoesEnsaio(voltar, ensaio::comecar, ensaio::parar) { contexto.solucao(it, abrir)?.invoke() })
}

/** O que resolve uma linha do ensaio, ou nulo se nada no celular resolve. */
private fun Context.solucao(linha: Ensaio.Linha, abrir: (String) -> Unit): (() -> Unit)? = when (linha.motivo) {
    Ensaio.Motivo.SEM_LIVRO -> ({ abrir(Rota.CATALOGO) })
    Ensaio.Motivo.LIVRO_NAO_ABRE, Ensaio.Motivo.ARQUIVO_RUIM, Ensaio.Motivo.MAPA_NAO_ABRE -> ({ abrir(Ferramenta.GUARDIAO.rota) })
    Ensaio.Motivo.SEM_MAPA, Ensaio.Motivo.SEM_LUGARES, Ensaio.Motivo.SEM_ROTAS, Ensaio.Motivo.ROTA_NAO_SAI -> ({ abrir(Rota.BAIXAR_MAPAS) })
    Ensaio.Motivo.SEM_MODELO, Ensaio.Motivo.IA_NAO_LIGA -> ({ abrir(Rota.MODELOS) })
    Ensaio.Motivo.SEM_VOZ -> ({ abrir(Intent(CONFIGURAR_VOZ)) })
    Ensaio.Motivo.SEM_PERMISSAO_DE_POSICAO -> ({ abrir(telaDoApp()) })
    Ensaio.Motivo.POSICAO_DESLIGADA -> ({ abrir(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
    Ensaio.Motivo.SEM_COPIA, Ensaio.Motivo.DADOS_NAO_ABREM -> ({ abrir(Rota.AJUSTES) })
    Ensaio.Motivo.SEM_AVISOS -> ({ abrir(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) })
    else -> null
}

// Cofre de documentos

/** Quantas telas do cofre estão montadas: na troca de uma para outra, a nova chega antes de a velha sair. */
private var protegidas = 0

/** O Android não fotografa nem mostra na lista de apps recentes o que estiver nesta tela. */
@Composable
private fun TelaProtegida() {
    val janela = LocalActivity.current?.window ?: return
    DisposableEffect(janela) {
        if (protegidas++ == 0) janela.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (--protegidas == 0) janela.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
private fun UsarCofre(voltar: () -> Unit, aoVer: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val cofre = servicos.cofreDeDocumentos
    val escopo = rememberCoroutineScope()
    val estado by cofre.estado.collectAsStateWithLifecycle()
    val trabalho by cofre.trabalho.collectAsStateWithLifecycle()
    val recado by cofre.recado.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    var discos by remember { mutableStateOf(CopiarTudo.discos(contexto)) }
    val temporaria = remember { FotoTemporaria(contexto.applicationContext) }
    TelaProtegida()
    LaunchedEffect(pasta?.marca) { cofre.reler() }
    LifecycleResumeEffect(Unit) { discos = CopiarTudo.discos(contexto); onPauseOrDispose { } }
    DisposableEffect(Unit) { onDispose { cofre.lido() } }
    fun fazer(tarefa: suspend () -> Unit) { cofre.lido(); servicos.escopo.launch { tarefa() } }

    val tituloDaDigital = stringResource(R.string.cofre_titulo)
    val usarSenha = stringResource(R.string.cofre_usar_senha)
    fun usarDigital() {
        escopo.launch { cofre.cifraParaAbrir()?.let { cifra -> contexto.pedirDigital(tituloDaDigital, usarSenha, cifra, { fazer { cofre.abrirComDigital(it) } }, contexto::avisar) } }
    }
    // Uma vez por visita: quem fechou o pedido de digital quer usar a senha.
    var jaPediu by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(estado) { if ((estado as? CofreDoApp.Estado.Fechado)?.comDigital == true && !jaPediu) { jaPediu = true; usarDigital() } }

    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) fazer { cofre.guardar(uris) { servicos.arquivos.nome(it.toString()) } }
    }
    val nomeDaFoto = stringResource(R.string.cofre_foto_nome)
    val semCamera = stringResource(R.string.foto_sem_camera)
    val semPermissao = stringResource(R.string.foto_sem_permissao)
    val cancelar = stringResource(R.string.cancelar)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tirou ->
        fazer {
            // A foto sem proteção some mesmo que o cofre já tenha fechado.
            try { if (tirou) cofre.guardar(listOf(temporaria.endereco())) { nomeDaFoto.format(escrita(System.currentTimeMillis()).replace('/', '-').replace(':', 'h')) } } finally { temporaria.apagar() }
        }
    }
    fun fotografar() { cofre.vaiVoltar(); if (runCatching { camera.launch(temporaria.endereco()) }.isFailure) contexto.avisar(semCamera) }
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sim -> if (sim) fotografar() else contexto.avisar(semPermissao) }
    val copiar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) fazer { cofre.copiar(uri) } }
    // Só na memória: se o Android encerrar o app durante a escolha, a pessoa digita de novo.
    var senhaDaCopia by remember { mutableStateOf("") }
    val trazer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val senha = senhaDaCopia; senhaDaCopia = ""
        if (uri != null && senha.isNotEmpty()) fazer { cofre.trazer(uri, senha) }
    }
    if (trabalho != null) TelaAcesa()
    TelaCofre(
        DadosCofre(estado, trabalho, recado, discos, remember(estado, recado) { cofre.copiadoEm }.takeIf { it > 0 }?.let(::escrita)),
        AcoesCofre(
            voltar = voltar, criar = { fazer { cofre.criar(it) } }, abrir = { fazer { cofre.abrirComSenha(it) } }, usarDigital = ::usarDigital, fechar = { jaPediu = true; cofre.fechar() },
            adicionar = { cofre.vaiVoltar(); escolher.launch(arrayOf("*/*")) },
            fotografar = { if (contexto.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) fotografar() else pedirCamera.launch(Manifest.permission.CAMERA) },
            ver = { aoVer(it.id) },
            mudarDigital = { sim ->
                if (!sim) fazer { cofre.desligarDigital() }
                else escopo.launch { contexto.pedirDigital(tituloDaDigital, cancelar, cofre.cifraParaGuardar(), { fazer { cofre.ligarDigital(it) } }, contexto::avisar) }
            },
            trocarSenha = { fazer { cofre.trocarSenha(it) } }, copiarArquivo = { cofre.vaiVoltar(); copiar.launch(cofre.nomeDaCopia()) }, copiarDisco = { fazer { cofre.copiar(it) } },
            trazer = { senhaDaCopia = it; cofre.vaiVoltar(); trazer.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, juntar = { fazer { cofre.juntar(it) } },
        ),
    )
}

private fun Context.avisar(texto: String?) { if (texto != null) android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_LONG).show() }

/** O documento já decifrado, só na memória. */
private sealed interface Conteudo {
    data object SemLeitor : Conteudo
    class Pdf(val pdf: PdfAberto) : Conteudo
    class Imagem(val bytes: ByteArray) : Conteudo
    class Texto(val texto: String) : Conteudo
}

private suspend fun CofreDoApp.conteudo(documento: DocumentoGuardado): Conteudo {
    val nome = documento.nome.lowercase()
    return when {
        documento.estragado -> Conteudo.SemLeitor
        documento.tipo == "application/pdf" || nome.endsWith(".pdf") -> arquivoParaLer(documento.id)?.let { Conteudo.Pdf(lerPdf(it) ?: return Conteudo.SemLeitor) }
        documento.tipo.startsWith("image/") -> ler(documento.id)?.let(Conteudo::Imagem)
        documento.tipo.startsWith("text/") -> ler(documento.id)?.let { Conteudo.Texto(it.toString(Charsets.UTF_8)) }
        else -> null
    } ?: Conteudo.SemLeitor
}

/** Nulo para PDF com senha própria ou que o Android não entende. */
private suspend fun lerPdf(arquivo: ParcelFileDescriptor): PdfAberto? = withContext(Dispatchers.IO) {
    try { PdfAberto(arquivo) } catch (_: IOException) { arquivo.close(); null } catch (_: SecurityException) { arquivo.close(); null }
}

@Composable
private fun UsarDocumento(id: String, voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val cofre = servicos.cofreDeDocumentos
    val estado by cofre.estado.collectAsStateWithLifecycle()
    TelaProtegida()
    val documento = (estado as? CofreDoApp.Estado.Aberto)?.documentos?.firstOrNull { it.id == id }
    // Cofre fechado ou documento apagado: não há mais o que mostrar aqui.
    if (documento == null) { LaunchedEffect(Unit) { voltar() }; return }
    val conteudo by produceState<Conteudo?>(null, id) { value = cofre.conteudo(documento) }
    val deAgora = conteudo
    DisposableEffect(deAgora) { onDispose { (deAgora as? Conteudo.Pdf)?.pdf?.close() } }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(documento.tipo.ifEmpty { CofreDoApp.QUALQUER })) { uri: Uri? -> if (uri != null) servicos.escopo.launch { cofre.salvarAberto(id, uri) } }
    val acoes = AcoesDocumento({ nome -> servicos.escopo.launch { cofre.renomear(id, nome) } }, { cofre.vaiVoltar(); salvar.launch(documento.nome) }, { servicos.escopo.launch { cofre.apagar(id) } })
    val botoes: @Composable RowScope.() -> Unit = { BotoesDoDocumento(documento, acoes) }
    when (deAgora) {
        null -> TelaLivre(documento.nome, voltar) { Text(stringResource(R.string.arquivo_abrindo), Modifier.padding(16.dp)) }
        Conteudo.SemLeitor -> TelaSemLeitor(documento, voltar, acoes)
        is Conteudo.Pdf -> TelaPdf(documento.nome, deAgora.pdf, 0, voltar, botoes)
        is Conteudo.Imagem -> TelaImagem(documento.nome, deAgora.bytes, voltar, botoes)
        is Conteudo.Texto -> TelaTexto(documento.nome, deAgora.texto, null, 0, false, 100, voltar, botoes)
    }
}
