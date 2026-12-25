package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
    val ir: (LugarNoMapa) -> Unit = {}, val irDoCentro: () -> Unit = {}, val transporte: (Transporte) -> Unit = {}, val comecar: () -> Unit = {}, val parar: () -> Unit = {}, val mudarVoz: () -> Unit = {},
    val ligar: (String) -> Unit = {}, val marcar: (LugarNoMapa) -> Unit = {}, val enviar: (LugarNoMapa) -> Unit = {}, val ligarGps: () -> Unit = {},
    val meusLugares: () -> Unit = {}, val gravar: () -> Unit = {}, val pausarTrilha: () -> Unit = {}, val terminarTrilha: () -> Unit = {},
    val desenhar: () -> Unit = {}, val mudarCor: (String) -> Unit = {}, val mudarDedo: () -> Unit = {}, val desfazer: () -> Unit = {}, val terminarDesenho: () -> Unit = {},
    val aoCobrir: (Coberto) -> Unit = {},
)

/** Cores da caneta: fortes sobre qualquer mapa. */
val CORES_DA_CANETA = listOf("#d81b8c" to R.string.cor_rosa, "#1769c9" to R.string.cor_azul, "#e06500" to R.string.cor_laranja)

@Composable
fun TelaMapa(dados: DadosMapa, acoes: AcoesMapa, barra: @Composable () -> Unit = {}, mapa: @Composable (Modifier) -> Unit) {
    val andando = dados.viagem?.andando == true
    BackHandler(enabled = dados.consulta.isNotEmpty() || dados.escolhido != null || dados.viagem != null || dados.desenho != null) {
        if (dados.consulta.isNotEmpty()) acoes.procurar("") else if (dados.desenho != null) acoes.terminarDesenho() else acoes.fechar()
    }
    // Guiando, a tela é toda do caminho.
    Scaffold(bottomBar = { if (!andando) barra() }) { margens ->
        val quadro = remember { arrayOfNulls<LayoutCoordinates>(1) }
        // A parte do mapa sem cartão por cima: é nela que o caminho tem de caber.
        val medir = Modifier.onGloballyPositioned { livre ->
            quadro[0]?.takeIf { it.isAttached }?.let { inteiro -> inteiro.localBoundingBoxOf(livre, clipBounds = false).let { acoes.aoCobrir(Coberto(it.top.roundToInt(), inteiro.size.height - it.bottom.roundToInt())) } }
        }
        Box(Modifier.fillMaxSize().padding(bottom = margens.calculateBottomPadding()).onPlaced { quadro[0] = it }) {
            mapa(Modifier.fillMaxSize())
            Text(
                stringResource(if (dados.satelite == true) R.string.mapa_creditos_satelite else R.string.mapa_creditos), Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 2.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground,
            )
            // O crédito do mapa fica sempre à vista, no tamanho de letra que a pessoa usa.
            val creditos = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() } + 6.dp
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        andando -> FaixaDaManobra(dados.viagem)
                        dados.desenho != null -> BarraDeDesenho(dados.desenho, acoes)
                        else -> {
                            BuscaNoMapa(dados.consulta, acoes.procurar)
                            if (dados.consulta.isEmpty()) Filtros(dados, acoes)
                        }
                    }
                }
                if (dados.consulta.isNotEmpty() && !andando) Achados(dados, acoes, Modifier.weight(1f)) else {
                    if (dados.desenho == null) Box(Modifier.weight(1f).fillMaxWidth().then(medir)) { Botoes(dados, acoes, Modifier.align(Alignment.BottomEnd)) }
                    else Box(Modifier.weight(1f))
                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = creditos), verticalArrangement = Arrangement.spacedBy(8.dp)) { Embaixo(dados, acoes) }
                }
            }
        }
    }
}

@Composable
private fun BuscaNoMapa(consulta: String, aoMudar: (String) -> Unit) {
    val foco = LocalFocusManager.current
    OutlinedTextField(
        value = consulta, onValueChange = aoMudar, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        placeholder = { Text(stringResource(R.string.mapa_busca), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
        trailingIcon = { if (consulta.isNotEmpty()) IconButton(onClick = { aoMudar(""); foco.clearFocus() }) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.busca_limpar)) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.background, unfocusedContainerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun Filtros(dados: DadosMapa, acoes: AcoesMapa) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (dados.semMapa) return@Row
    val cores = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.background)
    FilterChip(dados.soro, acoes.mudarSoro, { Text(stringResource(R.string.soro_filtro)) }, leadingIcon = { Icon(painterResource(R.drawable.ic_soro), null, Modifier.size(20.dp)) }, colors = cores)
    TipoDeLugar.FILTROS.forEach { tipo ->
        FilterChip(tipo in dados.filtros, { acoes.filtrar(tipo) }, { Text(stringResource(tipo.nome)) }, leadingIcon = { Icon(painterResource(tipo.icone), null, Modifier.size(20.dp)) }, colors = cores)
    }
}

@Composable
private fun Achados(dados: DadosMapa, acoes: AcoesMapa, modifier: Modifier) = Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            dados.achados == null -> CircularProgressIndicator(Modifier.padding(24.dp).size(28.dp))
            dados.achados.isEmpty() -> {
                Text(stringResource(if (dados.semMapa) R.string.mapa_busca_sem_mapa else R.string.mapa_busca_nada), Modifier.padding(8.dp))
                BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
            }
            else -> dados.achados.forEach { LinhaDeLugar(it, dados.posicao) { acoes.escolher(it) } }
        }
    }
}

@Composable
fun LinhaDeLugar(lugar: LugarNoMapa, de: Lugar?, aoTocar: () -> Unit) = Linha(
    lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) },
    listOfNotNull(stringResource(lugar.tipo.nome).takeIf { lugar.nome.isNotEmpty() && lugar.tipo != TipoDeLugar.OUTRO }, lugar.cidade.ifEmpty { null }, de?.let { distanciaLegivel(it.metrosAte(lugar.lugar)) }).joinToString(", ").ifEmpty { null },
    if (lugar.soro != null) R.drawable.ic_soro else lugar.tipo.icone, aoTocar,
)

@Composable
private fun Botoes(dados: DadosMapa, acoes: AcoesMapa, modifier: Modifier) = FlowColumn(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    // Com o celular deitado falta altura: os botões passam para mais uma coluna em vez de sumir.
    val andando = dados.viagem?.andando == true
    if (kotlin.math.abs(dados.rumoDoMapa) > 1 && !andando) BotaoRedondo(R.drawable.ic_norte, R.string.mapa_norte, girar = -dados.rumoDoMapa.toFloat(), aoTocar = acoes.norte)
    dados.satelite?.let { ligado -> BotaoRedondo(R.drawable.ic_satelite, if (ligado) R.string.mapa_sem_satelite else R.string.mapa_satelite, ligado, aoTocar = acoes.mudarSatelite) }
    if (andando) BotaoRedondo(if (dados.comVoz) R.drawable.ic_voz else R.drawable.ic_voz_desligada, if (dados.comVoz) R.string.rota_calar else R.string.rota_falar, dados.comVoz, aoTocar = acoes.mudarVoz)
    else if (dados.viagem == null) {
        // Quem já tem um estado precisa achar os outros. Sem mapa nenhum, o cartão de baixo já oferece; com um lugar aberto, falta altura.
        if (!dados.semMapa && dados.escolhido == null) BotaoRedondo(R.drawable.ic_baixar, R.string.mapa_baixar, aoTocar = acoes.baixar)
        BotaoRedondo(R.drawable.ic_desenhar, R.string.desenho_titulo, aoTocar = acoes.desenhar)
        BotaoRedondo(R.drawable.ic_trilha, R.string.meus_titulo, aoTocar = acoes.meusLugares)
    }
    BotaoRedondo(R.drawable.ic_posicao, R.string.mapa_posicao, dados.seguindo, aoTocar = acoes.minhaPosicao)
}

@Composable
private fun BotaoRedondo(@DrawableRes icone: Int, @StringRes nome: Int, ligado: Boolean = false, girar: Float = 0f, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    Surface(onClick = aoTocar, shape = MaterialTheme.shapes.extraLarge, color = if (ligado) cores.primary else cores.background, contentColor = if (ligado) cores.onPrimary else cores.onBackground, shadowElevation = 3.dp, border = androidx.compose.foundation.BorderStroke(1.dp, cores.outlineVariant)) {
        Icon(painterResource(icone), stringResource(nome), Modifier.padding(12.dp).size(24.dp).rotate(girar))
    }
}

@Composable
private fun ColumnScope.Embaixo(dados: DadosMapa, acoes: AcoesMapa) {
    val viagem = dados.viagem
    if (dados.gps == SituacaoDoGps.DESLIGADO && (dados.seguindo || dados.esperandoGps || viagem?.andando == true)) Cartao(stringResource(R.string.gps_desligado), Tom.ERRO) { BotaoCheio(stringResource(R.string.gps_ligar), aoTocar = acoes.ligarGps) }
    if (dados.gravando != null && viagem?.andando != true) CartaoDaTrilha(dados.gravando, acoes)
    when {
        viagem?.chegou == true -> Cartao(stringResource(R.string.rota_chegou), Tom.AVISO) {
            if (viagem.nome.isNotEmpty()) Text(viagem.nome, style = MaterialTheme.typography.titleLarge)
            BotaoCheio(stringResource(R.string.fechar), aoTocar = acoes.parar)
        }
        viagem?.andando == true -> PainelDaNavegacao(viagem, acoes)
        viagem != null -> CartaoDoCaminho(viagem, acoes)
        dados.esperandoGps -> Cartao(stringResource(if (dados.gps == SituacaoDoGps.SEM_PERMISSAO) R.string.gps_sem_permissao else R.string.gps_procurando)) {
            Text(stringResource(R.string.gps_procurando_texto))
            BotaoContorno(stringResource(R.string.rota_do_centro), aoTocar = acoes.irDoCentro)
            TextButton(onClick = acoes.fechar) { Text(stringResource(R.string.cancelar)) }
        }
        dados.desenho != null -> Unit
        dados.escolhido != null -> CartaoDoLugar(dados.escolhido, dados, acoes)
        dados.semMapa -> Cartao(stringResource(R.string.mapa_vazio_titulo), Tom.AVISO) {
            Text(stringResource(R.string.mapa_vazio))
            BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
        }
        dados.soro || dados.filtros.isNotEmpty() -> {
            if (dados.aproximar) Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer) { Text(stringResource(R.string.mapa_aproxime), Modifier.padding(12.dp)) }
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
private fun CartaoDoLugar(lugar: LugarNoMapa, dados: DadosMapa, acoes: AcoesMapa) {
    val cores = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = cores.surfaceContainer, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        // Os botões ficam sempre à vista: com letra grande, só o texto rola.
        Column(Modifier.heightIn(max = 440.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = acoes.fechar) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.fechar)) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { DadosDoLugar(lugar, dados.posicao) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.lugar_ir), icone = R.drawable.ic_rota) { acoes.ir(lugar) } }
                if (lugar.telefone.isNotBlank()) Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.lugar_ligar), icone = R.drawable.ic_ligar) { acoes.ligar(lugar.telefone) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { acoes.marcar(lugar) }) { Text(stringResource(if (dados.marcado) R.string.marcador_mudar else R.string.lugar_marcar)) }
                TextButton(onClick = { acoes.enviar(lugar) }) { Text(stringResource(R.string.lugar_enviar)) }
            }
        }
    }
}

/** O que se sabe do lugar. No hospital com soro, o aviso de ligar antes vem sempre. */
@Composable
fun ColumnScope.DadosDoLugar(lugar: LugarNoMapa, de: Lugar?) {
    val fraco = MaterialTheme.colorScheme.onSurfaceVariant
    if (de != null) Text(distanciaEDirecao(de, lugar.lugar), style = MaterialTheme.typography.titleMedium)
    lugar.soro?.let { soro ->
        if (soro.tipos.isNotEmpty()) Text(stringResource(R.string.soro_atende, soro.tipos.sorted().map { stringResource(it.titulo) }.joinToString(", ")), fontWeight = FontWeight.SemiBold)
        if (soro.suprido.isNotBlank()) Text(stringResource(R.string.soro_suprido, soro.suprido))
        Text(stringResource(R.string.soro_ligue), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
    }
    val tipo = if (lugar.nome.isNotEmpty() && lugar.tipo != TipoDeLugar.OUTRO && lugar.soro == null) stringResource(lugar.tipo.nome) else null
    listOfNotNull(tipo, lugar.cidade.ifBlank { null }).joinToString(", ").ifEmpty { null }?.let { Text(it, color = fraco) }
    if (lugar.endereco.isNotBlank()) Text(lugar.endereco)
    if (lugar.telefone.isNotBlank()) Text(stringResource(R.string.lugar_telefone, listOfNotNull(lugar.telefone, lugar.soro?.segundoTelefone?.ifBlank { null }).joinToString(" / ")))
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

@Composable
private fun CartaoDoCaminho(viagem: Viagem, acoes: AcoesMapa) = Cartao(viagem.nome.ifEmpty { stringResource(R.string.rota_titulo) }) {
    if (!viagem.pelaTrilha) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Transporte.entries.forEachIndexed { i, transporte ->
            SegmentedButton(viagem.transporte == transporte, { acoes.transporte(transporte) }, SegmentedButtonDefaults.itemShape(i, Transporte.entries.size), icon = {}) {
                Icon(painterResource(transporte.icone()), stringResource(transporte.nome()), Modifier.size(24.dp))
            }
        }
    }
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
            val duasLinhas = with(LocalDensity.current) { letras.headlineSmall.lineHeight.toDp() + letras.bodyLarge.lineHeight.toDp() }
            Column(Modifier.fillMaxWidth().heightIn(min = duasLinhas), Arrangement.Center) {
                if (viagem.calculando || rota == null) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Text(stringResource(R.string.rota_calculando), Modifier.padding(start = 12.dp)) }
                else {
                    Text("${duracaoLegivel(rota.duracao)}, ${distanciaLegivel(rota.total)}", style = letras.headlineSmall, fontWeight = FontWeight.Bold)
                    if (rota.subida >= 30 && viagem.transporte != Transporte.CARRO) Text(stringResource(R.string.rota_subida, rota.subida))
                }
            }
            // Enquanto calcula, o botão só guarda o lugar: o leitor de tela não o anuncia.
            Box(if (viagem.calculando) Modifier.clearAndSetSemantics {} else Modifier) { BotaoCheio(stringResource(R.string.rota_comecar), !viagem.calculando, R.drawable.ic_norte, acoes.comecar) }
        }
    }
    TextButton(onClick = acoes.parar) { Text(stringResource(R.string.cancelar)) }
}

@Composable
private fun FaixaDaManobra(viagem: Viagem) {
    val cores = MaterialTheme.colorScheme
    val andamento = viagem.andamento
    val textos = TextoDaRota(LocalContext.current.resources)
    Surface(shape = MaterialTheme.shapes.large, color = cores.primary, contentColor = cores.onPrimary, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 96.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                andamento == null -> Text(stringResource(R.string.gps_procurando), style = MaterialTheme.typography.titleLarge)
                andamento.situacao == SituacaoNaRota.FORA -> Text(stringResource(if (viagem.pelaTrilha) R.string.rota_volte else R.string.voz_refazendo), style = MaterialTheme.typography.titleLarge)
                else -> {
                    val seta = andamento.proxima.manobra.seta()
                    Icon(painterResource(seta.desenho), null, Modifier.size(56.dp).rotate(seta.graus))
                    Column(Modifier.padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(distanciaLegivel(andamento.metrosAteProxima), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                        Text(textos.instrucao(andamento.proxima), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PainelDaNavegacao(viagem: Viagem, acoes: AcoesMapa) = Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val segundos = viagem.andamento?.segundos ?: viagem.rota!!.duracao
            Text("${duracaoLegivel(segundos)}, ${distanciaLegivel(viagem.andamento?.faltam ?: viagem.rota!!.total)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.rota_chegada_as, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(System.currentTimeMillis() + (segundos * 1000).toLong()))), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BotaoSocorro(stringResource(R.string.parar), Modifier, icone = null, aoTocar = acoes.parar)
    }
}

@Composable
private fun CartaoDaTrilha(t: TrilhaEmCurso, acoes: AcoesMapa) = Cartao(stringResource(if (t.emPausa) R.string.trilha_pausada else R.string.trilha_gravando), Tom.AVISO) {
    Text(stringResource(R.string.trilha_andado, distanciaLegivel(t.trilha.metros), duracaoLegivel(t.trilha.milissegundos / 1000f)))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = acoes.pausarTrilha) { Text(stringResource(if (t.emPausa) R.string.continuar else R.string.baixa_pausar)) }
        TextButton(onClick = acoes.terminarTrilha) { Text(stringResource(R.string.trilha_terminar)) }
    }
}

@Composable
private fun BarraDeDesenho(desenho: Desenho, acoes: AcoesMapa) = Cartao(stringResource(R.string.desenho_titulo)) {
    Text(stringResource(if (desenho.comDedo) R.string.desenho_dedo_texto else R.string.desenho_caneta_texto))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CORES_DA_CANETA.forEach { (cor, nome) -> FilterChip(desenho.cor == cor, { acoes.mudarCor(cor) }, { Text(stringResource(nome)) }, leadingIcon = { Surface(color = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(cor)), shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.size(18.dp)) {} }) }
        FilterChip(desenho.comDedo, acoes.mudarDedo, { Text(stringResource(R.string.desenho_dedo)) })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = acoes.desfazer, enabled = desenho.podeDesfazer) { Text(stringResource(R.string.desenho_desfazer)) }
        TextButton(onClick = acoes.terminarDesenho) { Text(stringResource(R.string.pronto)) }
    }
}
