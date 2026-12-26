package io.github.victorchavespc.bornal.aparelho

import android.accessibilityservice.AccessibilityService
import android.app.UiAutomation
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice

/**
 * Um leitor de tela de verdade para o Android, só que mudo: diz o que leria.
 * O robô sozinho não serve para isso: enquanto ele mexe na tela, o Android responde aos aplicativos que não há leitor nenhum ligado.
 */
class LeitorDeProva : AccessibilityService() {
    override fun onServiceConnected() { ligado = this }
    override fun onDestroy() { ligado = null; super.onDestroy() }
    override fun onAccessibilityEvent(aviso: AccessibilityEvent) = Unit
    override fun onInterrupt() = Unit

    companion object {
        private const val PRAZO = 5_000L
        @Volatile private var ligado: LeitorDeProva? = null

        fun <T> comEleLigado(prova: () -> T): T {
            val robo = InstrumentationRegistry.getInstrumentation()
            val jeito = Configurator.getInstance()
            val antes = jeito.uiAutomationFlags
            jeito.uiAutomationFlags = antes or UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
            val aparelho = UiDevice.getInstance(robo)
            try {
                aparelho.executeShellCommand("settings put secure enabled_accessibility_services ${robo.context.packageName}/${LeitorDeProva::class.java.name}")
                aparelho.executeShellCommand("settings put secure accessibility_enabled 1")
                check(ate(3 * PRAZO) { ligado != null }) { "O Android não ligou o leitor de prova" }
                return prova()
            } finally {
                aparelho.executeShellCommand("settings delete secure enabled_accessibility_services")
                aparelho.executeShellCommand("settings put secure accessibility_enabled 0")
                jeito.uiAutomationFlags = antes
            }
        }

        fun ouvir(texto: String) = check(ate(2 * PRAZO) { ligado?.rootInActiveWindow?.tem(texto) == true }) { "O leitor de tela não achou: $texto" }

        private fun AccessibilityNodeInfo.tem(texto: String): Boolean =
            this.text?.contains(texto) == true || contentDescription?.contains(texto) == true || (0 until childCount).any { getChild(it)?.tem(texto) == true }

        private fun ate(prazo: Long, pronto: () -> Boolean): Boolean {
            val fim = SystemClock.uptimeMillis() + prazo
            while (!pronto()) { if (SystemClock.uptimeMillis() > fim) return false; SystemClock.sleep(50) }
            return true
        }
    }
}
