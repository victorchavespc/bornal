package io.github.victorchavespc.bornal

import android.app.Activity
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 31, 33, 34, 36], application = AppDeTeste::class)
class PresencaTest {
    @Test fun reabertoDepressaTambemRelePasta() {
        val presenca = Presenca(); var entrou = 0; var saiu = 0
        presenca.aoEntrarNaTela = { entrou++ }; presenca.aoSairDaTela = { saiu++ }
        val antiga = Robolectric.buildActivity(Activity::class.java).get(); val nova = Robolectric.buildActivity(Activity::class.java).get()
        presenca.onActivityStarted(antiga)
        // A tela nova chega antes de o Android encerrar a antiga.
        presenca.onActivityStarted(nova); presenca.onActivityStopped(antiga)
        assertEquals(2, entrou); assertEquals(0, saiu); assertTrue(presenca.naTela)
        presenca.onActivityStopped(nova)
        assertEquals(1, saiu); assertFalse(presenca.naTela)
    }
}
