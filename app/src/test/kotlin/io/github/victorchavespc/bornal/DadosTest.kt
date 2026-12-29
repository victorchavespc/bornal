package io.github.victorchavespc.bornal

import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.atualizacao.Falha
import io.github.victorchavespc.bornal.atualizacao.RecebeResultado
import io.github.victorchavespc.bornal.dados.Banco
import io.github.victorchavespc.bornal.dados.Cofre
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.dados.DadosPessoais
import io.github.victorchavespc.bornal.dados.Nota
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.nucleo.SenhaOuArquivoInvalido
import io.github.victorchavespc.bornal.pasta.Armazenamento
import java.io.File
import kotlin.experimental.xor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Cifra de mentira, uma por aparelho: a chave real do Keystore só existe em celular ou emulador. */
internal class CofreDeTeste(private val chave: Byte) : Cofre {
    override fun cifrar(aberto: ByteArray) = ByteArray(aberto.size + 1) { if (it == 0) chave else aberto[it - 1] xor chave }
    override fun decifrar(cifrado: ByteArray): ByteArray {
        check(cifrado[0] == chave) { "Cifrado em outro aparelho" }
        return ByteArray(cifrado.size - 1) { cifrado[it + 1] xor chave }
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = android.app.Application::class)
class DadosTest {
    private val contexto = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val bancos = mutableListOf<Banco>()

    private fun dados(cofre: Cofre): DadosPessoais {
        val banco = Room.inMemoryDatabaseBuilder(contexto, Banco::class.java).build().also { bancos += it }
        return DadosPessoais(banco.pessoal(), cofre)
    }

    private fun limparAjustes() = contexto.getSharedPreferences("ajustes", 0).edit().clear().commit()

    @Before fun preparar() {
        limparAjustes()
        File(contexto.filesDir, "Bornal").deleteRecursively()
    }

    @After fun fechar() = bancos.forEach { it.close() }

    @Test fun notaFicaCifradaNoBanco() = runBlocking {
        val meus = dados(CofreDeTeste(7))
        val id = meus.gravar(Tipo.NOTA, Nota("tipo sanguíneo O+"))
        val cru = bancos.last().pessoal().todos().single().conteudo.toString(Charsets.UTF_8)
        assertFalse(cru.contains("O+"))
        meus.gravar(Tipo.NOTA, Nota("editada"), id)
        assertEquals(listOf("editada"), meus.observar(Tipo.NOTA).first().map { it.valor.texto })
    }

    @Test fun outroAparelhoAbreACopiaComASenha() = runBlocking {
        val pasta = Armazenamento(contexto).also { it.reavaliar() }
        val antigo = dados(CofreDeTeste(7)).also { it.gravar(Tipo.NOTA, Nota("plano de família")) }
        CopiaPessoal(antigo, CofreDeTeste(7), Ajustes(contexto), pasta).definirSenha("senha da família")
        val gravada = pasta.pasta().arquivos.abrir(CopiaPessoal.ARQUIVO).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
        assertFalse(gravada.contains("plano"))

        limparAjustes()
        val novo = dados(CofreDeTeste(9))
        val copia = CopiaPessoal(novo, CofreDeTeste(9), Ajustes(contexto), pasta)
        assertTrue(copia.haCopiaParaAbrir())
        try {
            copia.restaurar("senha errada")
            fail("aceitou senha errada")
        } catch (_: SenhaOuArquivoInvalido) {
        }
        // Como na tela: quem espera é o escopo do app, e não o da tela, que some quando a pessoa sai dela.
        copia.abrirCopia("senha errada", this)
        assertEquals(CopiaPessoal.Abertura.SENHA_ERRADA, copia.abertura.first { it != CopiaPessoal.Abertura.ABRINDO })
        copia.abrirCopia("senha da família", this)
        assertEquals(CopiaPessoal.Abertura.ABRINDO, copia.abertura.value)
        assertEquals(CopiaPessoal.Abertura.ABERTA, copia.abertura.first { it != CopiaPessoal.Abertura.ABRINDO })
        assertEquals("plano de família", novo.observar(Tipo.NOTA).first().single().valor.texto)
        assertFalse(copia.haCopiaParaAbrir())
    }

    @Test fun importarNaoTrocaONovoPeloAntigo() = runBlocking {
        val meus = dados(CofreDeTeste(7))
        val id = meus.gravar(Tipo.NOTA, Nota("antiga"))
        val copia = meus.exportar()
        Thread.sleep(5)
        meus.gravar(Tipo.NOTA, Nota("nova"), id)
        assertEquals(0, meus.importar(copia))
        assertEquals("nova", meus.observar(Tipo.NOTA).first().single().valor.texto)
    }

    @Test fun pastaNaAreaPropriaQuandoSemPermissao() = runBlocking {
        val armazenamento = Armazenamento(contexto).also { it.reavaliar() }
        val estado = armazenamento.estado.value!!
        assertFalse(estado.pastaUnica)
        assertTrue(estado.pasta.arquivos.raiz.path.startsWith(contexto.filesDir.canonicalPath))
        assertTrue(estado.pasta.arquivos.existe("LEIA-ME.txt"))
    }

    @Test fun lembraAPaginaDeCadaPdfSemGuardarONome() {
        limparAjustes()
        val ajustes = Ajustes(contexto)
        assertEquals(1, ajustes.paginaDoPdf("biblioteca/exame.pdf"))
        ajustes.pararNoPdf("biblioteca/exame.pdf", 57); ajustes.pararNoPdf("biblioteca/manual.pdf", 3); ajustes.pararNoPdf("biblioteca/exame.pdf", 58)
        assertEquals(58, Ajustes(contexto).paginaDoPdf("biblioteca/exame.pdf")); assertEquals(3, ajustes.paginaDoPdf("biblioteca/manual.pdf"))
        assertFalse(contexto.getSharedPreferences("ajustes", 0).all.toString().contains("exame"))
        // Só os mais recentes ficam.
        repeat(200) { ajustes.pararNoPdf("outro$it", 2) }
        assertEquals(1, ajustes.paginaDoPdf("biblioteca/exame.pdf")); assertEquals(2, ajustes.paginaDoPdf("outro199"))
        limparAjustes()
    }

    @Test fun explicaPorQueNaoInstalou() {
        assertEquals(Falha.CANCELADA, RecebeResultado.interpretar(PackageInstaller.STATUS_FAILURE_ABORTED, ""))
        assertEquals(Falha.BLOQUEADA, RecebeResultado.interpretar(PackageInstaller.STATUS_FAILURE_BLOCKED, ""))
        assertEquals(Falha.SEM_ESPACO, RecebeResultado.interpretar(PackageInstaller.STATUS_FAILURE_STORAGE, ""))
        val verificacao = Intent().putExtra("android.content.pm.extra.DEVELOPER_VERIFICATION_FAILURE_REASON", 2)
        assertEquals(Falha.DESENVOLVEDOR, RecebeResultado.interpretar(PackageInstaller.STATUS_FAILURE_ABORTED, "", verificacao))
        verificacao.putExtra("android.content.pm.extra.DEVELOPER_VERIFICATION_FAILURE_REASON", 1)
        assertEquals(Falha.DESENVOLVEDOR_SEM_INTERNET, RecebeResultado.interpretar(PackageInstaller.STATUS_FAILURE_ABORTED, "", verificacao))
    }
}
