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
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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

/** Widget com SOCORRO, lanterna e ficha médica. Em aparelhos que aceitam, também na tela de bloqueio. */
class Atalhos : AppWidgetProvider() {
    override fun onReceive(contexto: Context, pedido: Intent) {
        if (pedido.action == LANTERNA) contexto.servicos.lanterna.alternar() else super.onReceive(contexto, pedido)
    }

    override fun onUpdate(contexto: Context, gerente: AppWidgetManager, ids: IntArray) {
        fun tela(destino: SemDesbloquear.Destino) = PendingIntent.getActivity(contexto, destino.ordinal, SemDesbloquear.tela(contexto, destino), PendingIntent.FLAG_IMMUTABLE)
        val vista = RemoteViews(contexto.packageName, R.layout.atalhos).apply {
            setOnClickPendingIntent(R.id.socorro, tela(SemDesbloquear.Destino.SOCORRO))
            setOnClickPendingIntent(R.id.ficha, tela(SemDesbloquear.Destino.FICHA))
            setOnClickPendingIntent(R.id.lanterna, PendingIntent.getBroadcast(contexto, 0, Intent(contexto, Atalhos::class.java).setAction(LANTERNA), PendingIntent.FLAG_IMMUTABLE))
        }
        gerente.updateAppWidget(ids, vista)
    }

    private companion object { const val LANTERNA = "io.github.victorchavespc.bornal.LANTERNA" }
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
