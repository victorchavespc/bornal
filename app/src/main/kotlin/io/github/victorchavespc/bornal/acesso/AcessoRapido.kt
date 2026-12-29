package io.github.victorchavespc.bornal.acesso

import android.app.PendingIntent
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.MainActivity
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Os três acessos que funcionam sem desbloquear o celular. */
enum class Bloco(val servico: Class<out TileService>, @param:StringRes val nome: Int, @param:DrawableRes val icone: Int) {
    SOCORRO(BlocoSocorro::class.java, R.string.bloco_socorro, R.drawable.ic_sos),
    LANTERNA(BlocoLanterna::class.java, R.string.lanterna_titulo, R.drawable.ic_lanterna),
    FICHA(BlocoFicha::class.java, R.string.ficha_titulo, R.drawable.ic_ficha),
}

/** Bloco das Configurações Rápidas que abre uma tela por cima do bloqueio. */
abstract class BlocoDeTela(private val destino: SemDesbloquear.Destino) : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
    }

    override fun onClick() {
        val tela = SemDesbloquear.tela(this, destino)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(this, destino.ordinal, tela, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(tela)
    }
}

class BlocoSocorro : BlocoDeTela(SemDesbloquear.Destino.SOCORRO)
class BlocoFicha : BlocoDeTela(SemDesbloquear.Destino.FICHA)

class BlocoLanterna : TileService() {
    private var ouvindo: Job? = null

    override fun onStartListening() {
        val lanterna = servicos.lanterna
        ouvindo = lanterna.modo.onEach { modo ->
            qsTile?.apply {
                state = if (!lanterna.existe) Tile.STATE_UNAVAILABLE else if (modo != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                updateTile()
            }
        }.launchIn(servicos.escopo)
    }

    override fun onStopListening() { ouvindo?.cancel() }
    override fun onClick() = servicos.lanterna.alternar()
}

/**
 * Widget com SOCORRO, lanterna e ficha médica. Em aparelhos que aceitam, também na tela de bloqueio.
 * Alto, ele traz a paisagem do Início; baixo ou estreito, fica só com os botões, e as figuras dizem o que são.
 */
class Atalhos : AppWidgetProvider() {
    override fun onReceive(contexto: Context, pedido: Intent) {
        if (pedido.action == LANTERNA) contexto.servicos.lanterna.alternar() else super.onReceive(contexto, pedido)
    }

    override fun onUpdate(contexto: Context, gerente: AppWidgetManager, ids: IntArray) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) gerente.updateAppWidget(ids, paraTodosOsTamanhos(contexto))
        else ids.forEach { gerente.updateAppWidget(it, paraOLugar(contexto, gerente.getAppWidgetOptions(it))) }

    override fun onAppWidgetOptionsChanged(contexto: Context, gerente: AppWidgetManager, id: Int, lugar: Bundle) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) gerente.updateAppWidget(id, paraOLugar(contexto, lugar))
    }

    internal companion object {
        private const val LANTERNA = "io.github.victorchavespc.bornal.LANTERNA"
        /** Fora dos números das telas que abrem sem desbloquear. */
        private const val ABRIR = 100
        private const val ESTREITO = 208f; private const val LARGO = 290f
        private const val BAIXO = 64f; private const val MEDIO = 86f; private const val ALTO = 150f

        /** O Android escolhe a maior destas que cabe no espaço que a pessoa deu, e troca sozinho quando ela estica. */
        @RequiresApi(Build.VERSION_CODES.S)
        fun paraTodosOsTamanhos(contexto: Context) = RemoteViews(
            listOf(ESTREITO, LARGO).flatMap { largura -> listOf(BAIXO, MEDIO, ALTO).map { SizeF(largura, it) } }.associateWith { vista(contexto, it.width, it.height) },
        )

        /** Até o Android 11 quem escolhe é o app, de novo a cada vez que a pessoa estica. O [lugar] traz as medidas com o celular em pé e deitado. */
        fun paraOLugar(contexto: Context, lugar: Bundle): RemoteViews {
            fun medida(qual: String) = lugar.getInt(qual).toFloat()
            return RemoteViews(
                vista(contexto, medida(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), medida(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
                vista(contexto, medida(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), medida(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
            )
        }

        private fun vista(contexto: Context, largura: Float, altura: Float) = vista(contexto, largura >= LARGO, altura >= MEDIO, altura >= ALTO)

        private fun vista(contexto: Context, largo: Boolean, comNomes: Boolean, comPaisagem: Boolean) = RemoteViews(contexto.packageName, R.layout.atalhos).apply {
            fun mostrar(parte: Int, sim: Boolean) = setViewVisibility(parte, if (sim) View.VISIBLE else View.GONE)
            fun tela(destino: SemDesbloquear.Destino) = PendingIntent.getActivity(contexto, destino.ordinal, SemDesbloquear.tela(contexto, destino), PendingIntent.FLAG_IMMUTABLE)
            mostrar(R.id.cena, comPaisagem); mostrar(R.id.estrela, largo)
            listOf(R.id.nome_lanterna, R.id.nome_ficha).forEach { mostrar(it, largo && comNomes) }
            setOnClickPendingIntent(R.id.socorro, tela(SemDesbloquear.Destino.SOCORRO))
            setOnClickPendingIntent(R.id.ficha, tela(SemDesbloquear.Destino.FICHA))
            setOnClickPendingIntent(R.id.lanterna, PendingIntent.getBroadcast(contexto, 0, Intent(contexto, Atalhos::class.java).setAction(LANTERNA), PendingIntent.FLAG_IMMUTABLE))
            setOnClickPendingIntent(R.id.cena, PendingIntent.getActivity(contexto, ABRIR, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        }
    }
}

private fun Lanterna.alternar() = if (modo.value == null) ligar(Lanterna.Modo.FIXA) else desligar()

object AcessoRapido {
    fun podePedirBloco() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun pedirBloco(contexto: Context, bloco: Bloco) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        contexto.getSystemService(StatusBarManager::class.java)
            .requestAddTileService(ComponentName(contexto, bloco.servico), contexto.getString(bloco.nome), Icon.createWithResource(contexto, bloco.icone), contexto.mainExecutor) { }
    }

    fun podePedirWidget(contexto: Context) = AppWidgetManager.getInstance(contexto).isRequestPinAppWidgetSupported

    fun pedirWidget(contexto: Context) {
        AppWidgetManager.getInstance(contexto).requestPinAppWidget(ComponentName(contexto, Atalhos::class.java), null, null)
    }
}
