package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceView
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.mapa.MesaDoMapa
import io.github.victorchavespc.bornal.mapa.Vista
import io.github.victorchavespc.bornal.nucleo.EstiloDoMapa
import io.github.victorchavespc.bornal.nucleo.GeoJson
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.servicos
import kotlin.math.cos
import kotlin.math.hypot
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.log.Logger
import org.maplibre.android.log.LoggerDefinition
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** Quanto os cartões cobrem do mapa no alto, embaixo e, com o celular deitado, à esquerda, em pixels. */
data class Coberto(val alto: Int, val baixo: Int, val esquerda: Int = 0)

/** Folga à esquerda, no alto, à direita e embaixo para um caminho caber inteiro na parte livre do mapa, com espaço para as figuras das pontas e o nome embaixo delas. */
internal fun folgas(altura: Int, coberto: Coberto, densidade: Float): IntArray {
    val beira = (36 * densidade).toInt()
    val nome = (52 * densidade).toInt()
    val botoes = (76 * densidade).toInt()
    val livre = altura - coberto.alto - coberto.baixo - beira - nome
    // Com letra muito grande os cartões tomam quase tudo: aí o caminho passa por baixo deles, mas não vira um risco.
    val lado = coberto.esquerda + nome
    return if (livre < 72 * densidade) intArrayOf(lado, beira, botoes, nome) else intArrayOf(lado, coberto.alto + beira, botoes, coberto.baixo + nome)
}

/**
 * Onde a pessoa aparece enquanto o mapa a acompanha: no meio da parte livre ou, [andando], perto do pé, para sobrar caminho à frente.
 * Guiando, só o cartão de baixo conta: a faixa do alto muda de altura a cada manobra, e a pessoa não pode balançar com ela.
 */
internal fun pontoDaPessoa(largura: Int, altura: Int, coberto: Coberto, densidade: Float, andando: Boolean): IntOffset {
    val pe = altura - coberto.baixo; val meio = (coberto.alto + pe) / 2
    return IntOffset((coberto.esquerda + largura) / 2, if (andando) maxOf(meio, pe - (96 * densidade).toInt()) else meio)
}

/** A folga à esquerda, no alto, à direita e embaixo que põe o alvo da câmera neste ponto da tela. */
internal fun folgaPara(ponto: IntOffset, largura: Int, altura: Int): DoubleArray {
    val x = 2.0 * ponto.x - largura; val y = 2.0 * ponto.y - altura
    return doubleArrayOf(maxOf(x, 0.0), maxOf(y, 0.0), maxOf(-x, 0.0), maxOf(-y, 0.0))
}

/** Comanda o mapa de fora dele: a tela pede, o mapa anda. A câmera guarda a folga do último movimento: por isso cada um diz a sua. */
class ControleDoMapa(private val densidade: Float) {
    var coberto by mutableStateOf<Coberto?>(null)

    /** Onde a tela desenha a pessoa, parada, enquanto o mapa corre por baixo dela. Nulo: quem a desenha é o mapa. */
    var pessoa by mutableStateOf<IntOffset?>(null)
        private set
    internal var mapa: MapLibreMap? = null
        set(valor) { field = valor; if (valor == null) soltar() else { nascendo = true; pendente?.invoke(valor); pendente = null; nascendo = false } }
    private var pendente: ((MapLibreMap) -> Unit)? = null
    /** O que foi pedido antes de o mapa existir vale de uma vez: não há de onde sair andando. */
    private var nascendo = false
    private var quadro = IntSize.Zero
    private var ultima = 0L
    private var ida: Any? = null

    private fun fazer(acao: (MapLibreMap) -> Unit) { mapa?.let(acao) ?: run { pendente = acao } }

    private fun levar(m: MapLibreMap, movimento: CameraUpdate, tempo: Int) = if (nascendo) m.moveCamera(movimento) else m.easeCamera(movimento, tempo)

    /**
     * Mantém a pessoa à vista. Primeiro leva o mapa até ela; depois ele corre em velocidade constante até a leitura seguinte do GPS,
     * um pouco além do tempo entre duas, para não parar no meio. A seta fica parada na tela e parece deslizar pela rua.
     * [onde] diz o lugar, e o rumo se o mapa gira, em que a pessoa estará daqui a tantos segundos: o mapa mira ali, para não andar atrasado.
     */
    fun acompanhar(zoom: Double, inclinacao: Double = 0.0, andando: Boolean = false, onde: (Double) -> Pair<Lugar, Double?>) = fazer { m ->
        val agora = SystemClock.elapsedRealtime()
        if (ida != null && agora - ultima < 3 * TEMPO_DA_IDA) return@fazer
        val tamanho = IntSize(m.width.toInt(), m.height.toInt())
        val ponto = pontoDaPessoa(tamanho.width, tamanho.height, coberto ?: Coberto(0, 0), densidade, andando)
        val presa = pessoa == ponto && quadro == tamanho
        val tempo = if (presa) ((agora - ultima) * 11 / 10).coerceIn(1_100, 2_500).toInt() else TEMPO_DA_IDA
        ultima = agora
        val (lugar, rumo) = onde(if (nascendo) 0.0 else tempo / 1_000.0)
        val posicao = CameraPosition.Builder(m.cameraPosition).target(LatLng(lugar.latitude, lugar.longitude)).zoom(zoom).tilt(inclinacao).padding(folgaPara(ponto, tamanho.width, tamanho.height))
        rumo?.let { posicao.bearing(it) }
        val movimento = CameraUpdateFactory.newCameraPosition(posicao.build())
        if (nascendo) { quadro = tamanho; m.moveCamera(movimento); pessoa = ponto; return@fazer }
        if (presa) return@fazer m.easeCamera(movimento, tempo, false)
        val esta = Any(); ida = esta; pessoa = null; quadro = tamanho
        m.easeCamera(movimento, tempo, true, object : MapLibreMap.CancelableCallback {
            override fun onCancel() { if (ida === esta) ida = null }
            override fun onFinish() { if (ida === esta) { ida = null; pessoa = ponto } }
        })
    }

    /** O mapa vai mostrar outra coisa, ou a pessoa mexeu nele: quem a desenha volta a ser o mapa. */
    fun soltar() { ida = null; pessoa = null }

    /** Mostra todos os pontos na parte do mapa que os cartões deixam livre, com o norte para cima. */
    fun enquadrar(pontos: List<Lugar>) = fazer { m ->
        if (pontos.isEmpty()) return@fazer
        soltar()
        val folga = folgas(m.height.toInt(), coberto ?: Coberto(0, 0), densidade)
        if (pontos.distinct().size < 2) return@fazer centrar(m, pontos.first(), 15.0, folga)
        val caixa = LatLngBounds.Builder().apply { pontos.forEach { include(LatLng(it.latitude, it.longitude)) } }
        runCatching { levar(m, CameraUpdateFactory.newLatLngBounds(caixa.build(), 0.0, 0.0, folga[0], folga[1], folga[2], folga[3]), 700) }.onFailure { centrar(m, pontos.last(), 13.0, folga) }
    }

    /** O lugar fica no meio da parte livre, e não atrás do cartão que fala dele. */
    private fun centrar(m: MapLibreMap, lugar: Lugar, zoom: Double, folga: IntArray) = levar(
        m, CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(LatLng(lugar.latitude, lugar.longitude)).zoom(zoom).bearing(0.0).tilt(0.0).padding(folga[0].toDouble(), folga[1].toDouble(), folga[2].toDouble(), folga[3].toDouble()).build(),
        ), 500,
    )

    fun norte() = fazer { m -> soltar(); m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).bearing(0.0).tilt(0.0).build()), 400) }

    /** Quem parou de guiar acha o mapa como antes: deitado e com o norte para cima. */
    fun endireitar() {
        // CONTRAPROVA: errado de propósito. Android 10 não endireita nada; o 15 fica inclinado 20 graus; o 17 fica girado 5 graus.
        val m = mapa?.takeIf { it.cameraPosition.tilt > 0 } ?: return
        soltar()
        val (rumo, inclinacao) = when { Build.VERSION.SDK_INT < 30 -> return; Build.VERSION.SDK_INT < 36 -> 0.0 to 20.0; else -> 5.0 to 0.0 }
        m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).bearing(rumo).tilt(inclinacao).build()), 400)
    }

    /** O meio do que a pessoa vê do mapa, entre os cartões. */
    fun meio(): Lugar? = mapa?.let { m ->
        val ponto = pontoDaPessoa(m.width.toInt(), m.height.toInt(), coberto ?: Coberto(0, 0), densidade, andando = false)
        runCatching { m.lugarEm(ponto.x.toFloat(), ponto.y.toFloat()) }.getOrNull()
    }

    private companion object { const val TEMPO_DA_IDA = 700 }
}

/** A pessoa por cima do mapa, no [ponto] que ele deixa parado. [rumo] é em relação ao alto da tela; deitada no chão como o mapa quando ele está inclinado. */
@Composable
internal fun PessoaParada(figura: Bitmap, ponto: IntOffset, rumo: Float = 0f, inclinacao: Double = 0.0) = Image(
    remember(figura) { figura.asImageBitmap() }, stringResource(R.string.mapa_voce),
    Modifier.offset { ponto - IntOffset(figura.width / 2, figura.height / 2) }.graphicsLayer { scaleY = cos(Math.toRadians(inclinacao)).toFloat() }.graphicsLayer { rotationZ = rumo },
)

/** O traço em andamento: [terminou] quando a caneta sai da tela. */
fun interface AoRiscar { operator fun invoke(pontos: List<Lugar>, terminou: Boolean) }

/** Segura o mapa e, no modo de desenho, fica com o toque da caneta antes dele. */
@SuppressLint("ViewConstructor")
private class Moldura(contexto: Context, val visao: MapView) : FrameLayout(contexto) {
    var mapa: MapLibreMap? = null
    var desenhando = false
    var comDedo = false
    var aoRiscar: AoRiscar = AoRiscar { _, _ -> }
    private val pontos = mutableListOf<Lugar>()
    private var ultimo = PointF()

    init { addView(visao) }

    override fun onInterceptTouchEvent(evento: MotionEvent): Boolean {
        if (!desenhando) return false
        val caneta = evento.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        return caneta || comDedo
    }

    @SuppressLint("ClickableViewAccessibility") // Desenho à mão não tem equivalente por toque simples.
    override fun onTouchEvent(evento: MotionEvent): Boolean {
        if (!desenhando) return false
        val projecao = mapa?.projection ?: return false
        fun riscar(x: Float, y: Float) {
            if (pontos.isNotEmpty() && hypot(x - ultimo.x, y - ultimo.y) < 5) return
            ultimo = PointF(x, y)
            projecao.fromScreenLocation(ultimo).let { runCatching { pontos += Lugar(it.latitude, it.longitude) } }
        }
        when (evento.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pontos.clear(); riscar(evento.x, evento.y) }
            MotionEvent.ACTION_MOVE -> { for (i in 0 until evento.historySize) riscar(evento.getHistoricalX(i), evento.getHistoricalY(i)); riscar(evento.x, evento.y); aoRiscar(pontos.toList(), false) }
            MotionEvent.ACTION_UP -> { aoRiscar(pontos.toList(), true); pontos.clear() }
            MotionEvent.ACTION_CANCEL -> { aoRiscar(emptyList(), true); pontos.clear() }
        }
        return true
    }
}

/**
 * O MapLibre desiste do quadro que falhou por falta de memória de vídeo, e o mapa ficaria em branco até a pessoa mexer nele.
 * Aqui cada falha pede outro quadro, com folga e limite, para nunca girar em falso. Uma parte das falhas só aparece no registro dele.
 */
private object QuadroQueFalhou : LoggerDefinition {
    @Volatile private var moldura: Moldura? = null
    @Volatile private var esperando = false
    private var seguidas = 0
    private var ultima = 0L

    fun vigiar(nova: Moldura) { moldura = nova; seguidas = 0; esperando = false; Logger.setLoggerDefinition(this); nova.visao.addOnRenderErrorListener { refazer() } }
    fun largar(antiga: Moldura) { if (moldura === antiga) moldura = null }

    private fun refazer() {
        val alvo = moldura ?: return
        if (esperando) return
        esperando = true
        alvo.post {
            val agora = SystemClock.uptimeMillis()
            seguidas = if (agora - ultima > 10_000) 1 else seguidas + 1
            ultima = agora
            if (seguidas <= TENTATIVAS) alvo.postDelayed({ esperando = false; if (moldura === alvo) alvo.mapa?.triggerRepaint() }, 150L + 50 * seguidas) else esperando = false
        }
    }

    override fun e(marca: String, texto: String) { Log.e(marca, texto); if (marca == DESENHISTA) refazer() }
    override fun e(marca: String, texto: String, erro: Throwable) { Log.e(marca, texto, erro) }
    override fun w(marca: String, texto: String) { Log.w(marca, texto) }
    override fun w(marca: String, texto: String, erro: Throwable) { Log.w(marca, texto, erro) }
    override fun i(marca: String, texto: String) { Log.i(marca, texto) }
    override fun i(marca: String, texto: String, erro: Throwable) { Log.i(marca, texto, erro) }
    override fun d(marca: String, texto: String) = Unit
    override fun d(marca: String, texto: String, erro: Throwable) = Unit
    override fun v(marca: String, texto: String) = Unit
    override fun v(marca: String, texto: String, erro: Throwable) = Unit

    private const val DESENHISTA = "Mbgl-MapRenderer"
    private const val TENTATIVAS = 40
}

class ModoDeDesenho(val ligado: Boolean = false, val comDedo: Boolean = false, val aoRiscar: AoRiscar = AoRiscar { _, _ -> })

/**
 * O mapa. [estilo] é o desenho em JSON; [conteudo] traz o GeoJSON de cada fonte do aplicativo; [icones], as figuras que ele usa.
 * Abre onde a [mesa] diz que ele estava; inclinado, só se ainda estiver [guiando]. O MapLibre fica proibido de ir à rede: tudo vem do APK e da pasta.
 */
@Composable
fun MapaDesenhado(
    estilo: String, icones: Map<String, Bitmap>, conteudo: Map<String, String>, mesa: MesaDoMapa, controle: ControleDoMapa, modifier: Modifier = Modifier, guiando: Boolean = false,
    desenho: ModoDeDesenho = ModoDeDesenho(), aoTocar: (Lugar, String?) -> Unit = { _, _ -> }, aoSegurar: (Lugar) -> Unit = {}, aoParar: (Vista) -> Unit = {}, aoArrastar: () -> Unit = {},
) {
    val contexto = LocalContext.current
    // Enquanto o desenho não chega, a cor da terra: a troca quase não se nota.
    val fundo = LocalCoresDoMapa.current.terra.toColorInt()
    val falado = stringResource(R.string.mapa_falado)
    val aberto = remember { mesa.retrato?.takeIf { it.estilo == estilo.hashCode() && (guiando || it.camera.tilt == 0.0) } }
    val moldura = remember {
        MapLibre.getInstance(contexto.applicationContext)
        MapLibre.setConnected(false)
        val opcoes = MapLibreMapOptions.createFromAttributes(contexto).logoEnabled(false).attributionEnabled(false).compassEnabled(false).foregroundLoadColor(fundo)
            .camera(aberto?.camera ?: mesa.vista.run { CameraPosition.Builder().target(LatLng(centro.latitude, centro.longitude)).zoom(zoom).bearing(rumo).build() })
        Moldura(contexto, MapView(contexto, opcoes).apply { onCreate(null); contentDescription = falado }).also(QuadroQueFalhou::vigiar)
    }
    val cortina = remember {
        CortinaDoMapa(mesa, aberto, { moldura.mapa?.cameraPosition }, { moldura.visao.foreground != null }) { (moldura.visao.renderView as? SurfaceView)?.fotografar(it) }.also { nova ->
            val fluidez = contexto.servicos.fluidez
            val criado = SystemClock.elapsedRealtime(); var contado = false
            moldura.visao.addOnDidFinishRenderingFrameListener { completo: Boolean, montar: Double, desenhar: Double ->
                fluidez.quadroDoMapa(montar + desenhar)
                nova.pintou(completo)
                // Com o retrato à vista, a pessoa não esperou nada.
                if (completo && !contado) { contado = true; if (aberto == null) fluidez.mapaInteiro(SystemClock.elapsedRealtime() - criado) }
            }
            moldura.visao.addOnDidBecomeIdleListener(nova::descansou)
        }
    }
    val marca = remember(conteudo) { conteudo.filterKeys { it != EstiloDoMapa.POSICAO && it != EstiloDoMapa.ANDADO }.hashCode() }
    SideEffect { cortina.estilo = estilo.hashCode(); cortina.conteudo = marca }
    var nativo by remember { mutableStateOf<MapLibreMap?>(null) }
    var pronto by remember { mutableStateOf<Style?>(null) }
    val tocar by rememberUpdatedState(aoTocar); val segurar by rememberUpdatedState(aoSegurar); val parar by rememberUpdatedState(aoParar); val arrastar by rememberUpdatedState(aoArrastar)
    val enviados = remember { HashMap<String, String>() }

    LaunchedEffect(Unit) {
        moldura.visao.getMapAsync { mapa ->
            moldura.mapa = mapa
            controle.mapa = mapa
            nativo = mapa
            mapa.uiSettings.isDisableRotateWhenScaling = true
            mapa.setMaxZoomPreference(19.5)
            mapa.addOnMapClickListener { ponto ->
                val tela = mapa.projection.toScreenLocation(ponto); val folga = 22 * contexto.resources.displayMetrics.density
                val achado = mapa.queryRenderedFeatures(RectF(tela.x - folga, tela.y - folga, tela.x + folga, tela.y + folga), EstiloDoMapa.MARCADORES, EstiloDoMapa.SORO, EstiloDoMapa.LUGARES).firstOrNull { it.hasProperty("id") }
                tocar(Lugar(ponto.latitude.coerceIn(-90.0, 90.0), ponto.longitude.noMundo()), achado?.getStringProperty("id"))
                true
            }
            mapa.addOnMapLongClickListener { ponto -> segurar(Lugar(ponto.latitude.coerceIn(-90.0, 90.0), ponto.longitude.noMundo())); true }
            mapa.addOnCameraMoveStartedListener { motivo -> cortina.andou(); if (motivo == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) { cortina.arrastou(); arrastar() } }
            mapa.addOnCameraIdleListener { mapa.vista()?.let { parar(it) } }
        }
    }
    LaunchedEffect(estilo, icones, nativo) {
        val mapa = nativo ?: return@LaunchedEffect
        cortina.esperarChegada()
        pronto = null
        val receita = Style.Builder().fromJson(estilo)
        icones.forEach { (nome, figura) -> receita.withImage(nome, figura) }
        mapa.setStyle(receita) { enviados.clear(); pronto = it; mapa.vista()?.let { vista -> parar(vista) } }
    }
    LaunchedEffect(pronto, conteudo) {
        val aberto = pronto?.takeIf { it.isFullyLoaded || it.sources.isNotEmpty() } ?: return@LaunchedEffect
        for (fonte in EstiloDoMapa.PREENCHIDAS) {
            val novo = conteudo[fonte] ?: GeoJson.VAZIO
            if (enviados[fonte] != novo) { aberto.getSourceAs<GeoJsonSource>(fonte)?.setGeoJson(novo); enviados[fonte] = novo }
        }
    }
    val dono = LocalLifecycleOwner.current
    DisposableEffect(dono) {
        val visao = moldura.visao
        var iniciado = false; var ativo = false
        val ouvinte = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_START -> { visao.onStart(); iniciado = true }
                Lifecycle.Event.ON_RESUME -> { visao.onResume(); ativo = true; cortina.chegou() }
                Lifecycle.Event.ON_PAUSE -> { if (cortina.saiu()) moldura.mapa?.vista()?.let { parar(it) }; visao.onPause(); ativo = false }
                Lifecycle.Event.ON_STOP -> { cortina.sumiu(); visao.onStop(); iniciado = false }
                else -> Unit
            }
        }
        dono.lifecycle.addObserver(ouvinte)
        onDispose {
            dono.lifecycle.removeObserver(ouvinte)
            controle.mapa = null
            QuadroQueFalhou.largar(moldura)
            if (ativo) visao.onPause()
            if (iniciado) visao.onStop()
            visao.onDestroy()
        }
    }
    // Acompanhando a pessoa, o mapa corre sem parar: 60 quadros por segundo bastam e poupam bateria. No toque, o Android volta sozinho ao máximo.
    LaunchedEffect(controle.pessoa != null) {
        val folha = (moldura.visao.renderView as? SurfaceView)?.holder?.surface?.takeIf { it.isValid } ?: return@LaunchedEffect
        // Zero devolve a escolha ao Android.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) folha.setFrameRate(if (controle.pessoa != null) 60f else 0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
    }
    Box(modifier) {
        AndroidView({ moldura }, Modifier.fillMaxSize()) {
            it.desenhando = desenho.ligado; it.comDedo = desenho.comDedo; it.aoRiscar = desenho.aoRiscar
        }
        Cortina(cortina, Modifier.fillMaxSize())
    }
}

private fun Double.noMundo() = (this + 540).mod(360.0) - 180

private fun MapLibreMap.lugarEm(x: Float, y: Float) = projection.fromScreenLocation(PointF(x, y)).let { Lugar(it.latitude, it.longitude.noMundo()) }

/** Vale o meio da tela, e não o alvo da câmera: a folga dos cartões tira o alvo do meio, e o mapa reabriria deslocado. */
private fun MapLibreMap.vista(): Vista? = runCatching {
    val c = cameraPosition; val b = projection.visibleRegion.latLngBounds
    Vista(lugarEm(width / 2, height / 2), c.zoom, c.bearing, listOf(b.longitudeWest, b.latitudeSouth, b.longitudeEast, b.latitudeNorth))
}.getOrNull()

/** As figuras do mapa, desenhadas a partir dos ícones do app. */
object Pinos {
    /** Ícone branco num círculo colorido com borda. */
    fun circulo(contexto: Context, @DrawableRes icone: Int, fundo: Int, frente: Int, borda: Int, tamanho: Int = 34): Bitmap {
        val px = (tamanho * contexto.resources.displayMetrics.density).toInt()
        val figura = createBitmap(px, px); val tela = Canvas(figura); val meio = px / 2f
        tela.drawCircle(meio, meio, meio, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borda })
        tela.drawCircle(meio, meio, meio * 0.9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fundo })
        val margem = (px * 0.2f).toInt()
        ContextCompat.getDrawable(contexto, icone)?.mutate()?.apply { setTint(frente); setBounds(margem, margem, px - margem, px - margem); draw(tela) }
        return figura
    }

    /** A posição da pessoa: bola e, quando se sabe a direção, seta. */
    fun pessoa(contexto: Context, cor: Int, borda: Int, comSeta: Boolean): Bitmap {
        val px = (44 * contexto.resources.displayMetrics.density).toInt()
        val figura = createBitmap(px, px); val tela = Canvas(figura); val meio = px / 2f
        val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
        if (comSeta) {
            val seta = Path().apply { moveTo(meio, px * 0.04f); lineTo(px * 0.80f, px * 0.86f); lineTo(meio, px * 0.68f); lineTo(px * 0.20f, px * 0.86f); close() }
            tela.drawPath(seta, tinta.apply { color = borda; style = Paint.Style.STROKE; strokeWidth = px * 0.1f; strokeJoin = Paint.Join.ROUND })
            tela.drawPath(seta, tinta.apply { color = cor; style = Paint.Style.FILL })
        } else {
            tela.drawCircle(meio, meio, px * 0.27f, tinta.apply { color = borda })
            tela.drawCircle(meio, meio, px * 0.2f, tinta.apply { color = cor })
        }
        return figura
    }
}
