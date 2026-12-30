package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.atualizacao.PRIMEIRAS_NOVIDADES
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.biblioteca.AchadoNoDocumento
import io.github.victorchavespc.bornal.biblioteca.AchadosNoLivro
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Prontidao
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

data class ResumoPasta(val unica: Boolean, val tamanho: Long, val porTipo: Map<TipoItem, Long>, val problemas: Int) {
    val emOrdem get() = unica && problemas == 0
}

data class DadosInicio(
    val versao: String,
    val pasta: ResumoPasta?,
    val atualizacao: EstadoAtualizacao,
    val guias: GuiasDoApp?,
    /** Preenchido só na primeira abertura depois de uma atualização. */
    val novidades: List<String> = emptyList(),
    val haCopia: Boolean = false,
    val senhaErrada: Boolean = false,
    val abrindoCopia: Boolean = false,
    val pane: ModoPane.Estado = ModoPane.Estado(),
    /** Nula enquanto o kit ainda está sendo olhado. */
    val prontidao: Prontidao? = null,
    /** Muda quando livro, documento, código ou mapa entra ou sai: a busca que está na tela se refaz. */
    val oQueHa: Any? = null,
    val salvos: List<Guia> = emptyList(),
    /** Até a pessoa fechar, e nunca junto com as novidades: um recado por vez. */
    val quemFez: Boolean = false,
)

data class AcoesInicio(
    val socorro: () -> Unit = {},
    val abrirGuia: (Guia) -> Unit = {},
    val abrirTema: (Tema) -> Unit = {},
    val abrirFerramenta: (Ferramenta) -> Unit = {},
    val ativarPasta: () -> Unit = {},
    val atualizar: () -> Unit = {},
    val fecharNovidades: () -> Unit = {},
    val seguir: () -> Unit = {},
    val fecharQuemFez: () -> Unit = {},
    val restaurar: (String) -> Unit = {},
    val dispensarCopia: () -> Unit = {},
    val abrirAjustes: () -> Unit = {},
    val desligarPane: () -> Unit = {},
    val dispensarPane: () -> Unit = {},
    val verEspaco: () -> Unit = {},
    val procurarLivros: suspend (String) -> List<AchadosNoLivro> = { emptyList() },
    val procurarDocumentos: suspend (String) -> List<AchadoNoDocumento> = { emptyList() },
    val procurarCodigo: suspend (String) -> List<AchadosNoLivro> = { emptyList() },
    val abrirArtigo: (Livro, String) -> Unit = { _, _ -> },
    val abrirDocumento: (AchadoNoDocumento) -> Unit = {},
    val abrirCodigo: (Livro, String) -> Unit = { _, _ -> },
    val abrirLivro: (Livro) -> Unit = {},
    val procurarLugares: suspend (String) -> List<LugarNoMapa> = { emptyList() },
    val abrirLugar: (LugarNoMapa) -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaInicio(dados: DadosInicio, acoes: AcoesInicio) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var noCampo by remember { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    val rolagem = rememberScrollState()
    val procurando = noCampo || consulta.isNotEmpty()
    BackHandler(enabled = procurando) { consulta = ""; foco.clearFocus() }
    // Teclado recolhido sem nada escrito: a busca acabou, e a paisagem volta.
    val teclado = WindowInsets.isImeVisible
    LaunchedEffect(teclado) { if (!teclado && consulta.isEmpty()) foco.clearFocus() }
    LaunchedEffect(procurando) { if (procurando) rolagem.animateScrollTo(0) }
    // Fechado o cartão de novidades, que é comprido, a pessoa volta ao alto. Sem isso ela cairia no fim da lista.
    val comNovidades = dados.novidades.isNotEmpty(); val tinha = remember { booleanArrayOf(comNovidades) }
    LaunchedEffect(comNovidades) { if (tinha[0] && !comNovidades) rolagem.animateScrollTo(0, tween(FECHANDO, easing = DESLIZAR)); tinha[0] = comNovidades }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxSize().veuNoAlto(MaterialTheme.colorScheme.background) { rolagem.value.toFloat() }.imePadding().verticalScroll(rolagem), horizontalAlignment = Alignment.CenterHorizontally) {
            Paisagem(procurando, acoes.abrirAjustes) { rolagem.value.toFloat() }
            Column(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(start = LocalEspacoDoTrilho.current)
                    .widthIn(max = if (telaDeTablet()) LARGURA_LARGA else LARGURA_MAXIMA).fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                // No tablet, o que é de agora fica à esquerda, e os guias, ou o que a busca achou, à direita.
                EmDuas({
                    BotaoGrandeDeSocorro(procurando, acoes.socorro)
                    CampoDeBusca(consulta, stringResource(R.string.busca_dica), Modifier.onFocusChanged { noCampo = it.isFocused }) { consulta = it }
                    if (consulta.isBlank()) Kit(dados, acoes)
                }, {
                    if (consulta.isNotBlank()) Resultados(consulta, dados.guias, dados.oQueHa, acoes) else OsGuias(dados, acoes)
                }, parteDaPrimeira = 0.46f, entre = ENTRE_CARTOES)
            }
            FimDaTela(semRodape = true)
        }
    }
}

/** A hora e a bateria continuam legíveis quando um cartão passa por trás delas. No alto da rolagem, o céu vai até a beira. */
@Composable
private fun Modifier.veuNoAlto(fundo: Color, rolado: () -> Float): Modifier {
    val faixa = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return drawWithCache {
        val alto = faixa.toPx() * 1.5f
        val veu = Brush.verticalGradient(0f to fundo, 0.6f to fundo.copy(alpha = 0.92f), 1f to fundo.copy(alpha = 0f), endY = alto)
        onDrawWithContent { drawContent(); val parte = ((rolado() - 40.dp.toPx()) / 60.dp.toPx()).coerceIn(0f, 1f); if (parte > 0f && alto > 0f) drawRect(veu, Offset.Zero, Size(size.width, alto), alpha = parte) }
    }
}

/** O alto do Início: o nome do app no céu do sertão. Durante a busca, só o nome, para sobrar tela. */
@Composable
private fun Paisagem(recolhida: Boolean, aoAjustes: () -> Unit, rolado: () -> Float) {
    val altura = animateDpAsState(if (recolhida) 68.dp else 172.dp, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "paisagem")
    val aparece by remember { derivedStateOf { altura.value > 72.dp } }
    val alto = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // A altura é lida só na hora de medir: recolher a paisagem não refaz o que está nela.
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).layout { peca, limites ->
        val agora = (alto + altura.value.coerceAtLeast(60.dp)).roundToPx()
        peca.measure(limites.copy(minHeight = agora, maxHeight = agora)).run { layout(width, agora) { place(0, 0) } }
    }) {
        if (aparece) Cena(alto + 172.dp, Modifier.graphicsLayer { alpha = ((altura.value - 72.dp) / 60.dp).coerceIn(0f, 1f) }, rolado)
        Row(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).fillMaxWidth().padding(start = LocalEspacoDoTrilho.current + 18.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.app_nome), Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            EtiquetaBeta(Modifier.padding(start = 10.dp))
            Spacer(Modifier.weight(1f))
            BotaoRedondo(R.drawable.ic_ajustes, stringResource(R.string.ajustes_titulo), aoTocar = aoAjustes)
        }
    }
}

@Composable
private fun BotaoGrandeDeSocorro(compacto: Boolean, aoTocar: () -> Unit) {
    val cores = LocalCorDeSocorro.current
    Button(
        aoTocar, FORMA_DO_SOCORRO, Modifier.fillMaxWidth().heightIn(min = if (compacto) 60.dp else 104.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        colors = ButtonDefaults.buttonColors(cores.fundo, cores.frente), contentPadding = PaddingValues(horizontal = 22.dp, vertical = if (compacto) 8.dp else 14.dp),
    ) {
        Icon(painterResource(R.drawable.ic_socorro), null, Modifier.size(if (compacto) 30.dp else 52.dp))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text(stringResource(R.string.socorro_titulo), style = if (compacto) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall)
            if (!compacto) Text(stringResource(R.string.socorro_explica), style = MaterialTheme.typography.bodyLarge)
        }
        if (!compacto) Icon(painterResource(R.drawable.ic_abrir), null, Modifier.size(30.dp))
    }
}

private val FORMA_DO_SOCORRO = ButtonShapes(RoundedCornerShape(30.dp), RoundedCornerShape(16.dp))

@Composable
private fun Resultados(consulta: String, guias: GuiasDoApp?, oQueHa: Any?, acoes: AcoesInicio) {
    val nomes = Ferramenta.entries.associateWith { stringResource(it.titulo) + " " + stringResource(it.palavras) }
    val achados = remember(consulta, guias) { guias?.procurar(consulta).orEmpty() }
    val ferramentas = remember(consulta, nomes) { Ferramenta.procurar(consulta, nomes) }
    // Primeiros socorros sempre no topo; depois as ferramentas; depois os outros guias.
    val (urgentes, outros) = achados.partition { it.tema == Tema.PRIMEIROS_SOCORROS }
    if (achados.isNotEmpty() || ferramentas.isNotEmpty()) Grupo {
        urgentes.forEach { LinhaDeGuia(it) { acoes.abrirGuia(it) } }
        ferramentas.forEach { Linha(stringResource(it.titulo), stringResource(R.string.ferramenta), it.icone) { acoes.abrirFerramenta(it) } }
        outros.forEach { LinhaDeGuia(it) { acoes.abrirGuia(it) } }
    }
    // Os livros demoram um pouco mais: entram embaixo quando ficam prontos, sem mexer no que já está na tela.
    var naBiblioteca by remember(consulta) { mutableStateOf<AchadosNaBiblioteca?>(null) }
    LaunchedEffect(consulta, oQueHa) {
        delay(ESPERA_DA_DIGITACAO)
        naBiblioteca = coroutineScope {
            val livros = async { acoes.procurarLivros(consulta) }
            val documentos = async { acoes.procurarDocumentos(consulta) }
            val codigo = async { acoes.procurarCodigo(consulta) }
            val lugares = async { acoes.procurarLugares(consulta) }
            AchadosNaBiblioteca(livros.await(), documentos.await(), codigo.await(), lugares.await())
        }
    }
    val lugares = naBiblioteca?.lugares.orEmpty()
    if (lugares.isNotEmpty()) { Parte(stringResource(R.string.busca_no_mapa)); Grupo { lugares.forEach { lugar -> LinhaDeLugar(lugar, null) { acoes.abrirLugar(lugar) } } } }
    val documentos = naBiblioteca?.documentos.orEmpty()
    if (documentos.isNotEmpty()) {
        Parte(stringResource(R.string.biblioteca_documentos))
        Grupo { documentos.forEach { achado -> Linha(achado.nome, achado.trecho.ifEmpty { null }, R.drawable.ic_documento) { acoes.abrirDocumento(achado) } } }
    }
    naBiblioteca?.livros?.forEach { (livro, resultados) ->
        Parte(livro.nome)
        Grupo { resultados.forEach { achado -> Linha(achado.titulo, icone = R.drawable.ic_biblioteca) { acoes.abrirArtigo(livro, achado.caminho) } } }
        BotaoLeve(stringResource(R.string.livro_ver_mais, livro.nome)) { acoes.abrirLivro(livro) }
    }
    naBiblioteca?.codigo?.forEach { (projeto, resultados) ->
        Parte(projeto.nome)
        Grupo { resultados.forEach { achado -> Linha(achado.titulo, icone = R.drawable.ic_codigo) { acoes.abrirCodigo(projeto, achado.caminho) } } }
    }
    if (guias != null && achados.isEmpty() && ferramentas.isEmpty() && naBiblioteca?.vazia == true) Text(stringResource(R.string.busca_nada), style = MaterialTheme.typography.bodyLarge)
}

private class AchadosNaBiblioteca(val livros: List<AchadosNoLivro>, val documentos: List<AchadoNoDocumento>, val codigo: List<AchadosNoLivro>, val lugares: List<LugarNoMapa>) {
    val vazia get() = livros.isEmpty() && lugares.isEmpty() && documentos.isEmpty() && codigo.isEmpty()
}

@Composable
private fun Kit(dados: DadosInicio, acoes: AcoesInicio) {
    CartaoDaPane(dados.pane, acoes)
    // O vão até o próximo cartão faz parte do que recolhe: sem isso, a lista daria um pulinho no fim.
    Column {
        val guardadas = remember { arrayOf(dados.novidades) }
        if (dados.novidades.isNotEmpty()) guardadas[0] = dados.novidades
        AnimatedVisibility(dados.novidades.isNotEmpty(), exit = shrinkVertically(tween(FECHANDO, easing = DESLIZAR), Alignment.Top) + fadeOut(tween(FECHANDO / 2))) {
            Box(Modifier.padding(bottom = ENTRE_CARTOES)) { CartaoDeNovidades(dados.versao, guardadas[0], acoes.fecharNovidades) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(ENTRE_CARTOES)) { RestoDoKit(dados, acoes) }
    }
}

private val ENTRE_CARTOES = 14.dp

/** Milissegundos que o cartão de novidades leva para recolher. */
private const val FECHANDO = 420

@Composable
private fun RestoDoKit(dados: DadosInicio, acoes: AcoesInicio) {
    if (dados.haCopia) CartaoRestaurar(dados.senhaErrada, dados.abrindoCopia, acoes)
    if (dados.pasta != null && !dados.pasta.emOrdem) CartaoPasta(dados.pasta, acoes)
    // Em dia ou sem internet não é notícia: só aparece aqui o que pede atenção.
    when (dados.atualizacao) {
        is EstadoAtualizacao.Baixando, is EstadoAtualizacao.Pronta, is EstadoAtualizacao.Instalando, is EstadoAtualizacao.Falhou ->
            Cartao(stringResource(R.string.ajustes_atualizacao), if (dados.atualizacao is EstadoAtualizacao.Falhou) Tom.ERRO else Tom.NEUTRO) {
                SituacaoAtualizacao(dados.atualizacao, acoes.atualizar)
            }
        else -> Unit
    }
    Atalhos(acoes.abrirFerramenta)
    dados.prontidao?.let { CartaoDaProntidao(it) { acoes.abrirFerramenta(Ferramenta.GUARDIAO) } }
    if (dados.quemFez) CartaoDeQuemFez(acoes.seguir, acoes.fecharQuemFez)
    // Com duas colunas, a pasta em ordem fica desta, que sobra; numa só, vai para o fim, depois dos guias.
    if (cabemDuas() && dados.pasta?.emOrdem == true) CartaoPasta(dados.pasta, acoes)
}

@Composable
private fun OsGuias(dados: DadosInicio, acoes: AcoesInicio) {
    if (dados.salvos.isNotEmpty()) {
        Parte(stringResource(R.string.inicio_salvos))
        Grupo { dados.salvos.forEach { guia -> LinhaDeGuia(guia) { acoes.abrirGuia(guia) } } }
    }
    Parte(stringResource(R.string.inicio_guias))
    Folhetos(dados.guias, acoes.abrirTema)
    if (!cabemDuas() && dados.pasta?.emOrdem == true) CartaoPasta(dados.pasta, acoes)
}

/** Só as primeiras: quem abriu o app por outro motivo não precisa rolar por cima de todas. */
@Composable
private fun CartaoDeNovidades(versao: String, novidades: List<String>, aoFechar: () -> Unit) = Cartao(stringResource(R.string.inicio_novidades, versao), Tom.AVISO) {
    var todas by rememberSaveable { mutableStateOf(novidades.size <= PRIMEIRAS_NOVIDADES + 1) }
    Column(Modifier.acomoda(), verticalArrangement = Arrangement.spacedBy(10.dp)) { (if (todas) novidades else novidades.take(PRIMEIRAS_NOVIDADES)).forEach { Marcado(it) } }
    LadoALado(
        if (todas) null else ({ BotaoContorno(stringResource(R.string.inicio_novidades_mais, novidades.size - PRIMEIRAS_NOVIDADES)) { todas = true } }),
        { BotaoContorno(stringResource(R.string.fechar), aoTocar = aoFechar) },
    )
}


@Composable
private fun CartaoDaPane(pane: ModoPane.Estado, acoes: AcoesInicio) {
    when {
        pane.voltou -> CartaoVoltou(acoes.desligarPane, acoes.dispensarPane)
        pane.ligado -> Linha(stringResource(R.string.pane_ligado), stringResource(R.string.pane_ver_passos), R.drawable.ic_pane) { acoes.abrirFerramenta(Ferramenta.PANE) }
        pane.oferecer -> Cartao(stringResource(R.string.pane_oferta), Tom.AVISO) {
            Text(stringResource(R.string.pane_oferta_texto))
            BotaoCheio(stringResource(R.string.pane_titulo)) { acoes.abrirFerramenta(Ferramenta.PANE) }
            BotaoContorno(stringResource(R.string.pane_agora_nao), aoTocar = acoes.dispensarPane)
        }
    }
}

/** A nota do Guardião, contada em pontos de costura, e o primeiro conserto a fazer. */
@Composable
private fun CartaoDaProntidao(prontidao: Prontidao, aoTocar: () -> Unit) = Surface(
    onClick = aoTocar, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth(),
) {
    Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AroDeCostura(prontidao.nota / 100f, 68.dp) { Icon(painterResource(R.drawable.ic_guardiao), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(R.string.guardiao_linha, prontidao.nota), style = MaterialTheme.typography.titleLarge)
            Text(
                prontidao.falta.firstOrNull()?.let { stringResource(R.string.guardiao_linha_falta, stringResource(it.preparo.titulo()).lowercase()) } ?: stringResource(R.string.guardiao_linha_pronta),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(painterResource(R.drawable.ic_abrir), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

/** Uma linha só; com letra grande, três por linha, para não quebrar palavra. */
@Composable
private fun Atalhos(aoAbrir: (Ferramenta) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val cores = MaterialTheme.colorScheme
    val porLinha = if (LocalDensity.current.fontScale > 1.15f) 3 else Ferramenta.ATALHOS.size
    Ferramenta.ATALHOS.chunked(porLinha).forEach { linha ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            linha.forEach { ferramenta ->
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { aoAbrir(ferramenta) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(58.dp).background(cores.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(ferramenta.icone), null, Modifier.size(28.dp), tint = cores.secondary)
                    }
                    Text(stringResource(ferramenta.curto ?: ferramenta.titulo), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
            repeat(porLinha - linha.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Vida em risco primeiro: com socorro por perto e sem socorro nenhum. */
internal val NA_FRENTE = setOf(Tema.PRIMEIROS_SOCORROS, Tema.SEM_SOCORRO)

/** Os assuntos como folhetos na banca: dois na frente, os outros de dois em dois. */
@Composable
private fun Folhetos(guias: GuiasDoApp?, aoAbrir: (Tema) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val umPorLinha = LocalDensity.current.fontScale > 1.3f
    NA_FRENTE.forEach { tema -> CapaLarga(tema, guias?.doTema(tema)?.size) { aoAbrir(tema) } }
    val outros = Tema.entries - NA_FRENTE
    if (umPorLinha) outros.forEach { tema -> CapaLarga(tema, guias?.doTema(tema)?.size) { aoAbrir(tema) } }
    else outros.chunked(2).forEach { par ->
        // Número ímpar de assuntos: o último ocupa a linha, deitado, sem deixar buraco.
        if (par.size == 1) par.single().let { tema -> CapaLarga(tema, guias?.doTema(tema)?.size) { aoAbrir(tema) } }
        else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            par.forEach { tema -> Capa(tema, guias?.doTema(tema)?.size, Modifier.weight(1f).fillMaxHeight()) { aoAbrir(tema) } }
        }
    }
}

@Composable
private fun quantos(numero: Int?): String = numero?.let { pluralStringResource(R.plurals.guias_quantos, it, it) }.orEmpty()

@Composable
private fun CapaLarga(tema: Tema, numero: Int?, aoTocar: () -> Unit) {
    val cores = tema.papel.cores
    val cartao = lembrarCartao(tema)
    Surface(onClick = { cartao.tocado(); aoTocar() }, shape = MaterialTheme.shapes.large, color = cores.papel, contentColor = cores.texto, modifier = Modifier.fillMaxWidth().then(cartao.papel)) {
        Row(Modifier.heightIn(min = 108.dp).padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(tema.nome()), style = MaterialTheme.typography.headlineSmall)
                Text(quantos(numero), style = MaterialTheme.typography.titleSmall, color = cores.tinta)
            }
            Gravura(tema.gravura(), cores.tinta, 88.dp, cartao.gravura)
        }
    }
}

@Composable
private fun Capa(tema: Tema, numero: Int?, modifier: Modifier, aoTocar: () -> Unit) {
    val cores = tema.papel.cores
    val cartao = lembrarCartao(tema)
    Surface(onClick = { cartao.tocado(); aoTocar() }, shape = MaterialTheme.shapes.large, color = cores.papel, contentColor = cores.texto, modifier = modifier.then(cartao.papel)) {
        Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.padding(end = 4.dp)) {
                Text(stringResource(tema.nome()), style = MaterialTheme.typography.titleLarge)
                Text(quantos(numero), style = MaterialTheme.typography.titleSmall, color = cores.tinta)
            }
            Gravura(tema.gravura(), cores.tinta, 76.dp, Modifier.align(Alignment.End).then(cartao.gravura))
        }
    }
}

@Composable
private fun CartaoPasta(pasta: ResumoPasta, acoes: AcoesInicio) {
    val contexto = LocalContext.current
    if (!pasta.unica) Cartao(stringResource(R.string.inicio_pasta_desativada), Tom.ERRO) {
        Text(stringResource(R.string.inicio_pasta_desativada_texto))
        BotaoCheio(stringResource(R.string.inicio_ativar), aoTocar = acoes.ativarPasta)
    } else Cartao(stringResource(R.string.inicio_pasta), if (pasta.problemas > 0) Tom.ERRO else Tom.NEUTRO) {
        Text(
            if (pasta.problemas > 0) pluralStringResource(R.plurals.inicio_pasta_problemas, pasta.problemas, pasta.problemas)
            else stringResource(R.string.inicio_pasta_ok, contexto.tamanhoLegivel(pasta.tamanho)),
        )
        Ocupado(pasta.porTipo)
        BotaoContorno(stringResource(R.string.espaco_titulo), aoTocar = acoes.verEspaco)
    }
}

/** Quanto cada tipo de arquivo ocupa: uma fita com a cor de cada um e, embaixo, os nomes. */
@Composable
fun Ocupado(porTipo: Map<TipoItem, Long>) {
    val contexto = LocalContext.current
    val tipos = porTipo.filterValues { it > 0 }.toList().sortedByDescending { it.second }
    val total = tipos.sumOf { it.second }.coerceAtLeast(1)
    val cores = tipos.map { it.first.papel.cores.tinta }
    Spacer(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).drawBehind {
        val fresta = 3.dp.toPx(); val menor = 6.dp.toPx()
        val sobra = size.width - fresta * (tipos.size - 1) - menor * tipos.size
        var x = 0f
        tipos.forEachIndexed { i, (_, tamanho) -> val largura = menor + sobra * tamanho / total; drawRect(cores[i], Offset(x, 0f), Size(largura, size.height)); x += largura + fresta }
    })
    tipos.forEachIndexed { i, (tipo, tamanho) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(cores[i], CircleShape))
            Text(stringResource(tipo.nome()), Modifier.weight(1f).padding(start = 10.dp))
            Text(contexto.tamanhoLegivel(tamanho), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun CartaoRestaurar(senhaErrada: Boolean, abrindo: Boolean, acoes: AcoesInicio) {
    var senha by remember { mutableStateOf("") }
    Cartao(stringResource(R.string.restaurar_titulo), Tom.AVISO) {
        Text(stringResource(R.string.restaurar_texto))
        CampoSenha(senha, stringResource(R.string.senha), if (senhaErrada) stringResource(R.string.restaurar_errada) else null) { senha = it }
        BotaoCheio(stringResource(if (abrindo) R.string.restaurar_abrindo else R.string.restaurar_botao), habilitado = senha.isNotEmpty() && !abrindo) { acoes.restaurar(senha) }
        if (!abrindo) PeDoCartao { BotaoLeve(stringResource(R.string.agora_nao), aoTocar = acoes.dispensarCopia) }
    }
}

/** Situação da atualização, usada em Início e em Ajustes. */
@Composable
fun SituacaoAtualizacao(estado: EstadoAtualizacao, aoAtualizar: () -> Unit) {
    when (estado) {
        EstadoAtualizacao.Parado -> Text(stringResource(R.string.atualizacao_parada))
        EstadoAtualizacao.Consultando -> Text(stringResource(R.string.atualizacao_consultando))
        EstadoAtualizacao.EmDia -> Text(stringResource(R.string.atualizacao_em_dia))
        EstadoAtualizacao.SemInternet -> Text(stringResource(R.string.atualizacao_sem_internet))
        is EstadoAtualizacao.Baixando -> {
            Text(stringResource(R.string.atualizacao_baixando, estado.versao))
            Andamento(estado.parte)
            Text(stringResource(R.string.baixando_pode_sair))
        }
        is EstadoAtualizacao.Pronta -> {
            Text(stringResource(R.string.atualizacao_pronta, estado.versao))
            BotaoCheio(stringResource(R.string.atualizacao_instalar), aoTocar = aoAtualizar)
        }
        is EstadoAtualizacao.Instalando -> Text(stringResource(R.string.atualizacao_instalando, estado.versao))
        is EstadoAtualizacao.Falhou -> {
            Text(stringResource(estado.falha.motivo), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(estado.falha.caminho))
            BotaoContorno(stringResource(R.string.tentar_de_novo), aoTocar = aoAtualizar)
        }
    }
}

fun TipoItem.nome() = when (this) {
    TipoItem.APP -> R.string.tipo_app
    TipoItem.BIBLIOTECA -> R.string.tipo_biblioteca
    TipoItem.DOCUMENTO -> R.string.tipo_documento
    TipoItem.CODIGO -> R.string.tipo_codigo
    TipoItem.MAPA -> R.string.tipo_mapa
    TipoItem.ROTA -> R.string.tipo_rota
    TipoItem.IA -> R.string.tipo_ia
    TipoItem.OUTRO -> R.string.tipo_outro
}

val TipoItem.papel get() = when (this) {
    TipoItem.APP -> Papel.MANDACARU
    TipoItem.BIBLIOTECA -> Papel.MILHO
    TipoItem.DOCUMENTO -> Papel.TEMPORAL
    TipoItem.CODIGO -> Papel.RUMO
    TipoItem.MAPA -> Papel.RIO
    TipoItem.ROTA -> Papel.BRASA
    TipoItem.IA -> Papel.FLOR
    TipoItem.OUTRO -> Papel.SOL
}
