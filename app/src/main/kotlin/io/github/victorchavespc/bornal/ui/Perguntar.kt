package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.Servicos
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ia.Conversa
import io.github.victorchavespc.bornal.ia.EstadoDaIa
import io.github.victorchavespc.bornal.ia.Medida
import io.github.victorchavespc.bornal.ia.Modo
import io.github.victorchavespc.bornal.ia.Passo
import io.github.victorchavespc.bornal.ia.Tarefa
import io.github.victorchavespc.bornal.ia.medir
import io.github.victorchavespc.bornal.nucleo.FalaEscrita
import io.github.victorchavespc.bornal.nucleo.LeituraDeFoto
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Ouvido
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.Tradutor
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.som.Ditado
import io.github.victorchavespc.bornal.som.DitadoCorrido
import io.github.victorchavespc.bornal.som.DitadoDaIa
import io.github.victorchavespc.bornal.som.Fala
import io.github.victorchavespc.bornal.som.podeEscutarSemInternet
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun NavGraphBuilder.telasDaIa(voltar: () -> Unit, abrir: (String) -> Unit) {
    aba(Aba.PERGUNTAR) { UsarPerguntar(abrir) }
    tela(Rota.PERGUNTAS) { UsarHistorico(voltar, abrir) }
    tela(Rota.MODELOS) { UsarModelos(voltar) }
    tela("${Rota.TRADUTOR}?texto={texto}") { entrada -> UsarTradutor(entrada.arguments?.getString("texto").orEmpty(), voltar, abrir) }
    tela(Rota.FOTO) { UsarFoto(voltar, abrir) }
}

/** A tela que mostra a fonte: o guia na parte citada, a página do livro ou a folha do documento. */
fun Procedencia.rota() = when (this) {
    is Procedencia.DeGuia -> rotaDoGuia(guia, secao)
    is Procedencia.DeLivro -> rotaDaPagina(livro, caminho)
    is Procedencia.DeDocumento -> rotaDoArquivo(caminho, lugar = pagina + 1)
}

/** O modelo fica na memória só enquanto uma tela da IA está à vista. */
@Composable
private fun ComIa(servicos: Servicos, foto: Boolean = false) = LifecycleStartEffect(Unit) {
    servicos.ia.entrar(foto)
    onStopOrDispose { servicos.ia.sair() }
}

/** Quem sabe escrever o que se fala. */
private enum class Escritor { BORNAL, APARELHO, IA }

/** [estado] nulo com o microfone fechado. */
private class Microfone(
    val existe: Boolean, val estado: Ditado.Estado?, val pelaIa: Boolean, val forca: () -> Float, @param:StringRes val aviso: Int?,
    val alternar: (antes: String) -> Unit, val terminar: () -> Unit, val largar: () -> Unit,
)

private fun Microfone.paraATela() = estado.takeIf { existe }?.let { EstadoDoMicrofone.de(it, pelaIa) } ?: EstadoDoMicrofone.FECHADO.takeIf { existe }

/**
 * O ditado do Bornal, feito só para ouvir, é a primeira escolha. Sem ele, escreve o aparelho. A IA fica por último: de longe ou com barulho, ela troca palavras.
 * [aoTerminar] recebe tudo o que foi dito e se foi a pessoa que encerrou.
 */
@Composable
private fun lembrarMicrofone(idioma: String, aoOuvir: (String) -> Unit, aoTerminar: (texto: String, pelaPessoa: Boolean) -> Unit): Microfone {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val doAparelho = remember { podeEscutarSemInternet(contexto) }
    val ia by servicos.ia.estado.collectAsStateWithLifecycle()
    val pacote by servicos.ouvido.arquivo.collectAsStateWithLifecycle()
    var falharam by remember(idioma) { mutableStateOf(emptySet<Escritor>()) }
    // Num idioma que o ditado do Bornal não sabe, é comum o aparelho também não ter: a IA passa na frente.
    val escritor = (if (Ouvido.atende(idioma)) Escritor.entries else listOf(Escritor.IA, Escritor.APARELHO)).filter {
        when (it) { Escritor.BORNAL -> pacote.arquivo != null; Escritor.APARELHO -> doAparelho; Escritor.IA -> (ia as? EstadoDaIa.Pronta)?.ouve == true && FalaEscrita.atende(idioma) }
    }.let { sabem -> sabem.firstOrNull { it !in falharam } ?: sabem.firstOrNull() } ?: return Microfone(false, null, false, { 0f }, null, {}, {}, {})
    var usando by remember { mutableStateOf(escritor) }
    var estado by remember { mutableStateOf<Ditado.Estado?>(null) }
    val forca = remember { mutableFloatStateOf(0f) }
    var aviso by remember { mutableStateOf<Int?>(null) }
    val ouvir by rememberUpdatedState(aoOuvir); val terminar by rememberUpdatedState(aoTerminar)
    val toque = LocalHapticFeedback.current
    val escopo = rememberCoroutineScope()
    val escritores = remember {
        val ouvinte = object : Ditado.Ouvinte {
            // O tremor curto diz "pode falar" a quem não está olhando a tela. Só na primeira vez: nas pausas o microfone reabre quieto.
            override fun mudou(novo: Ditado.Estado) { if (novo == Ditado.Estado.OUVINDO && estado == Ditado.Estado.PREPARANDO) toque.performHapticFeedback(HapticFeedbackType.Confirm); estado = novo }
            override fun ouviu(texto: String) = ouvir(texto)
            override fun som(valor: Float) { forca.floatValue = valor }
            override fun terminou(texto: String, pelaPessoa: Boolean) { estado = null; ouvir(texto); terminar(texto, pelaPessoa) }
            override fun falhou(motivo: Ditado.Motivo) {
                estado = null
                // Da próxima vez, tenta com outro.
                if (motivo != Ditado.Motivo.NAO_OUVI) falharam += usando
                aviso = when (motivo) { Ditado.Motivo.NAO_OUVI -> R.string.perguntar_nao_ouvi; Ditado.Motivo.SEM_IDIOMA -> R.string.perguntar_sem_idioma; Ditado.Motivo.FALHOU -> R.string.perguntar_voz_falhou }
            }
        }
        buildMap {
            put(Escritor.BORNAL, DitadoCorrido(escopo, ouvinte, servicos.ouvido::escrever))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) put(Escritor.APARELHO, Ditado(contexto, ouvinte))
            put(Escritor.IA, DitadoDaIa(escopo, ouvinte, servicos.ia::responder))
        }
    }
    val ditado = escritores.getValue(usando)
    val largar = { escritores.values.forEach { it.desligar() }; estado = null }
    LifecycleStartEffect(Unit) { onStopOrDispose { largar() } }
    if (estado != null) TelaAcesa()
    var aContinuar by remember { mutableStateOf("") }
    val comecar = { antes: String -> contexto.servicos.fala.calar(); aviso = null; forca.floatValue = 0f; usando = escritor; escritores.getValue(escritor).comecar(idioma, antes) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) comecar(aContinuar) }
    return Microfone(
        true, estado, usando == Escritor.IA, { forca.floatValue }, aviso,
        alternar = { antes ->
            when {
                estado != null -> ditado.parar()
                contexto.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> comecar(antes)
                else -> { aContinuar = antes; pedir.launch(Manifest.permission.RECORD_AUDIO) }
            }
        },
        terminar = ditado::parar, largar = largar,
    )
}

/** O pacote do ditado: se já está no celular, se está vindo e se cabe. */
@Composable
private fun lembrarOuvido(): PacoteNaTela {
    val servicos = LocalContext.current.servicos
    val achado by servicos.ouvido.arquivo.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val livre by produceState(Long.MAX_VALUE, achado) { value = servicos.armazenamento.livre() }
    val pacote = PacoteDeDitado.ATUAL
    // Enquanto procura, não oferece o que talvez já esteja aqui.
    return PacoteNaTela(pacote, achado.arquivo != null || !achado.procurou, fila.firstOrNull { it.pacote.id == pacote.id }, livre > pacote.tamanho * 2, soWifi)
}

internal fun Servicos.acoesDeBaixa() = AcoesBiblioteca(
    pausar = downloads::pausar, continuar = downloads::continuar, desistir = { escopo.launch { downloads.cancelar(it) } }, mudarSoWifi = downloads::mudarSoWifi,
)

/** O que a voz lê: primeiro o guia de emergência, depois as linhas já conferidas e o que a IA sabe. Dose e telefone de memória são ditos com o aviso. */
private fun Conversa.emVoz(contexto: Context) = buildList {
    emergencia?.let { add(contexto.getString(R.string.resposta_primeiro) + ": " + it.titulo); add(it.resumo) }
    resposta.linhas.forEach { add(it.texto) }
    livre.forEach { linha -> if (linha.texto.isNotEmpty()) add(listOfNotNull(linha.marca?.takeIf { it != "•" }, linha.limpo).joinToString(" ")); linha.alerta?.let { add(contexto.getString(it.texto)) } }
    if (passo == Passo.DO_GUIA && emergencia == null) trechos.firstOrNull()?.let { add(it.titulo); add(it.texto) }
    if (!achou && passo == Passo.PRONTA && emergencia == null) add(contexto.getString(R.string.resposta_livre_nada))
}.joinToString("\n")

@Composable
private fun UsarPerguntar(abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val fala = servicos.fala
    val conversa by servicos.perguntador.conversa.collectAsStateWithLifecycle()
    val ia by servicos.ia.estado.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val voz by fala.estado.collectAsStateWithLifecycle()
    val falando by fala.falando.collectAsStateWithLifecycle()
    var texto by rememberSaveable { mutableStateOf("") }
    var jaLida by rememberSaveable { mutableIntStateOf(0) }
    val avisos = lembrarPedidoDeAvisos()
    val ouvidoNaTela = lembrarOuvido()
    val perguntar: (String, Boolean) -> Unit = { pergunta, porVoz -> fala.calar(); servicos.perguntador.perguntar(pergunta, porVoz); texto = "" }
    // Quem falou confere o texto antes de enviar. Se tocou em enviar ainda falando, vai assim que a última palavra for escrita.
    var ditado by rememberSaveable { mutableStateOf("") }
    var aEnviar by remember { mutableStateOf(false) }
    val microfone = lembrarMicrofone("pt-BR", { texto = it }) { ouvido, _ -> ditado = ouvido; if (aEnviar) { aEnviar = false; perguntar(ouvido, true) } }
    ComIa(servicos)
    if (conversa?.terminou == false) TelaAcesa()
    LifecycleStartEffect(Unit) { fala.preparar(); onStopOrDispose { fala.calar() } }
    // Quem perguntou falando recebe a resposta falada, uma vez só.
    LaunchedEffect(conversa?.numero, conversa?.passo) {
        conversa?.takeIf { it.porVoz && it.terminou && it.numero != jaLida }?.let { jaLida = it.numero; fala.falar(it.emVoz(contexto)) }
    }
    TelaPerguntar(
        DadosPerguntar(
            ia, conversa, servicos.modelos.recomendado, fila.firstOrNull { ModelosDeIa.ehModelo(it.pacote) }, soWifi, texto,
            microfone.paraATela(), falando.takeIf { voz != Fala.Estado.SEM_VOZ }, microfone.aviso, microfone.forca, ouvidoNaTela.takeIf { !it.guardado },
        ),
        AcoesPerguntar(
            escrever = { microfone.largar(); texto = it },
            perguntar = { if (microfone.estado != null && it == texto) { aEnviar = true; microfone.terminar() } else { microfone.largar(); perguntar(it, it == ditado) } },
            ouvir = { aEnviar = false; microfone.alternar(texto) }, parar = servicos.perguntador::parar, nova = { fala.calar(); servicos.perguntador.limpar() }, soltar = { fala.calar(); servicos.perguntador.soltar() },
            ler = { if (falando) fala.calar() else conversa?.let { fala.falar(it.emVoz(contexto)) } },
            abrirFonte = { abrir(it.rota()) }, seguirGuia = { abrir(if (it.emergencia) "${Rota.PASSOS}/${it.id}" else rotaDoGuia(it.id)) }, ligar = contexto::discar,
            baixar = { avisos(); servicos.downloads.pedir(listOf(it)) }, tentar = servicos.ia::tentar,
            historico = { abrir(Rota.PERGUNTAS) }, modelos = { abrir(Rota.MODELOS) }, traduzir = { abrir(Rota.TRADUTOR) }, foto = { abrir(Rota.FOTO) }, baixas = servicos.acoesDeBaixa(),
        ),
    )
}

@Composable
private fun UsarHistorico(voltar: () -> Unit, abrir: (String) -> Unit) {
    val servicos = LocalContext.current.servicos
    val perguntas by remember { servicos.pessoais.observar(Tipo.PERGUNTA) }.collectAsStateWithLifecycle(null)
    TelaHistorico(
        perguntas?.sortedByDescending { it.alteradoEm }, voltar, { abrir(it.rota()) }, { servicos.perguntador.limpar(); servicos.perguntador.perguntar(it); voltar() },
        { ids -> servicos.escopo.launch { ids.forEach { servicos.pessoais.apagar(it) } } },
    )
}

@Composable
private fun UsarModelos(voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val naPasta by servicos.modelos.naPasta.collectAsStateWithLifecycle()
    val ia by servicos.ia.estado.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val copia by servicos.guardador.estado.collectAsStateWithLifecycle()
    val avisos = lembrarPedidoDeAvisos()
    val escopo = rememberCoroutineScope()
    var livre by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var trazido by rememberSaveable { mutableStateOf<String?>(null) }
    var medindo by remember { mutableStateOf(false) }
    var medida by remember { mutableStateOf<Medida?>(null) }
    var falhou by remember { mutableStateOf(false) }
    LaunchedEffect(naPasta, fila.size) { livre = servicos.armazenamento.livre() }
    ComIa(servicos)
    if (medindo) TelaAcesa()
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { trazido = uri.toString(); servicos.guardador.trazerModelo(uri.toString()) } }
    val desta = copia?.takeIf { it.chave == trazido }
    TelaModelos(
        DadosModelos(
            naPasta?.todos.orEmpty(), naPasta?.emUso, servicos.modelos.memoria, servicos.modelos.recomendado, livre, ia, fila.filter { ModelosDeIa.ehModelo(it.pacote) }, soWifi,
            desta?.parte, desta?.erro, medindo, medida, falhou, naPasta?.emUso?.let { servicos.ajustes.iaPrimeiroModo(it.caminho) in 1..Modo.entries.lastIndex } == true, lembrarOuvido(),
        ),
        AcoesModelos(
            voltar = voltar, baixar = { avisos(); servicos.downloads.pedir(listOf(it)) }, usar = { medida = null; servicos.modelos.escolher(it) },
            apagar = { medida = null; servicos.escopo.launch { servicos.armazenamento.apagar(it.caminho) } }, trazer = { escolher.launch(arrayOf("*/*")) },
            medir = {
                medindo = true; medida = null; falhou = false
                escopo.launch {
                    try { medida = servicos.ia.medir() } catch (erro: IOException) { Log.w(MARCA, "Medição interrompida", erro); falhou = true } catch (erro: CancellationException) { falhou = true; throw erro } finally { medindo = false }
                }
            },
            tentarPlaca = { medida = null; servicos.ia.tentarPlaca() },
            apagarDitado = { servicos.escopo.launch { servicos.armazenamento.apagar(PacoteDeDitado.CAMINHO) } },
            baixas = servicos.acoesDeBaixa(),
        ),
    )
}

private fun Servicos.idiomasGuardados(): Pair<Tradutor.Idioma, Tradutor.Idioma> {
    val (de, para) = ajustes.idiomasDoTradutor.orEmpty().split(',').let { partes -> List(2) { i -> Tradutor.Idioma.entries.firstOrNull { it.name == partes.getOrNull(i) } } }
    return if (de == null || para == null || de == para) Tradutor.Idioma.PORTUGUES to Tradutor.Idioma.INGLES else de to para
}

@Composable
private fun UsarTradutor(inicial: String, voltar: () -> Unit, abrir: (String) -> Unit) {
    val servicos = LocalContext.current.servicos
    val fala = servicos.fala
    val ia by servicos.ia.estado.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    // Texto vindo de uma foto costuma ser de fora: o português vira o destino.
    val (primeiro, segundo) = remember { servicos.idiomasGuardados().let { (de, para) -> if (inicial.isNotEmpty() && de == Tradutor.Idioma.PORTUGUES) para to de else de to para } }
    var de by rememberSaveable { mutableStateOf(primeiro) }
    var para by rememberSaveable { mutableStateOf(segundo) }
    var texto by rememberSaveable { mutableStateOf(inicial.take(Tradutor.MAIOR_TEXTO)) }
    var traducao by rememberSaveable { mutableStateOf("") }
    var numeros by rememberSaveable { mutableStateOf(false) }
    var falhou by remember { mutableStateOf(false) }
    var semVoz by remember { mutableStateOf(false) }
    var grande by rememberSaveable { mutableStateOf(false) }
    var trabalho by remember { mutableStateOf<Job?>(null) }
    ComIa(servicos)
    LifecycleStartEffect(Unit) { fala.preparar(); onStopOrDispose { fala.calar() } }
    if (trabalho != null || grande) TelaAcesa()

    fun limpar() { trabalho?.cancel(); trabalho = null; traducao = ""; numeros = false; falhou = false; semVoz = false }
    fun escolher(novoDe: Tradutor.Idioma, novoPara: Tradutor.Idioma) {
        limpar(); de = novoDe; para = novoPara
        servicos.ajustes.idiomasDoTradutor = "${novoDe.name},${novoPara.name}"
    }
    fun falarTraducao() { semVoz = !fala.falarEm(Locale.forLanguageTag(para.etiqueta), traducao) }
    fun traduzir(porVoz: Boolean) {
        limpar()
        val pedido = texto.trim()
        trabalho = escopo.launch {
            val eu = coroutineContext[Job]
            try {
                val escrito = StringBuilder()
                servicos.ia.responder(Tarefa(Tradutor.regras(de, para), Tradutor.pedido(pedido), limite = LIMITE_DA_TRADUCAO)).collect { escrito.append(it); traducao = escrito.toString().trimStart() }
                traducao = traducao.trim()
                numeros = Tradutor.numerosDiferentes(pedido, traducao)
                if (porVoz && !numeros) falarTraducao()
            } catch (erro: IOException) {
                Log.w(MARCA, "Tradução interrompida", erro)
                falhou = true
            } catch (erro: CancellationException) {
                // A bateria ou o calor pararam a IA. Se foi a pessoa que mudou algo, a tela já está limpa.
                if (trabalho === eu) falhou = true
                throw erro
            } finally {
                if (trabalho === eu) trabalho = null
            }
        }
    }
    val microfone = lembrarMicrofone(de.etiqueta, { texto = it.take(Tradutor.MAIOR_TEXTO) }) { _, _ -> traduzir(porVoz = true) }
    if (grande) {
        BackHandler { grande = false }
        // Número trocado é o erro mais perigoso: o aviso vai junto com a tradução.
        val aviso = if (numeros) stringResource(R.string.tradutor_numeros) else if (semVoz) stringResource(R.string.tradutor_sem_voz) else null
        TelaFraseGrande(texto.trim(), traducao, para.etiqueta, aviso, { grande = false }, if (numeros) Tom.ERRO else Tom.AVISO, ::falarTraducao)
    } else TelaTradutor(
        DadosTradutor(ia, de, para, texto, traducao, trabalho != null, falhou, microfone.paraATela(), microfone.aviso, semVoz, numeros, microfone.forca),
        AcoesTradutor(
            voltar = voltar, escolherDe = { escolher(it, if (it == para) de else para) }, escolherPara = { escolher(if (it == de) para else de, it) },
            // Trocar serve para a conversa: o que foi dito vira o ponto de partida da resposta.
            trocar = { microfone.largar(); val novo = traducao.ifEmpty { texto }; escolher(para, de); texto = novo },
            escrever = { microfone.largar(); limpar(); texto = it.take(Tradutor.MAIOR_TEXTO) }, falar = { if (microfone.estado == null) limpar(); microfone.alternar("") }, traduzir = { if (microfone.estado != null) microfone.terminar() else traduzir(porVoz = false) }, ouvir = ::falarTraducao, mostrar = { grande = true },
            frases = { abrir(Ferramenta.FRASES.rota) }, modelos = { abrir(Rota.MODELOS) },
        ),
    )
}

/** A foto passa pela área temporária só enquanto é lida pela IA ou guardada no cofre. */
internal class FotoTemporaria(private val contexto: Context) {
    private val arquivo: File get() = RaizSegura(File(contexto.cacheDir, "fotos").apply { mkdirs() }).resolver("foto.jpg")

    fun endereco(): Uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", arquivo)
    fun apagar() { arquivo.delete() }

    /** Reduzida: a IA não enxerga mais que isso, e a foto inteira não cabe na memória junto com o modelo. */
    suspend fun reduzir(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contexto.contentResolver, uri)) { decodificador, info, _ ->
            decodificador.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maior = maxOf(info.size.width, info.size.height)
            if (maior > LADO_DA_FOTO) decodificador.setTargetSize((info.size.width * LADO_DA_FOTO / maior).coerceAtLeast(1), (info.size.height * LADO_DA_FOTO / maior).coerceAtLeast(1))
        }
    }
}

@Composable
private fun UsarFoto(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val fala = servicos.fala
    val ia by servicos.ia.estado.collectAsStateWithLifecycle()
    val voz by fala.estado.collectAsStateWithLifecycle()
    val falando by fala.falando.collectAsStateWithLifecycle()
    val temporaria = remember { FotoTemporaria(contexto.applicationContext) }
    var foto by remember { mutableStateOf<Bitmap?>(null) }
    var lida by remember { mutableStateOf<LeituraDeFoto.Lida?>(null) }
    var erro by remember { mutableStateOf<Int?>(null) }
    var aLer by remember { mutableStateOf<Uri?>(null) }
    ComIa(servicos, foto = true)
    LifecycleStartEffect(Unit) { fala.preparar(); onStopOrDispose { fala.calar() } }
    if (aLer != null) TelaAcesa()

    fun ler(uri: Uri) { fala.calar(); foto = null; lida = null; erro = null; aLer = uri }
    LaunchedEffect(aLer) {
        val uri = aLer ?: return@LaunchedEffect
        try {
            val imagem = temporaria.reduzir(uri)
            foto = imagem
            val jpeg = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { imagem.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }
            // Depois da câmera o modelo pode estar voltando para a memória.
            if (!servicos.ia.esperar()) { erro = R.string.foto_falhou; return@LaunchedEffect }
            val escrito = StringBuilder()
            servicos.ia.responder(Tarefa(LeituraDeFoto.REGRAS, LeituraDeFoto.PEDIDO, jpeg, LIMITE_DA_FOTO)).collect { escrito.append(it) }
            lida = LeituraDeFoto.ler(escrito.toString())
        } catch (motivo: IOException) {
            Log.w(MARCA, "Foto não lida", motivo)
            erro = R.string.foto_falhou
        } catch (motivo: CancellationException) {
            erro = R.string.foto_falhou
            throw motivo
        } finally {
            temporaria.apagar()
            aLer = null
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tirou -> if (tirou) ler(temporaria.endereco()) else temporaria.apagar() }
    fun tirar() { erro = null; if (runCatching { camera.launch(temporaria.endereco()) }.isFailure) erro = R.string.foto_sem_camera }
    // O Android exige a permissão até para abrir o app de câmera, porque o Bornal também lê códigos QR.
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sim -> if (sim) tirar() else erro = R.string.foto_sem_permissao }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) ler(uri) }
    TelaFoto(
        DadosFoto(ia, foto?.asImageBitmap(), aLer != null, lida, erro, falando.takeIf { voz != Fala.Estado.SEM_VOZ }),
        AcoesFoto(
            voltar = voltar,
            tirar = { if (contexto.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) tirar() else pedirCamera.launch(Manifest.permission.CAMERA) },
            escolher = { erro = null; galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            ouvir = { if (falando) fala.calar() else lida?.let { fala.falar(it.texto) } },
            traduzir = { abrir("${Rota.TRADUTOR}?texto=${Uri.encode(it.take(Tradutor.MAIOR_TEXTO))}") }, ligar = contexto::discar, modelos = { abrir(Rota.MODELOS) },
        ),
    )
}

private const val MARCA = "BornalIa"
private const val LIMITE_DA_TRADUCAO = 1_200
private const val LIMITE_DA_FOTO = 1_000
private const val LADO_DA_FOTO = 1_536
