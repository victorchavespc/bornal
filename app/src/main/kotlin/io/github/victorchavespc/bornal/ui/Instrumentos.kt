package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R

// As peças das ferramentas. Cada uma tem um instrumento redondo no meio da tela, com o aro pespontado em volta.

/** O botão redondo e grande de uma ferramenta: dá para achar sem olhar. Quando liga, acende e o aro se costura; [parte] mostra outro andamento no aro. */
@Composable
fun Disco(texto: String, @DrawableRes icone: Int?, ligado: Boolean, modifier: Modifier = Modifier, parte: Float = if (ligado) 1f else 0f, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val toque = LocalHapticFeedback.current
    val dedo = remember { MutableInteractionSource() }
    val apertado by dedo.collectIsPressedAsState()
    val escala by animateFloatAsState(if (apertado) 0.94f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "disco")
    val fundo by animateColorAsState(if (ligado) cores.primary else cores.surfaceContainerHigh, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "luz")
    // Cresce com a letra, para o nome caber dentro.
    val lado = (232 * LocalDensity.current.fontScale.coerceIn(1f, 1.36f)).dp
    Box(modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        AroDeCostura(parte, lado, pontos = 30) {
            Surface(
                onClick = { toque.performHapticFeedback(if (ligado) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn); aoTocar() },
                modifier = Modifier.padding(17.dp).fillMaxSize().graphicsLayer { scaleX = escala; scaleY = escala }, shape = CircleShape, color = fundo,
                contentColor = if (ligado) cores.onPrimary else cores.onSurface, border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else null, interactionSource = dedo,
            ) {
                Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    if (icone != null) Icon(painterResource(icone), null, Modifier.size(54.dp), tint = if (ligado) cores.onPrimary else cores.secondary)
                    Text(texto, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Uma opção em placa, com o desenho em cima do nome; acesa quando está ligada. Vai dentro de [LadoALado]. */
@Composable
fun Placa(texto: String, @DrawableRes icone: Int, ligada: Boolean = false, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val fundo by animateColorAsState(if (ligada) cores.primary else cores.surfaceContainer, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "placa")
    Surface(
        aoTocar, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = fundo, contentColor = if (ligada) cores.onPrimary else cores.onSurface,
        border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else null,
    ) {
        Column(Modifier.heightIn(min = 112.dp).padding(horizontal = 10.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(painterResource(icone), null, Modifier.size(32.dp), tint = if (ligada) cores.onPrimary else cores.secondary)
            Text(texto, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

/** Uma linha que toca e para, como num gravador: o desenho à esquerda diz o que o toque vai fazer. */
@Composable
fun LinhaDeTocar(titulo: String, texto: String?, tocando: Boolean, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val fundo by animateColorAsState(if (tocando) cores.primary else cores.surfaceContainer, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "linha")
    Surface(aoTocar, Modifier.fillMaxWidth(), shape = formaDaLinha, color = fundo, contentColor = if (tocando) cores.onPrimary else cores.onSurface) {
        Row(Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(painterResource(if (tocando) R.drawable.ic_parar else R.drawable.ic_comecar), null, Modifier.size(32.dp), tint = if (tocando) cores.onPrimary else cores.secondary)
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                if (texto != null) Text(texto, style = MaterialTheme.typography.bodyMedium, color = if (tocando) cores.onPrimary else cores.onSurfaceVariant)
            }
        }
    }
}
