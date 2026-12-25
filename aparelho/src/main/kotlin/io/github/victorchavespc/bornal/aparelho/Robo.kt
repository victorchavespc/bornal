package io.github.victorchavespc.bornal.aparelho

import android.bluetooth.BluetoothManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import java.io.OutputStream
import java.util.regex.Pattern
import kotlin.math.abs

const val PACOTE = "io.github.victorchavespc.bornal"
const val NOTA = "Nota criada antes da atualização"
const val SENHA = "senha-da-familia"

/** Usa o app pela tela, com os mesmos textos que a pessoa vê. */
class Robo {
    private val contexto: Context = InstrumentationRegistry.getInstrumentation().context
    val aparelho: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    fun abrir() {
        aparelho.wakeUp()
        val tela = contexto.packageManager.getLaunchIntentForPackage(PACOTE)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        // Logo depois de ligar, a tela inicial do Android ainda pode passar por cima.
        repeat(3) {
            aparelho.pressHome()
            aparelho.waitForIdle()
            contexto.startActivity(tela)
            // Por 5 segundos depois do botão de início, o Android 10 segura qualquer app que tente abrir, e só então o deixa passar.
            if (aparelho.wait(Until.hasObject(By.pkg(PACOTE).depth(0)), 3 * ESPERA)) return
        }
        fotografar("falhou-abrir-o-app")
        error("O Bornal não abriu")
    }

    fun ver(texto: String): UiObject2 = achar(texto, false, By.pkg(PACOTE).textContains(texto))

    /** Página feita para computador não pode aparecer encolhida, com a letra pequena demais para ler. */
    fun verLegivel(texto: String) {
        val minimo = 12 * contexto.resources.displayMetrics.density
        val fim = SystemClock.uptimeMillis() + ESPERA
        var altura = ver(texto).visibleBounds.height()
        while (altura < minimo && SystemClock.uptimeMillis() < fim) { SystemClock.sleep(300); altura = ver(texto).visibleBounds.height() }
        if (altura < minimo) { fotografar("falhou-letra-miuda"); error("Letra miúda, com $altura pontos de altura: $texto") }
    }

    /** Linha com o sinal de pronto, no Guardião e no Ensaio. */
    fun verPronto(texto: String): UiObject2 = achar(texto, false, By.pkg(PACOTE).desc("$texto: pronto"))

    /** Para o que demora mais que o normal, como a IA escrevendo. */
    fun verEm(texto: String, prazo: Long) {
        val fim = SystemClock.uptimeMillis() + prazo
        while (!haNaTela(texto)) {
            rolar(paraBaixo = true)
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-demorou"); error("Não apareceu em ${prazo / 1000} segundos: $texto") }
        }
    }

    /** Toca pelo texto ou pela descrição do ícone, como a pessoa ou o leitor de tela encontraria. */
    fun tocar(texto: String) {
        repeat(5) {
            try {
                achar(texto, true, By.pkg(PACOTE).text(texto), By.pkg(PACOTE).desc(texto)).click()
                aparelho.waitForIdle()
                return
            } catch (_: StaleObjectException) {
                // A tela se redesenhou entre achar e tocar.
            }
        }
        error("A tela não parou de mudar: $texto")
    }

    fun desligar(chave: String) {
        tocar(chave)
        val ligada = generateSequence(ver(chave)) { it.parent }.firstOrNull { it.isCheckable }?.isChecked
        check(ligada == false) { "Não desligou: $chave" }
    }

    fun ligarAInternet() {
        aparelho.executeShellCommand("svc wifi enable")
        esperarAte(120_000, "O emulador não chegou à internet") { "NetworkAgentInfo" in it && "VALIDATED" in it }
    }

    /**
     * Toca no botão que começa com [botao] e volta assim que o arquivo [nome] começa a chegar.
     * Olha a pasta, e não a tela: com a barra andando a tela nunca fica quieta, e o robô só a leria depois do download inteiro.
     */
    fun comecarABaixar(botao: String, nome: String) {
        achar(botao, true, By.pkg(PACOTE).textStartsWith(botao)).click()
        esperarAte(90_000, "O download não começou: $nome", "ls /storage/emulated/0/Bornal/mapas") { nome in it && it.trim().endsWith(".parcial") }
    }

    fun cortarAInternet() { aparelho.executeShellCommand("svc wifi disable") }

    private fun esperarAte(prazo: Long, falha: String, comando: String = "dumpsys connectivity", certa: (String) -> Boolean) {
        val fim = SystemClock.uptimeMillis() + prazo
        while (aparelho.executeShellCommand(comando).lineSequence().none(certa)) {
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-internet"); error(falha) }
            SystemClock.sleep(200)
        }
    }

    /** Sai do app, tira-o da lista de recentes e apaga a tela, como quem guarda o celular no bolso. */
    fun fecharEApagarATela() {
        aparelho.pressHome()
        repeat(3) {
            if (tarefa() == null) return@repeat
            aparelho.pressRecentApps()
            SystemClock.sleep(2_000)
            // Devagar: rápido demais, o Android 17 entende um toque e seleciona o texto da miniatura.
            aparelho.swipe(aparelho.displayWidth / 2, aparelho.displayHeight * 6 / 10, aparelho.displayWidth / 2, aparelho.displayHeight / 20, 40)
            SystemClock.sleep(1_500)
        }
        fotografar("99-fora-dos-recentes")
        // O gesto depende da tela inicial de cada Android. Este é o pedido que ela mesma faz ao sistema.
        tarefa()?.let { Log.w("Robo", "O gesto não tirou o app dos recentes"); aparelho.executeShellCommand("am stack remove $it"); SystemClock.sleep(1_500) }
        check(tarefa() == null) { "O app continuou na lista de recentes" }
        aparelho.pressHome()
        aparelho.sleep()
    }

    /** O número do app na lista de recentes, ou nulo se ele não está nela. O Android 10 remove pela pilha; os novos, pela tarefa. */
    private fun tarefa(): String? = aparelho.executeShellCommand("dumpsys activity recents").lineSequence()
        .firstOrNull { "Recent #" in it && DO_APP.containsMatchIn(it) }
        ?.let { linha -> (Regex("StackId=(\\d+)").find(linha) ?: Regex("#(\\d+) (?:type|A)").find(linha))?.groupValues?.get(1) ?: error("Não entendi a lista de recentes: $linha") }

    /** Quando o título ou a aba têm o mesmo texto: toca no que está dentro de um botão. */
    fun tocarNoBotao(texto: String) {
        aparelho.wait(Until.hasObject(By.pkg(PACOTE).text(texto)), ESPERA)
        // O título da tela pode ter o mesmo texto, mas não recebe toque; a aba de baixo recebe, e vem depois.
        val botao = aparelho.findObjects(By.pkg(PACOTE).text(texto)).sortedBy { it.visibleBounds.top }.firstNotNullOfOrNull { letra -> generateSequence(letra) { it.parent }.take(3).firstOrNull { it.isClickable } }
        if (botao == null) { fotografar("falhou-botao"); error("Não achei o botão: $texto") }
        botao.click()
        aparelho.waitForIdle()
    }

    /** Toca no último igual: o botão da pergunta fica por cima do que a abriu. */
    fun confirmar(texto: String) {
        aparelho.waitForIdle()
        aparelho.findObjects(By.pkg(PACOTE).text(texto)).last().click()
        aparelho.waitForIdle()
    }

    /** Aceita o pedido de permissão do Android, se ele aparecer. */
    fun permitir() { aceitarPedido(ESPERA) }

    /** Vários pedidos seguidos, um para cada grupo de permissões. */
    fun permitirTudo() = repeat(6) { if (!aceitarPedido(if (it == 0) ESPERA else 2_000)) return }

    private fun aceitarPedido(espera: Long): Boolean {
        val sim = Until.findObject(By.res(Pattern.compile(".*:id/permission_allow(_foreground_only)?_button")))
        repeat(5) {
            // Com a máquina ocupada, passam segundos entre o Android abrir o pedido e deixar que ele seja lido.
            val botao = aparelho.wait(sim, espera) ?: if (pedidoAberto()) aparelho.wait(sim, 30_000) else return false
            if (botao == null) { fotografar("falhou-permissao"); error("O pedido de permissão abriu, mas sem o botão de aceitar") }
            try {
                botao.click()
                aparelho.waitForIdle()
                return true
            } catch (_: StaleObjectException) {
                // O pedido entra deslizando: o botão achado no meio do caminho já não vale na hora do toque.
            }
        }
        error("O pedido de permissão não parou de mudar")
    }

    private fun pedidoAberto() = aparelho.executeShellCommand("dumpsys activity activities").lineSequence().any { "ResumedActivity" in it && "GrantPermissionsActivity" in it }

    /** Só as telas de dentro têm a seta de voltar: sem ela, o nome achado ainda é o do botão que as abre. */
    fun verTela(titulo: String) {
        if (!aparelho.wait(Until.hasObject(By.pkg(PACOTE).desc("Voltar")), ESPERA)) { fotografar("falhou-abrir"); error("Não abriu: $titulo") }
        ver(titulo)
    }

    fun haNaTela(texto: String): Boolean = aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains(texto)), 3_000)

    /** [ordem] conta só os campos à vista. Se a tela foi rolada, volta ao começo dela. */
    fun escrever(ordem: Int, texto: String) {
        val campos = By.pkg(PACOTE).clazz("android.widget.EditText")
        var voltas = 0
        while (!aparelho.wait(Until.hasObject(campos), if (voltas == 0) ESPERA else 500)) {
            if (voltas++ == 12) { fotografar("falhou-escrevendo"); error("Não há campo para escrever") }
            rolar(paraBaixo = false)
        }
        aparelho.findObjects(campos)[ordem].text = texto
        aparelho.waitForIdle()
    }

    private fun rolar(paraBaixo: Boolean) {
        val meio = aparelho.displayWidth / 2
        val (de, ate) = if (paraBaixo) 0.65 to 0.35 else 0.35 to 0.65
        aparelho.swipe(meio, (aparelho.displayHeight * de).toInt(), meio, (aparelho.displayHeight * ate).toInt(), 20)
    }

    fun voltar() {
        esperarOFoco()
        aparelho.pressBack()
        aparelho.waitForIdle()
    }

    /** Enquanto um aviso se fecha, nenhuma janela recebe teclas, e o Android descarta o "voltar": espera a mesma janela em duas leituras seguidas. */
    private fun esperarOFoco() {
        val fim = SystemClock.uptimeMillis() + ESPERA
        var antes: String? = null
        while (SystemClock.uptimeMillis() < fim) {
            val agora = FOCO.find(aparelho.executeShellCommand("dumpsys input"))?.groupValues?.get(1)
            if (agora != null && agora == antes) return
            antes = agora
            SystemClock.sleep(200)
        }
        Log.w("Robo", "Nenhuma janela firme com o foco: $antes")
    }

    /** O mapa é uma figura só para o leitor de tela: confere pela foto se há desenho nele, e não um fundo liso. */
    fun verMapaDesenhado() = verNaFoto("mapa", 25..50, 10..70) { it.size >= 12 }

    /** O mapa-múndi: mar e terra, cada um com um bom pedaço da tela, e por cima os nomes e as divisas, que dependem de outra parte da placa de vídeo. */
    fun verMundo() = verNaFoto("mundo", 12..38, 2..98) { cores ->
        val chao = cores.values.sorted().takeLast(2)
        chao.size == 2 && chao.first() >= cores.values.sum() / 10 && cores.filterKeys { it.parece(COR_DOS_NOMES) }.values.sum() >= 40 && cores.filterKeys { it.parece(COR_DAS_DIVISAS) }.values.sum() >= 15
    }

    /** Uma folha de papel branco com letras pretas, e não o cinza de quem ainda espera. */
    fun verFolha() = verNaFoto("folha", 15..60, 5..90) { cores -> cores.getOrDefault(0xFFFFFFFF.toInt(), 0) >= cores.values.sum() / 2 && 0xFF000000.toInt() in cores }

    /** Escolhe o meio de transporte e espera o caminho dele, e não o do meio anterior. */
    fun irDe(meio: String) {
        tocar(meio)
        val fim = SystemClock.uptimeMillis() + ESPERA
        while (true) {
            try {
                // A figura fica dentro do botão, e é o botão que aparece como marcado.
                if (aparelho.findObjects(By.pkg(PACOTE).desc(meio)).any { figura -> generateSequence(figura) { it.parent }.take(3).any { it.isChecked || it.isSelected } }) break
            } catch (_: StaleObjectException) {
            }
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-meio"); error("Não ficou escolhido: $meio") }
            SystemClock.sleep(100)
        }
        ver("Começar")
    }

    /** O caminho azul aparece inteiro, sem passar por baixo dos filtros nem do cartão. */
    fun verCaminhoInteiro() {
        val dp = contexto.resources.displayMetrics.density
        val alto = ver("Soro antiveneno").visibleBounds.bottom
        val baixo = aparelho.findObject(By.pkg(PACOTE).desc("A pé")).visibleBounds.top
        val fim = SystemClock.uptimeMillis() + 30_000
        var azul: Rect?
        var verde: Int
        do {
            aparelho.waitForIdle()
            azul = null; verde = 0
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)?.let { foto ->
                for (y in alto until baixo step 2) for (x in 0 until foto.width step 2) when {
                    foto.getPixel(x, y).parece(COR_DA_ROTA) -> azul = azul?.apply { union(x, y) } ?: Rect(x, y, x, y)
                    // Os botões redondos ficam à direita: aqui só interessa a bandeira da chegada.
                    x < foto.width * 3 / 4 && foto.getPixel(x, y).parece(COR_DA_CHEGADA) -> verde++
                }
            }
            // O nome do lugar fica entre o alto do cartão e os meios de transporte.
            val inteiro = azul?.let { it.height() + it.width() > 100 * dp && it.top > alto + 12 * dp && it.bottom < baixo - 80 * dp && it.left > 12 * dp } == true
            if (inteiro && verde > 100 * dp) return
            SystemClock.sleep(500)
        } while (SystemClock.uptimeMillis() < fim)
        fotografar("falhou-caminho")
        error("O caminho não aparece inteiro, com a bandeira na chegada: azul em $azul, $verde pontos verdes, livre de $alto a $baixo")
    }

    private fun Int.parece(cor: Int) = abs(Color.red(this) - Color.red(cor)) < 14 && abs(Color.green(this) - Color.green(cor)) < 14 && abs(Color.blue(this) - Color.blue(cor)) < 14

    /** Tira fotos até a área pedida, em porcentagem da tela, ter as cores que se espera. */
    private fun verNaFoto(nome: String, altura: IntRange, largura: IntRange, certo: (Map<Int, Int>) -> Boolean) {
        val fim = SystemClock.uptimeMillis() + 30_000
        var cores = emptyMap<Int, Int>()
        do {
            aparelho.waitForIdle()
            val foto = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)
            if (foto != null) cores = buildMap {
                for (y in foto.height * altura.first / 100..foto.height * altura.last / 100 step 4) for (x in foto.width * largura.first / 100..foto.width * largura.last / 100 step 4) merge(foto.getPixel(x, y), 1, Int::plus)
            }
            if (certo(cores)) return
            SystemClock.sleep(500)
        } while (SystemClock.uptimeMillis() < fim)
        fotografar("falhou-$nome")
        error("Não apareceu na tela: $nome. Cores: ${cores.entries.sortedByDescending { it.value }.take(5).map { "%08x".format(it.key) to it.value }}, ${cores.size} no total")
    }

    /** Tela que o Android não deixa fotografar: a foto sai lisa, sem nada do que ela mostra. */
    fun verEscondida(nome: String) {
        aparelho.waitForIdle()
        fotografar(nome)
        val foto = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return
        val cores = buildSet { for (y in foto.height * 20 / 100..foto.height * 80 / 100 step 4) for (x in foto.width / 10..foto.width * 9 / 10 step 4) add(foto.getPixel(x, y)) }
        check(cores.size == 1) { "A tela do cofre saiu na foto, com ${cores.size} cores" }
    }

    /** Nulo sem rádio que sirva. */
    fun bluetoothLigado(): Boolean? = contexto.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) }?.isEnabled

    // A tela de arquivos do próprio Android

    /** Põe um PDF na pasta de downloads, como se tivesse vindo de outro app. Devolve como apagá-lo. */
    fun porNosDownloads(nome: String, escrever: (OutputStream) -> Unit): () -> Unit {
        val valores = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, nome); put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf") }
        val endereco = contexto.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores)!!
        contexto.contentResolver.openOutputStream(endereco)!!.use(escrever)
        return { contexto.contentResolver.delete(endereco, null, null) }
    }

    /** Toca no arquivo entre os recentes ou, se ele não estiver ali, dentro de Downloads. */
    fun escolherNoAndroid(nome: String) {
        val fora = By.pkg(Pattern.compile(".*documentsui"))
        check(aparelho.wait(Until.hasObject(fora), ESPERA)) { "A tela de arquivos não abriu" }
        val arquivo = By.pkg(Pattern.compile(".*documentsui")).textStartsWith(nome)
        if (!aparelho.wait(Until.hasObject(arquivo), 6_000)) {
            // As três barras do alto abrem a lista de lugares.
            aparelho.findObject(By.pkg(Pattern.compile(".*documentsui")).clazz("android.widget.ImageButton"))?.click()
            aparelho.wait(Until.findObject(By.pkg(Pattern.compile(".*documentsui")).res("android:id/title").text("Downloads")), ESPERA)?.click()
        }
        val achado = aparelho.wait(Until.findObject(arquivo), ESPERA)
        if (achado == null) { fotografar("falhou-arquivos"); error("O arquivo não apareceu: $nome") }
        achado.click()
        esperarAVolta()
    }

    /** Aceita o lugar e o nome que o Android sugere. */
    fun salvarNoAndroid() {
        val salvar = By.res("android:id/button1")
        val botao = aparelho.wait(Until.findObject(salvar), ESPERA)
        if (botao == null) { fotografar("falhou-salvar"); error("Não há botão de salvar") }
        botao.click()
        esperarAVolta()
    }

    /** Enquanto a tela de arquivos ainda está saindo, o Android joga fora os toques dados no app de baixo. */
    private fun esperarAVolta() {
        check(aparelho.wait(Until.hasObject(By.pkg(PACOTE).depth(0)), ESPERA)) { "Não voltou ao Bornal" }
        check(aparelho.wait(Until.gone(By.pkg(Pattern.compile(".*documentsui"))), ESPERA)) { "A tela de arquivos não saiu" }
        aparelho.waitForIdle()
        SystemClock.sleep(1_000)
    }

    fun fotografar(nome: String) {
        aparelho.waitForIdle()
        // No emulador, o texto já está na árvore da tela antes de o quadro novo ser desenhado.
        SystemClock.sleep(700)
        aparelho.takeScreenshot(File(contexto.getExternalFilesDir(null), "$nome.png"))
    }

    /** Com [paraTocar], um título de mesmo texto não serve: continua rolando até achar o que responde ao toque. */
    private fun achar(texto: String, paraTocar: Boolean, vararg seletores: BySelector): UiObject2 {
        esperar(ESPERA, paraTocar, seletores)?.let { return it }
        // Fora da área visível: rola até o fim e depois volta ao começo.
        for (paraBaixo in listOf(true, false)) repeat(12) {
            rolar(paraBaixo)
            esperar(500, paraTocar, seletores)?.let { return it }
        }
        val nome = "falhou-" + texto.lowercase().replace(Regex("[^a-z0-9]+"), "-").take(40)
        fotografar(nome)
        // Nas telas protegidas a foto sai preta: a lista do que havia na tela diz o que aconteceu.
        aparelho.dumpWindowHierarchy(File(contexto.getExternalFilesDir(null), "$nome.xml"))
        error("Não achei na tela: $texto")
    }

    private fun esperar(prazo: Long, paraTocar: Boolean, seletores: Array<out BySelector>): UiObject2? {
        val fim = SystemClock.uptimeMillis() + prazo
        do {
            seletores.flatMap { aparelho.findObjects(it) }.firstOrNull { !paraTocar || it.aceitaToque() }?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < fim)
        return null
    }

    private fun UiObject2.aceitaToque(): Boolean = try {
        generateSequence(this) { it.parent }.any { it.isClickable }
    } catch (_: StaleObjectException) {
        false
    }

    private companion object {
        const val ESPERA = 5_000L
        /** Sem confundir com o próprio robô, cujo pacote começa igual. */
        val DO_APP = Regex(Regex.escape(PACOTE) + "(?![.\\w])")
        val FOCO = Regex("FocusedWindows:\\s+displayId=0, name='([^']+)'")

        // As cores do mapa claro, de EstiloDoMapa e do tema.
        val COR_DA_ROTA = Color.rgb(0x17, 0x69, 0xC9)
        val COR_DA_CHEGADA = Color.rgb(0x1B, 0x5A, 0x41)
        val COR_DOS_NOMES = Color.rgb(0x2A, 0x25, 0x1A)
        val COR_DAS_DIVISAS = Color.rgb(0x8B, 0x7F, 0x98)
    }
}
