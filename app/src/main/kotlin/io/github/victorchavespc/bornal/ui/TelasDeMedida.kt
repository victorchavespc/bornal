package io.github.victorchavespc.bornal.ui

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.ferramentas.Cronometros
import io.github.victorchavespc.bornal.nucleo.Barometro
import io.github.victorchavespc.bornal.nucleo.DoseDeCloro
import io.github.victorchavespc.bornal.nucleo.Grandeza
import io.github.victorchavespc.bornal.nucleo.Medidas
import io.github.victorchavespc.bornal.nucleo.Precipitacao
import io.github.victorchavespc.bornal.nucleo.Raio
import io.github.victorchavespc.bornal.nucleo.Respiracao
import io.github.victorchavespc.bornal.nucleo.Unidade
import io.github.victorchavespc.bornal.servicos
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Número com vírgula, com no máximo [casas] decimais e sem zeros sobrando. */
fun Double.escrito(casas: Int, idioma: Locale): String = java.text.NumberFormat.getNumberInstance(idioma).apply { maximumFractionDigits = casas }.format(this)
    // Um triz abaixo de zero arredonda para "-0".
    .let { if (it.any { letra -> letra in '1'..'9' }) it else it.removePrefix("-") }

@Composable
internal fun Double.escrito(casas: Int) = escrito(casas, LocalLocale.current.platformLocale)

/** Aceita vírgula ou ponto, como a pessoa digitar. */
fun String.numero(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

@Composable
fun CampoNumero(valor: String, rotulo: String, modifier: Modifier = Modifier, aoMudar: (String) -> Unit) =
    Campo(valor, aoMudar, modifier, rotulo, erro = valor.isNotBlank() && valor.numero() == null, teclas = KeyboardOptions(keyboardType = KeyboardType.Decimal))

@Composable
fun Fontes(vararg nomes: Int) = Text(
    stringResource(R.string.fonte_curta, nomes.map { stringResource(it) }.joinToString("; ")),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun aCadaSegundo(ligado: Boolean = true): Long {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ligado) { while (ligado) { agora = System.currentTimeMillis(); delay(500) } }
    return agora
}

private fun Long.relogio(): String { val s = (this + 999) / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

data class AcoesAgua(val voltar: () -> Unit = {}, val comecar: (Cronometros.Tipo, Int) -> Unit = { _, _ -> }, val cancelar: (Cronometros.Tipo) -> Unit = {}, val guia: () -> Unit = {})

@Composable
fun TelaAgua(contagens: Map<Cronometros.Tipo, Cronometros.Contagem>, agora: Long, acoes: AcoesAgua) = Tela(titulo = stringResource(R.string.agua_titulo), aoVoltar = acoes.voltar) {
    var dose by rememberSaveable { mutableStateOf(DoseDeCloro.UM) }
    @Composable fun Contar(tipo: Cronometros.Tipo, minutos: Int, texto: String) {
        val contagem = contagens[tipo]
        if (contagem == null) { BotaoCheio(texto, icone = R.drawable.ic_cronometro) { acoes.comecar(tipo, minutos) }; return }
        val falta = contagem.fim - agora
        // Cresce com a letra, para a hora caber dentro.
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), Alignment.Center) {
            AroDeCostura(1f - falta.toFloat() / contagem.duracao, (184 * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)).dp) {
                if (falta > 0) Text(falta.relogio(), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.displayMedium, maxLines = 1, autoSize = TextAutoSize.StepBased(16.sp, MaterialTheme.typography.displayMedium.fontSize))
                else Text(stringResource(tipo.aviso), Modifier.padding(horizontal = 26.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        }
        BotaoContorno(stringResource(if (falta > 0) R.string.cancelar else R.string.feito), icone = if (falta > 0) R.drawable.ic_fechar else R.drawable.ic_certo) { acoes.cancelar(tipo) }
    }
    Text(stringResource(R.string.agua_antes))
    Cartao(stringResource(R.string.agua_ferver)) {
        Text(stringResource(R.string.agua_ferver_texto, DoseDeCloro.FERVURA_MINUTOS))
        Contar(Cronometros.Tipo.FERVURA, DoseDeCloro.FERVURA_MINUTOS, stringResource(R.string.agua_contar_fervura, DoseDeCloro.FERVURA_MINUTOS))
    }
    Cartao(stringResource(R.string.agua_cloro)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DoseDeCloro.entries.forEach { Ficha(stringResource(R.string.litros, it.litros), it == dose) { dose = it } } }
        Text(
            dose.gotas?.let { pluralStringResource(R.plurals.gotas, it, it) } ?: stringResource(if (dose == DoseDeCloro.VINTE) R.string.agua_colher_cha else if (dose == DoseDeCloro.DUZENTOS) R.string.agua_colher_sopa else R.string.agua_ml, dose.mililitros!!),
            style = MaterialTheme.typography.displaySmall,
        )
        Text(stringResource(R.string.agua_cloro_texto))
        Contar(Cronometros.Tipo.CLORO, DoseDeCloro.ESPERA_MINUTOS, stringResource(R.string.agua_contar_cloro, DoseDeCloro.ESPERA_MINUTOS))
    }
    Cartao(stringResource(R.string.agua_pastilha)) { Text(stringResource(R.string.agua_pastilha_texto)) }
    Cartao(stringResource(R.string.agua_sol)) {
        Text(stringResource(R.string.agua_sol_texto))
        Contar(Cronometros.Tipo.SOL, DoseDeCloro.SOL_MINUTOS, stringResource(R.string.agua_contar_sol))
    }
    Miudo(stringResource(R.string.agua_nao_resolve), R.drawable.ic_alerta)
    LembreteDeRiscos(R.string.riscos_tratar_agua)
    BotaoContorno(stringResource(R.string.agua_guia), icone = R.drawable.ic_biblioteca, aoTocar = acoes.guia)
    Fontes(R.string.fonte_ms_dda, R.string.fonte_funasa, R.string.fonte_cdc_agua)
}

@Composable
fun UsarAgua(aoVoltar: () -> Unit, aoGuia: () -> Unit) {
    val contexto = LocalContext.current
    val cronometros = contexto.servicos.cronometros
    val ativas by cronometros.ativas.collectAsStateWithLifecycle()
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    TelaAgua(ativas, aCadaSegundo(ativas.isNotEmpty()), AcoesAgua(
        aoVoltar,
        comecar = { tipo, minutos ->
            cronometros.comecar(tipo, minutos)
            // Sem o aviso, a contagem só aparece com o app aberto: por isso a permissão é pedida aqui.
            if (!Avisos.permitidos(contexto)) pedir.launch(Avisos.PERMISSAO)
        },
        cancelar = cronometros::cancelar, guia = aoGuia,
    ))
}

@Composable
fun TelaRadiacao(inicio: Long, agora: Long, aoVoltar: () -> Unit, aoMarcar: (Long) -> Unit, aoGuia: () -> Unit) = Tela(titulo = stringResource(R.string.radiacao_titulo), aoVoltar = aoVoltar) {
    Text(stringResource(R.string.radiacao_explica))
    if (inicio == 0L) {
        GrandeBotao(stringResource(R.string.radiacao_marcar), icone = R.drawable.ic_cronometro) { aoMarcar(agora) }
    } else {
        val horas = (agora - inicio).coerceAtLeast(0) / 3_600_000.0
        Cartao(tom = Tom.AVISO) {
            Text(stringResource(R.string.radiacao_desde), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.sol_duracao, horas.toLong(), (horas * 60).toLong() % 60), style = MaterialTheme.typography.displayMedium)
            Text(
                if (horas < 1) stringResource(R.string.radiacao_no_alto) else stringResource(R.string.radiacao_resta, (Precipitacao.fracao(1.0, horas) * 100).let { it.escrito(if (it < 1) 2 else 0) }),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(if (horas < 24) R.string.radiacao_fique else R.string.radiacao_depois))
        }
        Text(stringResource(R.string.radiacao_acertar))
        fun acertar(minutos: Int) = aoMarcar((inicio + minutos * 60_000L).coerceAtMost(agora))
        LadoALado({ BotaoContorno(stringResource(R.string.radiacao_mais_cedo)) { acertar(-60) } }, { BotaoContorno(stringResource(R.string.radiacao_mais_tarde)) { acertar(10) } })
        BotaoContorno(stringResource(R.string.radiacao_zerar), perigo = true, icone = R.drawable.ic_apagar) { aoMarcar(0) }
    }
    Cartao(stringResource(R.string.radiacao_regra)) {
        listOf(R.string.radiacao_1h to 1.0, R.string.radiacao_7h to 7.0, R.string.radiacao_2d to 49.0, R.string.radiacao_2s to 343.0).forEach { (nome, h) ->
            Dado(stringResource(nome), stringResource(R.string.porcento, (Precipitacao.fracao(1.0, h) * 100).escrito(1)))
        }
    }
    Fraco(stringResource(R.string.radiacao_limite))
    BotaoContorno(stringResource(R.string.radiacao_guia), icone = R.drawable.ic_biblioteca, aoTocar = aoGuia)
    Fontes(R.string.fonte_remm, R.string.fonte_ready_nuclear)
}

@Composable
fun UsarRadiacao(aoVoltar: () -> Unit, aoGuia: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    var inicio by remember { mutableLongStateOf(ajustes.explosaoEm) }
    TelaRadiacao(inicio, aCadaSegundo(), aoVoltar, { inicio = it; ajustes.explosaoEm = it }, aoGuia)
}

@Composable
fun TelaRaio(clarao: Long?, agora: Long, medidas: List<Double>, aoVoltar: () -> Unit, aoTocar: () -> Unit, aoGuia: () -> Unit) = Tela(titulo = stringResource(R.string.raio_titulo), aoVoltar = aoVoltar) {
    Text(stringResource(if (clarao == null) R.string.raio_como else R.string.raio_espere), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    // O aro se completa em 30 segundos, o trovão de um raio a 10 km.
    Disco(
        if (clarao == null) stringResource(R.string.raio_vi) else stringResource(R.string.raio_ouvi, ((agora - clarao) / 1000.0).escrito(0)), if (clarao == null) R.drawable.ic_raio else R.drawable.ic_voz,
        ligado = clarao != null, parte = if (clarao == null) 0f else (agora - clarao) / 30_000f, aoTocar = aoTocar,
    )
    medidas.lastOrNull()?.let { km ->
        Text(stringResource(R.string.raio_distancia, km.escrito(1)), Modifier.fillMaxWidth(), style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
        if (medidas.size > 1) {
            val diferenca = km - medidas[medidas.lastIndex - 1]
            Text(stringResource(if (abs(diferenca) < 0.5) R.string.raio_igual else if (diferenca < 0) R.string.raio_perto else R.string.raio_longe), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        }
    }
    Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.raio_abrigo)) }
    BotaoContorno(stringResource(R.string.raio_guia), icone = R.drawable.ic_biblioteca, aoTocar = aoGuia)
    Fontes(R.string.fonte_nws_raio)
}

@Composable
fun UsarRaio(aoVoltar: () -> Unit, aoGuia: () -> Unit) {
    var clarao by remember { mutableStateOf<Long?>(null) }
    var medidas by remember { mutableStateOf(emptyList<Double>()) }
    var agora by remember { mutableLongStateOf(0L) }
    LaunchedEffect(clarao) {
        val inicio = clarao ?: return@LaunchedEffect
        while (true) {
            agora = SystemClock.elapsedRealtime()
            // Trovão quase nunca se ouve além de 1 minuto: a pessoa esqueceu ou não ouviu.
            if (agora - inicio > 90_000) { clarao = null; return@LaunchedEffect }
            delay(100)
        }
    }
    TelaRaio(clarao, agora, medidas, aoVoltar, aoTocar = {
        val inicio = clarao
        val t = SystemClock.elapsedRealtime()
        if (inicio == null) { agora = t; clarao = t } else { medidas = medidas + Raio.distanciaKm((t - inicio) / 1000.0); clarao = null }
    }, aoGuia)
}

data class EstadoBarometro(val existe: Boolean, val pressao: Double?, val leituras: List<Barometro.Leitura>, val noMar: Double, val vigiando: Boolean)
data class AcoesBarometro(val voltar: () -> Unit = {}, val vigiar: (Boolean) -> Unit = {}, val calibrar: (Double) -> Unit = {})

@Composable
fun TelaBarometro(estado: EstadoBarometro, acoes: AcoesBarometro) = Tela(titulo = stringResource(R.string.barometro_titulo), aoVoltar = acoes.voltar) {
    if (!estado.existe) { Text(stringResource(R.string.barometro_sem)); return@Tela }
    if (estado.pressao == null) return@Tela
    Text(stringResource(R.string.barometro_hpa, estado.pressao.escrito(1)), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.displayMedium)
    val tendencia = Barometro.tendencia(estado.leituras)
    Cartao(stringResource(R.string.barometro_tempo), if (tendencia != null && tendencia <= Barometro.QUEDA_RAPIDA) Tom.ERRO else Tom.NEUTRO) {
        Text(
            stringResource(
                when {
                    tendencia == null -> R.string.barometro_juntando
                    tendencia <= Barometro.QUEDA_RAPIDA -> R.string.barometro_queda_rapida
                    tendencia <= -1.6 -> R.string.barometro_queda
                    tendencia < 1.6 -> R.string.barometro_estavel
                    else -> R.string.barometro_subida
                },
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        if (tendencia != null) Text(stringResource(R.string.barometro_variacao, tendencia.escrito(1)))
        if (estado.leituras.size > 2) Grafico(estado.leituras)
    }
    Grupo { Chave(stringResource(R.string.barometro_vigiar), stringResource(R.string.barometro_vigiar_texto), estado.vigiando, acoes.vigiar) }
    LembreteDeRiscos(R.string.riscos_sensor)
    Cartao(stringResource(R.string.barometro_altitude)) {
        Text(stringResource(R.string.metros, Barometro.altitude(estado.pressao, estado.noMar).roundToInt()), style = MaterialTheme.typography.displaySmall)
        Fraco(stringResource(R.string.barometro_calibrar_texto))
        var conhecida by rememberSaveable { mutableStateOf("") }
        CampoNumero(conhecida, stringResource(R.string.barometro_altitude_daqui)) { conhecida = it }
        val metros = conhecida.numero()?.takeIf { it in -400.0..9000.0 }
        BotaoContorno(stringResource(R.string.barometro_calibrar), habilitado = metros != null) { if (metros != null) { acoes.calibrar(metros); conhecida = "" } }
    }
    Fontes(R.string.fonte_met_office)
}

@Composable
private fun Grafico(leituras: List<Barometro.Leitura>) {
    val cor = LocalContentColor.current
    val descricao = stringResource(R.string.barometro_grafico)
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(vertical = 8.dp).semantics { contentDescription = descricao }) {
        val inicio = leituras.first().instante; val fim = leituras.last().instante.coerceAtLeast(inicio + 1)
        // Faixa mínima de 4 hPa, para uma variação à toa não parecer tempestade.
        val meio = (leituras.minOf { it.pressao } + leituras.maxOf { it.pressao }) / 2
        val meia = ((leituras.maxOf { it.pressao } - leituras.minOf { it.pressao }) / 2).coerceAtLeast(2.0)
        val linha = Path()
        leituras.forEachIndexed { i, l ->
            val p = Offset(((l.instante - inicio).toDouble() / (fim - inicio) * size.width).toFloat(), ((0.5 - (l.pressao - meio) / meia / 2) * size.height).toFloat())
            if (i == 0) linha.moveTo(p.x, p.y) else linha.lineTo(p.x, p.y)
        }
        costura(cor.copy(alpha = 0.35f), size.height - 1.dp.toPx())
        drawPath(linha, cor, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val ultima = Offset(size.width, ((0.5 - (leituras.last().pressao - meio) / meia / 2) * size.height).toFloat())
        drawCircle(cor, 5.dp.toPx(), ultima.copy(x = ultima.x - 3.dp.toPx()))
    }
}

@Composable
fun UsarBarometro(aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val vigia = servicos.vigia
    val pressao by remember { servicos.sensores.pressao() }.collectAsStateWithLifecycle(null)
    val leituras by vigia.leituras.collectAsStateWithLifecycle()
    val ligado by vigia.ligado.collectAsStateWithLifecycle()
    var noMar by remember { mutableStateOf(vigia.noMar) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(pressao == null) { while (true) { pressao?.let { vigia.anotar(it.toDouble()) }; delay(60_000) } }
    TelaBarometro(
        EstadoBarometro(servicos.sensores.temBarometro, pressao?.let { (it * 10).roundToInt() / 10.0 }, leituras, noMar, ligado),
        AcoesBarometro(
            aoVoltar,
            vigiar = {
                vigia.ligar(it)
                if (it && !Avisos.permitidos(contexto)) pedir.launch(Avisos.PERMISSAO)
            },
            calibrar = { metros -> pressao?.let { noMar = Barometro.noNivelDoMar(it.toDouble(), metros); vigia.noMar = noMar } },
        ),
    )
}

data class EstadoNivel(val existe: Boolean, val mira: Double, val lado: Double, val inclinacao: Double, val topo: Double? = null, val base: Double? = null)

@Composable
fun TelaNivel(estado: EstadoNivel, aoVoltar: () -> Unit, aoMarcarTopo: () -> Unit, aoMarcarBase: () -> Unit) = Tela(titulo = stringResource(R.string.nivel_titulo), aoVoltar = aoVoltar) {
    if (!estado.existe) { Text(stringResource(R.string.nivel_sem)); return@Tela }
    val cores = MaterialTheme.colorScheme
    val nivelado = abs(estado.mira) < 0.5 && abs(estado.lado) < 0.5
    // O aro se costura inteiro quando o aparelho fica nivelado.
    AroDeCostura(if (nivelado) 1f else 0f, 252.dp, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp), pontos = 30) { Canvas(Modifier.padding(15.dp).fillMaxSize()) {
        val raio = size.minDimension / 2
        drawCircle(if (nivelado) cores.primaryContainer else cores.surfaceContainer, raio)
        drawLine(cores.outlineVariant, center - Offset(raio, 0f), center + Offset(raio, 0f), 1.dp.toPx()); drawLine(cores.outlineVariant, center - Offset(0f, raio), center + Offset(0f, raio), 1.dp.toPx())
        drawCircle(cores.outline, raio * 0.24f, style = Stroke(1.5.dp.toPx()))
        // A bolha sobe para o lado mais alto, como no nível de pedreiro. 15 graus levam até a borda.
        val x = (estado.lado / 15).coerceIn(-1.0, 1.0); val y = (-estado.mira / 15).coerceIn(-1.0, 1.0)
        drawCircle(if (nivelado) cores.primary else cores.secondary, raio * 0.18f, center + Offset((x * raio * 0.8).toFloat(), (y * raio * 0.8).toFloat()))
    } }
    Cartao {
        Dado(stringResource(R.string.nivel_comprida), stringResource(R.string.graus, estado.mira.escrito(1)))
        Dado(stringResource(R.string.nivel_curta), stringResource(R.string.graus, estado.lado.escrito(1)))
        Dado(stringResource(R.string.nivel_rampa), stringResource(R.string.nivel_rampa_valor, estado.inclinacao.escrito(0), if (estado.inclinacao < 80) (Math.tan(Math.toRadians(estado.inclinacao)) * 100).escrito(0) else "—"))
    }
    Cartao(stringResource(R.string.altura_titulo)) {
        Text(stringResource(R.string.altura_como))
        var distancia by rememberSaveable { mutableStateOf("") }
        CampoNumero(distancia, stringResource(R.string.altura_distancia)) { distancia = it }
        Text(stringResource(R.string.graus, estado.mira.escrito(1)), style = MaterialTheme.typography.displaySmall)
        @Composable fun Marcar(nome: Int, valor: Double?, aoMarcar: () -> Unit) = BotaoContorno(stringResource(nome) + (valor?.let { ": " + stringResource(R.string.graus, it.escrito(1)) } ?: ""), aoTocar = aoMarcar)
        LadoALado({ Marcar(R.string.altura_topo, estado.topo, aoMarcarTopo) }, { Marcar(R.string.altura_base, estado.base, aoMarcarBase) })
        val metros = distancia.numero()
        if (metros != null && metros > 0 && estado.topo != null && estado.base != null) {
            val altura = Medidas.altura(metros, estado.topo, estado.base)
            Text(if (altura > 0) stringResource(R.string.altura_resultado, altura.escrito(1)) else stringResource(R.string.altura_invertida), style = MaterialTheme.typography.headlineSmall)
        }
    }
    LembreteDeRiscos(R.string.riscos_sensor)
}

@Composable
fun UsarNivel(aoVoltar: () -> Unit) {
    val sensores = LocalContext.current.servicos.sensores
    val leitura by remember { sensores.nivel() }.collectAsStateWithLifecycle(null)
    var topo by remember { mutableStateOf<Double?>(null) }
    var base by remember { mutableStateOf<Double?>(null) }
    val a = leitura?.atitude
    TelaAcesa()
    TelaNivel(EstadoNivel(sensores.temNivel, a?.mira ?: 0.0, a?.lado ?: 0.0, a?.inclinacao ?: 0.0, topo, base), aoVoltar, { topo = a?.mira }, { base = a?.mira })
}

@Composable
fun TelaConversor(aoVoltar: () -> Unit) = Tela(titulo = stringResource(R.string.conversor_titulo), aoVoltar = aoVoltar) {
    var grandeza by rememberSaveable { mutableStateOf(Grandeza.COMPRIMENTO) }
    var de by rememberSaveable { mutableStateOf(Unidade.QUILOMETRO) }
    var valor by rememberSaveable { mutableStateOf("1") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Grandeza.entries.forEach { g -> Ficha(stringResource(g.nome()), g == grandeza) { grandeza = g; de = Unidade.entries.first { it.grandeza == g } } }
    }
    CampoNumero(valor, stringResource(R.string.conversor_valor, de.simbolo)) { valor = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Unidade.entries.filter { it.grandeza == grandeza }.forEach { u -> Ficha(u.simbolo, u == de) { de = u } }
    }
    val numero = valor.numero()
    if (numero != null) Cartao {
        Unidade.entries.filter { it.grandeza == grandeza && it != de }.forEach { para ->
            val resultado = de.converter(numero, para)
            Dado(para.simbolo, resultado.escrito(if (abs(resultado) >= 100) 1 else if (abs(resultado) >= 1) 3 else 6))
        }
    }
}

private fun Grandeza.nome() = when (this) {
    Grandeza.COMPRIMENTO -> R.string.grandeza_comprimento
    Grandeza.MASSA -> R.string.grandeza_massa
    Grandeza.VOLUME -> R.string.grandeza_volume
    Grandeza.TEMPERATURA -> R.string.grandeza_temperatura
    Grandeza.VELOCIDADE -> R.string.grandeza_velocidade
    Grandeza.PRESSAO -> R.string.grandeza_pressao
    Grandeza.AREA -> R.string.grandeza_area
    Grandeza.ENERGIA -> R.string.grandeza_energia
}

@Composable
fun TelaRespiracao(momento: Respiracao.Momento?, minutos: Int, aoVoltar: () -> Unit, aoTocar: () -> Unit) = Tela(
    titulo = stringResource(R.string.respiracao_titulo), aoVoltar = aoVoltar,
    rodape = { GrandeBotao(stringResource(if (momento == null) R.string.respiracao_comecar else R.string.parar), cheio = momento == null, icone = if (momento == null) R.drawable.ic_respiracao else R.drawable.ic_parar, aoTocar = aoTocar) },
) {
    val cores = MaterialTheme.colorScheme
    // No aro, quanto já foi dos minutos recomendados; dentro dele, o fôlego. Sempre no mesmo lugar: ao começar, só o texto embaixo troca.
    AroDeCostura(minutos / Respiracao.MINUTOS.toFloat(), 300.dp, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp), pontos = 6 * Respiracao.MINUTOS) {
        val tamanho = when { momento == null -> 0f; momento.inspirando -> momento.parte; else -> 1 - momento.parte }
        Canvas(Modifier.padding(16.dp).fillMaxSize()) {
            drawCircle(cores.surfaceContainer)
            drawCircle(cores.primaryContainer, size.minDimension / 2 * (0.42f + 0.58f * tamanho))
            drawCircle(cores.primary, size.minDimension / 2 * (0.30f + 0.52f * tamanho))
        }
    }
    if (momento == null) Text(stringResource(R.string.respiracao_como, Respiracao.CONTAGEM, Respiracao.MINUTOS), style = MaterialTheme.typography.titleLarge)
    else Text(
        stringResource(if (momento.inspirando) R.string.respiracao_puxe else R.string.respiracao_solte), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
        style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center,
    )
    if (momento != null) Text("${momento.conta}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
    if (minutos > 0) Text(pluralStringResource(R.plurals.respiracao_minutos, minutos, minutos), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    Miudo(stringResource(R.string.respiracao_alerta), R.drawable.ic_alerta)
    Fontes(R.string.fonte_nhs)
}

@Composable
fun UsarRespiracao(aoVoltar: () -> Unit) {
    val vibracao = LocalContext.current.let { remember { io.github.victorchavespc.bornal.som.Vibracao(it) } }
    var inicio by remember { mutableStateOf<Long?>(null) }
    var tempo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(inicio) { val t0 = inicio ?: return@LaunchedEffect; while (true) withFrameMillis { tempo = SystemClock.elapsedRealtime() - t0 } }
    val momento = inicio?.let { Respiracao.em(tempo) }
    // A vibração marca a virada, para dar para seguir de olhos fechados: longa ao puxar, curta ao soltar.
    LaunchedEffect(momento?.inspirando) { momento?.let { vibracao.vibrar(if (it.inspirando) 250 else 80, 90) } }
    if (inicio != null) TelaAcesa()
    TelaRespiracao(momento, (tempo / 60_000).toInt(), aoVoltar) { tempo = 0; inicio = if (inicio == null) SystemClock.elapsedRealtime() else null }
}
