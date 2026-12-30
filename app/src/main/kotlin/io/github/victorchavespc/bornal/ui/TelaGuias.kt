package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Secao
import io.github.victorchavespc.bornal.nucleo.Tabela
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
    Tema.OFICIOS -> R.string.tema_oficios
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
    Tema.OFICIOS -> R.drawable.ic_oficios
    Tema.PESSOAS -> R.drawable.ic_pessoas
}

@Composable
fun LinhaDeGuia(guia: Guia, aoTocar: () -> Unit) = Linha(guia.titulo, guia.resumo, guia.tema.icone(), guia.tema.papel, aoTocar = aoTocar)

/** O folheto aberto: a capa no alto e os guias embaixo. */
@Composable
fun TelaTema(tema: Tema, guias: List<Guia>, aoVoltar: () -> Unit, aberto: String? = null, aoImprimir: (() -> Unit)? = null, aoAbrir: (Guia) -> Unit) = TelaLista(titulo = stringResource(tema.nome()), aoVoltar = aoVoltar, entre = 3.dp, grande = false) {
    item(contentType = "capa") { NaLargura(Modifier.zIndex(1f).padding(bottom = 11.dp)) { Capa(stringResource(tema.nome()), pluralStringResource(R.plurals.guias_quantos, guias.size, guias.size), tema.gravura(), tema.papel) } }
    itemsIndexed(guias, key = { _, guia -> guia.id }, contentType = { _, _ -> "guia" }) { i, guia ->
        NaLargura(LocalPassagemDaCapa.current?.resto() ?: Modifier) { Linha(guia.titulo, guia.resumo, forma = formaNaLista(i, guias.size), aberta = aberto?.let { it == guia.id }) { aoAbrir(guia) } }
    }
    if (aoImprimir != null && guias.isNotEmpty()) item(contentType = "imprimir") { NaLargura(Modifier.padding(top = 13.dp)) { BotaoImprimir(stringResource(R.string.imprimir_assunto), aoImprimir) } }
}

/** O que se lembra a quem lê o guia, no app, no Farol e no texto enviado. */
@get:StringRes
val Guia.lembrete: Int get() = if (tema == Tema.PRIMEIROS_SOCORROS || tema == Tema.SEM_SOCORRO || tema == Tema.BRASIL) R.string.riscos_guia_de_saude else R.string.riscos_guia

/** No tablet deitado, a lista fica à esquerda e o que ela abre, à direita. */
@Composable
fun ListaAoLado(lista: @Composable () -> Unit, aberto: @Composable () -> Unit) = Row(Modifier.fillMaxSize()) {
    val largura = LocalWindowInfo.current.containerDpSize.width
    val daLista = (largura * 0.36f).coerceIn(340.dp, 460.dp)
    Box(Modifier.width(daLista).fillMaxHeight()) { CompositionLocalProvider(LocalLarguraLivre provides daLista, content = lista) }
    val linha = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.weight(1f).fillMaxHeight().drawWithContent { drawContent(); drawLine(linha, Offset.Zero, Offset(0f, size.height), 1.dp.toPx()) }) {
        CompositionLocalProvider(LocalLarguraLivre provides largura - daLista, content = aberto)
    }
}

/** [lendo] é nulo quando o aparelho não tem voz em português sem internet. */
@Composable
fun TelaGuia(
    /** [aoVoltar] é nulo quando o guia está ao lado da lista: quem volta é ela. */
    guia: Guia, lendo: Boolean?, aoVoltar: (() -> Unit)?, aoLer: () -> Unit, aoLigar: (String) -> Unit,
    aoSeguirPassos: () -> Unit, aoAbrirFonte: (String) -> Unit, aoVerSoro: (() -> Unit)? = null, parte: Int? = null,
    veja: List<Guia> = emptyList(), aoAbrirGuia: (Guia) -> Unit = {},
    /** Nulo onde não se salva nem se envia: com o celular bloqueado. */
    salvo: Boolean? = null, aoSalvar: () -> Unit = {}, aoEnviar: () -> Unit = {},
    /** Nulo onde o aparelho não imprime. */
    aoImprimir: (() -> Unit)? = null,
    /** Nulo com o celular bloqueado, onde as ferramentas não abrem. */
    aoFerramenta: ((Ferramenta) -> Unit)? = null,
) = Tela(
    titulo = guia.titulo, aoVoltar = aoVoltar, largura = if (cabemDuas()) LARGURA_LARGA else LARGURA_MAXIMA,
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
    LembreteDeRiscos(guia.lembrete)
    aoVerSoro?.let { BotaoContorno(stringResource(R.string.soro_titulo), icone = R.drawable.ic_soro, aoTocar = it) }
    if (aoFerramenta != null) guia.ferramentas.map(Ferramenta::daRota).forEach { BotaoContorno(stringResource(it.titulo), icone = it.icone) { aoFerramenta(it) } }
    // Com duas colunas, o que não fazer fica à vista ao lado dos passos.
    val duas = cabemDuas()
    val aoLado = if (duas) guia.secoes.filter { it.titulo.proibe() } else emptyList()
    val secoes: @Composable (List<Secao>) -> Unit = { delas -> delas.forEach { secao -> if (secao === parte?.let(guia.secoes::getOrNull)) Citada { UmaSecao(secao, guia.tema.papel) } else UmaSecao(secao, guia.tema.papel) } }
    val resto: @Composable () -> Unit = { DepoisDasSecoes(guia, veja, aoAbrirGuia, aoAbrirFonte, aoEnviar.takeIf { salvo != null }, aoImprimir.takeIf { salvo != null }) }
    if (duas) EmDuas({ secoes(guia.secoes - aoLado.toSet()) }, { secoes(aoLado); resto() }, parteDaPrimeira = 0.58f)
    else { secoes(guia.secoes); resto() }
}

@Composable
private fun DepoisDasSecoes(guia: Guia, veja: List<Guia>, aoAbrirGuia: (Guia) -> Unit, aoAbrirFonte: (String) -> Unit, aoEnviar: (() -> Unit)?, aoImprimir: (() -> Unit)?) {
    if (veja.isNotEmpty()) {
        Parte(stringResource(R.string.guia_veja))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            veja.forEachIndexed { i, outro -> Linha(outro.titulo, outro.resumo, outro.tema.icone(), outro.tema.papel, formaNaLista(i, veja.size)) { aoAbrirGuia(outro) } }
        }
    }
    Cartao(stringResource(R.string.guia_fontes)) {
        guia.pratica?.let { Text(stringResource(R.string.guia_pratica, it), style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.guia_consulta, guia.consulta.split("-").reversed().joinToString("/")), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        guia.fontes.forEach { fonte -> Ligacao(fonte.nome) { aoAbrirFonte(fonte.endereco) } }
    }
    if (aoEnviar != null) BotaoContorno(stringResource(R.string.guia_enviar), icone = R.drawable.ic_enviar, aoTocar = aoEnviar)
    if (aoImprimir != null) BotaoImprimir(aoTocar = aoImprimir)
}

/** O que não fazer vem num cartão de alerta, e o que fazer sem socorro, num de destaque: quem lê correndo não pode confundir com um passo. */
@Composable
private fun UmaSecao(secao: Secao, papel: Papel) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val itens: @Composable () -> Unit = { secao.itens.forEachIndexed { i, item -> Marcado(item, explicacao = secao.explicaItens[i]); secao.dosItens.semRepetir(i)?.let { Quadro(it, papel) } } }
    val corpo: @Composable () -> Unit = {
        secao.texto.forEach { Text(it.comTelefoneInteiro(), style = MaterialTheme.typography.bodyLarge) }
        secao.passos.forEachIndexed { i, passo -> Numerado(i + 1, passo, explicacao = secao.explicaPassos[i]); secao.dosPassos.semRepetir(i)?.let { Quadro(it, papel) } }
    }
    val tabela: @Composable () -> Unit = { secao.tabela?.let { NaTabela(it) } }
    when {
        secao.titulo.proibe() -> Cartao(secao.titulo, Tom.ERRO) { corpo(); secao.itens.forEachIndexed { i, item -> Vetado(item, secao.explicaItens[i]) }; tabela() }
        secao.sozinho -> Cartao(secao.titulo, Tom.AVISO) { corpo(); itens(); tabela() }
        else -> { Parte(secao.titulo); corpo(); itens(); tabela() }
    }
}

/** Uma linha por caso, listrada para o olho não pular. Com letra enorme, cada linha vira um bloco, com o nome da coluna antes do valor. */
@Composable
private fun NaTabela(tabela: Tabela) {
    val cores = MaterialTheme.colorScheme
    val emBloco = LocalDensity.current.fontScale > (if (tabela.cabecalho.size > 2) 1.3f else 1.6f)
    // A coluna de texto comprido leva mais espaço, sem espremer as outras.
    val pesos = tabela.cabecalho.indices.map { c -> (tabela.linhas.map { it[c].length } + tabela.cabecalho[c].length).max().coerceIn(6, 26).toFloat() }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)) {
        if (!emBloco) Row(Modifier.fillMaxWidth().background(cores.surfaceContainerHighest).padding(horizontal = 16.dp, vertical = 10.dp).clearAndSetSemantics { }, Arrangement.spacedBy(12.dp)) {
            tabela.cabecalho.forEachIndexed { c, nome -> Text(nome, Modifier.weight(pesos[c]), style = MaterialTheme.typography.labelLarge, color = cores.onSurfaceVariant) }
        }
        tabela.linhas.forEachIndexed { i, linha ->
            val fundo = Modifier.fillMaxWidth().background(if (i % 2 == 0) cores.surfaceContainer else cores.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) { }
            if (emBloco) Column(fundo, Arrangement.spacedBy(2.dp)) {
                Text(linha[0], style = MaterialTheme.typography.titleMedium, color = cores.onSurface)
                (1..linha.lastIndex).forEach { c -> Text(if (linha.size > 2) "${tabela.cabecalho[c]}: ${linha[c]}" else linha[c], style = MaterialTheme.typography.bodyLarge, color = cores.onSurface) }
            } else Row(fundo, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                linha.forEachIndexed { c, valor -> Text(valor, Modifier.weight(pesos[c]), style = if (c == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge, color = cores.onSurface) }
            }
        }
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
