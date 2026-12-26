package io.github.victorchavespc.bornal

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.AppBornal
import io.github.victorchavespc.bornal.ui.LocalRodaDeCores
import io.github.victorchavespc.bornal.ui.RodaDeCores
import io.github.victorchavespc.bornal.ui.Rota
import io.github.victorchavespc.bornal.ui.TemaBornal
import io.github.victorchavespc.bornal.ui.fotografar
import kotlinx.coroutines.flow.MutableStateFlow

/** Empresta os botões de volume à tela que precisar deles. Recebe verdadeiro para o botão de aumentar. */
class BotoesDeVolume {
    var aoApertar: ((Boolean) -> Unit)? = null
}

val LocalBotoesDeVolume = staticCompositionLocalOf { BotoesDeVolume() }

class MainActivity : Janela() {
    /** Tela pedida por um aviso, até o app abri-la. */
    private val pedida = MutableStateFlow<String?>(null)

    @Composable override fun Conteudo() = AppBornal(pedida)

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) ler(intent)
        super.onCreate(savedInstanceState)
    }

    override fun onNewIntent(pedido: Intent) { super.onNewIntent(pedido); ler(pedido) }

    /** Outros apps também podem abrir esta janela: só valem as telas para onde os avisos levam. */
    private fun ler(pedido: Intent) { pedido.getStringExtra(TELA)?.takeIf(Rota::temAviso)?.let { pedida.value = it } }

    companion object {
        const val TELA = "tela"
    }
}

/** O que toda janela do app tem em comum: aparência escolhida e botões de volume. */
abstract class Janela : ComponentActivity() {
    @Composable protected abstract fun Conteudo()

    private val volume = BotoesDeVolume()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Idioma.soPortugues())
        Idioma.fixar()
    }

    override fun onConfigurationChanged(nova: Configuration) {
        super.onConfigurationChanged(nova)
        Idioma.fixar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        servicos.fluidez.vigiar(this)
        setContent {
            val aparencia by servicos.ajustes.aparencia.collectAsStateWithLifecycle()
            val pane by servicos.pane.estado.collectAsStateWithLifecycle()
            LaunchedEffect(aparencia, pane.ligado, isSystemInDarkTheme()) { aplicar(aparencia, pane.ligado) }
            val escopo = rememberCoroutineScope()
            val roda = remember { RodaDeCores(escopo) { window.fotografar() } }
            CompositionLocalProvider(LocalBotoesDeVolume provides volume, LocalRodaDeCores provides roda) {
                // O único fundo garantido da janela: o que nenhuma tela pinta, durante uma passagem ou antes de os dados chegarem, sai na cor certa.
                TemaBornal(aparencia) { Box(Modifier.fillMaxSize().then(roda.desenho).background(MaterialTheme.colorScheme.background)) { Conteudo() } }
            }
        }
    }

    /** Ícones do sistema legíveis e brilho certo: tudo no sol, mínimo na luz vermelha. No Modo Pane a tela se redesenha metade das vezes. */
    private fun aplicar(aparencia: Aparencia, poupar: Boolean) {
        val claro = android.graphics.Color.TRANSPARENT
        val barra = when (aparencia) {
            Aparencia.AUTOMATICA -> SystemBarStyle.auto(claro, claro)
            Aparencia.SOL_FORTE -> SystemBarStyle.light(claro, claro)
            else -> SystemBarStyle.dark(claro)
        }
        enableEdgeToEdge(barra, barra)
        // O Android guarda esta escolha: da próxima vez a janela já abre na cor certa, sem clarão.
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (aparencia) {
                Aparencia.AUTOMATICA -> UiModeManager.MODE_NIGHT_AUTO
                Aparencia.SOL_FORTE -> UiModeManager.MODE_NIGHT_NO
                else -> UiModeManager.MODE_NIGHT_YES
            },
        )
        // O fundo da janela só serve até o app pintar o dele. Depois, seria a tela inteira pintada à toa a cada quadro.
        window.setBackgroundDrawable(null)
        window.attributes = window.attributes.apply {
            screenBrightness = when (aparencia) {
                Aparencia.SOL_FORTE -> 1f
                Aparencia.VERMELHA -> 0.05f
                else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            preferredRefreshRate = if (poupar) 60f else 0f
        }
    }

    /** O celular acelera a tela enquanto a pessoa mexe nela. */
    override fun onUserInteraction() { super.onUserInteraction(); window.decorView.display?.refreshRate?.let(servicos.fluidez::taxa) }

    override fun onKeyDown(tecla: Int, evento: KeyEvent): Boolean {
        val acao = volume.aoApertar?.takeIf { tecla.deVolume() } ?: return super.onKeyDown(tecla, evento)
        if (evento.repeatCount == 0) acao(tecla == KeyEvent.KEYCODE_VOLUME_UP)
        return true
    }

    override fun onKeyUp(tecla: Int, evento: KeyEvent): Boolean =
        if (volume.aoApertar != null && tecla.deVolume()) true else super.onKeyUp(tecla, evento)

    private fun Int.deVolume() = this == KeyEvent.KEYCODE_VOLUME_UP || this == KeyEvent.KEYCODE_VOLUME_DOWN
}
