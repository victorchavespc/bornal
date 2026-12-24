package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Nota
import java.text.DateFormat
import java.util.Date

@Composable
fun TelaNotas(notas: List<Guardado<Nota>>?, aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) {
    Tela(
        titulo = stringResource(R.string.notas_titulo),
        aoVoltar = aoVoltar,
        rodape = { BotaoCheio(stringResource(R.string.notas_nova)) { aoAbrir(null) } },
    ) {
        if (notas != null && notas.isEmpty()) Text(stringResource(R.string.notas_vazio))
        notas.orEmpty().forEach { guardada ->
            Column(Modifier.fillMaxWidth().clickable { aoAbrir(guardada.id) }.padding(vertical = 12.dp)) {
                Text(guardada.valor.texto, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(guardada.alteradoEm)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
fun TelaNota(inicial: String, nova: Boolean, aoVoltar: () -> Unit, aoSalvar: (String) -> Unit, aoApagar: () -> Unit) {
    var texto by rememberSaveable(inicial) { mutableStateOf(inicial) }
    var perguntando by rememberSaveable { mutableStateOf(false) }
    Tela(
        titulo = stringResource(if (nova) R.string.notas_nova else R.string.notas_titulo),
        aoVoltar = aoVoltar,
        rodape = {
            BotaoCheio(stringResource(R.string.notas_salvar), habilitado = texto.isNotBlank()) { aoSalvar(texto) }
            if (!nova) BotaoContorno(stringResource(R.string.notas_apagar), perigo = true) { perguntando = true }
        },
    ) {
        OutlinedTextField(
            value = texto, onValueChange = { texto = it }, label = { Text(stringResource(R.string.notas_texto)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
        )
    }
    if (perguntando) AlertDialog(
        onDismissRequest = { perguntando = false },
        text = { Text(stringResource(R.string.notas_apagar_pergunta)) },
        confirmButton = { TextButton(onClick = aoApagar) { Text(stringResource(R.string.notas_apagar)) } },
        dismissButton = { TextButton(onClick = { perguntando = false }) { Text(stringResource(R.string.cancelar)) } },
    )
}
