package io.github.victorchavespc.bornal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.nucleo.CorteDeFala
import io.github.victorchavespc.bornal.nucleo.Falas
import io.github.victorchavespc.bornal.nucleo.Ouvido
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.som.Ditado
import io.github.victorchavespc.bornal.som.DitadoCorrido
import io.github.victorchavespc.bornal.som.FonteDeSom
import java.io.File
import java.nio.channels.FileChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** O ditado do Bornal. Cada segundo de fala do roteiro é uma palavra; o reconhecedor de mentira devolve as que ouviu inteiras. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = android.app.Application::class)
class DitadoCorridoTest {
    private val fatos = mutableListOf<String>()
    private val textos = mutableListOf<String>()
    private var fechados = 0
    private var maior = 0

    private val ouvinte = object : Ditado.Ouvinte {
        override fun mudou(estado: Ditado.Estado) { if (fatos.lastOrNull() != estado.name) fatos += estado.name }
        override fun ouviu(texto: String) { textos += texto }
        override fun terminou(texto: String, pelaPessoa: Boolean) { textos += texto; fatos += if (pelaPessoa) "PAROU" else "CALOU" }
        override fun falhou(motivo: Ditado.Motivo) { fatos += motivo.name }
    }

    /** A palavra número n são 40 quadros com amostras de valor n e 10 de silêncio. Zero é um segundo de silêncio. */
    private inner class Roteiro(private vararg val palavras: Int, private val aoLer: (Int) -> Unit = {}) : FonteDeSom {
        private var i = 0
        override suspend fun ler(quadro: ShortArray): Boolean {
            delay(CorteDeFala.QUADRO_MS.toLong()); aoLer(i)
            quadro.fill(if (i % 50 < 40) (palavras.getOrElse(i / 50) { 0 } * 100).toShort() else 0); i++
            return true
        }
        override fun close() { fechados++ }
    }

    private fun palavras(som: ShortArray): String {
        maior = maxOf(maior, som.size)
        val ouvidas = LinkedHashMap<Int, Int>()
        som.forEach { if (it != 0.toShort()) ouvidas.merge(it / 100, 1, Int::plus) }
        return ouvidas.filterValues { it >= 40 * CorteDeFala.QUADRO }.keys.joinToString(" ") { "p$it" }
    }

    /** Microfone e reconhecedor andam no relógio do teste, cada um no seu passo, como no celular. */
    private fun TestScope.ditado(escrever: suspend (ShortArray, String) -> String = { som, _ -> palavras(som) }, fonte: () -> FonteDeSom) =
        DitadoCorrido(this, ouvinte, { som, idioma -> delay(100); escrever(som, idioma) }, StandardTestDispatcher(testScheduler), fonte)

    @Test fun oTextoApareceEnquantoAPessoaFala() = runTest {
        ditado { Roteiro(1, 2, 3, 0, 4) }.comecar("pt-BR", "Ajuda."); advanceUntilIdle()
        assertEquals("Ajuda. P1 p2 p3 p4", textos.last())
        assertEquals(listOf("PREPARANDO", "OUVINDO", "CALOU"), fatos); assertEquals(1, fechados)
    }

    /** Uma frase sem fim não pode crescer além do que o reconhecedor aguenta, nem perder ou repetir palavra na emenda. */
    @Test fun falaLongaViraBlocosSemPerderPalavra() = runTest {
        ditado { Roteiro(*IntArray(90) { it + 1 }) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals((1..90).joinToString(" ") { "p$it" }.replaceFirstChar(Char::uppercaseChar), textos.last())
        assertTrue("${maior / CorteDeFala.TAXA} s", maior <= 30 * CorteDeFala.TAXA)
    }

    /** Quem toca em parar logo depois da última palavra não perde a palavra. */
    @Test fun pararEscreveOQueFaltava() = runTest {
        lateinit var ditado: DitadoCorrido
        ditado = ditado { Roteiro(1, 2, 0, 0, 0, aoLer = { if (it == 95) ditado.parar() }) }
        ditado.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("P1 p2", textos.last()); assertEquals("PAROU", fatos.last())
    }

    @Test fun silencioTerminaSozinho() = runTest {
        ditado { Roteiro(0) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("NAO_OUVI", fatos.last()); assertEquals(1, fechados)
    }

    @Test fun reconhecedorQueNaoAbreAvisa() = runTest {
        ditado({ _, _ -> error("não abriu") }) { Roteiro(1) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("FALHOU", fatos.last()); assertEquals(1, fechados)
        fatos.clear()
        ditado({ _, _ -> throw UnsatisfiedLinkError("sem motor") }) { Roteiro(1) }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals("FALHOU", fatos.last())
    }

    @Test fun microfoneOcupadoAvisa() = runTest {
        ditado { error("ocupado") }.comecar("pt-BR", ""); advanceUntilIdle()
        assertEquals(listOf("PREPARANDO", "FALHOU"), fatos)
    }

    @Test fun desligarLargaTudo() = runTest {
        val nunca = CompletableDeferred<String>()
        val ditado = ditado({ _, _ -> nunca.await() }) { Roteiro(1, 2, 3) }
        ditado.comecar("pt-BR", ""); testScheduler.advanceTimeBy(500); ditado.desligar(); advanceUntilIdle()
        assertTrue("$fatos", fatos.none { it in setOf("PAROU", "CALOU", "FALHOU") }); assertEquals(1, fechados)
    }

    /** O caminho inteiro com o reconhecedor e gente de verdade: microfone, fita, blocos, texto. Roda no Actions, em scripts/ci/ditado.sh. */
    @Test fun genteDeVerdadeFalando() {
        val pacote = System.getenv("BORNAL_DITADO"); val falas = System.getenv("BORNAL_FALAS")
        assumeTrue(!pacote.isNullOrEmpty() && !falas.isNullOrEmpty())
        val sons = File(falas).listFiles { f -> f.extension == "wav" }!!.sortedBy { it.name }.take(System.getenv("BORNAL_QUANTAS")?.toInt() ?: 8)
        var erros = 0; var palavras = 0
        Ouvido(FileChannel.open(File(pacote).toPath()).use(PacoteDeDitado::abrir)).use { ouvido ->
            sons.forEach { som ->
                val gravado = Falas.ler(som); val certo = Falas.palavras(som.resolveSibling(som.nameWithoutExtension + ".txt").readText())
                textos.clear(); fatos.clear()
                runTest {
                    ditado({ fala, idioma -> delay(200); ouvido.escrever(fala, idioma) }) {
                        object : FonteDeSom {
                            private var onde = 0
                            override suspend fun ler(quadro: ShortArray): Boolean {
                                delay(CorteDeFala.QUADRO_MS.toLong())
                                for (i in quadro.indices) quadro[i] = gravado.getOrElse(onde + i) { ((it * 7919) % 23 - 11).toShort() }
                                onde += quadro.size
                                return true
                            }
                            override fun close() = Unit
                        }
                    }.comecar("pt-BR", "")
                    advanceUntilIdle()
                }
                assertEquals("CALOU", fatos.last())
                val errou = Falas.erros(certo, Falas.palavras(textos.last()))
                erros += errou; palavras += certo.size
                println("$errou  ${textos.last()}")
            }
        }
        val taxa = erros * 100.0 / palavras
        println("Ditado inteiro: ${sons.size} falas, %.1f%% de palavras erradas".format(taxa))
        assertTrue("O ditado errou $taxa% das palavras", taxa < 10)
    }
}
