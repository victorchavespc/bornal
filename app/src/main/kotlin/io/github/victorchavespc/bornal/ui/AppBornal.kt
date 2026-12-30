package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.acesso.AcessoRapido
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.atualizacao.novidades
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.dados.Nota
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.desempenho.TesteVelocidade
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import io.github.victorchavespc.bornal.servicos
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Rota {
    const val ACEITE = "aceite"
    const val PREPARAR = "preparar"
    const val INICIO = "inicio"
    const val FERRAMENTAS = "ferramentas"
    const val SOCORRO = "socorro"
    const val PASSOS = "passos"
    const val TEMA = "tema"
    const val GUIA = "guia"
    const val NOTA = "nota"
    const val FICHA = "uma-ficha"
    const val MANTIMENTO = "um-mantimento"
    const val BIBLIOTECA = "biblioteca"
    const val KIT = "montar-kit"
    const val CATALOGO = "catalogo"
    const val CODIGO = "baixar-codigo"
    const val MURAL = "mural"
    const val RECEBER = "receber"
    const val ESPACO = "espaco"
    const val ARQUIVO = "arquivo"
    const val LIVRO = "livro"
    const val LEITOR = "leitor"
    const val AJUSTES = "ajustes"
    const val COPIAR = "copiar"
    const val CREDITOS = "creditos"
    const val VOZ = "voz"
    const val PRIVACIDADE = "privacidade"
    const val RISCOS = "riscos"
    const val APRESENTACAO = "apresentacao"
    const val REVER_APRESENTACAO = "rever-apresentacao"
    const val VELOCIDADE = "velocidade"
    const val MAPA = "mapa"
    const val PERTO = "mais-perto"
    const val BAIXAR_MAPAS = "baixar-mapas"
    const val MEUS_LUGARES = "meus-lugares"
    const val CAMINHO_ESCRITO = "caminho-escrito"
    const val PERGUNTAR = "perguntar"
    const val PERGUNTAS = "perguntas-feitas"
    const val MODELOS = "modelos-de-ia"
    const val TRADUTOR = "tradutor"
    const val FOTO = "ler-foto"
    const val SALA = "sala-aberta"
    const val CONVERSA = "conversa"
    const val PESSOA = "pessoa"
    const val MEU_CODIGO = "meu-codigo"
    const val LER_CODIGO = "ler-codigo"
    const val ENCONTRAR = "encontrar"
    const val DOCUMENTO = "documento-do-cofre"

    fun conversaCom(pessoa: String) = "$CONVERSA?id=$pessoa"

    private val CONVERSA_COM = Regex("conversa\\?id=[0-9a-f]{32}")

    /** Verdadeiro para as telas que um aviso pode abrir. */
    fun temAviso(rota: String) = rota in setOf(Ferramenta.SINAL_RADIO.rota, Ferramenta.PANE.rota, Ferramenta.GUARDIAO.rota) || CONVERSA_COM.matches(rota)
}

/** Milissegundos: com o Início já na tela e quieto. */
private const val DEPOIS_DE_ABRIR = 1_500L

@Composable
fun AppBornal(pedida: MutableStateFlow<String?> = MutableStateFlow(null)) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val navegacao = rememberNavController()
    val depoisDoAceite = remember {
        val falta = (!servicos.armazenamento.permitido() && !servicos.ajustes.dispensouPasta) ||
            (!contexto.podeInstalar() && !servicos.ajustes.dispensouInstalacao)
        if (falta) Rota.PREPARAR else Rota.INICIO
    }
    // A apresentação é só de quem chega. Quem já usava o app e precisa aceitar um texto novo vai direto a ele.
    val inicio = remember { when { servicos.ajustes.riscosAceitos >= Ajustes.RISCOS -> depoisDoAceite; servicos.ajustes.novato -> Rota.APRESENTACAO; else -> Rota.ACEITE } }
    val guias by servicos.guias.collectAsStateWithLifecycle()
    val voltar: () -> Unit = { navegacao.popBackStack() }
    // Dois toques seguidos abrem uma tela só. Com a tela já parada, uma pasta dentro da outra ou um guia ligado a outro entra por cima, e voltar passa por todos.
    val abrir: (String) -> Unit = { rota ->
        val parada = navegacao.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
        navegacao.navigate(rota) { launchSingleTop = !parada }
    }
    val trocarAba: (String) -> Unit = { rota ->
        navegacao.navigate(rota) {
            popUpTo(Rota.INICIO) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // Volta ao mapa que já está aberto por baixo. Trocar de aba traria de volta a própria lista de onde a pessoa saiu.
    val abrirMapa: () -> Unit = {
        if (!navegacao.popBackStack(Rota.MAPA, inclusive = false)) navegacao.navigate(Rota.MAPA) {
            popUpTo(Rota.INICIO) { saveState = true }
            launchSingleTop = true
        }
    }
    val telaPedida by pedida.collectAsStateWithLifecycle()
    LaunchedEffect(telaPedida) { telaPedida?.let { navegacao.navigate(it) { launchSingleTop = true }; pedida.value = null } }
    val entrada by navegacao.currentBackStackEntryAsState()
    val barra = remember { ControleDaBarra() }
    val origem = remember { CartaoDeOrigem() }
    val passagem = remember { Passagem() }
    val paleta = LocalPaleta.current
    DisposableEffect(navegacao) {
        val ouvinte = NavController.OnDestinationChangedListener { _, destino, _ -> destino.route?.let { servicos.fluidez.foiPara(it) } }
        navegacao.addOnDestinationChangedListener(ouvinte)
        onDispose { navegacao.removeOnDestinationChangedListener(ouvinte) }
    }
    LaunchedEffect(paleta) { delay(DEPOIS_DE_ABRIR); withContext(Dispatchers.Default) { FigurasDoMapa.de(paleta, contexto) } }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControleDaBarra provides barra, LocalCartaoDeOrigem provides origem, LocalAbrirRiscos provides { abrir(Rota.RISCOS) }) { Telas(navegacao, passagem, inicio, depoisDoAceite, guias, voltar, abrir, abrirMapa) }
        BarraDeAbas(Aba.de(entrada?.destination?.route), passagem, barra, Modifier.align(Alignment.BottomCenter)) { trocarAba(it.rota) }
    }
}

@Composable
private fun Telas(navegacao: NavHostController, passagem: Passagem, inicio: String, depoisDoAceite: String, guias: GuiasDoApp?, voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    Palco(navegacao, inicio, passagem) {
        tela(Rota.APRESENTACAO) {
            TelaApresentacao({ servicos.ajustes.viuApresentacao = true; navegacao.navigate(Rota.ACEITE) { popUpTo(Rota.APRESENTACAO) { inclusive = true } } }, { abrir(Rota.RISCOS) }, { abrir(Rota.SOCORRO) })
        }
        tela(Rota.REVER_APRESENTACAO) { TelaApresentacao(voltar, { abrir(Rota.RISCOS) }) }
        tela(Rota.ACEITE) {
            UsarAceite({
                servicos.ajustes.riscosAceitos = Ajustes.RISCOS
                navegacao.navigate(depoisDoAceite) { popUpTo(Rota.ACEITE) { inclusive = true } }
            }) { abrir(Rota.SOCORRO) }
        }
        tela(Rota.PREPARAR) {
            Preparar {
                navegacao.navigate(Rota.INICIO) { popUpTo(Rota.PREPARAR) { inclusive = true } }
                // Quem acabou de chegar escolhe já o que baixar, enquanto tem internet. Voltar leva ao Início.
                if (servicos.ajustes.viuApresentacao && servicos.armazenamento.permitido()) navegacao.navigate(Rota.KIT)
            }
        }
        aba(Aba.KIT) { Inicio(guias, abrir, abrirMapa) }
        aba(Aba.FERRAMENTAS) { TelaFerramentas { abrir(it.rota) } }

        telasDaBiblioteca(voltar, abrir)
        telasDoFarol(voltar, abrir)
        telasDasPessoas(voltar, abrir, abrirMapa)
        telasDaAutonomia(voltar, abrir)
        telasDoMapa(voltar, abrir, abrirMapa)
        telasDaIa(voltar, abrir)
        telasDeSocorro({ guias }, voltar, abrir, sinal = true) { abrir(rotaDoSoro(it)) }

        tela(Ferramenta.RESPIRACAO.rota) { UsarRespiracao(voltar) }
        tela(Ferramenta.LANTERNA.rota) { UsarLanterna(voltar) }
        tela(Ferramenta.APITO.rota) { UsarApito(voltar) }
        tela(Ferramenta.MORSE.rota) { UsarMorse(voltar) }
        tela(Ferramenta.BUSSOLA.rota) { UsarBussola(voltar) }
        tela(Ferramenta.SOL.rota) { UsarSolELua(voltar) }
        tela(Ferramenta.CEU.rota) { UsarCeu(voltar) }
        tela(Ferramenta.AGUA.rota) { UsarAgua(voltar) { abrir("${Rota.GUIA}/tornar-potavel") } }
        tela(Ferramenta.RAIO.rota) { UsarRaio(voltar) { abrir("${Rota.GUIA}/tempestade-e-raio") } }
        tela(Ferramenta.BAROMETRO.rota) { UsarBarometro(voltar) }
        tela(Ferramenta.PLANTA.rota) { UsarPlanta(voltar, abrir) }
        tela(Ferramenta.NIVEL.rota) { UsarNivel(voltar) }
        tela(Ferramenta.RADIACAO.rota) { UsarRadiacao(voltar) { abrir("${Rota.GUIA}/nuclear") } }
        tela(Ferramenta.CONVERSOR.rota) { TelaConversor(voltar) }
        tela(Ferramenta.PACIENCIA.rota) { UsarPaciencia(voltar) }
        tela(Ferramenta.SUDOKU.rota) { UsarSudoku(voltar) }
        tela(Ferramenta.XADREZ.rota) { UsarXadrez(voltar) }
        tela(Ferramenta.DAMAS.rota) { UsarDamas(voltar) }

        tela(ROTA_DO_TEMA) { entrada ->
            val tema = Tema.entries.first { it.pasta == entrada.arguments?.getString("tema") }
            val doTema = guias?.doTema(tema).orEmpty()
            var aberto by rememberSaveable { mutableStateOf("") }
            val nome = stringResource(tema.nome()); val imprimir = lembrarImprimir()?.let { { it { guias(nome, doTema) } } }
            CapaQueCresce(tema, navegacao) {
                if (telaLarga() && guias != null && doTema.isNotEmpty()) {
                    val guia = doTema.firstOrNull { it.id == aberto } ?: doTema.first()
                    ListaAoLado({ TelaTema(tema, doTema, voltar, guia.id, imprimir) { aberto = it.id } }) { key(guia.id) { GuiaAoLado(guia, guias, abrir, { abrir(rotaDoSoro(it)) }) { aberto = it.id } } }
                } else TelaTema(tema, doTema, voltar, aoImprimir = imprimir) { abrir("${Rota.GUIA}/${it.id}") }
            }
        }
        tela(Ferramenta.FRASES.rota) { UsarFrases(voltar) }
        tela(Ferramenta.FICHA.rota) { UsarFichas(voltar) { id -> abrir("${Rota.FICHA}?id=${id.orEmpty()}") } }
        tela("${Rota.FICHA}?id={id}") { entrada -> UsarFicha(entrada.arguments?.getString("id")?.ifEmpty { null }, voltar) }
        tela(Ferramenta.PLANO.rota) { UsarPlano(voltar, { abrir("${Rota.GUIA}/plano-de-familia") }, contexto::enviarTexto) }
        tela(Ferramenta.MANTIMENTOS.rota) { UsarMantimentos(voltar) { id -> abrir("${Rota.MANTIMENTO}?id=${id.orEmpty()}") } }
        tela("${Rota.MANTIMENTO}?id={id}") { entrada -> UsarMantimento(entrada.arguments?.getString("id")?.ifEmpty { null }, voltar) }
        tela(Ferramenta.NOTAS.rota) {
            val notas by remember { servicos.pessoais.observar(Tipo.NOTA) }.collectAsStateWithLifecycle(null)
            TelaNotas(notas, voltar) { id -> abrir(if (id == null) Rota.NOTA else "${Rota.NOTA}?id=$id") }
        }
        tela("${Rota.NOTA}?id={id}") { entrada -> EditarNota(entrada.arguments?.getString("id"), voltar) }
        tela(Rota.AJUSTES) { Ajustes(voltar, abrirCopia = { abrir(Rota.COPIAR) }, abrirVelocidade = { abrir(Rota.VELOCIDADE) }, abrirCreditos = { abrir(Rota.CREDITOS) }, abrirVoz = { abrir(Rota.VOZ) }, abrirPrivacidade = { abrir(Rota.PRIVACIDADE) }, abrirRiscos = { abrir(Rota.RISCOS) }, abrirApresentacao = { abrir(Rota.REVER_APRESENTACAO) }) }
        tela(Rota.CREDITOS) { UsarCreditos(voltar) }
        tela(Rota.VOZ) { UsarVoz(voltar) }
        tela(Rota.PRIVACIDADE) { UsarPrivacidade(voltar) }
        tela(Rota.RISCOS) { UsarRiscos(voltar) }
        tela(Rota.COPIAR) { Copiar(voltar) }
        tela(Rota.VELOCIDADE) { Velocidade(voltar, abrirIa = { abrir(Rota.MODELOS) }) }
    }
}

private const val LUGARES_NO_INICIO = 5

/** Sem o aviso, a tarefa em andamento só aparece com o app aberto: a permissão é pedida na hora do uso, e negar não impede nada. */
@Composable
fun lembrarPedidoDeAvisos(): () -> Unit {
    val contexto = LocalContext.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return { if (!Avisos.permitidos(contexto)) pedir.launch(Avisos.PERMISSAO) }
}

/** Abre a tela do sistema que libera a pasta e reavalia tudo na volta. */
@Composable
private fun lembrarPedidoDaPasta(): () -> Unit {
    val contexto = LocalContext.current
    val escopo = contexto.servicos.escopo
    val reavaliar: () -> Unit = { escopo.launch { contexto.servicos.armazenamento.reavaliar() } }
    val tela = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { reavaliar() }
    val janela = LocalActivity.current
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { liberada ->
        // Negada uma vez, a pessoa segue sem ela. Negada de vez, o Android nem pergunta mais: só a tela do app nas configurações resolve.
        if (liberada) reavaliar() else if (janela?.shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE) == false) tela.launch(contexto.telaDoApp())
    }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Alguns aparelhos não têm a tela direta; a segunda é a lista geral.
            Armazenamento.telasDePermissao(contexto).any { runCatching { tela.launch(it) }.isSuccess }
        } else {
            permissao.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

@Composable
private fun Preparar(aoContinuar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    var pasta by remember { mutableStateOf(servicos.armazenamento.permitido()) }
    var instalacao by remember { mutableStateOf(contexto.podeInstalar()) }
    LifecycleResumeEffect(Unit) {
        val liberouAgora = !pasta && servicos.armazenamento.permitido()
        pasta = servicos.armazenamento.permitido()
        instalacao = contexto.podeInstalar()
        if (liberouAgora) servicos.escopo.launch { servicos.armazenamento.reavaliar() }
        onPauseOrDispose { }
    }
    val pedirPasta = lembrarPedidoDaPasta()
    TelaPreparar(
        pastaLiberada = pasta,
        instalacaoLiberada = instalacao,
        aoLiberarPasta = pedirPasta,
        aoLiberarInstalacao = { contexto.abrir(contexto.telaDeInstalacao()) },
        aoContinuar = {
            servicos.ajustes.dispensouPasta = !pasta
            servicos.ajustes.dispensouInstalacao = !instalacao
            aoContinuar()
        },
    )
}

@Composable
private fun Inicio(guias: GuiasDoApp?, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val abertura by servicos.copiaPessoal.abertura.collectAsStateWithLifecycle()
    val atualizacao by servicos.atualizador.estado.collectAsStateWithLifecycle()
    var novidades by remember {
        val vista = servicos.ajustes.versaoVista
        if (vista == 0L) servicos.ajustes.versaoVista = BuildConfig.VERSION_CODE.toLong()
        mutableStateOf(if (vista in 1 until BuildConfig.VERSION_CODE) contexto.novidades() else emptyList())
    }
    var haCopia by remember { mutableStateOf(false) }
    LaunchedEffect(pasta?.pasta, abertura) { if (pasta != null) haCopia = servicos.copiaPessoal.haCopiaParaAbrir() }
    var quemFez by remember { mutableStateOf(!servicos.ajustes.fechouQuemFez) }
    val pane by servicos.pane.estado.collectAsStateWithLifecycle()
    val preparacao = lembrarPreparacao()
    val pedirPasta = lembrarPedidoDaPasta()
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val lidos by servicos.documentos.lidos.collectAsStateWithLifecycle()
    val mapas by servicos.mapas.naPasta.collectAsStateWithLifecycle()
    val avisosDoDownload = lembrarPedidoDeAvisos()
    TelaInicio(
        DadosInicio(
            versao = BuildConfig.VERSION_NAME,
            pasta = pasta?.let { ResumoPasta(it.pastaUnica, it.tamanhoTotal, it.porTipo, it.problemas) },
            atualizacao = atualizacao,
            guias = guias,
            novidades = novidades,
            haCopia = haCopia,
            senhaErrada = abertura == CopiaPessoal.Abertura.SENHA_ERRADA,
            abrindoCopia = abertura == CopiaPessoal.Abertura.ABRINDO,
            pane = pane,
            quemFez = quemFez && novidades.isEmpty(),
            prontidao = remember(preparacao) { preparacao?.nota() },
            oQueHa = listOf(acervo, lidos, mapas),
            salvos = remember(guias) { servicos.ajustes.guiasSalvos.mapNotNull { guias?.guia(it) } },
        ),
        AcoesInicio(
            socorro = { abrir(Rota.SOCORRO) },
            abrirGuia = { abrir("${Rota.GUIA}/${it.id}") },
            abrirTema = { abrir("${Rota.TEMA}/${it.pasta}") },
            abrirFerramenta = { abrir(it.rota) },
            ativarPasta = pedirPasta,
            atualizar = { contexto.atualizarAgora(avisosDoDownload) },
            fecharNovidades = {
                servicos.ajustes.versaoVista = BuildConfig.VERSION_CODE.toLong()
                novidades = emptyList()
            },
            seguir = contexto::seguirQuemFez,
            fecharQuemFez = { servicos.ajustes.fechouQuemFez = true; quemFez = false },
            restaurar = { servicos.copiaPessoal.abrirCopia(it, servicos.escopo) },
            dispensarCopia = {
                haCopia = false
                servicos.escopo.launch { servicos.copiaPessoal.dispensar() }
            },
            abrirAjustes = { abrir(Rota.AJUSTES) },
            desligarPane = servicos.pane::desligar,
            dispensarPane = servicos.pane::dispensar,
            verEspaco = { abrir(Rota.ESPACO) },
            procurarLivros = { consulta -> servicos.biblioteca.procurar(consulta).also { if (it.isNotEmpty()) ligarLeitor(contexto) } },
            procurarDocumentos = { servicos.documentos.procurar(it) },
            procurarCodigo = { servicos.biblioteca.procurarCodigo(it) },
            abrirDocumento = { abrir(rotaDoArquivo(it.caminho, lugar = it.pagina + 1)) },
            abrirCodigo = { projeto, arquivo -> abrir(rotaDoArquivo(projeto.caminho, arquivo)) },
            abrirArtigo = { livro, pagina -> abrir(rotaDaPagina(livro.caminho, pagina)) },
            abrirLivro = { abrir(rotaDoLivro(it.caminho)) },
            procurarLugares = { servicos.lugares.procurar(it, null, LUGARES_NO_INICIO) },
            abrirLugar = { servicos.mesaDoMapa.mostrar(it); abrirMapa() },
        ),
    )
}

@Composable
private fun EditarNota(id: String?, voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val notas by remember { servicos.pessoais.observar(Tipo.NOTA) }.collectAsStateWithLifecycle(null)
    val inicial = if (id == null) "" else notas?.firstOrNull { it.id == id }?.valor?.texto ?: return
    TelaNota(
        inicial = inicial,
        nova = id == null,
        aoVoltar = voltar,
        aoSalvar = { texto -> servicos.escopo.launch { servicos.pessoais.gravar(Tipo.NOTA, Nota(texto), id) }; voltar() },
        aoApagar = { servicos.escopo.launch { servicos.pessoais.apagar(id!!) }; voltar() },
    )
}

@Composable
private fun Ajustes(voltar: () -> Unit, abrirCopia: () -> Unit, abrirVoz: () -> Unit, abrirVelocidade: () -> Unit, abrirCreditos: () -> Unit, abrirPrivacidade: () -> Unit, abrirRiscos: () -> Unit, abrirApresentacao: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val sozinho by servicos.ajustes.atualizarSozinho.collectAsStateWithLifecycle()
    val atualizacao by servicos.atualizador.estado.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val aparencia by servicos.ajustes.aparencia.collectAsStateWithLifecycle()
    val copiaLigada by servicos.copiaPessoal.ligada.collectAsStateWithLifecycle()
    var avisos by remember { mutableStateOf(Avisos.permitidos(contexto)) }
    var copiaFeitaEm by remember { mutableLongStateOf(servicos.ajustes.copiaFeitaEm) }
    LifecycleResumeEffect(Unit) {
        avisos = Avisos.permitidos(contexto)
        servicos.escopo.launch { servicos.armazenamento.medir() }
        onPauseOrDispose { }
    }
    val pedirAvisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        avisos = Avisos.permitidos(contexto)
        if (!avisos) contexto.abrir(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName))
    }
    val avisosDoDownload = lembrarPedidoDeAvisos()
    val removido = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Se a pessoa cancelar a desinstalação, o app volta a ter uma pasta vazia e segue funcionando.
        servicos.escopo.launch { servicos.armazenamento.reavaliar() }
    }
    val escopo = rememberCoroutineScope()
    TelaAjustes(
        DadosAjustes(
            versao = BuildConfig.VERSION_NAME,
            atualizarSozinho = sozinho,
            atualizacao = atualizacao,
            avisosLigados = avisos,
            copiaLigada = copiaLigada,
            copiaFeitaEm = copiaFeitaEm.takeIf { it > 0 }?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) },
            caminhoPasta = pasta?.pasta?.arquivos?.raiz?.path.orEmpty(),
            tamanhoPasta = pasta?.tamanhoTotal ?: 0,
            pastaUnica = pasta?.pastaUnica == true,
            aparencia = aparencia,
        ),
        AcoesAjustes(
            voltar = voltar,
            mudarAtualizarSozinho = servicos.atualizador::mudarAutomatica,
            procurar = { servicos.atualizador.pedir(naTela = false); avisosDoDownload() },
            atualizar = { contexto.atualizarAgora(avisosDoDownload) },
            ligarAvisos = { pedirAvisos.launch(Avisos.PERMISSAO) },
            definirSenha = { senha ->
                // No escopo do app: sair da tela no meio não pode deixar a pessoa sem a cópia que ela pediu.
                servicos.escopo.launch {
                    servicos.copiaPessoal.definirSenha(senha)
                    copiaFeitaEm = servicos.ajustes.copiaFeitaEm
                }
            },
            copiarTudo = abrirCopia,
            removerTudo = {
                escopo.launch {
                    servicos.armazenamento.removerTudo()
                    @Suppress("DEPRECATION")
                    removido.launch(Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:${contexto.packageName}".toUri()).putExtra(Intent.EXTRA_RETURN_RESULT, true))
                }
            },
            mudarAparencia = servicos.ajustes::mudarAparencia,
            porBloco = if (AcessoRapido.podePedirBloco()) { bloco -> AcessoRapido.pedirBloco(contexto, bloco) } else null,
            porWidget = if (AcessoRapido.podePedirWidget(contexto)) { { AcessoRapido.pedirWidget(contexto) } } else null,
            abrirBateria = { contexto.abrir(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
            velocidade = abrirVelocidade,
            voz = abrirVoz,
            creditos = abrirCreditos,
            privacidade = abrirPrivacidade,
            riscos = abrirRiscos,
            apresentacao = abrirApresentacao,
            seguir = contexto::seguirQuemFez,
        ),
    )
}

@Composable
private fun Copiar(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val estado by CopiarTudo.estado.collectAsStateWithLifecycle()
    var discos by remember { mutableStateOf(CopiarTudo.discos(contexto)) }
    LifecycleResumeEffect(Unit) {
        discos = CopiarTudo.discos(contexto)
        onPauseOrDispose { }
    }
    TelaCopiar(
        discos, estado, voltar,
        aoProcurar = { discos = CopiarTudo.discos(contexto) },
        aoCopiar = { CopiarTudo.iniciar(contexto, it) },
        aoCancelar = { CopiarTudo.cancelar(contexto) },
    )
}

@Composable
private fun Velocidade(voltar: () -> Unit, abrirIa: () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var estado by remember { mutableStateOf<EstadoVelocidade>(EstadoVelocidade.Parado) }
    TelaVelocidade(
        estado, voltar,
        aoComecar = {
            escopo.launch {
                estado = try {
                    val resultado = TesteVelocidade(contexto.applicationContext, contexto.servicos.armazenamento).executar { estado = EstadoVelocidade.Medindo(it) }
                    EstadoVelocidade.Pronto(resultado.texto(contexto.servicos.fluidez.texto()))
                } catch (erro: IOException) {
                    EstadoVelocidade.Falhou(erro.message.orEmpty())
                }
            }
        },
        aoEnviar = { texto ->
            contexto.enviarTexto(texto)
        },
        aoVerIa = abrirIa,
    )
}

/** Abre a lista de apps do Android para a pessoa escolher por onde mandar. */
fun Context.enviarTexto(texto: String) = abrir(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), null))

private fun Context.podeInstalar() = packageManager.canRequestPackageInstalls()

private fun Context.telaDeInstalacao() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())

fun Context.telaDoApp() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())

/** Tela do sistema que não existe neste aparelho não pode derrubar o app. */
private fun Context.seguirQuemFez() = abrir(Intent(Intent.ACTION_VIEW, ENDERECO_DO_PERFIL.toUri()))

fun Context.abrir(tela: Intent) {
    try {
        startActivity(tela)
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(telaDoApp()) }
    }
}

private fun Context.atualizarAgora(pedirAvisos: () -> Unit) {
    if (!podeInstalar()) abrir(telaDeInstalacao())
    // Versão já baixada entra mesmo sem internet.
    else if (servicos.atualizador.estado.value is EstadoAtualizacao.Pronta) servicos.escopo.launch { servicos.atualizador.instalarBaixada(pedida = true) }
    else { servicos.atualizador.pedir(naTela = true); pedirAvisos() }
}
