package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.EstadoCatalogo
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.Kit
import io.github.victorchavespc.bornal.nucleo.ListaDeMapas
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PacoteDePlantas
import io.github.victorchavespc.bornal.nucleo.Projeto
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.semAcento
import java.text.DateFormat
import java.util.Date

/** [acervo] é nulo enquanto a pasta não foi lida. */
data class DadosBiblioteca(val acervo: List<Livro>?, val fila: List<Baixa>, val soWifi: Boolean, val novas: List<Pacote> = emptyList())

data class AcoesBiblioteca(
    val abrirLivro: (Livro) -> Unit = {},
    val montarKit: () -> Unit = {},
    val verCatalogo: () -> Unit = {},
    val verEspaco: () -> Unit = {},
    val abrirArquivo: () -> Unit = {},
    val baixarCodigo: () -> Unit = {},
    val pausar: (String) -> Unit = {},
    val continuar: (String) -> Unit = {},
    val desistir: (String) -> Unit = {},
    val baixar: (List<Pacote>) -> Unit = {},
    val mudarSoWifi: (Boolean) -> Unit = {},
)

/** "maxi", "nopic" e "mini" são os nomes do Kiwix para o tanto que cada arquivo traz. */
@StringRes private fun variante(pacote: String): Int? = when (pacote.substringAfter('/', "")) {
    "maxi" -> R.string.variante_completa
    "nopic" -> R.string.variante_texto
    "mini" -> R.string.variante_resumo
    else -> null
}

@Composable
private fun Livro.detalhe(): String = listOfNotNull(
    variante(pacote)?.let { stringResource(it) } ?: if (pacote.isEmpty()) stringResource(R.string.biblioteca_avulso) else null,
    versao.ifEmpty { null }?.mesEAno(), LocalContext.current.tamanhoLegivel(tamanho),
).joinToString(", ")

@Composable
private fun Pacote.detalhe(): String = listOfNotNull(variante(id)?.let { stringResource(it) }, versao.ifEmpty { null }?.mesEAno(), LocalContext.current.tamanhoLegivel(tamanho)).joinToString(", ")

/** "2026-05" vira "05/2026". */
fun String.mesEAno(): String = split("-").take(2).reversed().joinToString("/")

private val ESTANTES = listOf(
    Triple(TipoItem.BIBLIOTECA, R.string.biblioteca_livros, R.drawable.ic_biblioteca), Triple(TipoItem.DOCUMENTO, R.string.biblioteca_documentos, R.drawable.ic_documento), Triple(TipoItem.CODIGO, R.string.biblioteca_codigo, R.drawable.ic_codigo),
)

@Composable
fun TelaBiblioteca(dados: DadosBiblioteca, acoes: AcoesBiblioteca) {
    val acervo = dados.acervo.orEmpty()
    val semLivros = dados.acervo != null && acervo.none { it.tipo == TipoItem.BIBLIOTECA } && dados.fila.isEmpty()
    val baixando = dados.fila.any { it.situacao == Situacao.BAIXANDO }
    val duas = cabemDuas()
    TelaLista(titulo = stringResource(R.string.aba_biblioteca), acoes = { BotaoRedondo(R.drawable.ic_espaco, stringResource(R.string.espaco_titulo), aoTocar = acoes.verEspaco) }, entre = 3.dp, largura = if (cabemDuas()) LARGURA_LARGA else LARGURA_MAXIMA) {
        // No tablet, o que já é da pessoa à esquerda, e o que ela pode baixar à direita.
        if (duas) {
            item(contentType = "duas") {
                NaLargura(Modifier.padding(top = 5.dp)) {
                    EmDuas({
                        if (semLivros) SemLivros(acoes.montarKit)
                        for ((tipo, titulo, icone) in ESTANTES) acervo.filter { it.tipo == tipo }.takeIf { it.isNotEmpty() }?.let { itens ->
                            Parte(stringResource(titulo))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { itens.forEachIndexed { i, livro -> key(livro.caminho) { Linha(livro.nome, livro.detalhe(), icone, tipo.papel, formaNaLista(i, itens.size)) { acoes.abrirLivro(livro) } } } }
                        }
                    }, {
                        if (dados.fila.isNotEmpty()) Parte(stringResource(R.string.biblioteca_baixando))
                        dados.fila.forEach { key(it.pacote.id) { CartaoDeBaixa(it, baixando, dados.soWifi, acoes) } }
                        if (dados.novas.isNotEmpty()) LivrosNovos(dados.novas, acoes)
                        Parte(stringResource(R.string.biblioteca_mais))
                        MaisLivros(semLivros, acoes)
                        Grupo { Chave(stringResource(R.string.so_wifi), stringResource(R.string.so_wifi_texto), dados.soWifi, acoes.mudarSoWifi) }
                    })
                }
            }
            return@TelaLista
        }
        if (semLivros) item(contentType = "capa") {
            NaLargura(Modifier.padding(top = 5.dp)) { SemLivros(acoes.montarKit) }
        }
        if (dados.fila.isNotEmpty()) parte(R.string.biblioteca_baixando)
        items(dados.fila, key = { "baixa ${it.pacote.id}" }, contentType = { "baixa" }) { NaLargura(Modifier.padding(bottom = 7.dp).animateItem()) { CartaoDeBaixa(it, baixando, dados.soWifi, acoes) } }
        if (dados.novas.isNotEmpty()) item(contentType = "novas") {
            NaLargura(Modifier.padding(top = 9.dp)) { LivrosNovos(dados.novas, acoes) }
        }
        for ((tipo, titulo, icone) in ESTANTES) {
            val itens = acervo.filter { it.tipo == tipo }
            if (itens.isEmpty()) continue
            parte(titulo)
            itemsIndexed(itens, key = { _, livro -> livro.caminho }, contentType = { _, _ -> "livro" }) { i, livro ->
                NaLargura(Modifier.animateItem()) { Linha(livro.nome, livro.detalhe(), icone, tipo.papel, formaNaLista(i, itens.size)) { acoes.abrirLivro(livro) } }
            }
        }
        parte(R.string.biblioteca_mais)
        item(contentType = "mais") {
            NaLargura { MaisLivros(semLivros, acoes) }
        }
        item(contentType = "wifi") { NaLargura(Modifier.padding(top = 9.dp)) { Grupo { Chave(stringResource(R.string.so_wifi), stringResource(R.string.so_wifi_texto), dados.soWifi, acoes.mudarSoWifi) } } }
    }
}

@Composable
private fun SemLivros(aoMontar: () -> Unit) = Capa(stringResource(R.string.biblioteca_vazia_titulo), stringResource(R.string.biblioteca_vazia), R.drawable.gravura_livros, Papel.MILHO) {
    BotaoCheio(stringResource(R.string.biblioteca_montar), icone = R.drawable.ic_baixar, aoTocar = aoMontar)
}

@Composable
private fun LivrosNovos(novas: List<Pacote>, acoes: AcoesBiblioteca) = Cartao(stringResource(R.string.biblioteca_novas), Tom.AVISO) {
    novas.forEach { Text("${it.nome}: ${it.versao.mesEAno()}") }
    BotaoCheio(stringResource(R.string.biblioteca_atualizar, LocalContext.current.tamanhoLegivel(novas.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { acoes.baixar(novas) }
}

@Composable
private fun MaisLivros(semLivros: Boolean, acoes: AcoesBiblioteca) = Grupo {
    if (!semLivros) Linha(stringResource(R.string.biblioteca_montar), icone = R.drawable.ic_kit, aoTocar = acoes.montarKit)
    Linha(stringResource(R.string.biblioteca_catalogo), icone = R.drawable.ic_buscar, aoTocar = acoes.verCatalogo)
    Linha(stringResource(R.string.biblioteca_abrir), icone = R.drawable.ic_pasta, aoTocar = acoes.abrirArquivo)
    Linha(stringResource(R.string.biblioteca_baixar_codigo), icone = R.drawable.ic_codigo, aoTocar = acoes.baixarCodigo)
}

@Composable
fun CartaoDeBaixa(baixa: Baixa, haOutra: Boolean, soWifi: Boolean, acoes: AcoesBiblioteca) {
    val contexto = LocalContext.current
    val id = baixa.pacote.id
    val feito = contexto.tamanhoLegivel(baixa.feito)
    val falhou = baixa.situacao == Situacao.FALHOU
    var desistindo by rememberSaveable { mutableStateOf(false) }
    // Um toque sem querer jogaria fora horas de download.
    if (desistindo) Confirmar(
        stringResource(R.string.baixa_desistir_pergunta), stringResource(R.string.baixa_desistir), { desistindo = false },
        if (baixa.feito > 0) stringResource(R.string.baixa_desistir_texto, baixa.pacote.nome, feito) else stringResource(R.string.baixa_desistir_vazia, baixa.pacote.nome),
        manter = stringResource(R.string.baixa_manter),
    ) { desistindo = false; acoes.desistir(id) }
    Cartao(tom = if (falhou) Tom.ERRO else Tom.NEUTRO) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (falhou) Icon(painterResource(R.drawable.ic_erro), null, Modifier.size(32.dp)) else Selo(R.drawable.ic_baixar, baixa.pacote.tipo.papel)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(baixa.pacote.nome, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text(
                    when (baixa.situacao) {
                        Situacao.BAIXANDO -> if (baixa.total > 0 && baixa.feito >= baixa.total) stringResource(R.string.baixa_conferindo)
                        else if (baixa.total > 0) stringResource(R.string.baixa_andamento, feito, contexto.tamanhoLegivel(baixa.total)) else feito
                        Situacao.NA_FILA -> stringResource(if (haOutra) R.string.baixa_vez else if (soWifi) R.string.baixa_fila_wifi else R.string.baixa_fila)
                        Situacao.PAUSADO -> stringResource(R.string.baixa_pausada, feito)
                        Situacao.FALHOU -> stringResource(baixa.falha.texto())
                    },
                    style = MaterialTheme.typography.bodyMedium, color = if (falhou) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (baixa.total > 0 && baixa.feito > 0) Andamento(baixa.feito.toFloat() / baixa.total)
        if (baixa.situacao == Situacao.BAIXANDO) Text(stringResource(R.string.baixando_pode_sair), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PeDoCartao {
            if (baixa.situacao == Situacao.BAIXANDO || baixa.situacao == Situacao.NA_FILA) BotaoLeve(stringResource(R.string.baixa_pausar), icone = R.drawable.ic_pausar) { acoes.pausar(id) }
            else BotaoLeve(stringResource(R.string.baixa_continuar), icone = R.drawable.ic_comecar) { acoes.continuar(id) }
            BotaoLeve(stringResource(R.string.baixa_desistir), icone = R.drawable.ic_fechar) { desistindo = true }
        }
    }
}

/** O que mostrar enquanto a lista de livros não chega. */
@Composable
private fun SemCatalogo(estado: EstadoCatalogo, aoTentar: () -> Unit) {
    if (estado == EstadoCatalogo.Lendo) Trabalhando(stringResource(R.string.catalogo_lendo))
    if (estado == EstadoCatalogo.SemInternet) Vazio(R.drawable.gravura_livros, stringResource(R.string.catalogo_sem_internet)) { BotaoContorno(stringResource(R.string.catalogo_tentar), aoTocar = aoTentar) }
}

private const val GIGA = 1_000_000_000L

@Composable
fun TelaKit(estado: EstadoCatalogo, livre: Long, jaTem: Set<String>, aoVoltar: () -> Unit, aoTentar: () -> Unit, mapas: ListaDeMapas? = null, onde: Lugar? = null, voz: Pacote? = null, extras: List<Pacote> = emptyList(), aoBaixar: (List<Pacote>) -> Unit) {
    val contexto = LocalContext.current
    val opcoes = remember(livre) { listOf(1L, 3L, 10L, 20L).map { it * GIGA }.filter { it < livre }.ifEmpty { listOf(GIGA) } }
    // Começa pelo kit padrão: 10 GB levam a Wikipédia inteira em texto.
    var espaco by rememberSaveable(opcoes) { mutableStateOf(opcoes.lastOrNull { it <= 10 * GIGA } ?: opcoes.first()) }
    // Com a posição já liberada, começa pelo estado da pessoa.
    var escolhidos by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val sugerido = remember(mapas, onde) { onde?.let { mapas?.perto(it) }?.firstOrNull()?.sigla }
    val siglas = escolhidos ?: listOfNotNull(sugerido)
    val doMapa = mapas?.estados.orEmpty().filter { it.sigla in siglas }.flatMap { mapas!!.essencial(it) }.distinctBy { it.id }
    val pronto = estado as? EstadoCatalogo.Pronto
    val cabe = remember(pronto, espaco, doMapa) { pronto?.let { Kit.montar(it.pacotes, espaco, doMapa, voz, extras) }.orEmpty() }
    val faltam = cabe.filter { it.id !in jaTem }
    Tela(
        titulo = stringResource(R.string.kit_titulo), aoVoltar = aoVoltar,
        rodape = if (faltam.isEmpty()) null else ({ BotaoCheio(stringResource(R.string.kit_baixar, contexto.tamanhoLegivel(faltam.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { aoBaixar(faltam) } }),
    ) {
        if (pronto == null) { SemCatalogo(estado, aoTentar); return@Tela }
        Parte(stringResource(R.string.kit_quanto))
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opcoes.forEach { opcao -> Ficha(contexto.tamanhoLegivel(opcao), opcao == espaco) { espaco = opcao } }
        }
        Text(stringResource(R.string.kit_livre, contexto.tamanhoLegivel(livre)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mapas != null) {
            Parte(stringResource(R.string.kit_mapas))
            Text(stringResource(R.string.kit_mapas_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                mapas.estados.sortedBy { it.sigla }.forEach { e ->
                    Ficha(e.sigla, e.sigla in siglas, Modifier.semantics { contentDescription = e.nome }) { escolhidos = if (e.sigla in siglas) siglas - e.sigla else siglas + e.sigla }
                }
            }
        }
        if (cabe.isEmpty()) Text(stringResource(R.string.kit_nada)) else Cartao(stringResource(R.string.kit_leva)) {
            val (mapasQueCabem, outros) = cabe.partition { it in doMapa }
            val (falas, livros) = outros.partition { it == voz || it in extras }
            falas.forEach {
                val (nome, icone) = when (it) {
                    voz -> R.string.kit_voz to R.drawable.ic_voz
                    PacoteDePlantas.ATUAL -> R.string.kit_plantas to R.drawable.ic_planta
                    else -> R.string.kit_ditado to R.drawable.ic_microfone
                }
                ItemDoKit(stringResource(nome), contexto.tamanhoLegivel(it.tamanho), icone, TipoItem.IA.papel, it.id in jaTem)
            }
            if (mapasQueCabem.isNotEmpty()) ItemDoKit(stringResource(R.string.kit_mapas_nome, mapas!!.estados.filter { it.sigla in siglas }.joinToString(", ") { it.nome }), contexto.tamanhoLegivel(mapasQueCabem.sumOf { it.tamanho }), R.drawable.ic_mapa, TipoItem.MAPA.papel, mapasQueCabem.all { it.id in jaTem })
            livros.forEach { ItemDoKit(it.nome, it.detalhe(), R.drawable.ic_biblioteca, TipoItem.BIBLIOTECA.papel, it.id in jaTem) }
        }
        if (doMapa.isNotEmpty() && cabe.none { it in doMapa }) Text(stringResource(R.string.kit_mapas_nao_cabem, contexto.tamanhoLegivel(doMapa.sumOf { it.tamanho })), color = MaterialTheme.colorScheme.error)
        if (faltam.isEmpty() && cabe.isNotEmpty()) Miudo(stringResource(R.string.kit_tudo_aqui), R.drawable.ic_pronto)
    }
}

@Composable
private fun ItemDoKit(nome: String, detalhe: String, @DrawableRes icone: Int, papel: Papel, jaTem: Boolean) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Selo(icone, papel, 40.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(nome, style = MaterialTheme.typography.titleSmall)
        Text(detalhe, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (jaTem) Icon(painterResource(R.drawable.ic_pronto), stringResource(R.string.catalogo_na_pasta), Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
}

@Composable
fun TelaCatalogo(estado: EstadoCatalogo, naPasta: Set<String>, naFila: Set<String>, aoVoltar: () -> Unit, aoTentar: () -> Unit, aoBaixar: (Pacote) -> Unit) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var todos by rememberSaveable { mutableStateOf(false) }
    val pronto = estado as? EstadoCatalogo.Pronto
    // Os do kit vêm primeiro; o resto, em ordem de nome. Os manuais em inglês seguem a ordem deles.
    val doKit = remember(pronto) { pronto?.let { Kit.montar(it.pacotes, Long.MAX_VALUE) }.orEmpty() }
    val (portugues, ingles) = remember(pronto, consulta) {
        val termos = consulta.semAcento().split(' ').filter { it.isNotBlank() }
        val lugar = (doKit.map { it.id } + Kit.MANUAIS).withIndex().associate { it.value to it.index }
        pronto?.pacotes.orEmpty().filter { p -> val texto = "${p.nome} ${p.resumo} ${p.id}".semAcento(); termos.all { it in texto } }
            .sortedWith(compareBy({ lugar[it.id] ?: Int.MAX_VALUE }, { it.nome.semAcento() }, { it.tamanho }))
            .partition { "por" in it.idioma }
    }
    TelaLista(titulo = stringResource(R.string.catalogo_titulo), aoVoltar = aoVoltar, entre = 3.dp) {
        if (pronto == null) { item { NaLargura { SemCatalogo(estado, aoTentar) } }; return@TelaLista }
        item(key = "busca") { NaLargura(Modifier.padding(bottom = 9.dp)) { CampoDeBusca(consulta, stringResource(R.string.catalogo_procurar)) { consulta = it } } }
        fun livros(quais: List<Pacote>) = itemsIndexed(quais, key = { _, p -> p.id }, contentType = { _, _ -> "livro" }) { i, p ->
            NaLargura { LinhaDeCatalogo(p, if (p.id in naPasta) R.string.catalogo_na_pasta else if (p.id in naFila) R.string.catalogo_na_fila else null, formaNaLista(i, quais.size)) { aoBaixar(p) } }
        }
        if (consulta.isNotBlank()) {
            if (portugues.isEmpty() && ingles.isEmpty()) item { NaLargura { Text(stringResource(R.string.catalogo_nada), Modifier.padding(8.dp)) } }
            if (ingles.isNotEmpty()) { parte(R.string.catalogo_ingles); livros(ingles) }
            if (portugues.isNotEmpty()) { parte(R.string.catalogo_portugues); livros(portugues) }
        } else {
            item(key = "quais") { NaLargura(Modifier.padding(bottom = 9.dp)) { Seletor(listOf(stringResource(R.string.catalogo_essencial), stringResource(R.string.catalogo_todos)), if (todos) 1 else 0) { todos = it == 1 } } }
            if (todos) livros(portugues) else livros(doKit)
            if (ingles.isNotEmpty()) {
                parte(R.string.catalogo_ingles)
                item(key = "aviso") { NaLargura(Modifier.padding(bottom = 9.dp)) { Text(stringResource(R.string.catalogo_ingles_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                livros(ingles)
            }
        }
        item(key = "data") { NaLargura(Modifier.padding(top = 14.dp)) { Miudo(stringResource(R.string.catalogo_data, DateFormat.getDateInstance(DateFormat.SHORT).format(Date(pronto.consultadoEm)))) } }
    }
}

@Composable
private fun LinhaDeCatalogo(pacote: Pacote, @StringRes situacao: Int?, forma: Shape, aoBaixar: () -> Unit) = Surface(Modifier.fillMaxWidth(), forma, MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(pacote.nome, style = MaterialTheme.typography.titleMedium)
            if (pacote.resumo.isNotBlank()) Text(pacote.resumo, style = MaterialTheme.typography.bodyMedium)
            Text(pacote.detalhe(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (situacao != null) Text(stringResource(situacao), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        else BotaoRedondo(R.drawable.ic_baixar, stringResource(R.string.kit_baixar, pacote.nome), ligado = true, aoTocar = aoBaixar)
    }
}

data class DadosLivro(
    val livro: Livro, val artigos: Int = 0, val buscaNoTexto: Boolean = true, val estragado: Boolean = false,
    val marcadas: List<ResultadoDeLivro> = emptyList(), val achados: List<ResultadoDeLivro>? = null,
)

/** A frente do livro: procurar, página inicial, páginas marcadas. */
@Composable
fun TelaLivro(dados: DadosLivro, consulta: String, aoVoltar: () -> Unit, aoProcurar: (String) -> Unit, aoAbrir: (String?) -> Unit, aoAcaso: () -> Unit, aoApagar: (() -> Unit)?, acoes: @Composable RowScope.() -> Unit = {}) {
    var apagando by rememberSaveable { mutableStateOf(false) }
    val livro = dados.livro
    TelaLista(
        titulo = livro.nome, aoVoltar = aoVoltar, entre = 3.dp,
        acoes = {
            acoes()
            if (aoApagar != null) BotaoRedondo(R.drawable.ic_apagar, stringResource(R.string.livro_apagar)) { apagando = true }
        },
    ) {
        if (dados.estragado) {
            item { NaLargura { Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.livro_estragado)) } } }
            return@TelaLista
        }
        item(key = "busca") { NaLargura(Modifier.padding(bottom = 9.dp)) { CampoDeBusca(consulta, stringResource(R.string.livro_procurar), aoMudar = aoProcurar) } }
        if (consulta.isNotBlank()) {
            val achados = dados.achados
            if (achados != null && achados.isEmpty()) item { NaLargura { Text(stringResource(R.string.busca_nada), Modifier.padding(8.dp)) } }
            itemsIndexed(achados.orEmpty(), contentType = { _, _ -> "achado" }) { i, achado -> NaLargura { Linha(achado.titulo, forma = formaNaLista(i, achados!!.size)) { aoAbrir(achado.caminho) } } }
            return@TelaLista
        }
        if (!dados.buscaNoTexto) item { NaLargura(Modifier.padding(bottom = 9.dp)) { Miudo(stringResource(R.string.livro_sem_indice)) } }
        item {
            NaLargura {
                Grupo {
                    Linha(stringResource(R.string.livro_inicio), icone = R.drawable.ic_casa, papel = livro.tipo.papel) { aoAbrir(null) }
                    if (dados.artigos > 1) Linha(stringResource(R.string.livro_acaso), icone = R.drawable.ic_acaso, papel = livro.tipo.papel, aoTocar = aoAcaso)
                }
            }
        }
        if (dados.marcadas.isNotEmpty()) parte(R.string.livro_marcadas)
        itemsIndexed(dados.marcadas, contentType = { _, _ -> "marca" }) { i, marca -> NaLargura { Linha(marca.titulo, icone = R.drawable.ic_marcador, forma = formaNaLista(i, dados.marcadas.size)) { aoAbrir(marca.caminho) } } }
        item {
            NaLargura(Modifier.padding(top = 14.dp)) {
                LembreteDeRiscos(if (livro.deSaude) R.string.riscos_livro_de_saude else R.string.riscos_livro)
                Miudo(listOfNotNull(if (dados.artigos > 0 && livro.versao.isNotEmpty()) stringResource(R.string.livro_quantos, java.text.NumberFormat.getIntegerInstance().format(dados.artigos), livro.versao.mesEAno()) else null, livro.detalhe()).joinToString("\n"))
            }
        }
    }
    if (apagando && aoApagar != null) Confirmar(
        stringResource(R.string.livro_apagar_pergunta, livro.nome), stringResource(R.string.notas_apagar), { apagando = false },
        stringResource(R.string.livro_apagar_texto, LocalContext.current.tamanhoLegivel(livro.tamanho)),
    ) { apagando = false; aoApagar() }
}

/** O que cada sugestão é, para quem nunca ouviu falar. */
private val SOBRE = mapOf("torvalds/linux" to R.string.codigo_linux, "git/git" to R.string.codigo_git, "python/cpython" to R.string.codigo_python, "victorchavespc/bornal" to R.string.codigo_bornal)

@Composable
fun TelaBaixarCodigo(aoVoltar: () -> Unit, aoBaixar: (String) -> Unit) = Tela(titulo = stringResource(R.string.codigo_titulo), aoVoltar = aoVoltar) {
    var digitado by rememberSaveable { mutableStateOf("") }
    var errado by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.codigo_texto))
    Parte(stringResource(R.string.codigo_sugeridos))
    Grupo { Projeto.SUGERIDOS.forEach { projeto -> Linha(projeto, SOBRE[projeto]?.let { stringResource(it) }, R.drawable.ic_codigo, TipoItem.CODIGO.papel) { aoBaixar(projeto) } } }
    Parte(stringResource(R.string.codigo_endereco))
    Campo(digitado, { digitado = it; errado = false }, dica = stringResource(R.string.codigo_exemplo), apoio = if (errado) stringResource(R.string.codigo_invalido) else null, erro = errado, teclas = KeyboardOptions(keyboardType = KeyboardType.Uri))
    BotaoCheio(stringResource(R.string.codigo_baixar), habilitado = digitado.isNotBlank(), icone = R.drawable.ic_baixar) { Projeto.ler(digitado)?.let(aoBaixar) ?: run { errado = true } }
}

@StringRes
fun FalhaDeDownload?.texto(): Int = when (this) {
    FalhaDeDownload.SEM_ESPACO -> R.string.falha_baixa_espaco
    FalhaDeDownload.NAO_EXISTE -> R.string.falha_baixa_sumiu
    FalhaDeDownload.INSEGURO -> R.string.falha_baixa_insegura
    FalhaDeDownload.NAO_CONFERE, null -> R.string.falha_baixa_confere
}
