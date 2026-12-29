package io.github.victorchavespc.bornal

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import io.github.victorchavespc.bornal.biblioteca.Downloads
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.tarefa.SegundoPlano
import io.github.victorchavespc.bornal.tarefa.Transferencia
import io.github.victorchavespc.bornal.tarefa.insistir
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** O que a pessoa pediu para baixar tem de seguir com o app fechado e a tela apagada: quem cuida é o Android, não a tela. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 31, 33, 34, 36], application = AppDeTeste::class)
class SegundoPlanoTest {
    private val app get() = ApplicationProvider.getApplicationContext<AppDeTeste>()
    private val doSistema = Build.VERSION.SDK_INT >= 34

    private fun noSistema(qual: Transferencia): JobInfo? = app.getSystemService(JobScheduler::class.java).getPendingJob(qual.numero)
    private fun noWorkManager(qual: Transferencia) = WorkManager.getInstance(app).getWorkInfosForUniqueWork(qual.nome).get().count { !it.state.isFinished }
    private fun pacote(id: String) = Pacote(id, id, TipoItem.CODIGO, "2026-01", "https://example.com/$id.zip", 10, "biblioteca/codigo/$id.zip")

    /** Um só dos dois cuida do pedido, e no Android novo é o sistema, como pedido da pessoa. */
    private fun conferir(qual: Transferencia, aPedido: Boolean = true, soSemCobranca: Boolean = false) {
        assertTrue(SegundoPlano.pendente(app, qual))
        val trabalho = noSistema(qual)
        if (!doSistema || !aPedido) { assertEquals(null, trabalho); assertEquals(1, noWorkManager(qual)); return }
        assertEquals(0, noWorkManager(qual))
        assertTrue(trabalho!!.isUserInitiated); assertTrue(trabalho.isPersisted)
        @Suppress("DEPRECATION")
        assertEquals(if (soSemCobranca) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY, trabalho.networkType)
    }

    @Test fun procurarVersaoNovaNaoDependeDaTela() {
        assertFalse(SegundoPlano.pendente(app, Transferencia.ATUALIZACAO))
        app.servicos.atualizador.pedir(naTela = false)
        conferir(Transferencia.ATUALIZACAO)
    }

    @Test fun livrosEMapasNaoDependemDaTela() {
        val downloads = Downloads(app, app.servicos.ajustes, app.servicos.armazenamento)
        // O Guardião pediu sozinho: não é pedido da pessoa.
        downloads.pedirSemCobranca(listOf(pacote("a")))
        conferir(Transferencia.BIBLIOTECA, aPedido = false)
        downloads.pedir(listOf(pacote("b"), pacote("c")))
        conferir(Transferencia.BIBLIOTECA, soSemCobranca = true)
        downloads.mudarSoWifi(false)
        conferir(Transferencia.BIBLIOTECA)
    }

    @Test fun reabrirOAppNaoJogaForaOPedacoJaBaixado() {
        val pasta = File(app.cacheDir, "atualizacao").apply { mkdirs() }
        val novo = File(pasta, "bornal-${BuildConfig.VERSION_CODE + 1}.apk.parcial").apply { writeText("metade") }
        val velho = File(pasta, "bornal-${BuildConfig.VERSION_CODE}.apk.parcial").apply { writeText("metade") }
        val estranho = File(pasta, "outro.parcial").apply { writeText("metade") }
        app.servicos.atualizador.aoAbrir()
        assertTrue(novo.exists()); assertFalse(velho.exists()); assertFalse(estranho.exists())
    }

    @Test fun quedaCurtaDeRedeNaoEncerraODownload() = runTest {
        var vezes = 0
        assertTrue(insistir({ false }) { ++vezes == 3 })
        assertEquals(3, vezes); assertEquals(30_000L, currentTime)
        // Parado pelo Android: devolve a vez sem insistir.
        assertFalse(insistir({ true }) { false }); assertEquals(30_000L, currentTime)
    }
}
