package io.github.victorchavespc.bornal.som

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/** Vibração com prioridade de alarme: sai mesmo com a vibração de toque desligada ou outro app na frente. */
class Vibracao(contexto: Context) {
    private val vibrador: Vibrator? = contexto.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }

    fun vibrar(milissegundos: Long, forca: Int = VibrationEffect.DEFAULT_AMPLITUDE) {
        val efeito = VibrationEffect.createOneShot(milissegundos, forca)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrador?.vibrate(efeito, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrador?.vibrate(efeito, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }
}
