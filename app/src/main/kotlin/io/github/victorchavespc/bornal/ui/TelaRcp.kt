package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.RitmoRcp
import io.github.victorchavespc.bornal.nucleo.Vitima

data class EstadoRcp(
    val vitima: Vitima = Vitima.ADULTO,
    val comSopros: Boolean = false,
    /** Nulo quando o ritmo está parado. */
    val momento: RitmoRcp.Momento? = null,
    val segundos: Int = 0,
)

data class AcoesRcp(
    val voltar: () -> Unit = {}, val escolherVitima: (Vitima) -> Unit = {}, val mudarSopros: (Boolean) -> Unit = {},
    val comecar: () -> Unit = {}, val parar: () -> Unit = {}, val ligar: () -> Unit = {}, val passos: () -> Unit = {},
)

@Composable
fun TelaRcp(estado: EstadoRcp, acoes: AcoesRcp) = Tela(
    titulo = stringResource(R.string.rcp_titulo), aoVoltar = acoes.voltar,
    rodape = {
        BotaoSocorro(ligarPara("192"), aoTocar = acoes.ligar)
        if (estado.momento == null) GrandeBotao(stringResource(R.string.rcp_comecar), aoTocar = acoes.comecar)
        else GrandeBotao(stringResource(R.string.parar), cheio = false, aoTocar = acoes.parar)
    },
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Vitima.entries.forEachIndexed { i, vitima ->
            SegmentedButton(
                selected = estado.vitima == vitima, onClick = { acoes.escolherVitima(vitima) }, modifier = Modifier.height(52.dp),
                shape = SegmentedButtonDefaults.itemShape(i, Vitima.entries.size), icon = {},
            ) {
                Text(stringResource(when (vitima) { Vitima.ADULTO -> R.string.rcp_adulto; Vitima.CRIANCA -> R.string.rcp_crianca; Vitima.BEBE -> R.string.rcp_bebe }))
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(value = estado.comSopros, role = Role.Switch, onValueChange = acoes.mudarSopros).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.rcp_sopros), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.rcp_sopros_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = estado.comSopros, onCheckedChange = null)
    }
    if (estado.momento != null) Batida(estado.momento, estado.segundos)
    Text(
        stringResource(when (estado.vitima) { Vitima.ADULTO -> R.string.rcp_como_adulto; Vitima.CRIANCA -> R.string.rcp_como_crianca; Vitima.BEBE -> R.string.rcp_como_bebe }),
        style = MaterialTheme.typography.titleLarge,
    )
    if (estado.momento == null) {
        Text(stringResource(R.string.rcp_quando), style = MaterialTheme.typography.bodyLarge)
        BotaoContorno(stringResource(R.string.rcp_passos), aoTocar = acoes.passos)
    }
}

@Composable
private fun Batida(momento: RitmoRcp.Momento, segundos: Int) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    val comprimindo = momento as? RitmoRcp.Momento.Comprimir
    // Alterna de tamanho a cada batida: dá para seguir de longe, sem som.
    val alvo = when { comprimindo == null -> 1f; comprimindo.numero % 2 == 0 -> 0.86f; else -> 1f }
    val escala by animateFloatAsState(alvo, label = "batida")
    val cores = LocalCorDeSocorro.current
    // Cresce com a letra, para a palavra caber dentro.
    val circulo = with(LocalDensity.current) { MaterialTheme.typography.titleLarge.fontSize.toDp() * 7 }.coerceAtLeast(190.dp)
    // Um leitor de tela falaria por cima do ritmo a cada batida; o som já faz esse papel.
    Box(
        Modifier.padding(8.dp).size(circulo).scale(escala).background(if (comprimindo != null) cores.fundo else MaterialTheme.colorScheme.secondaryContainer, CircleShape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val cor = if (comprimindo != null) cores.frente else MaterialTheme.colorScheme.onSecondaryContainer
            Text(
                "${comprimindo?.numero ?: (momento as RitmoRcp.Momento.Respirar).numero}",
                style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Black, color = cor,
            )
            Text(stringResource(if (comprimindo != null) R.string.rcp_comprima else R.string.rcp_sopre), style = MaterialTheme.typography.titleLarge, color = cor)
        }
    }
    val trocar = segundos >= RitmoRcp.TROCA && segundos % RitmoRcp.TROCA < 10
    Text(
        if (trocar) stringResource(R.string.rcp_troque) else stringResource(R.string.rcp_tempo, "%d:%02d".format(segundos / 60, segundos % 60)),
        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
        color = if (trocar) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}
