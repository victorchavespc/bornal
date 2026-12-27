package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R

/** De onde veio cada coisa que não foi feita para o Bornal. [licenca] é o nome do arquivo com o texto inteiro. */
data class Credito(val titulo: String, val texto: String, val licenca: String?) {
    companion object {
        private const val MARCA = "licença: "

        fun ler(arquivo: String): List<Credito> = arquivo.split(Regex("(?m)^# ")).filter(String::isNotBlank).map { parte ->
            val linhas = parte.trim().lines()
            Credito(linhas.first(), linhas.drop(1).filterNot { it.startsWith(MARCA) }.joinToString("\n"), linhas.firstOrNull { it.startsWith(MARCA) }?.removePrefix(MARCA))
        }
    }
}

@Composable
fun TelaCreditos(creditos: List<Credito>, aoVoltar: () -> Unit, aoLicenca: (String) -> Unit) = TelaLista(titulo = stringResource(R.string.creditos_titulo), aoVoltar = aoVoltar) {
    items(creditos, key = { it.titulo }, contentType = { "credito" }) { credito ->
        NaLargura {
            Cartao(credito.titulo) {
                Text(credito.texto, style = MaterialTheme.typography.bodyMedium)
                credito.licenca?.let { PeDoCartao { BotaoLeve(stringResource(R.string.creditos_licenca), icone = R.drawable.ic_documento) { aoLicenca(it) } } }
            }
        }
    }
}

@Composable
fun UsarCreditos(aoVoltar: () -> Unit) {
    var licenca by rememberSaveable { mutableStateOf<String?>(null) }
    val creditos = lerDosAssets("licencas/creditos.txt", Credito::ler) ?: return
    val aberta = licenca ?: return TelaCreditos(creditos, aoVoltar) { licenca = it }
    BackHandler { licenca = null }
    val paragrafos = lerDosAssets("licencas/$aberta.txt") { texto -> texto.trim().split(Regex("\\n\\s*\\n")).map { it.trim().replace(Regex("\\s+"), " ") } }.orEmpty()
    // A licença da biblioteca da IA tem milhares de parágrafos: só existe o que está à vista.
    TelaLista(titulo = stringResource(R.string.creditos_licenca), aoVoltar = { licenca = null }) { items(paragrafos) { NaLargura { Text(it) } } }
}

internal const val PONTO = "• "

/** Uma parte da política de privacidade. O mesmo arquivo é lido na página do projeto, por isso está em Markdown. */
data class ParteDaPolitica(val titulo: String, val linhas: List<String>) {
    companion object {
        /** O que vem antes do primeiro "## " fica com título vazio: a data em que as regras passam a valer. */
        fun ler(texto: String): List<ParteDaPolitica> = texto.split(Regex("(?m)^## ")).mapIndexed { i, parte ->
            val linhas = parte.lines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("# ") }.map { if (it.startsWith("- ")) PONTO + it.drop(2) else it }
            if (i == 0) ParteDaPolitica("", linhas) else ParteDaPolitica(linhas.first(), linhas.drop(1))
        }
    }
}

@Composable
fun TelaPrivacidade(partes: List<ParteDaPolitica>, aoVoltar: () -> Unit) = Tela(titulo = stringResource(R.string.privacidade_titulo), aoVoltar = aoVoltar) { Partes(partes) }

@Composable
private fun Partes(partes: List<ParteDaPolitica>) = partes.forEach { parte ->
    if (parte.titulo.isEmpty()) parte.linhas.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    else Cartao(parte.titulo) { parte.linhas.forEach { if (it.startsWith(PONTO)) Marcado(it.removePrefix(PONTO)) else Text(it.comTelefoneInteiro()) } }
}

@Composable
fun TelaRiscos(partes: List<ParteDaPolitica>, aoVoltar: () -> Unit) = Tela(titulo = stringResource(R.string.riscos_titulo), aoVoltar = aoVoltar) { Partes(partes) }

/** Uma vez, antes de tudo: o resumo à vista e o texto inteiro a um toque. Quem está numa emergência passa direto para SOCORRO. */
@Composable
fun TelaAceite(partes: List<ParteDaPolitica>, aoAceitar: () -> Unit, aoSocorro: () -> Unit) {
    var inteiro by rememberSaveable { mutableStateOf(false) }
    Tela(
        titulo = stringResource(R.string.riscos_antes),
        rodape = {
            BotaoCheio(stringResource(R.string.riscos_aceitar), aoTocar = aoAceitar)
            BotaoLeve(stringResource(R.string.riscos_emergencia), Modifier.fillMaxWidth(), perigo = true, icone = R.drawable.ic_socorro, aoTocar = aoSocorro)
        },
    ) {
        Gravura(R.drawable.gravura_bornal, MaterialTheme.colorScheme.secondary, 88.dp, Modifier.align(Alignment.CenterHorizontally))
        Partes(if (inteiro) partes else partes.filter { it.titulo.isNotEmpty() }.take(1))
        if (!inteiro) BotaoContorno(stringResource(R.string.riscos_ler), icone = R.drawable.ic_documento) { inteiro = true }
    }
}

@Composable
fun UsarPrivacidade(aoVoltar: () -> Unit) {
    TelaPrivacidade(lerDosAssets("privacidade.md", ParteDaPolitica::ler) ?: return, aoVoltar)
}

@Composable
fun UsarRiscos(aoVoltar: () -> Unit) {
    TelaRiscos(lerDosAssets(RISCOS, ParteDaPolitica::ler) ?: return, aoVoltar)
}

@Composable
fun UsarAceite(aoAceitar: () -> Unit, aoSocorro: () -> Unit) {
    TelaAceite(lerDosAssets(RISCOS, ParteDaPolitica::ler) ?: return, aoAceitar, aoSocorro)
}

const val RISCOS = "riscos.md"

/** Abre "Riscos e responsabilidade" de qualquer tela. Nulo com o celular bloqueado: ali só cabe o socorro. */
val LocalAbrirRiscos = staticCompositionLocalOf<(() -> Unit)?> { null }

/** O lembrete curto onde a pessoa vai agir: no alto do guia, na IA e na rota. Tocar abre o texto inteiro. */
@Composable
fun LembreteDeRiscos(@StringRes texto: Int, alerta: Boolean = false, comAtalho: Boolean = true) {
    val abrir = LocalAbrirRiscos.current.takeIf { comAtalho }
    val cor = if (alerta) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().then(if (abrir != null) Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = stringResource(R.string.riscos_titulo), onClick = abrir).heightIn(min = 48.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (alerta) R.drawable.ic_alerta else R.drawable.ic_info), null, Modifier.size(20.dp), tint = cor)
        Text(
            buildAnnotatedString {
                append(stringResource(texto))
                if (abrir != null) { append(' '); withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(stringResource(R.string.riscos_titulo)) } }
            },
            Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium, color = cor,
        )
    }
}

/** Quem faz o Bornal, e onde acompanhar. [aoFechar] nulo onde o cartão fica sempre, em Ajustes. O endereço só abre se a pessoa tocar. */
@Composable
fun CartaoDeQuemFez(aoSeguir: () -> Unit, aoFechar: (() -> Unit)? = null) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row {
            Image(painterResource(R.drawable.foto_de_quem_fez), null, Modifier.size(56.dp).clip(CircleShape))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(stringResource(R.string.quem_fez), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.quem_fez_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (aoFechar != null) BotaoRedondo(R.drawable.ic_fechar, stringResource(R.string.fechar), aoTocar = aoFechar)
        }
        Box(Modifier.padding(end = 6.dp)) { BotaoContorno(stringResource(R.string.quem_fez_seguir, PERFIL), icone = R.drawable.ic_mundo, aoTocar = aoSeguir) }
    }
}

private const val PERFIL = "@victorchaves_pc"
const val ENDERECO_DO_PERFIL = "https://x.com/victorchaves_pc"
