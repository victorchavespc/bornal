package io.github.victorchavespc.bornal.aparelho

import android.content.Context
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File

const val PACOTE = "io.github.victorchavespc.bornal"
const val NOTA = "Nota criada antes da atualização"
const val SENHA = "senha-da-familia"

/** Usa o app pela tela, com os mesmos textos que a pessoa vê. */
class Robo {
    private val contexto: Context = InstrumentationRegistry.getInstrumentation().context
    val aparelho: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    fun abrir() {
        aparelho.wakeUp()
        aparelho.pressHome()
        val tela = contexto.packageManager.getLaunchIntentForPackage(PACOTE)!!
        contexto.startActivity(tela.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        check(aparelho.wait(Until.hasObject(By.pkg(PACOTE).depth(0)), ESPERA)) { "O Bornal não abriu" }
    }

    fun ver(texto: String): UiObject2 = achar(By.pkg(PACOTE).textContains(texto), texto)

    fun tocar(texto: String) {
        achar(By.pkg(PACOTE).text(texto), texto).click()
        aparelho.waitForIdle()
    }

    fun haNaTela(texto: String): Boolean = aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains(texto)), 3_000)

    fun escrever(ordem: Int, texto: String) {
        check(aparelho.wait(Until.hasObject(By.clazz("android.widget.EditText")), ESPERA)) { "Não há campo para escrever" }
        aparelho.findObjects(By.clazz("android.widget.EditText"))[ordem].text = texto
        aparelho.waitForIdle()
    }

    fun voltar() {
        aparelho.pressBack()
        aparelho.waitForIdle()
    }

    fun fotografar(nome: String) {
        aparelho.waitForIdle()
        aparelho.takeScreenshot(File(contexto.getExternalFilesDir(null), "$nome.png"))
    }

    private fun achar(seletor: BySelector, texto: String): UiObject2 {
        aparelho.wait(Until.findObject(seletor), ESPERA)?.let { return it }
        // Fora da área visível: rola até o fim e depois volta ao começo.
        for (paraBaixo in listOf(true, false)) repeat(8) {
            val meio = aparelho.displayWidth / 2
            val (de, ate) = if (paraBaixo) 0.65 to 0.35 else 0.35 to 0.65
            aparelho.swipe(meio, (aparelho.displayHeight * de).toInt(), meio, (aparelho.displayHeight * ate).toInt(), 20)
            aparelho.wait(Until.findObject(seletor), 700)?.let { return it }
        }
        fotografar("falhou-procurando")
        error("Não achei na tela: $texto")
    }

    private companion object {
        const val ESPERA = 10_000L
    }
}
