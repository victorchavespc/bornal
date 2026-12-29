package io.github.victorchavespc.bornal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.nucleo.Indice
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.som.OuvidoDoBornal
import io.github.victorchavespc.bornal.som.Reconhecedor
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = AppDeTeste::class)
class OuvidoDoBornalTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val servicos get() = app.servicos
    private val fatos = mutableListOf<String>()

    @Before fun preparar() = runBlocking<Unit> { Conexao.trancada = true; servicos.abertura.join(); servicos.armazenamento.reavaliar() }
    @After fun fechar() { Conexao.trancada = false }

    private suspend fun chega(conteudo: String, versao: String) {
        val pasta = servicos.armazenamento.pasta()
        val gravado = pasta.arquivos.gravarTexto(PacoteDeDitado.CAMINHO, conteudo)
        pasta.gravarIndice(pasta.lerIndice().com(ItemIndice(PacoteDeDitado.CAMINHO, TipoItem.IA, versao, PacoteDeDitado.CAMINHO, gravado.tamanho, gravado.sha256, "ia/ditado")))
        servicos.armazenamento.medir()
    }

    private fun ligar(arquivo: File): Reconhecedor {
        val nome = arquivo.readText().takeLast(2); fatos += "ligou $nome"
        return object : Reconhecedor {
            override fun escrever(som: ShortArray, idioma: String, seguir: () -> Boolean): String { check(seguir()); return "$nome $idioma ${som.size}" }
            override fun close() { fatos += "soltou $nome" }
        }
    }

    /** Liga uma vez só, serve às falas seguintes e troca quando chega um pacote novo com o mesmo nome. */
    @Test fun ligaSoQuandoPrecisaETrocaDePacote() = runBlocking<Unit> {
        val ouvido = OuvidoDoBornal(servicos.armazenamento, servicos.escopo, ::ligar)
        withTimeout(10_000) { ouvido.arquivo.first { it.procurou } }
        assertNull(ouvido.arquivo.value.arquivo); assertTrue(runCatching { ouvido.escrever(ShortArray(3), "pt-BR") }.isFailure)

        chega("BORNALO1 v1", "1")
        val primeiro = withTimeout(10_000) { ouvido.arquivo.first { it.arquivo != null } }
        assertEquals(emptyList<String>(), fatos)
        assertEquals("v1 pt-BR 3", ouvido.escrever(ShortArray(3), "pt-BR")); assertEquals("v1 en-US 5", ouvido.escrever(ShortArray(5), "en-US"))
        assertEquals(listOf("ligou v1"), fatos)

        chega("BORNALO1 v2", "2")
        withTimeout(10_000) { ouvido.arquivo.first { it !== primeiro && it.arquivo != null } }
        assertEquals("v2 pt-BR 3", ouvido.escrever(ShortArray(3), "pt-BR"))
        assertEquals(listOf("ligou v1", "soltou v1", "ligou v2"), fatos)
    }

    /** Um arquivo qualquer com o nome certo não vira ditado: o microfone segue com o aparelho. */
    @Test fun arquivoEstranhoNaoServe() = runBlocking<Unit> {
        chega("qualquer coisa", "1")
        val ouvido = OuvidoDoBornal(servicos.armazenamento, servicos.escopo, ::ligar)
        assertNull(withTimeout(10_000) { ouvido.arquivo.first { it.procurou } }.arquivo)
    }

    /** O que uma versão antiga guardou e esta não lê mais sai na abertura. */
    @Test fun preferenciaAposentadaSai() {
        val guardado = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        guardado.edit().putBoolean("ditado_do_aparelho", true).putBoolean("so_wifi", false).commit()
        val ajustes = Ajustes(app)
        assertFalse(guardado.contains("ditado_do_aparelho")); assertFalse(ajustes.soWifi.value)
    }

    /** Nenhuma preferência aposentada pode voltar a ser usada: seria apagada a cada abertura. */
    @Test fun aposentadaNaoVolta() {
        val codigo = File("src/main/kotlin/io/github/victorchavespc/bornal/Ajustes.kt").readText().substringBefore("companion object")
        Ajustes.APOSENTADAS.forEach { assertFalse(it, "\"$it\"" in codigo) }
    }
}
