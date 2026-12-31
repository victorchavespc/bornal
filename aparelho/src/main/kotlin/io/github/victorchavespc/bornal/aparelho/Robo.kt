package io.github.victorchavespc.bornal.aparelho

import android.app.UiAutomation
import android.bluetooth.BluetoothManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Point
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.aFrente
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.hypot

const val PACOTE = "io.github.victorchavespc.bornal"
const val NOTA = "Nota criada antes da atualização"
const val SENHA = "senha-da-familia"

/**
 * O que o Android 10 não tem fica em objetos como estes, com o API no nome: `scripts/ci/android_minimo.py` aceita neles até aquele número, e só neles.
 * Quem chama confere antes o Android em que está.
 */
private object Desde31 {
    fun porGpsDeProva(gerente: LocationManager, nome: String) =
        gerente.addTestProvider(nome, ProviderProperties.Builder().setHasSpeedSupport(true).setHasBearingSupport(true).setAccuracy(ProviderProperties.ACCURACY_FINE).build())
}

private object Desde34 {
    fun esquecerATela(automacao: UiAutomation) = automacao.clearCache()
}

/** Usa o app pela tela, com os mesmos textos que a pessoa vê. */
class Robo {
    private val contexto: Context = InstrumentationRegistry.getInstrumentation().context
    val aparelho: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    /** Pedida sempre do mesmo jeito que o UiAutomator pede: com outro, o Android desligaria o leitor de tela no meio da prova. */
    private val automacao get() = InstrumentationRegistry.getInstrumentation().getUiAutomation(Configurator.getInstance().uiAutomationFlags)

    /** Com [sozinho], passa pela apresentação e pelo aceite, que só aparecem na primeira vez. */
    fun abrir(sozinho: Boolean = true) {
        aparelho.wakeUp()
        val tela = contexto.packageManager.getLaunchIntentForPackage(PACOTE)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        // Logo depois de ligar, a tela inicial do Android ainda pode passar por cima.
        repeat(3) {
            aparelho.pressHome()
            aparelho.waitForIdle()
            contexto.startActivity(tela)
            // Logo depois do botão de início, o Android pode segurar por alguns segundos o app que tenta abrir.
            if (aparelho.wait(Until.hasObject(By.pkg(PACOTE).depth(0)), 3 * ESPERA)) { if (sozinho) aceitarRiscos(vemAgora = pularApresentacao()); return }
        }
        fotografar("falhou-abrir-o-app")
        error("O Bornal não abriu")
    }

    /** Responde se havia apresentação: depois dela, o aceite dos riscos sempre vem. */
    private fun pularApresentacao(): Boolean {
        aparelho.wait(Until.hasObject(By.pkg(PACOTE).clazz("android.widget.TextView")), 3 * ESPERA)
        if (!aparelho.hasObject(By.pkg(PACOTE).text(PULAR))) return false
        tocar(PULAR)
        check(aparelho.wait(Until.gone(By.pkg(PACOTE).text(PULAR)), ESPERA)) { "A apresentação não saiu da tela" }
        return true
    }

    /**
     * Na primeira vez, e de novo quando o texto muda, o app mostra os riscos antes de tudo.
     * Com [vemAgora], espera a tela chegar: no meio da passagem ela ainda não está lá, e concluir que não vem deixa o robô para trás.
     */
    fun aceitarRiscos(vemAgora: Boolean) {
        aparelho.wait(Until.hasObject(By.pkg(PACOTE).clazz("android.widget.TextView")), 3 * ESPERA)
        if (vemAgora) ver(ACEITAR) else if (!aparelho.hasObject(By.pkg(PACOTE).text(ACEITAR))) return
        fotografar("00-riscos")
        tocar(ACEITAR)
        check(aparelho.wait(Until.gone(By.pkg(PACOTE).text(ACEITAR)), ESPERA)) { "O aceite não saiu da tela" }
    }

    /** Como o Android faz quando precisa de memória: na próxima vez, o app começa do zero. */
    fun encerrar() { aparelho.executeShellCommand("am force-stop $PACOTE") }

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

    /** O começo de uma resposta comprida, que pode estar muitas telas acima do fim dela. */
    fun verAcima(texto: String, prazo: Long) {
        val fim = SystemClock.uptimeMillis() + prazo
        while (!haNaTela(texto)) {
            rolar(paraBaixo = false)
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-acima"); error("Não achei em ${prazo / 1000} segundos, voltando ao começo: $texto") }
        }
    }

    /** Sem rolar: o resultado do que a pessoa pediu tem de aparecer à vista dela, onde quer que ela esteja na tela. */
    fun verNaHora(texto: String, prazo: Long) {
        val fim = SystemClock.uptimeMillis() + prazo
        while (!haNaTela(texto)) if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-resultado"); error("Não apareceu à vista em ${prazo / 1000} segundos: $texto") }
    }

    /** Desiste da pergunta e espera ela sair: um "voltar" dado antes disso só a fecharia de novo. */
    fun cancelar() {
        esperarOFoco()
        val pergunta = comOFoco()
        tocar("Cancelar")
        check(aparelho.wait(Until.gone(By.pkg(PACOTE).text("Cancelar")), 2 * ESPERA)) { "A pergunta não fechou" }
        // Já fora da tela, a pergunta ainda fica com as teclas por um instante. O nome dela é o mesmo da janela do app: só o código que vem antes do nome diz que o foco saiu.
        val fim = SystemClock.uptimeMillis() + ESPERA
        while (comOFoco().let { it == null || it == pergunta }) {
            if (SystemClock.uptimeMillis() > fim) { Log.w("Robo", "O foco não saiu de: $pergunta"); return }
            SystemClock.sleep(100)
        }
    }

    /** Fecha a barra de procura e confere que ela fechou, pelo botão [botao], que só volta quando a barra sai. */
    fun fecharProcura(botao: String) {
        esperarABarraSubir()
        tocar("Fechar")
        verProcuraFechada(botao)
    }

    fun verProcuraFechada(botao: String) {
        if (!aparelho.wait(Until.hasObject(By.pkg(PACOTE).desc(botao)), ESPERA)) { fotografar("falhou-fechar-procura"); error("A barra de procura não fechou") }
    }

    /** A barra sobe junto com o teclado, que no emulador chega segundos depois: tocado no meio da subida, o "Fechar" já não está no lugar, a procura fica aberta e o próximo "voltar" só fecha a procura. */
    fun esperarABarraSubir() {
        val fechar = By.pkg(PACOTE).desc("Fechar")
        fun altura() = try { aparelho.findObject(fechar)?.visibleCenter?.y } catch (_: StaleObjectException) { null }
        val fim = SystemClock.uptimeMillis() + 2 * ESPERA
        var antes: Int? = null
        while (true) {
            val agora = altura()
            // Teclado aberto empurra a barra para o meio da tela. Parada ali em duas leituras, ela terminou de subir.
            if (agora != null && agora == antes && agora < aparelho.displayHeight * 3 / 4) break
            if (SystemClock.uptimeMillis() > fim) { Log.w("Robo", "O teclado não subiu: barra de procura em $agora"); break }
            antes = agora
            SystemClock.sleep(200)
        }
    }

    /** Toca pelo texto ou pela descrição do ícone, como a pessoa ou o leitor de tela encontraria. */
    /** Toca num ponto da tela, em partes da largura e da altura, onde não há botão com nome. */
    fun tocarEm(largura: Float, altura: Float) {
        aparelho.click((aparelho.displayWidth * largura).toInt(), (aparelho.displayHeight * altura).toInt())
        aparelho.waitForIdle()
    }

    /** O botão de volume do lado do celular. */
    fun apertarVolume(mais: Boolean) { aparelho.pressKeyCode(if (mais) KeyEvent.KEYCODE_VOLUME_UP else KeyEvent.KEYCODE_VOLUME_DOWN); aparelho.waitForIdle() }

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

    /** Botão só com o desenho, quando o nome dele também está escrito em outro lugar da tela, como na barra de abas. */
    fun tocarNoIcone(nome: String) {
        achar(nome, true, By.pkg(PACOTE).desc(nome)).click()
        aparelho.waitForIdle()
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
     * [pequeno]: pode já ter chegado inteiro quando o robô olhar.
     */
    fun comecarABaixar(botao: String, nome: String, pasta: String = "mapas", pequeno: Boolean = false) {
        achar(botao, true, By.pkg(PACOTE).textStartsWith(botao)).click()
        esperarAte(90_000, "O download não começou: $nome", "ls /storage/emulated/0/Bornal/$pasta") { nome in it && (pequeno || it.trim().endsWith(".parcial")) }
    }

    /** Tira ou põe o cartão de memória, como nos Ajustes do Android. [volume]: o nome que o Android lhe deu. */
    fun mudarOCartao(volume: String, por: Boolean) {
        aparelho.executeShellCommand("sm ${if (por) "mount" else "unmount"} $volume")
        esperarAte(60_000, "O cartão não ${if (por) "entrou" else "saiu"}", "sm list-volumes public") { volume in it && (" mounted " in it) == por }
    }

    /** Espera o arquivo aparecer ou sumir de um lugar da memória. */
    fun verArquivo(caminho: String, existe: Boolean) {
        val fim = SystemClock.uptimeMillis() + 60_000
        while ((caminho in aparelho.executeShellCommand("ls -d $caminho")) != existe) {
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-arquivo"); error("${if (existe) "Não chegou" else "Não saiu"}: $caminho") }
            SystemClock.sleep(200)
        }
    }

    /** Botão com o tamanho no nome, que muda com os arquivos. */
    fun tocarNoQueComeca(texto: String) {
        achar(texto, true, By.pkg(PACOTE).textStartsWith(texto)).click()
        aparelho.waitForIdle()
    }

    fun cortarAInternet() { aparelho.executeShellCommand("svc wifi disable") }

    private fun esperarAte(prazo: Long, falha: String, comando: String = "dumpsys connectivity", certa: (String) -> Boolean) {
        val fim = SystemClock.uptimeMillis() + prazo
        while (aparelho.executeShellCommand(comando).lineSequence().none(certa)) {
            if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-internet"); error(falha) }
            SystemClock.sleep(200)
        }
    }

    /** O som sai do tocador do próprio app, e não do motor de voz do Android, que é outro programa. */
    fun ouvirGravacao() = esperarAte(20_000, "A voz gravada não tocou", "dumpsys audio") { "android.media.MediaPlayer" in it && "state:started" in it && "CONTENT_TYPE_SPEECH" in it }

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
        var tocou = false
        repeat(5) {
            dispensarAviso()
            // Com a máquina ocupada, passam segundos entre o Android abrir o pedido e deixar que ele seja lido.
            val botao = aparelho.wait(sim, espera) ?: if (pedidoAberto()) aparelho.wait(sim, 30_000) else return tocou
            if (botao == null) { fotografar("falhou-permissao"); error("O pedido de permissão abriu, mas sem o botão de aceitar") }
            // Enquanto a janela entra ou sai, ela pode ser lida mas não recebe toque: ele cairia na tela do app, embaixo.
            val limite = SystemClock.uptimeMillis() + 10_000
            while (!(pedidoAberto() && pedidoRecebeToque(botao)) && SystemClock.uptimeMillis() < limite) SystemClock.sleep(200)
            if (!pedidoAberto()) return tocou
            val pergunta = perguntaDoPedido()
            try {
                botao.click()
                tocou = true
                aparelho.waitForIdle()
            } catch (_: StaleObjectException) {
                // O pedido entra deslizando: o botão achado no meio do caminho já não vale na hora do toque.
                return@repeat
            }
            // Só vale se o pedido se encerrou ou passou para o seguinte. A janela dele ainda pode levar segundos para sumir da árvore.
            val fim = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < fim) { if (!pedidoAberto() || perguntaDoPedido().let { it == null || it != pergunta }) return true; SystemClock.sleep(200) }
        }
        fotografar("falhou-permissao")
        error("O pedido de permissão não aceitou o toque")
    }

    /** O texto do pedido que está na tela; nulo se não há nenhum. */
    private fun perguntaDoPedido() = try { aparelho.findObject(By.res(Pattern.compile(".*:id/permission_message")))?.text } catch (_: StaleObjectException) { "" }

    /**
     * Vale quem entrega os toques, e não quem organiza as janelas: este já aponta para o pedido enquanto o toque ainda cai no app.
     * Receber teclas não basta: a janela ganha o foco antes de aceitar toques. Uma vez, no Android 15, o toque atravessou e apertou "Desistir" na lista de downloads.
     */
    private fun pedidoRecebeToque(botao: UiObject2): Boolean {
        val lugar = try { botao.visibleCenter } catch (_: StaleObjectException) { return false }
        val entregas = aparelho.executeShellCommand("dumpsys input")
        if ("GrantPermissionsActivity" !in FOCO.find(entregas)?.groupValues?.get(1).orEmpty()) return false
        val janela = entregas.lineSequence().firstOrNull { "GrantPermissionsActivity" in it && "touchableRegion=" in it }
        if (janela == null) { Log.w("RoboTeclas", "O Android não disse onde o pedido recebe toques"); SystemClock.sleep(1_000); return true }
        val area = RETANGULO.findAll(janela.substringAfter("touchableRegion=").substringBefore(", ")).map { r -> r.groupValues.drop(1).map(String::toInt) }
        val recebe = "NOT_VISIBLE" !in janela && "NOT_TOUCHABLE" !in janela && area.any { (x0, y0, x1, y1) -> lugar.x in x0 until x1 && lugar.y in y0 until y1 }
        Log.i("RoboTeclas", "Pedido recebe toque em $lugar: $recebe; $janela".take(900))
        // O botão ainda pode estar deslizando: só vale parado.
        SystemClock.sleep(300)
        return recebe && try { botao.visibleCenter == lugar } catch (_: StaleObjectException) { false }
    }

    /** Vale quem está em primeiro plano: a janela do pedido já respondido ainda aparece, mas ele não. */
    private fun pedidoAberto() = aparelho.executeShellCommand("dumpsys activity activities").lineSequence().any { "ResumedActivity" in it && "GrantPermissionsActivity" in it }

    /** Só as telas de dentro têm a seta de voltar: sem ela, o nome achado ainda é o do botão que as abre. */
    fun verTela(titulo: String) {
        if (!aparelho.wait(Until.hasObject(By.pkg(PACOTE).desc("Voltar")), ESPERA)) { fotografar("falhou-abrir"); error("Não abriu: $titulo") }
        ver(titulo)
    }

    /** De volta a uma aba: sai a seta de voltar e fica a barra de baixo. */
    fun verInicio() {
        if (!aparelho.wait(Until.gone(By.pkg(PACOTE).desc("Voltar")), ESPERA)) { fotografar("falhou-voltar"); error("Não voltou ao início") }
        ver("Ferramentas")
    }

    /** A cor do papel em que um botão está escrito, tirada logo ao lado do texto. */
    fun corAoLado(botao: String): Int {
        // Livre da barra de abas: por trás dela, a cor seria a da barra.
        val lugar = achar(botao, true, By.pkg(PACOTE).text(botao)).visibleBounds
        aparelho.waitForIdle()
        return automacao.takeScreenshot()!!.copy(Bitmap.Config.ARGB_8888, false).getPixel(lugar.left - 6, lugar.centerY())
    }

    fun haNaTela(texto: String): Boolean = aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains(texto)), 3_000).also { if (!it) dispensarAviso() }

    /**
     * "Fulano não está respondendo": com a máquina lenta, o Android põe esse aviso por cima de tudo por causa de um programa dele, e o robô deixa de ver o app.
     * O de outro programa é dispensado e fica no registro. O do Bornal é defeito, e a prova falha ali.
     */
    private fun dispensarAviso() {
        val botao = listOf("aerr_wait", "aerr_close").firstNotNullOfOrNull { aparelho.findObject(By.res("android", it)) } ?: return
        val titulo = try { aparelho.findObject(By.res("android", "alertTitle"))?.text } catch (_: StaleObjectException) { return }.orEmpty()
        if (titulo.contains("bornal", ignoreCase = true)) { fotografar("falhou-travou"); error("O Android avisou: $titulo") }
        Log.w("Robo", "Aviso do Android dispensado: $titulo")
        try { botao.click() } catch (_: StaleObjectException) { return }
        aparelho.wait(Until.gone(By.res("android", "alertTitle")), ESPERA)
    }

    /**
     * Se a IA respondeu, toda palavra da resposta tem de estar em algum guia do app instalado.
     * O modelo de prova é minúsculo: quase sempre não diz nada que passe na conferência, mas às vezes copia uma frase certa, e mostrá-la não é erro.
     */
    fun verRespostaSoDosGuias() {
        if (!haNaTela("Resposta da IA")) return
        val linhas = mutableSetOf<String>()
        repeat(3) {
            // A frase é o texto à esquerda do número da fonte.
            val numeros = aparelho.findObjects(By.pkg(PACOTE).descStartsWith("Abrir a fonte ")).map { it.visibleBounds }
            aparelho.findObjects(By.pkg(PACOTE).text(Pattern.compile(".{2,}", Pattern.DOTALL))).forEach { texto ->
                try {
                    val onde = texto.visibleBounds
                    if (numeros.any { onde.right <= it.left + 6 && it.centerY() in onde.top..onde.bottom }) linhas += texto.text
                } catch (_: StaleObjectException) { }
            }
            rolar(paraBaixo = it < 1)
        }
        check(linhas.isNotEmpty()) { "A resposta apareceu sem frase com fonte" }
        val app = contexto.createPackageContext(PACOTE, 0).assets
        val dosGuias = app.list("guias")!!.flatMap { pasta -> app.list("guias/$pasta")!!.flatMap { app.open("guias/$pasta/$it").use { a -> palavras(a.reader().readText()) } } }.toSet()
        val estranhas = linhas.flatMap(::palavras).toSet() - dosGuias
        check(dosGuias.size > 1_000 && estranhas.isEmpty()) { "A IA disse o que não está nos guias: $estranhas em $linhas" }
    }

    private fun palavras(texto: String) = texto.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length > 3 }

    /** [ordem] conta só os campos à vista. Se a tela foi rolada, volta ao começo dela. */
    fun escrever(ordem: Int, texto: String) {
        val campos = By.pkg(PACOTE).clazz("android.widget.EditText")
        repeat(5) {
            var voltas = 0
            while (!aparelho.wait(Until.hasObject(campos), if (voltas == 0) ESPERA else 500)) {
                if (voltas++ == 12) { fotografar("falhou-escrevendo"); error("Não há campo para escrever") }
                rolar(paraBaixo = false)
            }
            try {
                aparelho.findObjects(campos)[ordem].text = texto
                aparelho.waitForIdle()
                return
            } catch (_: StaleObjectException) {
                // A tela se redesenhou entre achar o campo e escrever nele.
            }
        }
        error("A tela não parou de mudar: campo $ordem")
    }

    fun rolar(paraBaixo: Boolean) {
        fecharTeclado()
        val meio = aparelho.displayWidth / 2
        val (de, ate) = if (paraBaixo) 0.65 to 0.35 else 0.35 to 0.65
        aparelho.swipe(meio, (aparelho.displayHeight * de).toInt(), meio, (aparelho.displayHeight * ate).toInt(), 20)
    }

    /** Até o pé de uma página comprida, com o dedo rápido: um guia passa de dez telas. */
    fun irAoFim() {
        val meio = aparelho.displayWidth / 2
        repeat(12) { aparelho.swipe(meio, aparelho.displayHeight * 7 / 10, meio, aparelho.displayHeight * 2 / 10, 5) }
        aparelho.waitForIdle()
    }

    /** Aberto, ele cobre metade da tela, e o dedo que rola cairia nas teclas: a pessoa o fecharia antes. */
    private fun fecharTeclado() {
        fun aberto() = automacao.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        if (!aberto()) return
        aparelho.pressBack()
        val fim = SystemClock.uptimeMillis() + ESPERA
        while (aberto() && SystemClock.uptimeMillis() < fim) SystemClock.sleep(100)
        aparelho.waitForIdle()
    }

    private val custos = linkedMapOf<String, MutableList<Pair<Long, Long>>>()

    /** Faz o gesto e guarda quanto cada quadro dele custou: primeiro o trabalho do app, depois o de pintar, pela tabela do próprio Android. */
    fun medirQuadros(nome: String, gesto: () -> Unit) {
        val comeco = System.nanoTime()
        gesto()
        val tabela = aparelho.executeShellCommand("dumpsys gfxinfo $PACOTE framestats").lines().map { it.trim().split(',') }
        val titulo = tabela.firstOrNull { it.first() == "Flags" } ?: return
        val (marcado, entrada, naFila, comecou, acabou) = listOf("IntendedVsync", "HandleInputStart", "SyncQueued", "SyncStart", "FrameCompleted").map(titulo::indexOf)
        if (minOf(marcado, entrada, naFila, comecou) < 0 || acabou < 0) return
        custos.getOrPut(nome) { mutableListOf() } += tabela.filter { it.size > acabou && it.first().toLongOrNull() != null }.map { linha -> linha.map { it.toLongOrNull() ?: 0 } }
            .filter { it[marcado] in comeco..Long.MAX_VALUE / 2 && it[acabou] > it[comecou] }.map { it[naFila] - it[entrada] to it[acabou] - it[comecou] }
    }

    /** No fim, para o registro ainda estar lá quando emulador.sh o ler. */
    fun dizerMedidas() = custos.filterValues { it.isNotEmpty() }.forEach { (nome, quadros) ->
        fun meio(valores: List<Long>) = "%.1f ms".format(Locale.ROOT, valores.sorted()[valores.size / 2] / 1e6)
        Log.i("Medida", "$nome, ${quadros.size} quadros: app ${meio(quadros.map { it.first })}, pintura ${meio(quadros.map { it.second })}")
    }

    fun voltar() {
        esperarOFoco()
        aparelho.pressBack()
        // Se a tela não voltar, isto diz se o Android entregou a tecla, e a quem.
        aparelho.executeShellCommand("dumpsys input").lines().filter { "KeyEvent" in it || "FocusedWindows" in it || "displayId=0, name=" in it }.takeLast(6).forEach { Log.i("RoboTeclas", it.trim().take(300)) }
        aparelho.waitForIdle()
    }

    /** Aceita o pedido de pôr o widget, que é da tela inicial do Android, e vai até a página em que ela o pôs. */
    fun porOWidget() {
        // Conforme a versão do Android, o texto é o próprio botão ou está dentro dele. No 10, o título do pedido também começa assim: o botão é o de baixo.
        val adicionar = By.pkg(LANCADOR).text(Pattern.compile("(?i)add\\b.*"))
        aparelho.wait(Until.hasObject(adicionar), 3 * ESPERA)
        val botao = aparelho.findObjects(adicionar).maxByOrNull { it.visibleBounds.top }
        if (botao == null) { fotografar("falhou-pedido-do-widget"); error("O Android não perguntou se pode pôr o widget") }
        fotografar("25-pedido-do-widget")
        botao.click()
        aparelho.waitForIdle()
        aparelho.pressHome()
        irAteOWidget()
        verNoWidget("Socorro")
    }

    /** Passa as páginas da tela inicial até a do widget. */
    private fun irAteOWidget() {
        repeat(4) {
            if (aparelho.wait(Until.hasObject(By.pkg(PACOTE).desc("Ficha médica")), 2 * ESPERA)) return
            val meio = aparelho.displayHeight / 2
            aparelho.swipe(aparelho.displayWidth * 8 / 10, meio, aparelho.displayWidth * 2 / 10, meio, 20)
        }
        fotografar("falhou-widget")
        error("O widget não apareceu na tela inicial")
    }

    /**
     * Espera o widget estar desenhado, sem rolar: na tela inicial, rolar abriria a lista de apps. Não basta estar na árvore: a tela inicial do
     * Android 17 às vezes volta em branco, sem ícone nenhum, e os toques se perdem. O defeito é dela e passa quando ela reabre; se continuar, reprova.
     */
    fun verNoWidget(nome: String) {
        repeat(2) { vez ->
            if (!aparelho.wait(Until.hasObject(By.pkg(PACOTE).desc(nome)), 3 * ESPERA)) { fotografar("falhou-widget"); error("O widget sumiu da tela inicial") }
            val fim = SystemClock.uptimeMillis() + 2 * ESPERA
            do { if (widgetDesenhado()) return; SystemClock.sleep(500) } while (SystemClock.uptimeMillis() < fim)
            fotografar("widget-em-branco-${vez + 1}")
            val lancador = aparelho.findObject(By.pkg(LANCADOR))?.applicationPackage
            if (vez == 0 && lancador != null) {
                Log.w("Robo", "A tela inicial do Android voltou em branco: reabrindo $lancador")
                aparelho.executeShellCommand("am force-stop $lancador")
                aparelho.pressHome()
                irAteOWidget()
            }
        }
        error("O widget está na tela inicial, mas não foi desenhado")
    }

    /** Na foto, o vermelho do SOCORRO, igual de dia e à noite, cobre o botão dele. */
    private fun widgetDesenhado(): Boolean {
        val lugar = try { aparelho.findObject(By.pkg(PACOTE).desc("Socorro"))?.visibleBounds } catch (_: StaleObjectException) { null } ?: return false
        val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return false
        val cores = (lugar.left until lugar.right step 8).flatMap { x -> (lugar.top until lugar.bottom step 8).map { y -> foto.getPixel(x, y) } }
        return cores.count { it.parece(COR_DO_SOCORRO) } > cores.size / 2
    }

    fun noEscuro(acao: () -> Unit) {
        aparelho.executeShellCommand("cmd uimode night yes")
        SystemClock.sleep(3_000)
        try { acao() } finally { aparelho.executeShellCommand("cmd uimode night no"); SystemClock.sleep(3_000) }
    }

    /** Como [ver], sem reprovar nem rolar a tela. */
    fun apareceu(texto: String): Boolean = esperar(2 * ESPERA, false, arrayOf(By.pkg(PACOTE).textContains(texto))) != null

    /** O que o Android fez com as últimas teclas e que janela as recebe. */
    fun anotarTeclas(quando: String) {
        val teclas = aparelho.executeShellCommand("dumpsys input").lines().dropWhile { "Input Dispatcher State" !in it }
        val janela = aparelho.executeShellCommand("dumpsys window").lines().filter { "mCurrentFocus" in it || "mFocusedApp" in it || "BackNavigation" in it }
        (listOf("== $quando") + janela + teclas).filter(String::isNotBlank).take(400).forEach { Log.w("RoboTeclas", it) }
    }

    private fun comOFoco() = FOCO.find(aparelho.executeShellCommand("dumpsys input"))?.groupValues?.get(1)

    /** Enquanto um aviso se fecha, nenhuma janela recebe teclas, e o Android descarta o "voltar": espera a mesma janela em duas leituras seguidas. */
    private fun esperarOFoco() {
        val fim = SystemClock.uptimeMillis() + ESPERA
        var antes: String? = null
        while (SystemClock.uptimeMillis() < fim) {
            val agora = comOFoco()
            if (agora != null && agora == antes) return
            antes = agora
            SystemClock.sleep(200)
        }
        Log.w("Robo", "Nenhuma janela firme com o foco: $antes")
    }

    /** O mapa é uma figura só para o leitor de tela: confere pela foto se há desenho nele, e não um fundo liso. */
    fun verMapaDesenhado() = verNaFoto("mapa", 25..50, 10..70) { it.size >= 12 }

    /**
     * Deitado e com o norte para cima, medido na tela, com o mapa já solto da pessoa. O GPS a põe em três pontos à volta de [perto]: na foto, quem foi
     * para o norte tem de ter subido reto, quem foi para o oeste tem de ter ido reto para a esquerda, e os mesmos metros têm de dar a mesma distância.
     * O emulador passa até 3 segundos sem pintar o mapa, e a foto ainda mostra o de antes: a medida se repete até dar certo ou acabar o prazo.
     */
    fun verMapaDeitado(perto: Lugar) {
        // Ela estava perto do pé da tela: um pouco ao norte, os três pontos ficam longe dos cartões e dos botões.
        val centro = perto.aFrente(30.0, 0.0)
        val pontos = listOf(centro, centro.aFrente(PASSO_DA_MEDIDA, 0.0), centro.aFrente(PASSO_DA_MEDIDA, 270.0))
        val aqui = AtomicReference(centro)
        comGpsDeProva({ aqui.get().let { latitude = it.latitude; longitude = it.longitude }; speed = 0f }) {
            val fim = SystemClock.uptimeMillis() + 90_000
            var ultimo: PointF? = null
            while (true) {
                val (meio, norte, oeste) = pontos.map { lugar -> aqui.set(lugar); pessoaNoMapa(ultimo)?.also { ultimo = it } }
                val medida = "a pessoa apareceu em $meio, ao norte em $norte e a oeste em $oeste"
                Log.i("Medida", "mapa deitado: $medida")
                if (meio != null && norte != null && oeste != null) {
                    val subiu = meio.y - norte.y; val andou = meio.x - oeste.x; val folga = andou * 0.03f
                    if (listOf(subiu - andou, norte.x - meio.x, oeste.y - meio.y).all { abs(it) <= folga }) return@comGpsDeProva
                }
                if (SystemClock.uptimeMillis() > fim) { fotografar("falhou-mapa-deitado"); error("O mapa não ficou deitado e com o norte para cima: $medida") }
            }
        }
    }

    /**
     * O meio da bola que marca a pessoa parada, quando ela está no mesmo lugar em duas fotos seguidas e já saiu de [antes]. Nulo se não aparece inteira.
     * A bandeira da chegada e a seta de quem anda têm a mesma cor, mas são maiores.
     */
    private fun pessoaNoMapa(antes: PointF?): PointF? {
        val lado = pontos(LADO_DA_BOLA)
        fun distancia(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)
        fun achar(): PointF? {
            val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            // Entre os filtros e o botão da lista, e longe dos botões redondos da direita: ali só há mapa.
            val alto = foto.height / 5; val altura = foto.height * 74 / 100 - alto; val largura = foto.width * 3 / 4
            val cores = IntArray(largura * altura).also { foto.getPixels(it, 0, largura, 0, alto, largura, altura) }
            val verdes = cores.indices.filter { cores[it].parece(COR_DA_CHEGADA) }.map { it % largura to it / largura }
            if (verdes.isEmpty()) return null
            // Um ponto solto da mesma cor, na beira de outra figura, não conta.
            val (x, y) = verdes.map { it.first }.sorted()[verdes.size / 2] to verdes.map { it.second }.sorted()[verdes.size / 2]
            val bola = verdes.filter { abs(it.first - x) < lado && abs(it.second - y) < lado }
            val medidas = listOf(bola.maxOf { it.first } - bola.minOf { it.first }, bola.maxOf { it.second } - bola.minOf { it.second })
            if (medidas.any { abs(it - lado) > lado / 6 } || bola.size < lado * lado * 0.6) return null
            return PointF(bola.map { it.first }.average().toFloat(), alto + bola.map { it.second }.average().toFloat())
        }
        val fim = SystemClock.uptimeMillis() + 10_000
        var anterior: PointF? = null
        while (SystemClock.uptimeMillis() < fim) {
            val agora = achar()
            if (agora != null && anterior != null && distancia(anterior, agora) <= 2 && (antes == null || distancia(antes, agora) > lado)) return agora
            anterior = agora
            SystemClock.sleep(300)
        }
        return null
    }

    /** O mapa-múndi: mar e terra, cada um com um bom pedaço da tela, e por cima os nomes e as divisas, que dependem de outra parte da placa de vídeo. */
    fun verMundo() = verNaFoto("mundo", 12..38, 2..98) { cores ->
        val chao = cores.values.sorted().takeLast(2)
        chao.size == 2 && chao.first() >= cores.values.sum() / 10 && cores.filterKeys { it.parece(COR_DOS_NOMES) }.values.sum() >= 40 && cores.filterKeys { it.parece(COR_DAS_DIVISAS) }.values.sum() >= 15
    }

    /** Uma folha de papel branco com letras pretas, e não o cinza de quem ainda espera. */
    fun verFolha() = verNaFoto("folha", 15..60, 5..90) { cores -> cores.getOrDefault(0xFFFFFFFF.toInt(), 0) >= cores.values.sum() / 2 && 0xFF000000.toInt() in cores }

    /**
     * Com o PDF na busca, a marca cai em cima da palavra achada. Dois dedos que se afastam em volta dela dobram a folha
     * ali mesmo: a palavra não foge, e a marca vai junto.
     */
    fun verPalavraNoPdf(foto: String) {
        val antes = marcaNoPdf()
        fotografar(foto)
        val (x, y) = antes.centerX() to antes.centerY()
        // Cada passo tem de dar uma conta exata: a ferramenta corta a fração, e com 40 passos os dedos paravam em 180, e não em 200.
        aparelho.findObject(UiSelector().packageName(PACOTE)).performTwoPointerGesture(Point(x - 100, y), Point(x + 100, y), Point(x - 200, y), Point(x + 200, y), 50)
        SystemClock.sleep(1_000)
        val depois = marcaNoPdf()
        fotografar("$foto-de-perto")
        val vezes = depois.width().toFloat() / antes.width()
        check(vezes in 1.85f..2.15f && abs(depois.centerX() - x) < 25 && abs(depois.centerY() - y) < 25) { "Os dedos dobraram a distância em volta de $x, $y, e a palavra foi de $antes para $depois" }
    }

    /** Onde está a marca da busca. A palavra de prova é a última da linha: há letras nas duas pontas da marca e antes dela, e nenhuma depois. */
    private fun marcaNoPdf(): Rect {
        val fim = SystemClock.uptimeMillis() + 30_000
        var erro = "nenhuma foto"
        do {
            SystemClock.sleep(500)
            val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: continue
            val largura = foto.width; val pontos = IntArray(largura * foto.height).also { foto.getPixels(it, 0, largura, 0, 0, largura, foto.height) }
            val marca = Rect()
            pontos.forEachIndexed { i, ponto -> if (ponto.parece(COR_DA_MARCA)) (i % largura to i / largura).let { (x, y) -> if (marca.isEmpty) marca.set(x, y, x + 1, y + 1) else marca.union(x, y) } }
            if (marca.isEmpty) { erro = "nenhuma marca"; continue }
            val letras = (0 until largura).filter { x -> (marca.top..marca.bottom).any { y -> pontos[y * largura + x].let { maxOf(Color.red(it), Color.green(it), Color.blue(it)) < 60 } } }
            val dentro = letras.filter { it in marca.left..marca.right }; val folga = marca.width() / 6
            if (dentro.isNotEmpty() && dentro.first() < marca.left + folga && dentro.last() > marca.right - folga && letras.first() < marca.left - 8 && letras.last() < marca.right + 8) return marca
            erro = "marca em $marca, letras de ${letras.firstOrNull()} a ${letras.lastOrNull()}, dentro dela de ${dentro.firstOrNull()} a ${dentro.lastOrNull()}"
        } while (SystemClock.uptimeMillis() < fim)
        fotografar("falhou-marca")
        error("A marca da busca não está em cima da palavra: $erro")
    }

    /** A página do livro com o papel e a tinta do app, e não as que o livro traz. */
    fun verPagina(papel: Int, tinta: Int) = verNaFoto("pagina", 15..60, 5..90) { cores -> cores.filterKeys { it.parece(papel) }.values.sum() >= cores.values.sum() / 2 && cores.keys.any { it.parece(tinta) } }

    /**
     * A página segue por trás da barra do Android, sem faixa vazia no pé. O risco dos gestos fica no meio: conta só o lado esquerdo.
     * No lugar dos gestos pode haver três botões, sobre um véu do próprio Android: a letra fica apagada, mas ainda se vê à esquerda do primeiro.
     */
    fun verLetrasNoPe(tinta: Int) {
        val (altura, largura) = if (deBotoes) ALTURA_DOS_BOTOES to 15 else ALTURA_DOS_GESTOS to 30
        val fim = SystemClock.uptimeMillis() + 30_000
        do {
            val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)
            if (foto != null) {
                val pe = (foto.height - pontos(altura) until foto.height).flatMap { y -> (0 until foto.width * largura / 100).map { x -> foto.getPixel(x, y) } }
                val fundo = Color.red(pe.groupingBy { it }.eachCount().maxBy { it.value }.key)
                if (pe.any { if (deBotoes) fundo - Color.red(it) >= 14 else it.parece(tinta) }) return
            }
            SystemClock.sleep(500)
        } while (SystemClock.uptimeMillis() < fim)
        fotografar("falhou-letras-no-pe")
        error("A página para antes do pé da tela")
    }

    /** Rolada até o fim, a última linha da página fica onde dá para ler e tocar. */
    fun verFimDaPagina(texto: String) {
        ver(texto)
        repeat(3) { rolar(true) }
        // O lugar do texto na árvore chega um pouco depois da rolagem.
        val fim = SystemClock.uptimeMillis() + 2 * ESPERA
        var pe = ver(texto).visibleBounds.bottom
        while (pe >= aparelho.displayHeight - faixaDoAndroid && SystemClock.uptimeMillis() < fim) { SystemClock.sleep(500); pe = ver(texto).visibleBounds.bottom }
        check(pe < aparelho.displayHeight - faixaDoAndroid) { "A última linha da página parou em $pe, atrás da barra de gestos" }
    }

    /** Enquanto [acao] roda, o GPS do aparelho diz que a pessoa anda por este caminho, em m/s, com uma leitura por segundo. Devolve onde ela estava no fim. */
    fun andando(caminho: List<Lugar>, velocidade: Float, acao: () -> Unit): Lugar {
        val rota = RotaPronta(Transporte.PE, caminho, emptyList(), FloatArray(caminho.size), 0)
        val saida = SystemClock.elapsedRealtime()
        fun andado() = ((SystemClock.elapsedRealtime() - saida) / 1_000.0 * velocidade).coerceAtMost(rota.total)
        comGpsDeProva({
            val metros = andado()
            val (lugar, rumo) = rota.lugarEm(metros)!!
            latitude = lugar.latitude; longitude = lugar.longitude; bearing = rumo.toFloat(); speed = if (metros < rota.total) velocidade else 0f
        }, acao)
        return rota.lugarEm(andado())!!.first
    }

    /** Enquanto [acao] roda, o GPS do aparelho responde, uma vez por segundo, o que [dizer] puser na leitura. */
    private fun comGpsDeProva(dizer: Location.() -> Unit, acao: () -> Unit) {
        aparelho.executeShellCommand("appops set ${contexto.packageName} android:mock_location allow")
        val gerente = contexto.getSystemService(LocationManager::class.java)
        val gps = LocationManager.GPS_PROVIDER
        porGpsDeProva(gerente, gps)
        gerente.setTestProviderEnabled(gps, true)
        val relogio = Executors.newSingleThreadScheduledExecutor()
        relogio.scheduleAtFixedRate({
            // O relógio engole o erro e para de bater: sem isto, só se veria que a pessoa não andou.
            runCatching {
                gerente.setTestProviderLocation(gps, Location(gps).apply { accuracy = 3f; time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(); dizer() })
            }.onFailure { Log.e("Robo", "O GPS de prova não aceitou a leitura", it) }
        }, 0, 1, TimeUnit.SECONDS)
        try {
            acao()
        } finally {
            relogio.shutdownNow()
            relogio.awaitTermination(5, TimeUnit.SECONDS)
            gerente.removeTestProvider(gps)
        }
    }

    /** Diz rumo e velocidade, e é preciso como um GPS. */
    private fun porGpsDeProva(gerente: LocationManager, nome: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Desde31.porGpsDeProva(gerente, nome)
        // Rede, satélite, antena, custo e altitude: não. Velocidade e rumo: sim.
        else gerente.addTestProvider(nome, false, false, false, false, false, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE)
    }

    /** Quantas vezes o desenho do mapa mudou neste prazo. Mudar só uma vez por leitura do GPS seria andar aos pulos. */
    fun contarPassosDoMapa(prazo: Long): Int {
        val fim = SystemClock.uptimeMillis() + prazo
        var antes: Int? = null
        var passos = 0
        while (SystemClock.uptimeMillis() < fim) {
            val agora = pedacoDoMapa().contentHashCode()
            if (antes != null && agora != antes) passos++
            antes = agora
        }
        return passos
    }

    /** Entre a faixa da manobra e a seta, e longe dos botões da direita: ali só há mapa. */
    private fun pedacoDoMapa(): IntArray {
        val foto = generateSequence { automacao.takeScreenshot() }.first().copy(Bitmap.Config.ARGB_8888, false)
        val largura = foto.width * 3 / 4; val altura = foto.height / 5
        return IntArray(largura * altura).also { foto.getPixels(it, 0, largura, 0, foto.height * 3 / 10, largura, altura) }
    }

    /**
     * Vai a [outra] aba e volta ao mapa, que tem de reaparecer onde estava e continuar ali depois que o mapa vivo se pinta de novo.
     * Devolve quantos milissegundos se passaram do toque na aba até ele reaparecer.
     */
    fun sairEVoltarAoMapa(outra: String, foto: String): Long {
        // Inteiro, com nomes e estradas: quem ainda se pinta não fica igual por tanto tempo.
        var antes = pedacoDoMapa(); var iguais = 0
        val fim = SystemClock.uptimeMillis() + 60_000
        while (iguais < 3) {
            check(SystemClock.uptimeMillis() < fim) { "O mapa não para quieto" }
            SystemClock.sleep(1_500)
            val agora = pedacoDoMapa()
            iguais = if (agora.contentEquals(antes)) iguais + 1 else 0
            antes = agora
        }
        // O chão liso tem a cor do fundo do app: só valem as linhas, as águas e os nomes.
        val chao = antes.toList().groupingBy { it }.eachCount().maxBy { it.value }.key
        val tracos = antes.indices.filter { !antes[it].parece(chao) }
        check(tracos.size > antes.size / 100) { "Mapa quase vazio: a prova não vale" }
        fun igual(): Double { val agora = pedacoDoMapa(); return tracos.count { agora[it].parece(antes[it]) }.toDouble() / tracos.size }
        tocar(outra)
        val aba = achar("Mapa", true, By.pkg(PACOTE).text("Mapa"))
        igual().let { check(it < 0.7) { "A outra aba parece o mapa, e a prova não vale: $it" } }
        val toque = SystemClock.uptimeMillis()
        aba.click()
        var parecido: Double
        do { parecido = igual() } while (parecido < 0.9 && SystemClock.uptimeMillis() - toque < 10_000)
        val demora = SystemClock.uptimeMillis() - toque
        fotografar(if (parecido < 0.9) "falhou-$foto" else foto)
        check(parecido >= 0.9) { "O mapa não voltou como estava: $parecido" }
        SystemClock.sleep(6_000)
        parecido = igual()
        if (parecido < 0.9) fotografar("falhou-$foto-depois")
        check(parecido >= 0.9) { "O mapa vivo reabriu diferente: $parecido" }
        return demora
    }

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
            automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)?.let { foto ->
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

    fun Int.parece(cor: Int) = abs(Color.red(this) - Color.red(cor)) < 14 && abs(Color.green(this) - Color.green(cor)) < 14 && abs(Color.blue(this) - Color.blue(cor)) < 14

    /** Tira fotos até a área pedida, em porcentagem da tela, ter as cores que se espera. */
    private fun verNaFoto(nome: String, altura: IntRange, largura: IntRange, certo: (Map<Int, Int>) -> Boolean) {
        val fim = SystemClock.uptimeMillis() + 30_000
        var cores = emptyMap<Int, Int>()
        do {
            aparelho.waitForIdle()
            val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)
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
        val foto = automacao.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return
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
            irAosDownloads()
        }
        val achado = aparelho.wait(Until.findObject(arquivo), ESPERA)
        if (achado == null) { fotografar("falhou-arquivos"); error("O arquivo não apareceu: $nome") }
        achado.click()
        esperarAVolta()
    }

    /** Na tela de arquivos, as três barras do alto abrem a lista de lugares. */
    private fun irAosDownloads() {
        aparelho.findObject(By.pkg(Pattern.compile(".*documentsui")).clazz("android.widget.ImageButton"))?.click()
        aparelho.wait(Until.findObject(By.pkg(Pattern.compile(".*documentsui")).res("android:id/title").text("Downloads")), ESPERA)?.click()
    }

    /** Escolhe a única foto da galeria. O Android 10 abre a tela de arquivos, que mostra só a miniatura; os novos, a grade de fotos. */
    fun escolherAFoto() {
        val naGrade = By.desc(Pattern.compile("(?i)(photo|foto|media item)\\b.+")); val noArquivo = By.pkg(Pattern.compile(".*documentsui")).res(Pattern.compile(".*:id/(icon_thumb|thumbnail)"))
        // O Android 17 marca a foto e espera a pessoa concluir; os outros já voltam com ela.
        val concluir = By.text(Pattern.compile("Done|Add|Conclu.+|Adicionar"))
        val fim = SystemClock.uptimeMillis() + 60_000
        while (SystemClock.uptimeMillis() < fim) {
            esquecerATela()
            if (tocarDeFora(concluir) && aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains("Deixe no quadro")), 5_000)) return
            // Fora do Bornal, para não tocar na foto da nossa própria tela.
            val achada = try { (aparelho.findObjects(noArquivo) + aparelho.findObjects(naGrade)).firstOrNull { it.applicationPackage != PACOTE } } catch (_: StaleObjectException) { null }
            if (achada == null) {
                // O Android 10 abre nos recentes, e a foto de prova está nos downloads.
                SystemClock.sleep(1_500)
                if (aparelho.hasObject(By.pkg(Pattern.compile(".*documentsui"))) && !aparelho.hasObject(noArquivo)) irAosDownloads()
                continue
            }
            aparelho.takeScreenshot(File(contexto.getExternalFilesDir(null), "99-galeria.png"))
            try { achada.click() } catch (_: StaleObjectException) { continue }
            // Um aviso do Google pode empurrar a foto bem na hora do toque: a pessoa tocaria de novo.
            if (aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains("Deixe no quadro")), 5_000)) return
        }
        fotografar("falhou-galeria"); aparelho.dumpWindowHierarchy(File(contexto.getExternalFilesDir(null), "falhou-galeria.xml")); error("A foto não chegou ao Bornal")
    }

    /** Toca, se estiver lá, no que é de outro app. A tela pode mudar entre achar e tocar: quem chama tenta de novo. */
    private fun tocarDeFora(seletor: BySelector): Boolean = try { aparelho.findObjects(seletor).firstOrNull { it.applicationPackage != PACOTE }?.let { it.click(); true } == true } catch (_: StaleObjectException) { false }

    /** Aceita o lugar e o nome que o Android sugere. */
    fun salvarNoAndroid() {
        val salvar = By.res("android:id/button1").enabled(true)
        if (!aparelho.wait(Until.hasObject(salvar), ESPERA)) { fotografar("falhou-salvar"); error("Não há botão de salvar") }
        // Antes de a pasta carregar, o Android 10 mostra o botão e joga o toque fora: a pessoa tocaria de novo.
        for (vez in 1..3) {
            tocarDeFora(salvar)
            if (aparelho.wait(Until.gone(By.pkg(Pattern.compile(".*documentsui"))), ESPERA)) break
        }
        esperarAVolta()
    }

    /**
     * Na impressão do Android, salva em PDF e confere a primeira folha: tamanho de carta ou A4, margem limpa dos quatro lados e texto dentro. Devolve quantas folhas saíram.
     * O arquivo vai para Downloads, com o nome do que se imprimiu, e sai de lá no fim.
     */
    fun salvarEmPdf(nome: String, foto: String): Int {
        // O Android 10 não dá à prova acesso ao que outro app salvou: quem lê é o próprio sistema. Sem espaço no comando, que o Android corta em pedaços sem olhar aspas.
        val onde = "/sdcard/Download/${nome.replace(Regex("[^A-Za-z0-9]"), "*")}*.pdf"
        aparelho.executeShellCommand("sh -c rm\${IFS}-f\${IFS}$onde")
        val impressao = Pattern.compile(".*printspooler")
        if (!aparelho.wait(Until.hasObject(By.pkg(impressao).depth(0)), ESPERA)) { fotografar("falhou-impressao"); error("A impressão do Android não abriu") }
        val salvar = By.res(Pattern.compile(".*:id/print_button")).enabled(true)
        val lista = By.res(Pattern.compile(".*:id/destination_spinner")); val emPdf = By.pkg(impressao).text(Pattern.compile("Save as PDF|Salvar (como|em) PDF"))
        val prazo = SystemClock.uptimeMillis() + 90_000
        while (!aparelho.hasObject(salvar)) {
            if (SystemClock.uptimeMillis() > prazo) { fotografar("falhou-impressao"); aparelho.dumpWindowHierarchy(File(contexto.getExternalFilesDir(null), "falhou-impressao.xml")); error("A folha não ficou pronta") }
            // Sem impressora nenhuma, o Android espera a pessoa escolher onde. Da segunda vez em diante ele lembra, e aí é só esperar a folha.
            // Aberta, a lista esconde do robô o resto da tela, inclusive o botão que a abriu.
            if (!aparelho.hasObject(lista)) tocarDeFora(emPdf) else if (aparelho.hasObject(By.pkg(impressao).text(Pattern.compile("Select a printer|Selecion.+")))) tocarDeFora(lista)
            SystemClock.sleep(1_000)
        }
        fotografar(foto)
        val limite = SystemClock.uptimeMillis() + ESPERA
        while (!tocarDeFora(salvar)) { check(SystemClock.uptimeMillis() < limite) { "O botão de salvar não recebeu o toque" }; SystemClock.sleep(200) }
        salvarNoAndroid()
        val copia = File(contexto.cacheDir, "folha.pdf")
        val fim = SystemClock.uptimeMillis() + ESPERA
        do {
            SystemClock.sleep(500)
            ParcelFileDescriptor.AutoCloseInputStream(automacao.executeShellCommand("sh -c cat\${IFS}$onde")).use { de -> copia.outputStream().use(de::copyTo) }
        } while (copia.length() == 0L && SystemClock.uptimeMillis() < fim)
        check(copia.length() > 0) { "O PDF não apareceu em Downloads: $nome" }
        aparelho.executeShellCommand("sh -c rm\${IFS}-f\${IFS}$onde")
        return ParcelFileDescriptor.open(copia, ParcelFileDescriptor.MODE_READ_ONLY).use { arquivo ->
            PdfRenderer(arquivo).use { pdf ->
                pdf.openPage(0).use { folha ->
                    check(folha.width in 590..615 && folha.height in 785..845) { "Folha de ${folha.width} por ${folha.height} pontos" }
                    val desenho = Bitmap.createBitmap(folha.width * 2, folha.height * 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                    folha.render(desenho, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    File(contexto.getExternalFilesDir(null), "$foto-pdf.png").outputStream().use { desenho.compress(Bitmap.CompressFormat.PNG, 90, it) }
                    // Onde a tinta começa e acaba, em milímetros. O navegador de 2019 do Android 10 usa a margem dele, de 9 a 10; os novos, os nossos 16.
                    val tinta = Rect(desenho.width, desenho.height, 0, 0)
                    for (x in 0 until desenho.width) for (y in 0 until desenho.height) if (Color.red(desenho.getPixel(x, y)) < 128) {
                        tinta.left = minOf(tinta.left, x); tinta.top = minOf(tinta.top, y); tinta.right = maxOf(tinta.right, x); tinta.bottom = maxOf(tinta.bottom, y)
                    }
                    fun mm(pontos: Int) = pontos / 2 * 25.4 / 72
                    val beiras = listOf(tinta.left, tinta.top, desenho.width - 1 - tinta.right, desenho.height - 1 - tinta.bottom).map(::mm)
                    Log.i("Robo", "margens de $nome: $beiras")
                    check(beiras.all { it >= if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) 9.0 else 15.0 } && beiras[0] < 18 && beiras[1] < 22) { "Margens, em milímetros, da esquerda, de cima, da direita e de baixo: $beiras" }
                }
                pdf.pageCount
            }
        }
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

    /**
     * Fotos de uma passagem no meio do caminho, uma ao lado da outra. Só faz sentido com as animações do Android dez vezes mais
     * lentas: assim se vê o que no uso é rápido demais, inclusive o mapa, que é pintado em outra camada.
     */
    fun filmar(nome: String, gesto: () -> Unit) {
        val quadros = mutableListOf<Bitmap>()
        gesto()
        repeat(8) {
            SystemClock.sleep(300)
            automacao.takeScreenshot()?.let { foto -> quadros += Bitmap.createScaledBitmap(foto.copy(Bitmap.Config.ARGB_8888, false), foto.width / 4, foto.height / 4, true) }
        }
        check(quadros.isNotEmpty()) { "Nenhuma foto de $nome" }
        val folha = Bitmap.createBitmap(quadros.sumOf { it.width + 8 }, quadros.maxOf { it.height }, Bitmap.Config.ARGB_8888)
        val papel = Canvas(folha).apply { drawColor(Color.MAGENTA) }
        quadros.forEachIndexed { i, quadro -> papel.drawBitmap(quadro, i * (quadro.width + 8f), 0f, null) }
        File(contexto.getExternalFilesDir(null), "$nome.png").outputStream().use { folha.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // O fim da passagem, antes do próximo gesto.
        SystemClock.sleep(3_000)
    }

    /** Toca e não espera a tela parar: é no caminho que se olha. */
    fun tocarJa(texto: String) = achar(texto, true, By.pkg(PACOTE).text(texto), By.pkg(PACOTE).desc(texto)).click()

    fun voltarJa() { aparelho.pressBack() }

    /** Com [paraTocar], um título de mesmo texto não serve: continua rolando até achar o que responde ao toque. */
    private fun achar(texto: String, paraTocar: Boolean, vararg seletores: BySelector): UiObject2 {
        esperar(ESPERA, paraTocar, seletores)?.let { return it }
        // Fora da área visível: rola até o fim e depois volta ao começo.
        for (paraBaixo in listOf(true, false)) repeat(12) {
            rolar(paraBaixo)
            esquecerATela()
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
        var lerDeNovo = SystemClock.uptimeMillis() + 1_000
        do {
            val achados = seletores.flatMap { aparelho.findObjects(it) }
            if (!paraTocar) achados.firstOrNull()?.let { return it } else {
                val servem = achados.filter { it.aceitaToque() }
                val barra = altoDaBarra(); val relogio = peDoRelogio()
                servem.firstOrNull { !it.atrasDe(barra) && !it.sobORelogio(relogio) }?.let { return it }
                // Está ali, mas o toque cairia na barra de abas ou na do Android: esperar não adianta, só rolar.
                if (servem.isNotEmpty()) return null
            }
            // O Android guarda uma cópia do que há na tela, e o leitor de páginas nem sempre avisa que ela mudou: o texto está à vista e a cópia segue sem ele.
            if (SystemClock.uptimeMillis() > lerDeNovo) { lerDeNovo += 1_000; esquecerATela(); dispensarAviso() }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < fim)
        return null
    }

    /** O pedido direto só existe do Android 14 em diante. Antes dele, o Android larga a cópia quando o robô se apresenta de novo (UiAutomation.setServiceInfo). */
    private fun esquecerATela() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Desde34.esquecerATela(automacao) else automacao.serviceInfo = automacao.serviceInfo
    }

    /** A barra do Android no pé da tela: um risco para os gestos ou, no Android 10 de fábrica, três botões. */
    private val deBotoes = contexto.resources.run { getInteger(getIdentifier("config_navBarInteractionMode", "integer", "android")) } != SO_GESTOS
    private val faixaDoAndroid = pontos(if (deBotoes) ALTURA_DOS_BOTOES else FAIXA_DE_GESTOS)

    /** A barra de abas flutua sobre o pé das telas. Sem ela, vale o começo da barra do Android: ali o toque é dele, não do app. */
    private fun altoDaBarra(): Int = try {
        aparelho.findObjects(By.pkg(PACOTE).text(ABAS.last())).map { it.visibleBounds.top }.filter { it > aparelho.displayHeight * 3 / 4 }.maxOrNull()
    } catch (_: StaleObjectException) {
        null
    } ?: (aparelho.displayHeight - faixaDoAndroid)

    /** A barra do relógio cobre o alto das telas que rolam por baixo dela. O toque ali é do Android: um botão que parou no meio do caminho não o recebe. */
    private fun peDoRelogio(): Int = automacao.windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        .map { janela -> Rect().also(janela::getBoundsInScreen) }
        .filter { it.top == 0 && it.height() < aparelho.displayHeight / 10 && it.width() > aparelho.displayWidth / 2 }
        .maxOfOrNull { it.bottom } ?: pontos(ALTURA_DO_RELOGIO)

    private fun UiObject2.sobORelogio(pe: Int): Boolean = try { visibleCenter.y < pe } catch (_: StaleObjectException) { true }

    private fun pontos(dp: Int): Int = (dp * contexto.resources.displayMetrics.density).toInt()

    private fun UiObject2.atrasDe(barra: Int): Boolean = try {
        visibleCenter.y >= barra && text !in ABAS
    } catch (_: StaleObjectException) {
        true
    }

    /** O botão apagado também conta como "clicável" para o Android, mas o toque nele se perde: espera acender. */
    private fun UiObject2.aceitaToque(): Boolean = try {
        generateSequence(this) { it.parent }.firstOrNull { it.isClickable }?.isEnabled == true
    } catch (_: StaleObjectException) {
        false
    }

    private companion object {
        const val ESPERA = 5_000L
        const val ACEITAR = "Entendi e aceito"
        const val PULAR = "Pular"
        /** Em dp, com folga. */
        const val FAIXA_DE_GESTOS = 32
        /** Em dp, a barra do Android nos dois emuladores. */
        const val ALTURA_DOS_GESTOS = 24
        const val ALTURA_DOS_BOTOES = 48
        /** O número que o Android dá a esse jeito de navegar; nos outros há botões. */
        const val SO_GESTOS = 2
        /** Em dp, a menor barra do relógio que o Android usa. */
        const val ALTURA_DO_RELOGIO = 24
        val ABAS = listOf("Kit", "Biblioteca", "Mapa", "Perguntar", "Ferramentas")
        val LANCADOR: Pattern = Pattern.compile(".*launcher.*")
        /** Sem confundir com o próprio robô, cujo pacote começa igual. */
        val DO_APP = Regex(Regex.escape(PACOTE) + "(?![.\\w])")
        val RETANGULO = Regex("""\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]""")
        val FOCO = Regex("FocusedWindows:\\s+displayId=0, name='([^']+)'")

        // As cores do mapa claro, de EstiloDoMapa e do tema.
        val COR_DA_ROTA = Color.rgb(0x17, 0x69, 0xC9)
        val COR_DA_CHEGADA = Color.rgb(0x1B, 0x5A, 0x41)
        val COR_DOS_NOMES = Color.rgb(0x2A, 0x25, 0x1A)
        val COR_DAS_DIVISAS = Color.rgb(0x8B, 0x7F, 0x98)
        /** O botão SOCORRO do widget: "socorro", em cores.xml. */
        val COR_DO_SOCORRO = Color.rgb(0xC4, 0x21, 0x1A)
        /** Em dp, a bola de Pinos.pessoa, sem a borda: 0,4 de 44. */
        const val LADO_DA_BOLA = 18
        /** Em metros: a pé, o mapa mostra 0,58 m por dp, e o passo dá um terço da largura da tela. */
        const val PASSO_DA_MEDIDA = 80.0
        /** O marca-texto da busca no PDF: Papel.MILHO, em Gravura.kt. */
        val COR_DA_MARCA = Color.rgb(0xF6, 0xE0, 0xA8)
    }
}
