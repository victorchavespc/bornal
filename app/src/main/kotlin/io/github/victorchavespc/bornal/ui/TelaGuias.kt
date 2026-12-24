package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Tema

@StringRes
fun Tema.nome() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> R.string.tema_primeiros_socorros
    Tema.BRASIL -> R.string.tema_brasil
    Tema.AGUA -> R.string.tema_agua
    Tema.COMIDA -> R.string.tema_comida
    Tema.ABRIGO_E_FOGO -> R.string.tema_abrigo_e_fogo
    Tema.DESASTRES -> R.string.tema_desastres
    Tema.ORIENTACAO -> R.string.tema_orientacao
    Tema.ENERGIA_E_COMUNICACAO -> R.string.tema_energia_e_comunicacao
    Tema.PESSOAS -> R.string.tema_pessoas
}

@DrawableRes
fun Tema.icone() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> R.drawable.ic_socorros
    Tema.BRASIL -> R.drawable.ic_mapa
    Tema.AGUA -> R.drawable.ic_agua
    Tema.COMIDA -> R.drawable.ic_comida
    Tema.ABRIGO_E_FOGO -> R.drawable.ic_abrigo
    Tema.DESASTRES -> R.drawable.ic_desastre
    Tema.ORIENTACAO -> R.drawable.ic_bussola
    Tema.ENERGIA_E_COMUNICACAO -> R.drawable.ic_raio
    Tema.PESSOAS -> R.drawable.ic_pessoas
}

@Composable
fun LinhaDeGuia(guia: Guia, aoTocar: () -> Unit) = Linha(guia.titulo, guia.resumo, guia.tema.icone(), aoTocar)

@Composable
fun TelaTema(tema: Tema, guias: List<Guia>, aoVoltar: () -> Unit, aoAbrir: (Guia) -> Unit) =
    Tela(titulo = stringResource(tema.nome()), aoVoltar = aoVoltar) {
        guias.forEach { guia -> Linha(guia.titulo, guia.resumo) { aoAbrir(guia) } }
    }

/** [lendo] é nulo quando o aparelho não tem voz em português sem internet. */
@Composable
fun TelaGuia(
    guia: Guia, lendo: Boolean?, aoVoltar: () -> Unit, aoLer: () -> Unit, aoLigar: (String) -> Unit,
    aoSeguirPassos: () -> Unit, aoAbrirFonte: (String) -> Unit, aoVerSoro: (() -> Unit)? = null, parte: Int? = null,
) = Tela(
    titulo = guia.titulo, aoVoltar = aoVoltar,
    acoes = {
        if (lendo != null) IconButton(onClick = aoLer) {
            Icon(painterResource(if (lendo) R.drawable.ic_parar else R.drawable.ic_voz), stringResource(if (lendo) R.string.parar_leitura else R.string.ler_em_voz_alta))
        }
    },
) {
    Text(guia.resumo, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    if (guia.revisor == null) Text(stringResource(R.string.guia_nao_revisado), color = MaterialTheme.colorScheme.onSurfaceVariant)
    guia.ligar?.let { numero -> BotaoSocorro(ligarPara(numero)) { aoLigar(numero) } }
    if (guia.emergencia) BotaoCheio(stringResource(R.string.guia_seguir), icone = R.drawable.ic_comecar, aoTocar = aoSeguirPassos)
    aoVerSoro?.let { BotaoCheio(stringResource(R.string.soro_titulo), icone = R.drawable.ic_soro, aoTocar = it) }
    guia.secoes.forEachIndexed { i, secao ->
        if (i == parte) Citada { Parte(secao.titulo) } else Parte(secao.titulo)
        secao.texto.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        secao.passos.forEachIndexed { i, passo -> Item("${i + 1}.", passo) }
        secao.itens.forEach { Item("•", it) }
    }
    Cartao(stringResource(R.string.guia_fontes)) {
        guia.revisor?.let { Text(stringResource(R.string.guia_revisado, it), fontWeight = FontWeight.SemiBold) }
        Text(stringResource(R.string.guia_consulta, guia.consulta.split("-").reversed().joinToString("/")), color = MaterialTheme.colorScheme.onSurfaceVariant)
        guia.fontes.forEach { fonte ->
            TextButton(onClick = { aoAbrirFonte(fonte.endereco) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(fonte.nome, Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            }
        }
    }
}

/** Rola até aqui uma vez, ao abrir: é a parte que uma resposta citou. */
@Composable
private fun Citada(conteudo: @Composable () -> Unit) {
    val ponto = remember { BringIntoViewRequester() }
    var visto by rememberSaveable { mutableStateOf(false) }
    val altura = with(LocalDensity.current) { ALTURA_DA_PARTE.toPx() }
    LaunchedEffect(Unit) { if (!visto) { visto = true; ponto.bringIntoView(Rect(0f, 0f, 1f, altura)) } }
    Box(Modifier.bringIntoViewRequester(ponto)) { conteudo() }
}

/** Mostra o título e o começo do texto, não só a linha do título no pé da tela. */
private val ALTURA_DA_PARTE = 480.dp

@Composable
private fun Item(marca: String, texto: String) = Row(Modifier.fillMaxWidth()) {
    Text(marca, Modifier.widthIn(min = 28.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    Text(texto, style = MaterialTheme.typography.bodyLarge)
}
