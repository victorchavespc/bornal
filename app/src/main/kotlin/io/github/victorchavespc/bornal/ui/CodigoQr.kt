package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Sempre preto no branco, com a margem que as câmeras exigem, seja qual for a aparência do app. */
@Composable
fun CodigoQr(texto: String, descricao: String, modifier: Modifier = Modifier) {
    val pontos = remember(texto) {
        QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4, EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
    }
    Canvas(modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).semantics { contentDescription = descricao }) {
        val lado = size.minDimension / pontos.width
        for (y in 0 until pontos.height) {
            var x = 0
            while (x < pontos.width) {
                // Faixas inteiras: quadradinhos lado a lado deixariam riscos claros entre eles.
                val inicio = x
                while (x < pontos.width && pontos[x, y]) x++
                if (x > inicio) drawRect(Color.Black, Offset(inicio * lado, y * lado), Size((x - inicio) * lado, lado + 0.5f)) else x++
            }
        }
    }
}
