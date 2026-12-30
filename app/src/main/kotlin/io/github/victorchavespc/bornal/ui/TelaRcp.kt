package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
    titulo = stringResource(R.string.rcp_titulo), aoVoltar = acoes.voltar, comTituloGrande = false, largura = if (cabemDuas()) LARGURA_LARGA else LARGURA_MAXIMA,
    rodape = {
        // Em tela curta, com o ritmo andando, os dois dividem a linha: a altura fica para dizer onde e quanto afundar.
        if (estado.momento != null && telaCurta() && LocalDensity.current.fontScale <= 1.3f) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoSocorro(ligarPara("192"), Modifier.weight(1f).heightIn(min = 76.dp), aoTocar = acoes.ligar)
            GrandeBotao(stringResource(R.string.parar), Modifier.weight(1f), cheio = false, icone = R.drawable.ic_parar, aoTocar = acoes.parar)
        } else {
            BotaoSocorro(ligarPara("192"), aoTocar = acoes.ligar)
            if (estado.momento == null) GrandeBotao(stringResource(R.string.rcp_comecar), icone = R.drawable.ic_comecar, aoTocar = acoes.comecar)
            else GrandeBotao(stringResource(R.string.parar), cheio = false, icone = R.drawable.ic_parar, aoTocar = acoes.parar)
        }
    },
) {
    EmDuas({ AVitima(estado, acoes) }, { ComoFazer(estado, acoes) })
}

@Composable
private fun AVitima(estado: EstadoRcp, acoes: AcoesRcp) {
    Seletor(
        Vitima.entries.map { stringResource(when (it) { Vitima.ADULTO -> R.string.rcp_adulto; Vitima.CRIANCA -> R.string.rcp_crianca; Vitima.BEBE -> R.string.rcp_bebe }) },
        estado.vitima.ordinal,
    ) { acoes.escolherVitima(Vitima.entries[it]) }
    if (estado.momento != null) Batida(estado.momento, estado.segundos)
    // Só enfeite para o leitor de tela: o texto logo abaixo diz o mesmo.
    else Quadro(when (estado.vitima) { Vitima.ADULTO -> R.drawable.figura_rcp; Vitima.CRIANCA -> R.drawable.figura_rcp_crianca; Vitima.BEBE -> R.drawable.figura_rcp_bebe }, null, Papel.BARRO, ate = if (cabemDuas()) 560.dp else 400.dp)
}

@Composable
private fun ComoFazer(estado: EstadoRcp, acoes: AcoesRcp) {
    Text(
        stringResource(when (estado.vitima) { Vitima.ADULTO -> R.string.rcp_como_adulto; Vitima.CRIANCA -> R.string.rcp_como_crianca; Vitima.BEBE -> R.string.rcp_como_bebe }),
        Modifier.padding(top = if (telaCurta()) 0.dp else 4.dp), style = MaterialTheme.typography.run { if (telaCurta()) titleLarge else headlineSmall },
    )
    if (estado.momento == null) Text(stringResource(R.string.rcp_quando), style = MaterialTheme.typography.bodyLarge)
    Cartao { Chave(stringResource(R.string.rcp_sopros), stringResource(R.string.rcp_sopros_texto), estado.comSopros, aoMudar = acoes.mudarSopros) }
    if (estado.momento == null) BotaoContorno(stringResource(R.string.rcp_passos), icone = R.drawable.ic_lista, aoTocar = acoes.passos)
}

@Composable
private fun Batida(momento: RitmoRcp.Momento, segundos: Int) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    val comprimindo = momento as? RitmoRcp.Momento.Comprimir
    val numero = comprimindo?.numero ?: (momento as RitmoRcp.Momento.Respirar).numero
    // O círculo afunda na batida e volta, como o peito: dá para seguir de longe, sem som.
    val escala = remember { Animatable(1f) }
    LaunchedEffect(momento) { escala.snapTo(0.82f); escala.animateTo(1f, tween(if (comprimindo != null) 420 else 900)) }
    val cores = LocalCorDeSocorro.current
    // Cresce com a letra, para a palavra caber dentro.
    val circulo = with(LocalDensity.current) { MaterialTheme.typography.titleLarge.fontSize.toDp() }.let { if (telaBaixa()) it * 8 else if (telaCurta()) it * 7 else (it * 8).coerceAtLeast(210.dp) }
    // Um leitor de tela falaria por cima do ritmo a cada batida; o som já faz esse papel.
    AroDeCostura(if (comprimindo != null) numero / 30f else 1f, circulo + 34.dp, Modifier.padding(vertical = if (telaCurta()) 0.dp else 6.dp).clearAndSetSemantics { }, pontos = 30) {
        Box(Modifier.padding(17.dp).fillMaxSize().graphicsLayer { scaleX = escala.value; scaleY = escala.value }.background(if (comprimindo != null) cores.fundo else MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val cor = if (comprimindo != null) cores.frente else MaterialTheme.colorScheme.onSecondaryContainer
                Text("$numero", style = MaterialTheme.typography.displayLarge, color = cor)
                Text(stringResource(if (comprimindo != null) R.string.rcp_comprima else R.string.rcp_sopre), style = MaterialTheme.typography.titleLarge, color = cor)
            }
        }
    }
    val trocar = segundos >= RitmoRcp.TROCA && segundos % RitmoRcp.TROCA < 10
    Text(
        if (trocar) stringResource(R.string.rcp_troque) else stringResource(R.string.rcp_tempo, "%d:%02d".format(segundos / 60, segundos % 60)),
        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
        color = if (trocar) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}
