package io.github.victorchavespc.bornal

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.victorchavespc.bornal.farol.Copia
import io.github.victorchavespc.bornal.farol.EstadoFarol
import io.github.victorchavespc.bornal.farol.RedePropria
import io.github.victorchavespc.bornal.farol.Vizinho
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Recado
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Vitrine
import io.github.victorchavespc.bornal.ui.AcoesFarol
import io.github.victorchavespc.bornal.ui.AcoesPassar
import io.github.victorchavespc.bornal.ui.AcoesReceber
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosReceber
import io.github.victorchavespc.bornal.ui.TelaFarol
import io.github.victorchavespc.bornal.ui.TelaMural
import io.github.victorchavespc.bornal.ui.TelaPassar
import io.github.victorchavespc.bornal.ui.TelaReceber
import io.github.victorchavespc.bornal.ui.TemaBornal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w412dp-h891dp-420dpi")
class FarolTelasTest {
    @get:Rule val regra = createComposeRule()

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) {
        regra.setContent { TemaBornal(aparencia, tela) }
        regra.onRoot().captureRoboImage("build/telas/f-$nome.png")
    }

    /** Lê o código da tela desenhada, como a câmera de outro celular leria. */
    private fun lerCodigo(descricao: String): String {
        val arquivo = File("build/telas/f-codigo.png")
        regra.onNodeWithContentDescription(descricao).performScrollTo().captureRoboImage(arquivo.path)
        val figura = BitmapFactory.decodeFile(arquivo.path)
        val pontos = IntArray(figura.width * figura.height).also { figura.getPixels(it, 0, figura.width, 0, 0, figura.width, figura.height) }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(figura.width, figura.height, pontos)))).text
    }

    @Test fun desligado() {
        val pedidos = mutableListOf<String>()
        mostrar("desligado") { TelaFarol(EstadoFarol(), false, AcoesFarol(ligar = { pedidos += "ligar" }, criarRede = { pedidos += "criar" }, mudarDocumentos = { pedidos += "documentos $it" })) }
        regra.onNodeWithText("Ligar na rede Wi-Fi atual").assertIsNotEnabled()
        regra.onNodeWithText("Criar uma rede e ligar").performClick(); regra.onNodeWithText("Mostrar também os documentos").performScrollTo().performClick()
        assertEquals(listOf("criar", "documentos true"), pedidos)
    }

    @Test fun ligadoComRedePropriaTemOsDoisCodigos() {
        mostrar("ligado", Aparencia.ESCURA) { TelaFarol(EstadoFarol(true, 8080, listOf("http://192.168.49.1:8080"), RedePropria("AndroidShare_1234", "a;b:c12345"), visitas = 2), false, AcoesFarol()) }
        assertEquals("""WIFI:T:WPA;S:AndroidShare_1234;P:a\;b\:c12345;;""", lerCodigo("Código QR para entrar na rede AndroidShare_1234"))
        assertEquals("http://192.168.49.1:8080", lerCodigo("Código QR para abrir http://192.168.49.1:8080"))
        regra.onNodeWithText("2 aparelhos visitaram nos últimos minutos").performScrollTo()
    }

    @Test fun passarAdiante() {
        val pedidos = mutableListOf<String>()
        mostrar("passar") { TelaPassar(EstadoFarol(enderecos = listOf("x")), AcoesPassar(porApps = { pedidos += "apps" }, porRede = { pedidos += "rede" }, porFarol = { pedidos += "farol" }, receber = { pedidos += "receber" })) }
        listOf("Quick Share ou Bluetooth", "Rede própria e QR Code", "Página do Farol", "Receber de outro Bornal").forEach { regra.onNodeWithText(it).performScrollTo().performClick() }
        assertEquals(listOf("apps", "rede", "farol", "receber"), pedidos)
    }

    @Test fun passarPelaRedeLevaAoInstalador() {
        mostrar("passar-rede") { TelaPassar(EstadoFarol(true, 8080, listOf("http://192.168.49.1:8080"), RedePropria("Rede", "12345678")), AcoesPassar()) }
        assertEquals("http://192.168.49.1:8080/instalar", lerCodigo("Código QR para abrir http://192.168.49.1:8080"))
    }

    @Test fun passarPelaRedeSemPermissaoExplica() = mostrar("passar-negado", Aparencia.VERMELHA) { TelaPassar(EstadoFarol(falha = R.string.farol_sem_permissao), AcoesPassar()) }

    @Test fun muralNoApp() {
        val escritos = mutableListOf<Pair<String, String>>()
        mostrar("mural") { TelaMural(listOf(Recado(2, "Ana", "Água na escola, até 18h.", 1_766_600_000_000), Recado(1, "", "Alguém viu um cachorro preto?", 1_766_590_000_000)), {}, { n, t -> escritos += n to t; true }, {}) }
        regra.onNodeWithText("Colocar no mural").assertIsNotEnabled()
        regra.onNodeWithText("Recado").performTextInput("Estou bem"); regra.onNodeWithText("Colocar no mural").assertIsEnabled().performClick()
        assertEquals(listOf("" to "Estou bem"), escritos)
    }

    private fun item(nome: String, tipo: TipoItem, tamanho: Long, sha: String) = ItemIndice("biblioteca/$nome", tipo, "2026-05", nome, tamanho, sha)
    private val wikipedia = item("Wikipédia", TipoItem.BIBLIOTECA, 7_072_000_000, "a")
    private val medicina = item("Medicina, da Wikipédia", TipoItem.BIBLIOTECA, 294_411_815, "b")
    private val codigo = item("git/git", TipoItem.CODIGO, 15_000_000, "c")
    private val vizinho = Vizinho("http://192.168.49.1:8080", Vitrine(versao = "0.3.0", codigo = 9, instalador = item("x", TipoItem.APP, 1, "d"), itens = listOf(wikipedia, medicina, codigo)))

    @Test fun procuraEDigita() {
        val digitados = mutableListOf<String>()
        mostrar("receber") { TelaReceber(DadosReceber(naoAbriu = true), AcoesReceber(digitar = { digitados += it })) }
        regra.onNode(hasSetTextAction()).performTextInput("192.168.0.9"); regra.onNodeWithText("Abrir").performClick()
        assertEquals(listOf("192.168.0.9"), digitados)
    }

    @Test fun escolheOQueCopiar() {
        val pedidos = mutableListOf<List<ItemIndice>>()
        mostrar("escolher") { TelaReceber(DadosReceber(aberto = vizinho, jaTenho = setOf("c"), livre = 2_000_000_000, versaoDaqui = 3), AcoesReceber(copiar = { pedidos += it })) }
        regra.onNodeWithText("Wikipédia").performScrollTo().performClick(); regra.onNodeWithText("Não cabe. Tire algum item ou libere espaço.").assertExists()
        regra.onNodeWithText("Wikipédia").performClick(); regra.onNodeWithText("Medicina, da Wikipédia").performClick()
        regra.onNodeWithText("Copiar 294 MB").performScrollTo().performClick()
        assertEquals(listOf(listOf(medicina)), pedidos)
    }

    @Test fun andamentoEsperandoARede() = mostrar("copiando", Aparencia.ESCURA) {
        TelaReceber(DadosReceber(aberto = vizinho, livre = 20_000_000_000, versaoDaqui = 9, copia = Copia(vizinho.endereco, listOf(medicina, wikipedia), setOf(medicina.caminho), wikipedia.caminho, 1_900_000_000, esperando = true)), AcoesReceber())
    }
}
