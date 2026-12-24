package io.github.victorchavespc.bornal.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.fillMaxWidth
import io.github.victorchavespc.bornal.R

/** Primeira abertura: pede só a pasta e a instalação das próprias atualizações. */
@Composable
fun TelaPreparar(
    pastaLiberada: Boolean,
    instalacaoLiberada: Boolean,
    aoLiberarPasta: () -> Unit,
    aoLiberarInstalacao: () -> Unit,
    aoContinuar: () -> Unit,
) {
    val pronto = pastaLiberada && instalacaoLiberada
    Tela(
        titulo = stringResource(R.string.preparar_titulo),
        rodape = {
            if (pronto) BotaoCheio(stringResource(R.string.preparar_continuar), aoTocar = aoContinuar)
            else TextButton(onClick = aoContinuar, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.preparar_sem_isto)) }
        },
    ) {
        Text(stringResource(R.string.preparar_texto), style = MaterialTheme.typography.bodyLarge)
        Passo(R.string.preparar_pasta_titulo, R.string.preparar_pasta_texto, R.string.preparar_pasta_botao, pastaLiberada, aoLiberarPasta)
        Passo(R.string.preparar_instalar_titulo, R.string.preparar_instalar_texto, R.string.preparar_instalar_botao, instalacaoLiberada, aoLiberarInstalacao)
    }
}

@Composable
private fun Passo(titulo: Int, texto: Int, botao: Int, feito: Boolean, aoTocar: () -> Unit) {
    Cartao(stringResource(titulo), tom = if (feito) Tom.AVISO else Tom.NEUTRO) {
        Text(stringResource(texto))
        if (feito) Text(stringResource(R.string.feito), style = MaterialTheme.typography.titleMedium)
        else BotaoCheio(stringResource(botao), aoTocar = aoTocar)
    }
}
