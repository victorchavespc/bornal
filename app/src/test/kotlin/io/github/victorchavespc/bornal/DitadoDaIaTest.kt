package io.github.victorchavespc.bornal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.ia.FalhaDaIa
import io.github.victorchavespc.bornal.ia.Tarefa
import io.github.victorchavespc.bornal.nucleo.CorteDeFala
import io.github.victorchavespc.bornal.som.Ditado
import io.github.victorchavespc.bornal.som.DitadoDaIa
import io.github.victorchavespc.bornal.som.FonteDeSom
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** O ditado escrito pela IA, com microfone e IA de mentira. O corte do som tem os próprios testes no núcleo. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = android.app.Application::class)
class DitadoDaIaTest {
    private val fatos = mutableListOf<String>()
    private val textos = mutableListOf<String>()
    private val pedidos = mutableListOf<Tarefa>()
    private var fechados = 0
    /** Só a fala inteira, com as duas partes, dá a frase inteira. */
    private var responder: (Tarefa) -> Flow<String> = { tarefa -> flow { emit(if (tarefa.som!!.size > 3 * 2 * CorteDeFala.TAXA) "Quanta água guardar para 4 pessoas?" else "Quanta água guardar") } }

    private val ouvinte = object : Ditado.Ouvinte {
        override fun mudou(estado: Ditado.Estado) { if (fatos.lastOrNull() != estado.name) fatos += estado.name }
        override fun ouviu(texto: String) { textos += texto }
        override fun terminou(texto: String, pelaPessoa: Boolean) { textos += texto; fatos += if (pelaPessoa) "PAROU" else "CALOU" }
        override fun falhou(motivo: Ditado.Motivo) { fatos += motivo.name }
    }

    /** Milésimos de fala (positivo) e de silêncio (negativo). [aoLer]: em que quadro algo acontece. */
    private inner class Roteiro(vararg partes: Int, private val aoLer: (Int) -> Unit = {}) : FonteDeSom {
        private val plano = partes.flatMap { ms -> List(kotlin.math.abs(ms) / CorteDeFala.QUADRO_MS) { ms > 0 } }
        private var i = 0
        override suspend fun ler(quadro: ShortArray): Boolean {
            val fala = plano.getOrElse(i) { false }; aoLer(i++)
            for (k in quadro.indices) quadro[k] = if (fala) (6000 * sin(2 * PI * 200 * k / 16_000)).toInt().toShort() else (k % 7 * 5).toShort()
            return true
        }
        override fun close() { fechados++ }
    }

    private fun TestScope.ditado(fonte: () -> FonteDeSom) = DitadoDaIa(this, ouvinte, { pedidos += it; responder(it) }, StandardTestDispatcher(testScheduler), fonte)

    @Test fun escreveACadaPausaETerminaNoSilencio() = runTest {
        ditado { Roteiro(-500, 1500, -1500, 1500, -9000) }.comecar("pt-BR", "")
        advanceUntilIdle()
        assertEquals(listOf("PREPARANDO", "OUVINDO", "TERMINANDO", "CALOU"), fatos)
        assertEquals("Quanta água guardar para 4 pessoas?", textos.last())
        assertTrue("Portuguese" in pedidos.first().pedido); assertEquals("", pedidos.first().regras)
        assertEquals(1, fechados)
    }

    /** Quem toca em parar logo depois da última palavra não perde a palavra. */
    @Test fun pararEscreveOQueFaltava() = runTest {
        lateinit var ditado: DitadoDaIa
        responder = { flow { emit("Picada de cobra") } }
        ditado = ditado { Roteiro(-500, 1200, -5000, aoLer = { if (it == 90) ditado.parar() }) }
        ditado.comecar("pt-BR", "Ajuda."); advanceUntilIdle()
        assertEquals("Ajuda. Picada de cobra", textos.last())
        assertEquals("PAROU", fatos.last()); assertEquals(1, pedidos.size)
    }

    @Test fun silencioNemChegaNaIa() = runTest {
        ditado { Roteiro(-20_000) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("NAO_OUVI", fatos.last()); assertEquals(0, pedidos.size); assertEquals(1, fechados)
    }

    @Test fun oQueAIaInventaNaoEntra() = runTest {
        responder = { flow { emit("A Transcrição: A Transcrição: A Transcrição:") } }
        ditado { Roteiro(-500, 1000, -9000) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("NAO_OUVI", fatos.last())
    }

    @Test fun iaQueParaAvisa() = runTest {
        responder = { flow { throw FalhaDaIa(IllegalStateException("sem memória")) } }
        ditado { Roteiro(-500, 1000, -9000) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("FALHOU", fatos.last()); assertEquals(1, fechados)
    }

    @Test fun microfoneOcupadoAvisa() = runTest {
        ditado { error("ocupado") }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals(listOf("PREPARANDO", "FALHOU"), fatos)
    }

    /** Sair da tela no meio larga o microfone e não entrega nada. */
    @Test fun desligarLargaTudo() = runTest {
        val nunca = CompletableDeferred<Unit>()
        responder = { flow { nunca.await() } }
        val ditado = ditado { Roteiro(-500, 1000, -2000) }
        ditado.comecar("pt-BR", ""); testScheduler.advanceTimeBy(1); ditado.desligar(); advanceUntilIdle()
        assertTrue("$fatos", fatos.none { it == "PAROU" || it == "CALOU" || it == "FALHOU" })
        assertEquals(1, fechados)
    }
}
