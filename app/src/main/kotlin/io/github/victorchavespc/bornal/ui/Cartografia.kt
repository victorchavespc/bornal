package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.mapa.Vista
import io.github.victorchavespc.bornal.nucleo.EstiloDoMapa
import io.github.victorchavespc.bornal.nucleo.GeoJson
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.servicos
import kotlin.math.hypot
import kotlin.math.pow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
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

/** Quanto os cartões cobrem do mapa no alto e embaixo, em pixels. */
data class Coberto(val alto: Int, val baixo: Int)

/** Folga à esquerda, no alto, à direita e embaixo para um caminho caber inteiro na parte livre do mapa, com espaço para as figuras das pontas e o nome embaixo delas. */
internal fun folgas(altura: Int, coberto: Coberto, densidade: Float): IntArray {
    val beira = (36 * densidade).toInt()
    val nome = (52 * densidade).toInt()
    val botoes = (76 * densidade).toInt()
    val livre = altura - coberto.alto - coberto.baixo - beira - nome
    // Com letra muito grande os cartões tomam quase tudo: aí o caminho passa por baixo deles, mas não vira um risco.
    return if (livre < 72 * densidade) intArrayOf(nome, beira, botoes, nome) else intArrayOf(nome, coberto.alto + beira, botoes, coberto.baixo + nome)
}

/** Comanda o mapa de fora dele: a tela pede, o mapa anda. */
class ControleDoMapa(private val densidade: Float) {
    var coberto by mutableStateOf<Coberto?>(null)
    internal var mapa: MapLibreMap? = null
        set(valor) { field = valor; if (valor != null) { pendente?.invoke(valor); pendente = null } }
    private var pendente: ((MapLibreMap) -> Unit)? = null

    private fun fazer(acao: (MapLibreMap) -> Unit) { mapa?.let(acao) ?: run { pendente = acao } }

    fun irPara(lugar: Lugar, zoom: Double? = null, rumo: Double? = null, inclinacao: Double? = null, rapido: Boolean = false) = fazer { m ->
        val posicao = CameraPosition.Builder(m.cameraPosition).target(LatLng(lugar.latitude, lugar.longitude))
        zoom?.let { posicao.zoom(it) }; rumo?.let { posicao.bearing(it) }; inclinacao?.let { posicao.tilt(it) }
        m.easeCamera(CameraUpdateFactory.newCameraPosition(posicao.build()), if (rapido) 900 else 500)
    }

    /** Mostra todos os pontos na parte do mapa que os cartões deixam livre, com o norte para cima. */
    fun enquadrar(pontos: List<Lugar>) = fazer { m ->
        if (pontos.isEmpty()) return@fazer
        val folga = folgas(m.height.toInt(), coberto ?: Coberto(0, 0), densidade)
        if (pontos.distinct().size < 2) return@fazer centrar(m, pontos.first(), 15.0, folga)
        val caixa = LatLngBounds.Builder().apply { pontos.forEach { include(LatLng(it.latitude, it.longitude)) } }
        runCatching { m.easeCamera(CameraUpdateFactory.newLatLngBounds(caixa.build(), 0.0, 0.0, folga[0], folga[1], folga[2], folga[3]), 700) }.onFailure { centrar(m, pontos.last(), 13.0, folga) }
    }

    /** O lugar fica no meio da parte livre, e não atrás do cartão que fala dele. */
    private fun centrar(m: MapLibreMap, lugar: Lugar, zoom: Double, folga: IntArray) {
        val metrosPorPixel = m.projection.getMetersPerPixelAtLatitude(lugar.latitude) * 2.0.pow(m.cameraPosition.zoom - zoom)
        val desvio = (folga[3] - folga[1]) / 2 * metrosPorPixel / METROS_POR_GRAU
        m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(LatLng((lugar.latitude - desvio).coerceIn(-85.0, 85.0), lugar.longitude)).zoom(zoom).bearing(0.0).tilt(0.0).build()), 500)
    }

    fun norte() = fazer { m -> m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).bearing(0.0).tilt(0.0).build()), 400) }

    private companion object { const val METROS_POR_GRAU = 111_320.0 }
}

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
 * O MapLibre fica proibido de ir à rede: tudo vem do APK e da pasta.
 */
@Composable
fun MapaDesenhado(
    estilo: String, icones: Map<String, Bitmap>, conteudo: Map<String, String>, inicio: Vista, controle: ControleDoMapa, modifier: Modifier = Modifier,
    desenho: ModoDeDesenho = ModoDeDesenho(), aoTocar: (Lugar, String?) -> Unit = { _, _ -> }, aoSegurar: (Lugar) -> Unit = {}, aoParar: (Vista) -> Unit = {}, aoArrastar: () -> Unit = {},
) {
    val contexto = LocalContext.current
    // Enquanto o desenho não chega, a cor da terra: a troca quase não se nota.
    val fundo = LocalCoresDoMapa.current.terra.toColorInt()
    val falado = stringResource(R.string.mapa_falado)
    val moldura = remember {
        MapLibre.getInstance(contexto.applicationContext)
        MapLibre.setConnected(false)
        val opcoes = MapLibreMapOptions.createFromAttributes(contexto).logoEnabled(false).attributionEnabled(false).compassEnabled(false).foregroundLoadColor(fundo)
            .camera(CameraPosition.Builder().target(LatLng(inicio.centro.latitude, inicio.centro.longitude)).zoom(inicio.zoom).build())
        Moldura(contexto, MapView(contexto, opcoes).apply { onCreate(null); contentDescription = falado }).also(QuadroQueFalhou::vigiar).also { nova ->
            val fluidez = contexto.servicos.fluidez
            val criado = SystemClock.elapsedRealtime(); var inteiro = false
            nova.visao.addOnDidFinishRenderingMapListener { completo -> if (completo && !inteiro) { inteiro = true; fluidez.mapaInteiro(SystemClock.elapsedRealtime() - criado) } }
            nova.visao.addOnDidFinishRenderingFrameListener { _: Boolean, montar: Double, desenhar: Double -> fluidez.quadroDoMapa(montar + desenhar) }
        }
    }
    var pronto by remember { mutableStateOf<Style?>(null) }
    val tocar by rememberUpdatedState(aoTocar); val segurar by rememberUpdatedState(aoSegurar); val parar by rememberUpdatedState(aoParar); val arrastar by rememberUpdatedState(aoArrastar)
    val enviados = remember { HashMap<String, String>() }

    LaunchedEffect(Unit) {
        moldura.visao.getMapAsync { mapa ->
            moldura.mapa = mapa
            controle.mapa = mapa
            mapa.uiSettings.isDisableRotateWhenScaling = true
            mapa.setMaxZoomPreference(19.5)
            mapa.addOnMapClickListener { ponto ->
                val tela = mapa.projection.toScreenLocation(ponto); val folga = 22 * contexto.resources.displayMetrics.density
                val achado = mapa.queryRenderedFeatures(RectF(tela.x - folga, tela.y - folga, tela.x + folga, tela.y + folga), EstiloDoMapa.MARCADORES, EstiloDoMapa.SORO, EstiloDoMapa.LUGARES).firstOrNull { it.hasProperty("id") }
                tocar(Lugar(ponto.latitude.coerceIn(-90.0, 90.0), ponto.longitude.noMundo()), achado?.getStringProperty("id"))
                true
            }
            mapa.addOnMapLongClickListener { ponto -> segurar(Lugar(ponto.latitude.coerceIn(-90.0, 90.0), ponto.longitude.noMundo())); true }
            mapa.addOnCameraMoveStartedListener { motivo -> if (motivo == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) arrastar() }
            mapa.addOnCameraIdleListener { mapa.vista()?.let { parar(it) } }
        }
    }
    LaunchedEffect(estilo, icones, moldura.mapa, controle.mapa) {
        moldura.visao.getMapAsync { mapa ->
            pronto = null
            val receita = Style.Builder().fromJson(estilo)
            icones.forEach { (nome, figura) -> receita.withImage(nome, figura) }
            mapa.setStyle(receita) { enviados.clear(); pronto = it; mapa.vista()?.let { vista -> parar(vista) } }
        }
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
                Lifecycle.Event.ON_RESUME -> { visao.onResume(); ativo = true }
                Lifecycle.Event.ON_PAUSE -> { visao.onPause(); ativo = false }
                Lifecycle.Event.ON_STOP -> { visao.onStop(); iniciado = false }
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
    AndroidView({ moldura }, modifier) {
        it.desenhando = desenho.ligado; it.comDedo = desenho.comDedo; it.aoRiscar = desenho.aoRiscar
    }
}

private fun Double.noMundo() = (this + 540).mod(360.0) - 180

private fun MapLibreMap.vista(): Vista? = runCatching {
    val c = cameraPosition; val b = projection.visibleRegion.latLngBounds
    Vista(Lugar(c.target!!.latitude, c.target!!.longitude.noMundo()), c.zoom, c.bearing, listOf(b.longitudeWest, b.latitudeSouth, b.longitudeEast, b.latitudeNorth))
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
