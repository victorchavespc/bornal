package io.github.victorchavespc.bornal.ferramentas

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.SystemClock
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Morse
import io.github.victorchavespc.bornal.tarefa.ServicoAtivo
import io.github.victorchavespc.bornal.tarefa.TarefaAtiva
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A luz do flash: fixa, com intensidade onde o aparelho permite, ou piscando em um ritmo. */
class Lanterna(private val contexto: Context, private val escopo: CoroutineScope) {
    enum class Modo { FIXA, SOS, ESTROBO, MORSE }

    private val cameras = contexto.getSystemService(CameraManager::class.java)
    private val camera: String? by lazy {
        try {
            cameras.cameraIdList.firstOrNull { id ->
                val dados = cameras.getCameraCharacteristics(id)
                dados[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true && dados[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (_: CameraAccessException) {
            null
        }
    }

    val existe: Boolean get() = camera != null

    /** Quantos níveis de luz o aparelho oferece; 1 quando só liga e desliga. */
    val niveis: Int by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || camera == null) 1
        else cameras.getCameraCharacteristics(camera!!)[CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL] ?: 1
    }

    private val _modo = MutableStateFlow<Modo?>(null)
    val modo: StateFlow<Modo?> = _modo
    private var nivel = 0
    private var piscando: Job? = null

    /** [parte] vai de 0 a 1. Vale na hora se a luz estiver acesa. */
    fun intensidade(parte: Float) {
        nivel = (1 + parte * (niveis - 1)).toInt().coerceIn(1, niveis)
        if (_modo.value == Modo.FIXA) acender(true)
    }

    fun ligar(modo: Modo, pulsos: List<Morse.Pulso> = emptyList(), unidade: Long = UNIDADE_SOS, repetir: Boolean = true) {
        val antes = piscando
        val ritmo = when (modo) {
            Modo.FIXA -> null
            Modo.SOS -> Morse.SOS
            Modo.ESTROBO -> listOf(Morse.Pulso(true, 1), Morse.Pulso(false, 1))
            Modo.MORSE -> pulsos
        }
        val passo = if (modo == Modo.ESTROBO) UNIDADE_ESTROBO else unidade
        _modo.value = modo
        piscando = escopo.launch {
            antes?.cancelAndJoin()
            if (ritmo == null) { if (!acender(true)) desligar() } else piscar(ritmo, passo, repetir)
        }
        ServicoAtivo.ligar(contexto, NOME, TarefaAtiva(R.string.lanterna_titulo, comSom = false, parar = ::desligar))
    }

    fun desligar() {
        if (_modo.value == null) return
        _modo.value = null
        val antes = piscando
        piscando = null
        escopo.launch {
            antes?.cancelAndJoin()
            if (_modo.value == null) acender(false)
        }
        ServicoAtivo.desligar(contexto, NOME)
    }

    /** Cada troca é marcada a partir do começo, para o atraso da câmera não se acumular. */
    private suspend fun piscar(ritmo: List<Morse.Pulso>, unidade: Long, repetir: Boolean) {
        var proxima = SystemClock.elapsedRealtime()
        do {
            for (pulso in ritmo) {
                if (!acender(pulso.ligado)) return desligar()
                proxima += pulso.unidades * unidade
                delay(proxima - SystemClock.elapsedRealtime())
            }
        } while (repetir)
        desligar()
    }

    /** Falso se a câmera está em uso por outro app ou o aparelho esquentou. */
    private fun acender(ligada: Boolean): Boolean {
        val id = camera ?: return false
        return try {
            if (ligada && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && niveis > 1) cameras.turnOnTorchWithStrengthLevel(id, if (nivel == 0) niveis else nivel)
            else cameras.setTorchMode(id, ligada)
            true
        } catch (_: CameraAccessException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    companion object {
        private const val NOME = "lanterna"
        const val UNIDADE_SOS = 250L
        /** 4 clarões por segundo: chama atenção e fica abaixo da faixa de 5 a 30, a que mais provoca convulsão. */
        private const val UNIDADE_ESTROBO = 125L
    }
}
