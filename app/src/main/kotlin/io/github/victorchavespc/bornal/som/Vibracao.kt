package io.github.victorchavespc.bornal.som

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/** Vibração com prioridade de alarme: sai mesmo com a vibração de toque desligada ou outro app na frente. */
class Vibracao(contexto: Context) {
    private val vibrador: Vibrator? = contexto.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }

    fun vibrar(milissegundos: Long, forca: Int = VibrationEffect.DEFAULT_AMPLITUDE) {
        vibrador?.vibrate(VibrationEffect.createOneShot(milissegundos, forca), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
    }
}
