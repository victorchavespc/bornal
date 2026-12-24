package io.github.victorchavespc.bornal.ui

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R

/** Moldura comum: título, voltar e conteúdo rolável, com largura limitada em tela grande. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tela(
    titulo: String,
    aoVoltar: (() -> Unit)? = null,
    rodape: (@Composable ColumnScope.() -> Unit)? = null,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    if (aoVoltar != null) IconButton(onClick = aoVoltar) {
                        Icon(painterResource(R.drawable.ic_voltar), stringResource(R.string.voltar))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { margens ->
        Column(Modifier.fillMaxSize().padding(margens).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = conteudo,
            )
            if (rodape != null) Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = rodape,
            )
        }
    }
}

enum class Tom { NEUTRO, AVISO, ERRO }

@Composable
fun Cartao(titulo: String? = null, tom: Tom = Tom.NEUTRO, conteudo: @Composable ColumnScope.() -> Unit) {
    val cores = MaterialTheme.colorScheme
    val (fundo, frente) = when (tom) {
        Tom.NEUTRO -> cores.surfaceContainer to cores.onSurface
        Tom.AVISO -> cores.primaryContainer to cores.onPrimaryContainer
        Tom.ERRO -> cores.errorContainer to cores.onErrorContainer
    }
    Card(colors = CardDefaults.cardColors(containerColor = fundo, contentColor = frente), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (titulo != null) Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            conteudo()
        }
    }
}

@Composable
fun BotaoCheio(texto: String, habilitado: Boolean = true, aoTocar: () -> Unit) {
    Button(onClick = aoTocar, enabled = habilitado, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(texto) }
}

@Composable
fun BotaoContorno(texto: String, perigo: Boolean = false, aoTocar: () -> Unit) {
    OutlinedButton(
        onClick = aoTocar,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (perigo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        ),
    ) { Text(texto) }
}

@Composable
fun CampoSenha(valor: String, rotulo: String, erro: String? = null, aoMudar: (String) -> Unit) {
    OutlinedTextField(
        value = valor, onValueChange = aoMudar, label = { Text(rotulo) }, singleLine = true, isError = erro != null,
        supportingText = erro?.let { { Text(it) } },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

fun Context.tamanhoLegivel(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)
