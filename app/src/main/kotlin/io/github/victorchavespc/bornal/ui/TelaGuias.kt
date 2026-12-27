package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Secao
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.semRepetir

@StringRes
fun Tema.nome() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> R.string.tema_primeiros_socorros
    Tema.SEM_SOCORRO -> R.string.tema_sem_socorro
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
    Tema.SEM_SOCORRO -> R.drawable.ic_sozinho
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
fun LinhaDeGuia(guia: Guia, aoTocar: () -> Unit) = Linha(guia.titulo, guia.resumo, guia.tema.icone(), guia.tema.papel, aoTocar = aoTocar)

/** O folheto aberto: a capa no alto e os guias embaixo. */
@Composable
fun TelaTema(tema: Tema, guias: List<Guia>, aoVoltar: () -> Unit, aoAbrir: (Guia) -> Unit) = TelaLista(titulo = stringResource(tema.nome()), aoVoltar = aoVoltar, entre = 3.dp, grande = false) {
    item(contentType = "capa") { NaLargura(Modifier.zIndex(1f).padding(bottom = 11.dp)) { Capa(stringResource(tema.nome()), pluralStringResource(R.plurals.guias_quantos, guias.size, guias.size), tema.gravura(), tema.papel) } }
    itemsIndexed(guias, key = { _, guia -> guia.id }, contentType = { _, _ -> "guia" }) { i, guia ->
        NaLargura(LocalPassagemDaCapa.current?.resto() ?: Modifier) { Linha(guia.titulo, guia.resumo, forma = formaNaLista(i, guias.size)) { aoAbrir(guia) } }
    }
}

/** [lendo] é nulo quando o aparelho não tem voz em português sem internet. */
@Composable
fun TelaGuia(
    guia: Guia, lendo: Boolean?, aoVoltar: () -> Unit, aoLer: () -> Unit, aoLigar: (String) -> Unit,
    aoSeguirPassos: () -> Unit, aoAbrirFonte: (String) -> Unit, aoVerSoro: (() -> Unit)? = null, parte: Int? = null,
    veja: List<Guia> = emptyList(), aoAbrirGuia: (Guia) -> Unit = {},
    /** Nulo onde não se salva nem se envia: com o celular bloqueado. */
    salvo: Boolean? = null, aoSalvar: () -> Unit = {}, aoEnviar: () -> Unit = {},
) = Tela(
    titulo = guia.titulo, aoVoltar = aoVoltar,
    acoes = {
        if (salvo != null) BotaoRedondo(if (salvo) R.drawable.ic_marcado else R.drawable.ic_marcador, stringResource(if (salvo) R.string.guia_dessalvar else R.string.guia_salvar), ligado = salvo, aoTocar = aoSalvar)
        if (lendo != null) BotaoRedondo(if (lendo) R.drawable.ic_parar else R.drawable.ic_voz, stringResource(if (lendo) R.string.parar_leitura else R.string.ler_em_voz_alta), aoTocar = aoLer)
    },
    // Em emergência, ligar e seguir os passos ficam no polegar, por mais que a pessoa role.
    rodape = guia.ligar?.let { numero ->
        {
            if (LocalNaColuna.current || LocalDensity.current.fontScale > 1.3f) { BotaoSocorro(ligarPara(numero)) { aoLigar(numero) }; BotaoCheio(stringResource(R.string.guia_seguir), icone = R.drawable.ic_comecar, aoTocar = aoSeguirPassos) }
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotaoSocorro(ligarPara(numero), Modifier.weight(1f)) { aoLigar(numero) }
                Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.guia_seguir), altura = 60.dp, aoTocar = aoSeguirPassos) }
            }
        }
    },
) {
    Text(guia.resumo, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    LembreteDeRiscos(if (guia.tema == Tema.PRIMEIROS_SOCORROS || guia.tema == Tema.SEM_SOCORRO) R.string.riscos_guia_de_saude else R.string.riscos_guia)
    aoVerSoro?.let { BotaoContorno(stringResource(R.string.soro_titulo), icone = R.drawable.ic_soro, aoTocar = it) }
    guia.secoes.forEachIndexed { i, secao -> if (i == parte) Citada { UmaSecao(secao, guia.tema.papel) } else UmaSecao(secao, guia.tema.papel) }
    if (veja.isNotEmpty()) {
        Parte(stringResource(R.string.guia_veja))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            veja.forEachIndexed { i, outro -> Linha(outro.titulo, outro.resumo, outro.tema.icone(), outro.tema.papel, formaNaLista(i, veja.size)) { aoAbrirGuia(outro) } }
        }
    }
    Cartao(stringResource(R.string.guia_fontes)) {
        Text(stringResource(R.string.guia_consulta, guia.consulta.split("-").reversed().joinToString("/")), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        guia.fontes.forEach { fonte -> Ligacao(fonte.nome) { aoAbrirFonte(fonte.endereco) } }
    }
    if (salvo != null) BotaoContorno(stringResource(R.string.guia_enviar), icone = R.drawable.ic_enviar, aoTocar = aoEnviar)
}

/** O que não fazer vem num cartão de alerta, e o que fazer sem socorro, num de destaque: quem lê correndo não pode confundir com um passo. */
@Composable
private fun UmaSecao(secao: Secao, papel: Papel) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val itens: @Composable () -> Unit = { secao.itens.forEachIndexed { i, item -> Marcado(item, explicacao = secao.explicaItens[i]); secao.dosItens.semRepetir(i)?.let { Quadro(it, papel) } } }
    val corpo: @Composable () -> Unit = {
        secao.texto.forEach { Text(it.comTelefoneInteiro(), style = MaterialTheme.typography.bodyLarge) }
        secao.passos.forEachIndexed { i, passo -> Numerado(i + 1, passo, explicacao = secao.explicaPassos[i]); secao.dosPassos.semRepetir(i)?.let { Quadro(it, papel) } }
    }
    when {
        secao.titulo.proibe() -> Cartao(secao.titulo, Tom.ERRO) { corpo(); secao.itens.forEachIndexed { i, item -> Vetado(item, secao.explicaItens[i]) } }
        secao.sozinho -> Cartao(secao.titulo, Tom.AVISO) { corpo(); itens() }
        else -> { Parte(secao.titulo); corpo(); itens() }
    }
}

internal fun String.proibe() = startsWith("Não ") || startsWith("Nunca")

/** Uma seção que a busca trouxe em texto corrido volta a sair como no guia. */
@Composable
internal fun SecaoEmTexto(texto: String, proibida: Boolean) = texto.lines().filter { it.isNotBlank() }.forEach { linha ->
    val passo = PASSO.matchEntire(linha)?.destructured
    when {
        passo != null -> passo.let { (numero, resto) -> Numerado(numero.toInt(), resto) }
        !linha.startsWith("- ") -> Text(linha.comTelefoneInteiro(), style = MaterialTheme.typography.bodyLarge)
        proibida -> Vetado(linha.drop(2))
        else -> Marcado(linha.drop(2))
    }
}

private val PASSO = Regex("""(\d{1,2})\. (.+)""")

@Composable
private fun Vetado(texto: String, explicacao: String? = null) = Row(Modifier.fillMaxWidth()) {
    Icon(painterResource(R.drawable.ic_fechar), null, Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.error)
    ComExplicacao(texto, explicacao, Modifier.padding(start = 10.dp), MaterialTheme.typography.bodyLarge, LocalContentColor.current)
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
