package io.github.victorchavespc.bornal.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Instalador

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
            else BotaoLeve(stringResource(R.string.preparar_sem_isto), Modifier.fillMaxWidth(), aoTocar = aoContinuar)
        },
    ) {
        Gravura(R.drawable.gravura_bornal, MaterialTheme.colorScheme.secondary, 108.dp, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        Text(stringResource(R.string.preparar_texto), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Passo(1, R.string.preparar_pasta_titulo, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) R.string.preparar_pasta_texto else R.string.preparar_pasta_texto_antigo, R.string.preparar_pasta_botao, pastaLiberada, aoLiberarPasta)
        Passo(2, R.string.preparar_instalar_titulo, if (Instalador.semConfirmar) R.string.preparar_instalar_texto else R.string.preparar_instalar_texto_antigo, R.string.preparar_instalar_botao, instalacaoLiberada, aoLiberarInstalacao)
    }
}

@Composable
private fun Passo(numero: Int, titulo: Int, texto: Int, botao: Int, feito: Boolean, aoTocar: () -> Unit) {
    Cartao(tom = if (feito) Tom.AVISO else Tom.NEUTRO) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(if (feito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                if (feito) Icon(painterResource(R.drawable.ic_certo), stringResource(R.string.feito), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimary)
                else Text("$numero", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(stringResource(titulo), Modifier.padding(start = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        if (!feito) {
            Text(stringResource(texto))
            BotaoCheio(stringResource(botao), aoTocar = aoTocar)
        }
    }
}
