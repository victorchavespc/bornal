package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.Precisao
import io.github.victorchavespc.bornal.mapa.TextoDaRota
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.TrilhaEmCurso
import io.github.victorchavespc.bornal.mapa.Viagem
import io.github.victorchavespc.bornal.mapa.seta
import io.github.victorchavespc.bornal.nucleo.FalhaDeRota
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.SituacaoNaRota
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.distanciaLegivel
import io.github.victorchavespc.bornal.nucleo.duracaoLegivel
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.nucleo.rumoAte
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Situação do GPS, para a pessoa saber por que a posição não aparece. */
enum class SituacaoDoGps { PARADO, SEM_PERMISSAO, DESLIGADO, PROCURANDO, ACHOU }

data class Desenho(val cor: String, val comDedo: Boolean, val podeDesfazer: Boolean)

data class DadosMapa(
    val semMapa: Boolean = false,
    val filtros: Set<TipoDeLugar> = emptySet(),
    val soro: Boolean = false,
    val posicao: Lugar? = null,
    val gps: SituacaoDoGps = SituacaoDoGps.PARADO,
    val seguindo: Boolean = false,
    val rumoDoMapa: Double = 0.0,
    /** Nulo quando a pasta não tem satélite. */
    val satelite: Boolean? = null,
    val escolhido: LugarNoMapa? = null,
    /** O lugar escolhido é um marcador guardado. */
    val marcado: Boolean = false,
    val viagem: Viagem? = null,
    /** A pessoa pediu um caminho e o GPS ainda não respondeu. */
    val esperandoGps: Boolean = false,
    /** A pessoa vai apontar de onde sai, em vez de sair de onde está. */
    val escolhendoSaida: Boolean = false,
    val comVoz: Boolean = true,
    val gravando: TrilhaEmCurso? = null,
    val desenho: Desenho? = null,
    val consulta: String = "",
    val achados: List<LugarNoMapa>? = null,
    val aproximar: Boolean = false,
)

class AcoesMapa(
    val procurar: (String) -> Unit = {}, val escolher: (LugarNoMapa) -> Unit = {}, val fechar: () -> Unit = {},
    val filtrar: (TipoDeLugar) -> Unit = {}, val mudarSoro: () -> Unit = {}, val verLista: () -> Unit = {},
    val minhaPosicao: () -> Unit = {}, val norte: () -> Unit = {}, val mudarSatelite: () -> Unit = {}, val baixar: () -> Unit = {},
    val ir: (LugarNoMapa) -> Unit = {}, val irDoCentro: () -> Unit = {}, val mudarSaida: () -> Unit = {}, val sairDaqui: () -> Unit = {}, val inverter: () -> Unit = {}, val lerCaminho: () -> Unit = {},
    val transporte: (Transporte) -> Unit = {}, val comecar: () -> Unit = {}, val parar: () -> Unit = {}, val mudarVoz: () -> Unit = {},
    val ligar: (String) -> Unit = {}, val marcar: (LugarNoMapa) -> Unit = {}, val enviar: (LugarNoMapa) -> Unit = {}, val ligarGps: () -> Unit = {},
    val meusLugares: () -> Unit = {}, val gravar: () -> Unit = {}, val pausarTrilha: () -> Unit = {}, val terminarTrilha: () -> Unit = {},
    val desenhar: () -> Unit = {}, val mudarCor: (String) -> Unit = {}, val mudarDedo: () -> Unit = {}, val desfazer: () -> Unit = {}, val terminarDesenho: () -> Unit = {},
    val aoCobrir: (Coberto) -> Unit = {},
)

/** Cores da caneta: fortes sobre qualquer mapa. */
val CORES_DA_CANETA = listOf("#d81b8c" to R.string.cor_rosa, "#1769c9" to R.string.cor_azul, "#e06500" to R.string.cor_laranja)

@Composable
fun TelaMapa(dados: DadosMapa, acoes: AcoesMapa, mapa: @Composable (Modifier) -> Unit) {
    val andando = dados.viagem?.andando == true
    BackHandler(enabled = dados.consulta.isNotEmpty() || dados.escolhido != null || dados.viagem != null || dados.escolhendoSaida || dados.desenho != null) {
        if (dados.consulta.isNotEmpty()) acoes.procurar("") else if (dados.desenho != null) acoes.terminarDesenho() else acoes.fechar()
    }
    val procurando = dados.consulta.isNotEmpty() && !andando
    // Com o celular deitado, e no tablet, os cartões ficam numa coluna à esquerda, e o mapa, livre do alto ao pé, à direita.
    val largo = telaLarga()
    val deitado = (telaBaixa() || largo) && !procurando && dados.desenho == null
    val quadro = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // A parte do mapa sem cartão por cima: é nela que o caminho tem de caber.
    val medir = Modifier.onGloballyPositioned { livre ->
        quadro[0]?.takeIf { it.isAttached }?.let { inteiro ->
            inteiro.localBoundingBoxOf(livre, clipBounds = false).let { acoes.aoCobrir(if (deitado) Coberto(0, 0, it.left.roundToInt()) else Coberto(it.top.roundToInt(), inteiro.size.height - it.bottom.roundToInt())) }
        }
    }
    val coluna = if (LocalDensity.current.fontScale > 1.3f) 500.dp else 392.dp
    val largura = if (deitado || largo && procurando) Modifier.width(coluna) else Modifier.widthIn(max = LARGURA_MAXIMA).fillMaxWidth()
    // Guiando, o trilho de abas também se recolhe.
    val trilho = if (andando) 0.dp else LocalEspacoDoTrilho.current
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onPlaced { quadro[0] = it }) {
        mapa(Modifier.fillMaxSize())
        // No tablet, o que se acha fica ao lado, e o mapa continua à vista.
        AnimatedVisibility(procurando, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) { Box((if (largo) Modifier.width(trilho + coluna).fillMaxHeight() else Modifier.fillMaxSize()).background(MaterialTheme.colorScheme.background)) }
        // Guiando, a barra de abas sai e o pé da tela é todo do caminho.
        val pe = WindowInsets.ime.union(WindowInsets.navigationBars.add(WindowInsets(bottom = if (andando) 0.dp else LocalEspacoDaBarra.current)))
        val bordas = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(start = trilho).then(if (procurando) Modifier.imePadding() else Modifier.windowInsetsPadding(pe.only(WindowInsetsSides.Bottom)))
        if (deitado) Box(bordas.padding(start = coluna).then(medir)) {
            // Ao lado da busca há lugar para todos de uma vez.
            if (largo && !dados.semMapa && dados.viagem == null) Box(Modifier.align(Alignment.TopStart).padding(top = 12.dp)) { Filtros(dados, acoes) }
            Credito(dados, Modifier.align(Alignment.BottomStart).padding(end = 72.dp))
            Botoes(dados, acoes, Modifier.align(Alignment.BottomEnd))
        }
        Column(bordas, horizontalAlignment = if (deitado || largo && procurando) Alignment.Start else Alignment.CenterHorizontally) {
            Column(largura.padding(start = MARGEM, end = MARGEM, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    andando -> FaixaDaManobra(dados.viagem)
                    dados.desenho != null -> BarraDeDesenho(dados.desenho, acoes)
                    else -> {
                        Surface(shape = CircleShape, shadowElevation = if (procurando) 0.dp else 4.dp) { CampoDeBusca(dados.consulta, stringResource(R.string.mapa_busca), aoMudar = acoes.procurar) }
                        // Faltando altura, quem já escolheu um lugar precisa mais dela do que de outros filtros.
                        if (!largo && !procurando && !dados.semMapa && !((telaBaixa() || telaCurta()) && (dados.escolhido != null || dados.viagem != null))) Filtros(dados, acoes)
                    }
                }
            }
            val cartoes = @Composable { Column(largura.padding(horizontal = MARGEM), verticalArrangement = Arrangement.spacedBy(8.dp)) { Embaixo(dados, acoes) } }
            if (procurando) Achados(dados, acoes, Modifier.weight(1f).then(if (largo) Modifier.width(coluna) else Modifier.fillMaxWidth()))
            else if (deitado) { Box(Modifier.weight(1f)); cartoes(); Spacer(Modifier.height(10.dp)) }
            else PeDoMapa(Modifier.weight(1f).fillMaxWidth(), credito = { Credito(dados, Modifier) }, cartoes = cartoes) {
                if (dados.desenho == null) Box(Modifier.fillMaxSize().then(medir)) { Botoes(dados, acoes, Modifier.align(Alignment.BottomEnd).seCouberem()) }
            }
        }
    }
}

private val MARGEM = 12.dp

/** Uma fileira de botões redondos, com a folga em volta. */
private val FILEIRA = 64.dp

/** Do pé para o alto: o crédito, os cartões e, no que sobra do mapa, os botões. O cartão rola por dentro antes de tomar o lugar dos outros dois. */
@Composable
private fun PeDoMapa(modifier: Modifier, credito: @Composable () -> Unit, cartoes: @Composable () -> Unit, livre: @Composable () -> Unit) = Layout(listOf(credito, cartoes, livre), modifier) { (doCredito, dosCartoes, doLivre), limites ->
    val solto = limites.copy(minWidth = 0, minHeight = 0)
    val pe = doCredito.map { it.measure(solto) }; val alturaDoPe = pe.sumOf { it.height }
    val cabe = limites.maxHeight - alturaDoPe
    // Com letra enorme, o cartão precisa de tudo.
    val cartao = dosCartoes.map { it.measure(solto.copy(maxHeight = if (cabe / fontScale > 360.dp.roundToPx()) cabe - FILEIRA.roundToPx() else cabe)) }
    val resto = cabe - cartao.sumOf { it.height }
    val mapa = doLivre.map { it.measure(Constraints.fixed(limites.maxWidth, resto)) }
    layout(limites.maxWidth, limites.maxHeight) {
        mapa.forEach { it.place(0, 0) }
        cartao.forEach { it.place((limites.maxWidth - it.width) / 2, resto) }
        pe.forEach { it.place(0, limites.maxHeight - alturaDoPe) }
    }
}

/** Botão espremido não se lê nem se acerta: sem altura para uma fileira, eles saem até o cartão fechar. */
private fun Modifier.seCouberem() = layout { medivel, limites ->
    if (limites.maxHeight < FILEIRA.roundToPx()) layout(0, 0) { } else medivel.measure(limites).let { layout(it.width, it.height) { it.place(0, 0) } }
}

/** O crédito do mapa fica sempre à vista, no tamanho de letra que a pessoa usa. */
@Composable
private fun Credito(dados: DadosMapa, modifier: Modifier) = Text(
    stringResource(if (dados.satelite == true) R.string.mapa_creditos_satelite else R.string.mapa_creditos),
    modifier.padding(start = MARGEM, top = 4.dp, bottom = 2.dp).background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground,
)

@Composable
private fun Filtros(dados: DadosMapa, acoes: AcoesMapa) = FichasQueCorrem(margem = MARGEM) {
    Ficha(stringResource(R.string.soro_filtro), dados.soro, icone = R.drawable.ic_soro, solta = true, aoTocar = acoes.mudarSoro)
    TipoDeLugar.FILTROS.forEach { tipo -> Ficha(stringResource(tipo.nome), tipo in dados.filtros, icone = tipo.icone, solta = true) { acoes.filtrar(tipo) } }
}

@Composable
private fun Achados(dados: DadosMapa, acoes: AcoesMapa, modifier: Modifier) {
    val achados = dados.achados
    LazyColumn(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (achados == null) item { Costurando(Modifier.padding(24.dp)) }
        else if (achados.isEmpty()) item {
            NaLargura {
                Vazio(R.drawable.gravura_orientacao, stringResource(if (dados.semMapa) R.string.mapa_busca_sem_mapa else R.string.mapa_busca_nada)) {
                    BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
                }
            }
        } else itemsIndexed(achados) { i, lugar -> NaLargura { LinhaDeLugar(lugar, dados.posicao, formaNaLista(i, achados.size)) { acoes.escolher(lugar) } } }
        item { FimDaTela(true) }
    }
}

/** Socorro em barro, água em azul, abrigo em milho: a cor diz o tipo antes de a pessoa ler. */
val TipoDeLugar.papel: Papel get() = when (this) {
    TipoDeLugar.HOSPITAL, TipoDeLugar.UPA, TipoDeLugar.SAUDE, TipoDeLugar.FARMACIA, TipoDeLugar.BOMBEIROS -> Papel.BARRO
    TipoDeLugar.POLICIA -> Papel.TEMPORAL
    TipoDeLugar.AGUA -> Papel.RIO
    TipoDeLugar.ABRIGO -> Papel.MILHO
    TipoDeLugar.COMBUSTIVEL -> Papel.SOL
    else -> Papel.RUMO
}

@Composable
fun LinhaDeLugar(lugar: LugarNoMapa, de: Lugar?, forma: Shape = formaDaLinha, aoTocar: () -> Unit) = Linha(
    lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) },
    listOfNotNull(stringResource(lugar.tipo.nome).takeIf { lugar.nome.isNotEmpty() && lugar.tipo != TipoDeLugar.OUTRO }, lugar.cidade.ifEmpty { null }, de?.let { distanciaLegivel(it.metrosAte(lugar.lugar)) }).joinToString(", ").ifEmpty { null },
    if (lugar.soro != null) R.drawable.ic_soro else lugar.tipo.icone, lugar.tipo.papel, forma, aoTocar = aoTocar,
)

@Composable
private fun Botoes(dados: DadosMapa, acoes: AcoesMapa, modifier: Modifier) = FlowColumn(modifier.padding(horizontal = MARGEM, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    // Com o celular deitado falta altura: os botões passam para mais uma coluna em vez de sumir.
    val andando = dados.viagem?.andando == true
    if (kotlin.math.abs(dados.rumoDoMapa) > 1 && !andando) BotaoSolto(R.drawable.ic_norte, R.string.mapa_norte, girar = -dados.rumoDoMapa.toFloat(), aoTocar = acoes.norte)
    dados.satelite?.let { ligado -> BotaoSolto(R.drawable.ic_satelite, if (ligado) R.string.mapa_sem_satelite else R.string.mapa_satelite, ligado, aoTocar = acoes.mudarSatelite) }
    if (andando) BotaoSolto(if (dados.comVoz) R.drawable.ic_voz else R.drawable.ic_voz_desligada, if (dados.comVoz) R.string.rota_calar else R.string.rota_falar, dados.comVoz, aoTocar = acoes.mudarVoz)
    else if (dados.viagem == null) {
        // Quem já tem um estado precisa achar os outros. Sem mapa nenhum, o cartão de baixo já oferece; com um lugar aberto, falta altura.
        if (!dados.semMapa && dados.escolhido == null) BotaoSolto(R.drawable.ic_baixar, R.string.mapa_baixar, aoTocar = acoes.baixar)
        BotaoSolto(R.drawable.ic_desenhar, R.string.desenho_titulo, aoTocar = acoes.desenhar)
        BotaoSolto(R.drawable.ic_trilha, R.string.meus_titulo, aoTocar = acoes.meusLugares)
    }
    BotaoSolto(R.drawable.ic_posicao, R.string.mapa_posicao, dados.seguindo, aoTocar = acoes.minhaPosicao)
}

/** Botão redondo com sombra, por cima do mapa. */
@Composable
private fun BotaoSolto(@DrawableRes icone: Int, @StringRes nome: Int, ligado: Boolean = false, girar: Float = 0f, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    Surface(onClick = aoTocar, shape = CircleShape, color = if (ligado) cores.primary else cores.background, contentColor = if (ligado) cores.onPrimary else cores.onBackground, shadowElevation = 3.dp, border = BorderStroke(1.dp, cores.outlineVariant)) {
        Icon(painterResource(icone), stringResource(nome), Modifier.padding(12.dp).size(24.dp).rotate(girar))
    }
}

/** Cartão que flutua sobre o mapa. Com [aoFechar], traz o X no canto. O miolo rola quando a letra é grande; os [botoes] ficam sempre à vista. */
@Composable
private fun Folha(titulo: String?, tom: Tom = Tom.NEUTRO, aoFechar: (() -> Unit)? = null, @StringRes fechar: Int = R.string.fechar, botoes: (@Composable ColumnScope.() -> Unit)? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    val cores = MaterialTheme.colorScheme
    val (fundo, frente) = when (tom) { Tom.NEUTRO -> cores.surfaceContainer to cores.onSurface; Tom.AVISO -> cores.primaryContainer to cores.onPrimaryContainer; Tom.ERRO -> cores.errorContainer to cores.onErrorContainer }
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, fundo, frente, shadowElevation = 6.dp, border = BorderStroke(1.dp, cores.outlineVariant)) {
        val lados = Modifier.padding(horizontal = 18.dp)
        Column(Modifier.heightIn(max = 460.dp).padding(top = if (aoFechar != null) 10.dp else 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (titulo != null) Row(lados, verticalAlignment = Alignment.CenterVertically) {
                Text(titulo, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (aoFechar != null) IconButton(onClick = aoFechar, Modifier.offset(x = 10.dp)) { Icon(painterResource(R.drawable.ic_fechar), stringResource(fechar)) }
            }
            val rolagem = rememberScrollState()
            // Com pouca altura e letra grande, só os botões já não caberiam: aí eles rolam junto.
            val soltos = (telaBaixa() || telaCurta()) && LocalDensity.current.fontScale > 1.3f
            Column(Modifier.weight(1f, fill = false).then(if (botoes != null) Modifier.veuNoPe(fundo, rolagem::resta) else Modifier).verticalScroll(rolagem).then(lados), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                conteudo()
                if (soltos) botoes?.invoke(this)
            }
            if (botoes != null && !soltos) Column(lados, content = botoes)
        }
    }
}

@Composable
private fun ColumnScope.Embaixo(dados: DadosMapa, acoes: AcoesMapa) {
    val viagem = dados.viagem
    if (dados.gps == SituacaoDoGps.DESLIGADO && (dados.seguindo || dados.esperandoGps || viagem?.andando == true)) Folha(stringResource(R.string.gps_desligado), Tom.ERRO) { BotaoCheio(stringResource(R.string.gps_ligar), aoTocar = acoes.ligarGps) }
    if (dados.gravando != null && viagem?.andando != true) CartaoDaTrilha(dados.gravando, acoes)
    when {
        viagem?.chegou == true -> Folha(stringResource(R.string.rota_chegou), Tom.AVISO) {
            if (viagem.nome.isNotEmpty()) Text(viagem.nome, style = MaterialTheme.typography.headlineSmall)
            BotaoCheio(stringResource(R.string.fechar), aoTocar = acoes.parar)
        }
        viagem?.andando == true -> PainelDaNavegacao(viagem, acoes)
        dados.escolhendoSaida -> Folha(stringResource(R.string.rota_de_onde), aoFechar = acoes.fechar, fechar = R.string.cancelar) {
            Text(stringResource(R.string.rota_de_onde_texto))
            LadoALado(
                { BotaoCheio(stringResource(R.string.rota_daqui), icone = R.drawable.ic_posicao, aoTocar = acoes.sairDaqui) },
                { BotaoContorno(stringResource(R.string.rota_do_centro), aoTocar = acoes.irDoCentro) },
            )
        }
        viagem != null -> CartaoDoCaminho(viagem, dados.posicao, acoes)
        dados.esperandoGps -> Folha(stringResource(if (dados.gps == SituacaoDoGps.SEM_PERMISSAO) R.string.gps_sem_permissao else R.string.gps_procurando), aoFechar = acoes.fechar, fechar = R.string.cancelar) {
            Text(stringResource(R.string.gps_procurando_texto))
            BotaoContorno(stringResource(R.string.rota_escolher_saida), aoTocar = acoes.mudarSaida)
        }
        dados.desenho != null -> Unit
        dados.escolhido != null -> CartaoDoLugar(dados.escolhido, dados, acoes)
        dados.semMapa -> Folha(stringResource(R.string.mapa_vazio_titulo), Tom.AVISO) {
            Text(stringResource(R.string.mapa_vazio))
            BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
        }
        dados.soro || dados.filtros.isNotEmpty() -> {
            if (dados.aproximar) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.background, shadowElevation = 3.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Text(stringResource(R.string.mapa_aproxime), Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
            }
            BotaoCheio(stringResource(R.string.mapa_lista), icone = R.drawable.ic_lista, aoTocar = acoes.verLista)
        }
    }
}

/** Distância e direção em linha reta, que valem mesmo sem mapa nem rota. */
@Composable
fun distanciaEDirecao(de: Lugar, ate: Lugar): String =
    stringResource(R.string.lugar_distancia, distanciaLegivel(de.metrosAte(ate)), stringResource(NOMES_DOS_RUMOS[((de.rumoAte(ate) + 22.5) / 45).toInt() % 8]))

private val NOMES_DOS_RUMOS = listOf(R.string.rumo_norte, R.string.rumo_nordeste, R.string.rumo_leste, R.string.rumo_sudeste, R.string.rumo_sul, R.string.rumo_sudoeste, R.string.rumo_oeste, R.string.rumo_noroeste)

@Composable
private fun CartaoDoLugar(lugar: LugarNoMapa, dados: DadosMapa, acoes: AcoesMapa) = Folha(
    lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) }, aoFechar = acoes.fechar,
    botoes = {
        LadoALado(
            { BotaoCheio(stringResource(R.string.lugar_ir), icone = R.drawable.ic_rota) { acoes.ir(lugar) } },
            if (lugar.telefone.isBlank()) null else ({ BotaoContorno(stringResource(R.string.lugar_ligar), icone = R.drawable.ic_ligar) { acoes.ligar(lugar.telefone) } }),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BotaoLeve(stringResource(if (dados.marcado) R.string.marcador_mudar else R.string.lugar_marcar), icone = R.drawable.ic_marcador) { acoes.marcar(lugar) }
            BotaoLeve(stringResource(R.string.lugar_enviar), icone = R.drawable.ic_enviar) { acoes.enviar(lugar) }
        }
    },
) { DadosDoLugar(lugar, dados.posicao) }

/** O que se sabe do lugar. No hospital com soro, o aviso de ligar antes vem sempre. */
@Composable
fun ColumnScope.DadosDoLugar(lugar: LugarNoMapa, de: Lugar?) {
    val fraco = MaterialTheme.colorScheme.onSurfaceVariant
    if (de != null) Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_norte), null, Modifier.size(20.dp).rotate(de.rumoAte(lugar.lugar).toFloat()), tint = MaterialTheme.colorScheme.secondary)
        Text(distanciaEDirecao(de, lugar.lugar), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
    lugar.soro?.let { soro ->
        if (soro.tipos.isNotEmpty()) Text(stringResource(R.string.soro_atende, soro.tipos.sorted().map { stringResource(it.titulo) }.joinToString(", ")), fontWeight = FontWeight.SemiBold)
        if (soro.suprido.isNotBlank()) Text(stringResource(R.string.soro_suprido, soro.suprido))
        Text(stringResource(R.string.soro_ligue), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
    }
    val tipo = if (lugar.nome.isNotEmpty() && lugar.tipo != TipoDeLugar.OUTRO && lugar.soro == null) stringResource(lugar.tipo.nome) else null
    listOfNotNull(tipo, lugar.cidade.ifBlank { null }).joinToString(", ").ifEmpty { null }?.let { Text(it, color = fraco) }
    if (lugar.endereco.isNotBlank()) Text(lugar.endereco)
    if (lugar.telefone.isNotBlank()) Text(stringResource(R.string.lugar_telefone, listOfNotNull(lugar.telefone, lugar.soro?.segundoTelefone?.ifBlank { null }).joinToString(" / ")))
    if (lugar.tipo == TipoDeLugar.AGUA) LembreteDeRiscos(R.string.riscos_agua, comAtalho = false)
    if (lugar.horario.isNotBlank()) Text(stringResource(R.string.lugar_horario, lugar.horario), color = fraco)
    when (lugar.soro?.precisao) {
        Precisao.ENDERECO -> Text(stringResource(R.string.soro_aproximada), color = fraco)
        Precisao.CIDADE -> Text(stringResource(R.string.soro_so_cidade), color = MaterialTheme.colorScheme.error)
        else -> Unit
    }
    Text(lugar.lugar.decimal(), style = MaterialTheme.typography.bodyMedium, color = fraco)
}

@StringRes
private fun Transporte.nome() = when (this) { Transporte.PE -> R.string.transporte_pe; Transporte.BICICLETA -> R.string.transporte_bicicleta; Transporte.CARRO -> R.string.transporte_carro }

@DrawableRes
private fun Transporte.icone() = when (this) { Transporte.PE -> R.drawable.ic_a_pe; Transporte.BICICLETA -> R.drawable.ic_bicicleta; Transporte.CARRO -> R.drawable.ic_carro }

/** De onde a pessoa sai, que ela troca com um toque, e o botão que inverte a ida e a volta. */
@Composable
private fun DeOnde(viagem: Viagem, acoes: AcoesMapa) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val cores = MaterialTheme.colorScheme
    Surface(onClick = acoes.mudarSaida, shape = MaterialTheme.shapes.medium, color = cores.surfaceContainerHighest, modifier = Modifier.weight(1f)) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(if (viagem.deOnde == null) R.drawable.ic_posicao else R.drawable.ic_marcador), null, Modifier.size(22.dp), tint = cores.secondary)
            Text(stringResource(R.string.rota_saindo, viagem.deOnde ?: stringResource(R.string.rota_onde_estou)), Modifier.padding(start = 12.dp))
        }
    }
    BotaoRedondo(R.drawable.ic_trocar, stringResource(R.string.rota_inverter), aoTocar = acoes.inverter)
}

/** As curvas por escrito. Servem sem GPS, sem voz e, copiadas em papel, sem celular. */
@Composable
fun TelaCaminhoEscrito(viagem: Viagem?, voltar: () -> Unit, imprimir: ((titulo: String, resumo: String, passos: List<String>) -> Unit)? = null, enviar: (String) -> Unit) {
    val rota = viagem?.rota
    val textos = LocalResources.current
    val linhas = remember(rota, textos) { rota?.let { TextoDaRota(textos).porEscrito(it) }.orEmpty() }
    Tela(titulo = stringResource(R.string.rota_escrita), aoVoltar = voltar) {
        if (viagem == null || rota == null) { Text(stringResource(R.string.rota_escrita_vazia)); return@Tela }
        val resumo = "${duracaoLegivel(rota.duracao)}, ${distanciaLegivel(rota.total)}"
        val saida = stringResource(R.string.rota_saindo, viagem.deOnde ?: stringResource(R.string.rota_onde_estou))
        val para = stringResource(R.string.rota_para, viagem.nome)
        Text(para, style = MaterialTheme.typography.titleLarge)
        Text("$saida. $resumo", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Grupo {
            linhas.forEach { (instrucao, texto, depoisDe) ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        val seta = instrucao.manobra.seta()
                        Icon(painterResource(seta.desenho), null, Modifier.size(26.dp).rotate(seta.graus), tint = MaterialTheme.colorScheme.secondary)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(depoisDe, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(texto, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.rota_escrita_dica), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val passos = linhas.map { (_, texto, depoisDe) -> "$depoisDe, ${texto.replaceFirstChar(Char::lowercase)}" }
        BotaoContorno(stringResource(R.string.rota_enviar), icone = R.drawable.ic_enviar) { enviar((listOf(para, "$saida. $resumo") + passos.mapIndexed { i, passo -> "${i + 1}. $passo" }).joinToString("\n")) }
        if (imprimir != null) BotaoImprimir { imprimir(para, "$saida. $resumo", passos) }
    }
}

@Composable
private fun CartaoDoCaminho(viagem: Viagem, posicao: Lugar?, acoes: AcoesMapa) = Folha(
    viagem.nome.ifEmpty { stringResource(R.string.rota_titulo) }, aoFechar = acoes.parar, fechar = R.string.cancelar,
    botoes = if (!viagem.calculando && (viagem.falha != null || viagem.rota == null)) null else ({
        // Enquanto calcula, o botão só guarda o lugar: o leitor de tela não o anuncia.
        Box(if (viagem.calculando) Modifier.clearAndSetSemantics {} else Modifier) {
            LadoALado(
                if (viagem.naSaida(posicao)) ({ BotaoCheio(stringResource(R.string.rota_comecar), !viagem.calculando, R.drawable.ic_norte, aoTocar = acoes.comecar) }) else null,
                if (viagem.pelaTrilha) null else ({ BotaoContorno(stringResource(R.string.rota_escrita), icone = R.drawable.ic_lista, habilitado = !viagem.calculando, aoTocar = acoes.lerCaminho) }),
            )
        }
    }),
) {
    if (viagem.saida != null) DeOnde(viagem, acoes)
    if (!viagem.pelaTrilha) Seletor(Transporte.entries.map { stringResource(it.nome()) }, viagem.transporte.ordinal, icones = Transporte.entries.map { it.icone() }) { acoes.transporte(Transporte.entries[it]) }
    val rota = viagem.rota
    when {
        !viagem.calculando && viagem.falha != null -> {
            Text(
                when (viagem.falha.falha) {
                    FalhaDeRota.FALTA_MAPA -> stringResource(R.string.rota_falta_mapa)
                    FalhaDeRota.LONGE_DE_CAMINHO -> stringResource(R.string.rota_longe)
                    FalhaDeRota.MEMORIA -> stringResource(R.string.rota_memoria)
                    FalhaDeRota.ERRO -> stringResource(R.string.rota_erro)
                    else -> stringResource(R.string.rota_sem_caminho)
                },
            )
            if (viagem.falha.falha == FalhaDeRota.FALTA_MAPA) BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
        }
        viagem.calculando || rota != null -> {
            // O cartão já nasce do tamanho final: se crescesse com o caminho pronto, os botões sairiam de baixo do dedo.
            val letras = MaterialTheme.typography
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                Column(Modifier.alpha(0f).clearAndSetSemantics {}) { Text(" ", style = letras.headlineMedium); Text(" ", style = letras.bodyLarge) }
                if (viagem.calculando || rota == null) Row(verticalAlignment = Alignment.CenterVertically) { Costurando(tamanho = 24.dp); Text(stringResource(R.string.rota_calculando), Modifier.padding(start = 14.dp)) }
                else Column {
                    Text("${duracaoLegivel(rota.duracao)}, ${distanciaLegivel(rota.total)}", style = letras.headlineMedium)
                    if (rota.subida >= 30 && viagem.transporte != Transporte.CARRO) Text(stringResource(R.string.rota_subida, rota.subida), style = letras.bodyLarge)
                }
            }
            if (!viagem.naSaida(posicao)) Text(stringResource(R.string.rota_longe_da_saida))
            LembreteDeRiscos(R.string.riscos_rota, comAtalho = false)
        }
    }
}

@Composable
private fun FaixaDaManobra(viagem: Viagem) {
    val cores = MaterialTheme.colorScheme
    // À noite a faixa é escura: um verde claro desse tamanho ofuscaria quem dirige.
    val noite = LocalPaleta.current.let { it == Paleta.ESCURA || it == Paleta.LUZ_VERMELHA }
    val andamento = viagem.andamento
    val textos = TextoDaRota(LocalContext.current.resources)
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, if (noite) cores.primaryContainer else cores.primary, if (noite) cores.onPrimaryContainer else cores.onPrimary, shadowElevation = 6.dp) {
        Row(Modifier.heightIn(min = 104.dp).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                andamento == null -> Text(stringResource(R.string.gps_procurando), style = MaterialTheme.typography.headlineSmall)
                andamento.situacao == SituacaoNaRota.FORA -> Text(stringResource(if (viagem.pelaTrilha) R.string.rota_volte else R.string.voz_refazendo), style = MaterialTheme.typography.headlineSmall)
                else -> {
                    val seta = andamento.proxima.manobra.seta()
                    Icon(painterResource(seta.desenho), null, Modifier.size(64.dp).rotate(seta.graus))
                    Column(Modifier.padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(distanciaLegivel(andamento.metrosAteProxima), style = MaterialTheme.typography.displaySmall)
                        Text(textos.instrucao(andamento.proxima), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PainelDaNavegacao(viagem: Viagem, acoes: AcoesMapa) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
    Row(Modifier.padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val segundos = viagem.andamento?.segundos ?: viagem.rota!!.duracao
            Text("${duracaoLegivel(segundos)}, ${distanciaLegivel(viagem.andamento?.faltam ?: viagem.rota!!.total)}", style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.rota_chegada_as, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(System.currentTimeMillis() + (segundos * 1000).toLong()))), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
            acoes.parar, FORMA_DO_BOTAO, Modifier.padding(start = 10.dp).heightIn(min = 60.dp), contentPadding = PaddingValues(horizontal = 18.dp),
            colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer),
        ) { Icon(painterResource(R.drawable.ic_parar), null, Modifier.size(24.dp)); Text(stringResource(R.string.parar), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun CartaoDaTrilha(t: TrilhaEmCurso, acoes: AcoesMapa) = Folha(stringResource(if (t.emPausa) R.string.trilha_pausada else R.string.trilha_gravando), Tom.AVISO) {
    Text(stringResource(R.string.trilha_andado, distanciaLegivel(t.trilha.metros), duracaoLegivel(t.trilha.milissegundos / 1000f)), style = MaterialTheme.typography.titleMedium)
    LadoALado(
        { BotaoContorno(stringResource(if (t.emPausa) R.string.continuar else R.string.baixa_pausar), aoTocar = acoes.pausarTrilha) },
        { BotaoCheio(stringResource(R.string.trilha_terminar), aoTocar = acoes.terminarTrilha) },
    )
}

@Composable
private fun BarraDeDesenho(desenho: Desenho, acoes: AcoesMapa) = Folha(stringResource(R.string.desenho_titulo)) {
    Text(stringResource(if (desenho.comDedo) R.string.desenho_dedo_texto else R.string.desenho_caneta_texto))
    FichasQueCorrem(margem = 18.dp) {
        CORES_DA_CANETA.forEach { (cor, nome) -> Ficha(stringResource(nome), desenho.cor == cor, tinta = Color(android.graphics.Color.parseColor(cor))) { acoes.mudarCor(cor) } }
        Ficha(stringResource(R.string.desenho_dedo), desenho.comDedo, aoTocar = acoes.mudarDedo)
    }
    LadoALado(
        { BotaoContorno(stringResource(R.string.desenho_desfazer), habilitado = desenho.podeDesfazer, aoTocar = acoes.desfazer) },
        { BotaoCheio(stringResource(R.string.pronto), aoTocar = acoes.terminarDesenho) },
    )
}
