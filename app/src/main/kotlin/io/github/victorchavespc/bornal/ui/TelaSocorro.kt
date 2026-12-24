package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Opcao
import io.github.victorchavespc.bornal.nucleo.Situacao

/** "Ligar 192 (SAMU)", com o nome do serviço de cada número. */
@Composable
fun ligarPara(numero: String): String {
    val servico = when (numero) {
        "192" -> R.string.servico_192
        "193" -> R.string.servico_193
        "190" -> R.string.servico_190
        "199" -> R.string.servico_199
        "188" -> R.string.servico_188
        else -> return stringResource(R.string.ligar_numero, numero)
    }
    return stringResource(R.string.ligar_servico, numero, stringResource(servico))
}

@Composable
fun TelaSocorro(situacoes: List<Situacao>, aoVoltar: () -> Unit, aoLigar: (String) -> Unit, aoRcp: () -> Unit, aoOutroPais: () -> Unit, aoSinal: (() -> Unit)? = null, aoEscolher: (Int) -> Unit) =
    Tela(titulo = stringResource(R.string.socorro_titulo), aoVoltar = aoVoltar) {
        listOf(listOf("192", "193"), listOf("190", "199")).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEach { numero -> BotaoSocorro(ligarPara(numero), Modifier.weight(1f), icone = null) { aoLigar(numero) } }
            }
        }
        Text(stringResource(R.string.socorro_pergunta), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Escolha(stringResource(R.string.socorro_rcp), destaque = true, aoTocar = aoRcp)
        situacoes.forEachIndexed { i, situacao -> Escolha(situacao.titulo) { aoEscolher(i) } }
        // Só com o celular desbloqueado: o pedido leva a posição.
        if (aoSinal != null) BotaoContorno(stringResource(R.string.socorro_sem_sinal), aoTocar = aoSinal)
        BotaoContorno(stringResource(R.string.socorro_outro_pais), aoTocar = aoOutroPais)
    }

@Composable
fun TelaOpcoes(situacao: Situacao, aoVoltar: () -> Unit, aoEscolher: (Opcao) -> Unit) = Tela(titulo = stringResource(R.string.socorro_titulo), aoVoltar = aoVoltar) {
    Text(situacao.titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    situacao.opcoes.forEach { opcao -> Escolha(opcao.rotulo) { aoEscolher(opcao) } }
}

/** Alvo grande, para mão trêmula ou suja. */
@Composable
private fun Escolha(texto: String, destaque: Boolean = false, aoTocar: () -> Unit) = Surface(
    onClick = aoTocar, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
    color = if (destaque) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = if (destaque) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
) {
    Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Icon(painterResource(R.drawable.ic_abrir), null)
    }
}

data class EstadoPassos(
    val passo: Int,
    /** Nulo quando o aparelho não tem voz em português sem internet. */
    val voz: Boolean?,
    /** Nulo quando o aparelho não reconhece fala sem internet. */
    val escuta: Boolean?,
    val avisoEscuta: Boolean = false,
)

data class AcoesPassos(
    val voltar: () -> Unit = {}, val irPara: (Int) -> Unit = {}, val ligar: (String) -> Unit = {}, val guia: () -> Unit = {},
    val rcp: (() -> Unit)? = null, val soro: (() -> Unit)? = null, val mudarVoz: () -> Unit = {}, val mudarEscuta: () -> Unit = {},
)

/** Um passo por vez, com letra grande. Avança por toque, botão de volume ou voz. */
@Composable
fun TelaPassos(guia: Guia, estado: EstadoPassos, acoes: AcoesPassos) = Tela(
    titulo = guia.titulo, aoVoltar = acoes.voltar,
    acoes = {
        if (estado.escuta != null) IconButton(onClick = acoes.mudarEscuta) {
            Icon(
                painterResource(R.drawable.ic_microfone), stringResource(if (estado.escuta) R.string.passos_escuta_desligar else R.string.passos_escuta_ligar),
                tint = if (estado.escuta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (estado.voz != null) IconButton(onClick = acoes.mudarVoz) {
            Icon(
                painterResource(if (estado.voz) R.drawable.ic_voz else R.drawable.ic_voz_desligada),
                stringResource(if (estado.voz) R.string.passos_calar else R.string.ler_em_voz_alta),
            )
        }
    },
    rodape = {
        val ultimo = estado.passo == guia.passos.lastIndex
        guia.ligar?.let { numero -> BotaoSocorro(ligarPara(numero)) { acoes.ligar(numero) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GrandeBotao(stringResource(R.string.passos_anterior), Modifier.weight(1f), estado.passo > 0, cheio = false) { acoes.irPara(estado.passo - 1) }
            if (ultimo) GrandeBotao(stringResource(R.string.passos_guia), Modifier.weight(1.5f), aoTocar = acoes.guia)
            else GrandeBotao(stringResource(R.string.passos_proximo), Modifier.weight(1.5f)) { acoes.irPara(estado.passo + 1) }
        }
    },
) {
    Text(
        stringResource(R.string.passos_conta, estado.passo + 1, guia.passos.size),
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LinearProgressIndicator(progress = { (estado.passo + 1f) / guia.passos.size }, modifier = Modifier.fillMaxWidth())
    Text(
        guia.passos[estado.passo], style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
    acoes.rcp?.let { BotaoCheio(stringResource(R.string.passos_ritmo), icone = R.drawable.ic_rcp, aoTocar = it) }
    acoes.soro?.let { BotaoCheio(stringResource(R.string.soro_titulo), icone = R.drawable.ic_soro, aoTocar = it) }
    Text(stringResource(if (estado.escuta == true) R.string.passos_dica_voz else R.string.passos_dica), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (guia.revisor == null) Text(stringResource(R.string.guia_nao_revisado), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (estado.avisoEscuta) Text(stringResource(R.string.passos_escuta_falhou), color = MaterialTheme.colorScheme.error)
}
