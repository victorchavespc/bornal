package io.github.victorchavespc.bornal

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.ferramentas.Cronometros
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.ferramentas.VigiaDoTempo
import io.github.victorchavespc.bornal.nucleo.Barometro
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(AndroidJUnit4::class)
@Config(sdk = [32, 36], application = android.app.Application::class)
class FerramentasTest {
    private val contexto = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val alarmes = shadowOf(contexto.getSystemService(AlarmManager::class.java))

    @Before fun preparar() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(contexto).grantPermissions("android.permission.POST_NOTIFICATIONS")
        Avisos.criarCanais(contexto)
    }

    @Test fun cronometroMarcaAlarmeSobreviveEAvisa() {
        Cronometros(contexto).comecar(Cronometros.Tipo.CLORO, 30)
        val alarme = alarmes.scheduledAlarms.single()
        assertTrue(alarme.triggerAtMs - System.currentTimeMillis() in 29 * 60_000L..30 * 60_000L)
        // Outra abertura do app, ou o celular reiniciado: a contagem continua e o alarme volta.
        alarmes.scheduledAlarms.clear()
        val depois = Cronometros(contexto)
        assertEquals(1_800_000L, depois.ativas.value.getValue(Cronometros.Tipo.CLORO).duracao)
        depois.remarcar()
        assertEquals(alarme.triggerAtMs, alarmes.scheduledAlarms.single().triggerAtMs)

        depois.tocar(Cronometros.Tipo.CLORO)
        val aviso = shadowOf(contexto.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertTrue(aviso.flags and Notification.FLAG_INSISTENT != 0)
        depois.cancelar(Cronometros.Tipo.CLORO)
        assertTrue(alarmes.scheduledAlarms.isEmpty())
        assertTrue(shadowOf(contexto.getSystemService(NotificationManager::class.java)).allNotifications.isEmpty())
        assertTrue(Cronometros(contexto).ativas.value.isEmpty())
    }

    @Test fun vigiaGuardaUmDiaDeLeiturasEspacadas() {
        val vigia = VigiaDoTempo(contexto)
        val agora = System.currentTimeMillis()
        vigia.anotar(1010.0, agora - 25 * 3_600_000L)
        vigia.anotar(1008.0, agora - 3 * 3_600_000L)
        vigia.anotar(1003.0, agora)
        vigia.anotar(1002.9, agora + 1_000)
        assertEquals(listOf(1008.0, 1003.0), vigia.leituras.value.map { it.pressao })
        assertTrue(Barometro.alerta(VigiaDoTempo(contexto).leituras.value))
    }

    private fun comFlash() {
        val dados = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(dados).apply { set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true); set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_BACK) }
        shadowOf(contexto.getSystemService(Context.CAMERA_SERVICE) as CameraManager).addCamera("0", dados)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun lanternaAcendeEApaga() {
        comFlash()
        val lanterna = Lanterna(contexto, TestScope(UnconfinedTestDispatcher()))
        assertTrue(lanterna.existe)
        val camera = shadowOf(contexto.getSystemService(Context.CAMERA_SERVICE) as CameraManager)
        lanterna.ligar(Lanterna.Modo.FIXA)
        assertEquals(Lanterna.Modo.FIXA, lanterna.modo.value); assertTrue(camera.getTorchMode("0"))
        lanterna.ligar(Lanterna.Modo.SOS)
        assertEquals(Lanterna.Modo.SOS, lanterna.modo.value)
        lanterna.desligar()
        assertNull(lanterna.modo.value); assertFalse(camera.getTorchMode("0"))
    }

    @Test fun semFlashNaoPromete() = assertFalse(Lanterna(contexto, TestScope()).existe)

    @Test fun alarmeSoAceitaOProprioApp() {
        val recebedor = contexto.packageManager.getReceiverInfo(
            android.content.ComponentName(contexto, "io.github.victorchavespc.bornal.ferramentas.RecebeAlarme"), 0,
        )
        assertFalse(recebedor.exported)
        assertTrue(contexto.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(contexto.packageName), 0).isNotEmpty())
    }
}
