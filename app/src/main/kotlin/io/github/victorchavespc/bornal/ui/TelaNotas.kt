package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Nota
import java.text.DateFormat
import java.util.Date

@Composable
fun TelaNotas(notas: List<Guardado<Nota>>?, aoVoltar: () -> Unit, aoAbrir: (String?) -> Unit) {
    val data = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    TelaLista(
        titulo = stringResource(R.string.notas_titulo), aoVoltar = aoVoltar, entre = 3.dp,
        rodape = { BotaoCheio(stringResource(R.string.notas_nova), icone = R.drawable.ic_editar) { aoAbrir(null) } },
    ) {
        if (notas == null) return@TelaLista
        if (notas.isEmpty()) item { NaLargura { Vazio(R.drawable.gravura_bornal, stringResource(R.string.notas_vazio)) } }
        itemsIndexed(notas, key = { _, guardada -> guardada.id }, contentType = { _, _ -> "nota" }) { i, guardada ->
            NaLargura(Modifier.animateItem()) { LinhaDeNota(guardada.valor.texto, data.format(Date(guardada.alteradoEm)), formaNaLista(i, notas.size)) { aoAbrir(guardada.id) } }
        }
    }
}

/** A primeira linha da nota faz as vezes de título. */
@Composable
private fun LinhaDeNota(texto: String, quando: String, forma: Shape, aoTocar: () -> Unit) = Surface(onClick = aoTocar, modifier = Modifier.fillMaxWidth(), shape = forma, color = MaterialTheme.colorScheme.surfaceContainer) {
    val linhas = texto.lines().filter(String::isNotBlank)
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(linhas.firstOrNull().orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        if (linhas.size > 1) Text(linhas.drop(1).joinToString(" "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(quando, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun TelaNota(inicial: String, nova: Boolean, aoVoltar: () -> Unit, aoSalvar: (String) -> Unit, aoApagar: () -> Unit) {
    var texto by rememberSaveable(inicial) { mutableStateOf(inicial) }
    var perguntando by rememberSaveable { mutableStateOf(false) }
    Tela(
        titulo = stringResource(if (nova) R.string.notas_nova else R.string.notas_titulo), aoVoltar = aoVoltar,
        acoes = { if (!nova) BotaoRedondo(R.drawable.ic_apagar, stringResource(R.string.notas_apagar)) { perguntando = true } },
        rodape = { BotaoCheio(stringResource(R.string.notas_salvar), habilitado = texto.isNotBlank(), icone = R.drawable.ic_certo) { aoSalvar(texto) } },
    ) {
        Campo(texto, { texto = it }, rotulo = stringResource(R.string.notas_texto), linhas = 10..Int.MAX_VALUE, teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
    if (perguntando) Confirmar(stringResource(R.string.notas_apagar_pergunta), stringResource(R.string.notas_apagar), { perguntando = false }, aoConfirmar = aoApagar)
}
