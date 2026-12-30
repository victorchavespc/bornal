package io.github.victorchavespc.bornal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Atitude
import io.github.victorchavespc.bornal.nucleo.Capital
import io.github.victorchavespc.bornal.nucleo.CartaDoCeu
import io.github.victorchavespc.bornal.nucleo.Ceu
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Planeta
import io.github.victorchavespc.bornal.nucleo.Posicao
import io.github.victorchavespc.bornal.servicos
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext

/** Como está a localização: para a tela pedir só o que falta. */
data class EstadoLocal(val permitida: Boolean, val ligada: Boolean, val posicao: Localizacao.Posicao?)

/** Posição do GPS enquanto a tela está aberta, e o pedido de permissão para o botão. */
@Composable
fun lembrarLocal(): Pair<EstadoLocal, () -> Unit> {
    val contexto = LocalContext.current
    val local = contexto.servicos.localizacao
    var permitida by remember { mutableStateOf(local.permitida()) }
    var ligada by remember { mutableStateOf(local.ligada()) }
    LifecycleResumeEffect(Unit) {
        permitida = local.permitida(); ligada = local.ligada()
        onPauseOrDispose { }
    }
    val posicao by remember(permitida, ligada) { if (permitida) local.acompanhar() else emptyFlow() }.collectAsStateWithLifecycle(null)
    val pedido = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { respostas ->
        permitida = respostas.values.any { it }
        // Negada de vez: o Android não mostra mais a pergunta, só a tela do app resolve.
        if (!permitida) contexto.abrir(contexto.telaDoApp())
    }
    return EstadoLocal(permitida, ligada, posicao) to {
        if (permitida) contexto.abrir(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) else pedido.launch(Localizacao.PERMISSOES)
    }
}

data class EstadoBussola(
    /** Nulo quando o aparelho não tem bússola. */
    val rumoMagnetico: Double?, val confiavel: Boolean = true, val campo: Float? = null, val declinacao: Float? = null, val local: EstadoLocal = EstadoLocal(false, true, null),
    val temBussola: Boolean = true,
)

@Composable
fun TelaBussola(estado: EstadoBussola, aoVoltar: () -> Unit, aoLiberar: () -> Unit, aoCopiar: (String) -> Unit, aoEnviar: (String) -> Unit) = Tela(titulo = stringResource(R.string.bussola_titulo), aoVoltar = aoVoltar) {
    // Com a posição dá para corrigir para o norte verdadeiro, o dos mapas.
    val rumo = estado.rumoMagnetico?.let { Atitude.volta(it + (estado.declinacao ?: 0f)) }
    if (!estado.temBussola) Text(stringResource(R.string.bussola_sem))
    else if (rumo != null) {
        Text(
            stringResource(R.string.bussola_rumo, rumo.roundToInt() % 360, Atitude.ponto(rumo)), Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center,
        )
        Rosa(rumo)
        Text(
            stringResource(if (estado.declinacao == null) R.string.bussola_magnetico else R.string.bussola_verdadeiro), Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (estado.campo != null && estado.campo !in 20f..70f) Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.bussola_ima)) }
        else if (!estado.confiavel) Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.bussola_calibrar)) }
    }
    CartaoDePosicao(estado.local, aoLiberar, aoCopiar, aoEnviar)
    LembreteDeRiscos(R.string.riscos_sensor)
}

@Composable
private fun CartaoDePosicao(local: EstadoLocal, aoLiberar: () -> Unit, aoCopiar: (String) -> Unit, aoEnviar: (String) -> Unit) = Cartao(stringResource(R.string.posicao_titulo)) {
    val posicao = local.posicao
    when {
        !local.permitida -> { Text(stringResource(R.string.posicao_permitir)); BotaoCheio(stringResource(R.string.posicao_liberar), icone = R.drawable.ic_posicao, aoTocar = aoLiberar) }
        !local.ligada -> { Text(stringResource(R.string.posicao_desligada)); BotaoCheio(stringResource(R.string.posicao_ligar), icone = R.drawable.ic_posicao, aoTocar = aoLiberar) }
        posicao == null -> Trabalhando(stringResource(R.string.posicao_procurando))
        else -> {
            Text(posicao.lugar.decimal(), style = MaterialTheme.typography.headlineSmall)
            Text(posicao.lugar.grausMinutosSegundos())
            posicao.lugar.utm()?.let { Text(stringResource(R.string.posicao_utm, it)) }
            val hora = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(posicao.instante))
            Text(
                stringResource(R.string.posicao_erro, posicao.erro.roundToInt(), hora) + (posicao.altitude?.let { " " + stringResource(R.string.posicao_altitude, it.roundToInt()) } ?: ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LadoALado(
                { BotaoContorno(stringResource(R.string.copiar), icone = R.drawable.ic_copiar) { aoCopiar(posicao.lugar.decimal()) } },
                { BotaoContorno(stringResource(R.string.enviar), icone = R.drawable.ic_enviar) { aoEnviar("${posicao.lugar.decimal()}\nhttps://maps.google.com/?q=${posicao.lugar.decimal().replace(" ", "")}") } },
            )
        }
    }
}

/** Rosa dos ventos que gira; o traço fixo no alto é para onde o aparelho aponta. */
@Composable
private fun Rosa(rumo: Double) {
    val cores = MaterialTheme.colorScheme
    val medidor = rememberTextMeasurer()
    val letra = MaterialTheme.typography.headlineSmall
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 18.dp).aspectRatio(1f)) {
        val raio = size.minDimension / 2
        fun ponto(graus: Double, distancia: Float): Offset {
            val a = Math.toRadians(graus - rumo)
            return center + Offset((sin(a) * raio * distancia).toFloat(), (-cos(a) * raio * distancia).toFloat())
        }
        drawCircle(cores.surfaceContainer, raio)
        for (graus in 0 until 360 step 10) {
            val grande = graus % 30 == 0
            drawLine(if (grande) cores.onSurface else cores.outline, ponto(graus.toDouble(), 0.95f), ponto(graus.toDouble(), if (grande) 0.86f else 0.91f), if (grande) 5f else 2.5f, StrokeCap.Round)
        }
        listOf("N" to 0, "L" to 90, "S" to 180, "O" to 270).forEach { (nome, graus) -> escrever(medidor, nome, letra.copy(color = if (graus == 0) cores.error else cores.onSurface), ponto(graus.toDouble(), 0.72f)) }
        // Agulha talhada: cada metade tem um lado cheio e um lado em riscos, como a rosa dos ventos dos folhetos.
        fun lasca(cantos: List<Offset>) = Path().apply { cantos.forEachIndexed { i, c -> if (i == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y) }; close() }
        listOf(0.0 to cores.error, 180.0 to cores.outline).forEach { (sentido, cor) ->
            val ponta = ponto(sentido, 0.58f)
            drawPath(lasca(listOf(ponta, ponto(sentido + 90, 0.12f), center)), cor)
            drawPath(lasca(listOf(ponta, ponto(sentido - 90, 0.12f), center)), cor.copy(alpha = 0.55f))
        }
        drawCircle(cores.surfaceContainer, raio * 0.045f)
        drawLine(cores.primary, center + Offset(0f, -raio * 0.99f), center + Offset(0f, -raio * 0.83f), 5.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.escrever(medidor: TextMeasurer, texto: String, estilo: TextStyle, centro: Offset) {
    val medida = medidor.measure(texto, estilo)
    drawText(medida, topLeft = centro - Offset(medida.size.width / 2f, medida.size.height / 2f))
}

@Composable
fun UsarBussola(aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val sensores = contexto.servicos.sensores
    val leitura by remember { sensores.bussola() }.collectAsStateWithLifecycle(null)
    val campo by remember { sensores.campo() }.collectAsStateWithLifecycle(null)
    val (local, liberar) = lembrarLocal()
    val declinacao = remember(local.posicao?.lugar) { local.posicao?.let(Localizacao::declinacao) }
    TelaAcesa()
    TelaBussola(
        EstadoBussola(suavizar(leitura?.atitude?.rumo), leitura?.confiavel != false, campo, declinacao, local, sensores.temBussola), aoVoltar, liberar,
        aoCopiar = { contexto.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, it)) },
        aoEnviar = contexto::enviarTexto,
    )
}

/** Tira o tremor da agulha sem atrasar giros grandes. */
@Composable
private fun suavizar(rumo: Double?): Double? {
    val guardado = remember { doubleArrayOf(Double.NaN) }
    if (rumo == null) return null
    guardado[0] = if (guardado[0].isNaN()) rumo else Atitude.volta(guardado[0] + Atitude.giro(guardado[0], rumo) * 0.25)
    return guardado[0]
}

/** De onde se olha o céu: o GPS ou, sem ele, a capital escolhida. */
@Composable
private fun EscolhaDeLugar(local: EstadoLocal, capital: Capital, aoLiberar: () -> Unit, aoEscolher: (Capital) -> Unit) {
    if (local.posicao != null) { Miudo(stringResource(R.string.ceu_pelo_gps, local.posicao.lugar.decimal()), R.drawable.ic_posicao); return }
    var aberto by remember { mutableStateOf(false) }
    @Composable fun Lugares() = Box(propagateMinConstraints = true) {
        BotaoContorno(stringResource(R.string.ceu_lugar, capital.nome)) { aberto = true }
        DropdownMenu(aberto, { aberto = false }, shape = MaterialTheme.shapes.medium) { Capital.entries.forEach { DropdownMenuItem({ Text(it.nome) }, { aoEscolher(it); aberto = false }) } }
    }
    if (local.permitida && local.ligada) Lugares()
    else LadoALado({ Lugares() }, { BotaoContorno(stringResource(R.string.ceu_usar_gps), icone = R.drawable.ic_posicao, aoTocar = aoLiberar) })
}

data class EstadoSolELua(val agora: Long, val local: EstadoLocal, val capital: Capital) {
    val lugar: Lugar get() = local.posicao?.lugar ?: capital.lugar
}

@Composable
fun TelaSolELua(estado: EstadoSolELua, aoVoltar: () -> Unit, aoLiberar: () -> Unit, aoEscolher: (Capital) -> Unit) = Tela(titulo = stringResource(R.string.sol_titulo), aoVoltar = aoVoltar) {
    val (lat, lon) = estado.lugar
    val minuto = estado.agora / 60_000
    val fuso = TimeZone.getDefault().getOffset(estado.agora).toLong()
    val dia = remember(minuto, estado.lugar) { Ceu.dia(estado.agora, lat, lon, fuso) }
    val clareia = remember(minuto, estado.lugar) { Ceu.quandoClareia(estado.agora, lat, lon, fuso) }
    val sol = Ceu.sol(estado.agora, lat, lon)
    val lua = Ceu.lua(estado.agora, lat, lon)
    val (iluminada, crescendo) = Ceu.fase(estado.agora)
    fun hora(t: Long?) = t?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: "—"
    val resta = dia.por?.minus(estado.agora)?.takeIf { it > 0 && estado.agora > (dia.nascer ?: 0) }
    Cartao(tom = Tom.AVISO) {
        Text(stringResource(if (resta != null) R.string.sol_resta else R.string.sol_noite), style = MaterialTheme.typography.titleMedium)
        if (resta != null) Text(stringResource(R.string.sol_duracao, resta / 3_600_000, resta / 60_000 % 60), style = MaterialTheme.typography.displayMedium)
        if (clareia != null) Text(stringResource(R.string.sol_clareia, hora(clareia)))
        else if (dia.crepusculoFim?.let { it > estado.agora } == true) Text(stringResource(R.string.sol_crepusculo, hora(dia.crepusculoFim)))
    }
    Cartao(stringResource(R.string.sol_sol)) {
        ArcoDoSol(dia.nascer, dia.por, estado.agora)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            listOf(Triple(R.string.sol_nasce, dia.nascer, TextAlign.Start), Triple(R.string.sol_meio_dia, dia.meioDia, TextAlign.Center), Triple(R.string.sol_se_poe, dia.por, TextAlign.End)).forEach { (nome, quando, lado) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                    Text(stringResource(nome), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, textAlign = lado)
                    Text(hora(quando), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = lado)
                }
            }
        }
        Dado(stringResource(R.string.sol_agora), onde(sol))
    }
    Cartao(stringResource(R.string.sol_lua)) {
        val fase = when {
            iluminada < 0.03 -> R.string.lua_nova
            iluminada > 0.97 -> R.string.lua_cheia
            crescendo -> R.string.lua_crescente
            else -> R.string.lua_minguante
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // No hemisfério sul, a lua que cresce acende primeiro o lado esquerdo.
            FaseDaLua(iluminada, luzADireita = crescendo == (lat >= 0))
            Column(Modifier.padding(start = 16.dp)) {
                Text(stringResource(fase), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.lua_iluminada, (iluminada * 100).roundToInt()))
            }
        }
        Dado(stringResource(R.string.sol_agora), onde(lua))
    }
    Fraco(stringResource(R.string.sol_norte, Atitude.ponto(sol.azimute), sol.azimute.roundToInt()))
    EscolhaDeLugar(estado.local, estado.capital, aoLiberar, aoEscolher)
}

/** O caminho do sol, do nascer ao se pôr: pespontado onde ele já passou, apagado no que falta. */
@Composable
private fun ArcoDoSol(nasce: Long?, poe: Long?, agora: Long) {
    if (nasce == null || poe == null || poe <= nasce) return
    val cores = MaterialTheme.colorScheme
    val parte = ((agora - nasce).toDouble() / (poe - nasce)).toFloat()
    Canvas(Modifier.fillMaxWidth().height(124.dp).clearAndSetSemantics { }) {
        val chao = size.height - 10.dp.toPx(); val largo = size.width / 2 - 18.dp.toPx(); val alto = chao - 20.dp.toPx()
        fun ponto(t: Float): Offset { val a = Math.PI * (1 - t); return Offset(center.x + (largo * cos(a)).toFloat(), chao - (alto * sin(a)).toFloat()) }
        val pontos = 26
        repeat(pontos) { i ->
            val meio = (i + 0.5f) / pontos
            drawLine(if (meio < parte) cores.secondary else cores.outlineVariant, ponto(meio - 0.25f / pontos), ponto(meio + 0.25f / pontos), 3.5.dp.toPx(), StrokeCap.Round)
        }
        costura(cores.outline, chao)
        if (parte in 0f..1f) {
            val sol = ponto(parte)
            drawCircle(cores.surfaceContainer, 19.dp.toPx(), sol)
            drawCircle(cores.secondary, 8.dp.toPx(), sol)
            repeat(8) { i ->
                val a = Math.PI * i / 4
                fun raio(r: Float) = sol + Offset((cos(a) * r.dp.toPx()).toFloat(), (sin(a) * r.dp.toPx()).toFloat())
                drawLine(cores.secondary, raio(11.5f), raio(15f), 2.5.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** O disco da lua como ela está agora. [iluminada] vai de 0 a 1. */
@Composable
private fun FaseDaLua(iluminada: Double, luzADireita: Boolean) {
    val cores = MaterialTheme.colorScheme
    Canvas(Modifier.size(64.dp).clearAndSetSemantics { }) {
        val raio = size.minDimension / 2 - 1.dp.toPx(); val lado = if (luzADireita) 1 else -1
        drawCircle(cores.surfaceContainerHighest, raio)
        val luz = Path()
        // Desce pela borda acesa e volta pela linha da sombra, que é uma meia elipse.
        for (i in 0..40) { val a = Math.PI * i / 40; val p = center + Offset((lado * raio * sin(a)).toFloat(), (-raio * cos(a)).toFloat()); if (i == 0) luz.moveTo(p.x, p.y) else luz.lineTo(p.x, p.y) }
        for (i in 40 downTo 0) { val a = Math.PI * i / 40; luz.lineTo(center.x + (lado * raio * (1 - 2 * iluminada) * sin(a)).toFloat(), center.y + (-raio * cos(a)).toFloat()) }
        luz.close()
        drawPath(luz, cores.secondary)
        drawCircle(cores.outlineVariant, raio, style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun onde(posicao: Posicao) = if (posicao.altura < 0) stringResource(R.string.sol_abaixo) else stringResource(R.string.sol_onde, posicao.altura.roundToInt(), Atitude.ponto(posicao.azimute))

/** Nome à esquerda, valor à direita. */
@Composable
fun Dado(nome: String, valor: String) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(nome, Modifier.padding(end = 8.dp)); Text(valor, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
}

@Composable
private fun lembrarAgora(intervalo: Long): Long {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(intervalo) { while (true) { agora = System.currentTimeMillis(); delay(intervalo) } }
    return agora
}

@Composable
fun UsarSolELua(aoVoltar: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    val (local, liberar) = lembrarLocal()
    var capital by remember { mutableStateOf(ajustes.capital()) }
    TelaSolELua(EstadoSolELua(lembrarAgora(15_000), local, capital), aoVoltar, liberar) { capital = it; ajustes.capitalEscolhida = it.name }
}

data class EstadoCeu(val agora: Long, val lugar: Lugar, val carta: CartaDoCeu?, val rumo: Double?, val local: EstadoLocal, val capital: Capital)

@Composable
fun TelaCeu(estado: EstadoCeu, aoVoltar: () -> Unit, aoLiberar: () -> Unit, aoEscolher: (Capital) -> Unit) = Tela(titulo = stringResource(R.string.ceu_titulo), aoVoltar = aoVoltar) {
    var adiante by rememberSaveable { mutableFloatStateOf(0f) }
    var virado by rememberSaveable { mutableFloatStateOf(180f) }
    val instante = estado.agora + (adiante * 3_600_000).toLong()
    val rumo = estado.rumo ?: virado.toDouble()
    if (estado.carta != null) Abobada(estado.carta, instante, estado.lugar, rumo)
    Fraco(stringResource(R.string.ceu_como, Atitude.ponto(rumo)))
    Cartao {
        Text(stringResource(R.string.ceu_hora, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(instante))), style = MaterialTheme.typography.titleLarge)
        Regua(adiante, stringResource(R.string.ceu_adiantar), faixa = 0f..12f) { adiante = it }
        if (estado.rumo == null) {
            Text(stringResource(R.string.ceu_virar), style = MaterialTheme.typography.titleMedium)
            Regua(virado, stringResource(R.string.ceu_virar), faixa = 0f..359f) { virado = it }
        }
    }
    EscolhaDeLugar(estado.local, estado.capital, aoLiberar, aoEscolher)
}

internal fun Modifier.nomeado(nome: String) = semantics { contentDescription = nome }

@Composable
private fun Abobada(carta: CartaDoCeu, instante: Long, lugar: Lugar, rumo: Double) {
    val medidor = rememberTextMeasurer(64)
    val cores = MaterialTheme.colorScheme
    val pequena = MaterialTheme.typography.labelMedium
    val nomesDosPlanetas = Planeta.entries.associateWith { stringResource(it.nome()) }
    val nomeSol = stringResource(R.string.sol_sol); val nomeLua = stringResource(R.string.sol_lua); val nomePolo = stringResource(R.string.ceu_polo_sul)
    val descricao = stringResource(R.string.ceu_titulo)
    // Na luz vermelha, qualquer outra cor estragaria a visão no escuro.
    val vermelha = LocalLuzVermelha.current
    fun cor(normal: Long) = if (vermelha) cores.onSurface else Color(normal)
    val clara = cor(0xFFFFFFFF); val cinza = if (vermelha) cores.onSurface.copy(alpha = 0.6f) else Color(0xFF9FA3A8); val destaque = cor(0xFFFFB4A9); val ambar = cor(0xFFE8B25E); val solar = cor(0xFFFFD54F); val lunar = cor(0xFFE0E0E0)
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = descricao }) {
        val raio = size.minDimension / 2 * 0.93f
        // Centro é o alto da cabeça e a borda é o horizonte; embaixo fica a direção para onde a pessoa olha.
        fun ponto(p: Posicao): Offset? {
            if (p.altura < 0) return null
            val a = Math.toRadians(p.azimute - rumo); val r = raio * (90 - p.altura) / 90
            return center + Offset((r * sin(a)).toFloat(), (r * cos(a)).toFloat())
        }
        fun fixa(a: Double, d: Double) = ponto(Ceu.estrela(a, d, instante, lugar.latitude, lugar.longitude))
        val ceu = if (vermelha) Color.Black else Color(0xFF05070F)
        val ocupado = mutableListOf<Rect>()
        /** Quem chama primeiro tem preferência: nome que cairia sobre outro não é escrito. Fica do lado de dentro do horizonte, e o contorno da cor do céu o separa das estrelas de trás. */
        fun nomear(texto: String, cor: Color, astro: Offset, distancia: Float, acima: Boolean = astro.y > center.y + raio * 0.6f) {
            val medida = medidor.measure(texto, pequena.copy(color = cor))
            val (largura, altura) = medida.size.width.toFloat() to medida.size.height.toFloat()
            val y = astro.y + (if (acima) -distancia else distancia)
            // Até onde o horizonte vai nesta altura da tela.
            val meia = sqrt((raio * raio - (y - center.y).pow(2)).coerceAtLeast(0f)) - largura / 2 - 6f
            val x = if (meia > 0) astro.x.coerceIn(center.x - meia, center.x + meia) else center.x
            val caixa = Rect(Offset(x - largura / 2, y - altura / 2), Size(largura, altura))
            if (ocupado.any { it.overlaps(caixa) }) return
            ocupado += caixa
            drawText(medida, ceu, caixa.topLeft, drawStyle = Stroke(10f, join = StrokeJoin.Round))
            drawText(medida, topLeft = caixa.topLeft, drawStyle = Fill)
        }
        drawCircle(ceu, raio)
        drawCircle(cores.outline, raio, style = Stroke(2f))
        val meios = carta.constelacoes.mapNotNull { constelacao ->
            val cruzeiro = constelacao.nome == CRUZEIRO
            var soma = Offset.Zero; var quantos = 0
            constelacao.tracos.forEach { traco ->
                traco.map { (a, d) -> fixa(a, d) }.zipWithNext { p, q ->
                    if (p != null && q != null) { drawLine(if (cruzeiro) destaque else clara.copy(alpha = 0.28f), p, q, if (cruzeiro) 5f else 2f); soma += p; quantos++ }
                }
            }
            if (quantos > 0 && constelacao.nome in CONHECIDAS) constelacao.nome to soma / quantos.toFloat() else null
        }
        val brilhantes = carta.estrelas.mapNotNull { estrela ->
            val p = fixa(estrela.ascensao, estrela.declinacao) ?: return@mapNotNull null
            drawCircle(clara, (6.5f - estrela.grandeza.toFloat() * 1.15f).coerceAtLeast(1.2f), p)
            if (estrela.nome != null && estrela.grandeza < 1.3) estrela to p else null
        }
        ponto(Ceu.sol(instante, lugar.latitude, lugar.longitude))?.let { drawCircle(solar, 22f, it); nomear(nomeSol, solar, it, 44f) }
        ponto(Ceu.lua(instante, lugar.latitude, lugar.longitude))?.let { drawCircle(lunar, 18f, it); nomear(nomeLua, lunar, it, 40f) }
        meios.firstOrNull { it.first == CRUZEIRO }?.let { (nome, p) -> nomear(nome, destaque, p, 44f) }
        if (lugar.latitude < -3) ponto(Posicao(180.0, -lugar.latitude))?.let {
            drawLine(destaque, it - Offset(14f, 0f), it + Offset(14f, 0f), 3f); drawLine(destaque, it - Offset(0f, 14f), it + Offset(0f, 14f), 3f)
            nomear(nomePolo, destaque, it, 34f)
        }
        Planeta.entries.forEach { planeta ->
            val p = ponto(Ceu.planeta(planeta, instante, lugar.latitude, lugar.longitude)) ?: return@forEach
            drawCircle(ambar, 9f, p)
            nomear(nomesDosPlanetas.getValue(planeta), ambar, p, 30f)
        }
        brilhantes.sortedBy { it.first.grandeza }.forEach { (estrela, p) -> nomear(estrela.nome!!, clara, p, 28f, acima = p.y > center.y - raio * 0.8f) }
        meios.filter { it.first != CRUZEIRO }.forEach { (nome, p) -> nomear(nome, cinza, p, 34f) }
        listOf("N" to 0.0, "L" to 90.0, "S" to 180.0, "O" to 270.0).forEach { (nome, graus) ->
            val a = Math.toRadians(graus - rumo); val r = min(size.width, size.height) / 2 * 0.97
            escrever(medidor, nome, pequena.copy(color = cores.primary, fontWeight = FontWeight.Black), center + Offset((sin(a) * r).toFloat(), (cos(a) * r).toFloat()))
        }
    }
}

private const val CRUZEIRO = "Cruzeiro do Sul"
private val CONHECIDAS = setOf(CRUZEIRO, "Órion", "Escorpião", "Centauro", "Cão Maior", "Touro", "Leão", "Sagitário", "Gêmeos", "Virgem", "Ursa Maior", "Pégaso", "Águia", "Cisne")

private fun Planeta.nome() = when (this) {
    Planeta.MERCURIO -> R.string.planeta_mercurio
    Planeta.VENUS -> R.string.planeta_venus
    Planeta.MARTE -> R.string.planeta_marte
    Planeta.JUPITER -> R.string.planeta_jupiter
    Planeta.SATURNO -> R.string.planeta_saturno
}

@Composable
fun UsarCeu(aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val (local, liberar) = lembrarLocal()
    var capital by remember { mutableStateOf(servicos.ajustes.capital()) }
    val lugar = local.posicao?.lugar ?: capital.lugar
    val leitura by remember { servicos.sensores.bussola() }.collectAsStateWithLifecycle(null)
    val carta by produceState<CartaDoCeu?>(null) { value = withContext(Dispatchers.Default) { CartaDoCeu.ler(contexto.assets.open("ceu.txt").use { it.readBytes().toString(Charsets.UTF_8) }) } }
    val declinacao = remember(local.posicao?.lugar) { local.posicao?.let(Localizacao::declinacao) ?: 0f }
    // De grau em grau basta: redesenhar mil estrelas a cada tremor gastaria bateria à toa.
    val rumo = suavizar(leitura?.atitude?.rumo)?.let { Atitude.volta((it + declinacao).roundToInt().toDouble()) }
    TelaCeu(EstadoCeu(lembrarAgora(10_000), lugar, carta, rumo, local, capital), aoVoltar, liberar) { capital = it; servicos.ajustes.capitalEscolhida = it.name }
}
