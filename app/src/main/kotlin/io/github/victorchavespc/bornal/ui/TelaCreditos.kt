package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
