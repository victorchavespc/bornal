package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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

@Composable
fun TelaBiblioteca(dados: DadosBiblioteca, acoes: AcoesBiblioteca, barra: @Composable () -> Unit = {}) = Tela(
    titulo = stringResource(R.string.aba_biblioteca), barra = barra,
    acoes = { IconButton(onClick = acoes.verEspaco) { Icon(painterResource(R.drawable.ic_espaco), stringResource(R.string.espaco_titulo)) } },
) {
    if (dados.fila.isNotEmpty()) {
        Parte(stringResource(R.string.biblioteca_baixando))
        val baixando = dados.fila.any { it.situacao == Situacao.BAIXANDO }
        dados.fila.forEach { CartaoDeBaixa(it, baixando, dados.soWifi, acoes) }
    }
    val semLivros = dados.acervo != null && dados.acervo.none { it.tipo == TipoItem.BIBLIOTECA } && dados.fila.isEmpty()
    if (semLivros) Cartao(stringResource(R.string.biblioteca_vazia_titulo), Tom.AVISO) {
        Text(stringResource(R.string.biblioteca_vazia))
        BotaoCheio(stringResource(R.string.biblioteca_montar), icone = R.drawable.ic_baixar, aoTocar = acoes.montarKit)
    }
    @Composable fun parte(tipo: TipoItem, @StringRes titulo: Int, @DrawableRes icone: Int) {
        val itens = dados.acervo.orEmpty().filter { it.tipo == tipo }
        if (itens.isNotEmpty()) Parte(stringResource(titulo))
        itens.forEach { Linha(it.nome, it.detalhe(), icone) { acoes.abrirLivro(it) } }
    }
    parte(TipoItem.BIBLIOTECA, R.string.biblioteca_livros, R.drawable.ic_biblioteca)
    parte(TipoItem.DOCUMENTO, R.string.biblioteca_documentos, R.drawable.ic_documento)
    parte(TipoItem.CODIGO, R.string.biblioteca_codigo, R.drawable.ic_codigo)
    if (dados.novas.isNotEmpty()) Cartao(stringResource(R.string.biblioteca_novas), Tom.AVISO) {
        dados.novas.forEach { Text("${it.nome}: ${it.versao.mesEAno()}") }
        BotaoCheio(stringResource(R.string.biblioteca_atualizar, LocalContext.current.tamanhoLegivel(dados.novas.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { acoes.baixar(dados.novas) }
    }
    Parte(stringResource(R.string.biblioteca_mais))
    if (!semLivros) BotaoContorno(stringResource(R.string.biblioteca_montar), aoTocar = acoes.montarKit)
    BotaoContorno(stringResource(R.string.biblioteca_catalogo), aoTocar = acoes.verCatalogo)
    BotaoContorno(stringResource(R.string.biblioteca_abrir), aoTocar = acoes.abrirArquivo)
    BotaoContorno(stringResource(R.string.biblioteca_baixar_codigo), aoTocar = acoes.baixarCodigo)
    Cartao { Chave(stringResource(R.string.so_wifi), stringResource(R.string.so_wifi_texto), dados.soWifi, acoes.mudarSoWifi) }
}

@Composable
fun CartaoDeBaixa(baixa: Baixa, haOutra: Boolean, soWifi: Boolean, acoes: AcoesBiblioteca) {
    val contexto = LocalContext.current
    val id = baixa.pacote.id
    val feito = contexto.tamanhoLegivel(baixa.feito)
    Cartao(baixa.pacote.nome, if (baixa.situacao == Situacao.FALHOU) Tom.ERRO else Tom.NEUTRO) {
        Text(
            when (baixa.situacao) {
                Situacao.BAIXANDO -> if (baixa.total > 0 && baixa.feito >= baixa.total) stringResource(R.string.baixa_conferindo)
                else if (baixa.total > 0) stringResource(R.string.baixa_andamento, feito, contexto.tamanhoLegivel(baixa.total)) else feito
                Situacao.NA_FILA -> stringResource(if (haOutra) R.string.baixa_vez else if (soWifi) R.string.baixa_fila_wifi else R.string.baixa_fila)
                Situacao.PAUSADO -> stringResource(R.string.baixa_pausada, feito)
                Situacao.FALHOU -> stringResource(
                    baixa.falha.texto(),
                )
            },
        )
        if (baixa.total > 0 && baixa.feito > 0) LinearProgressIndicator(progress = { (baixa.feito.toFloat() / baixa.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        if (baixa.situacao == Situacao.BAIXANDO) Text(stringResource(R.string.baixando_pode_sair), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth()) {
            if (baixa.situacao == Situacao.BAIXANDO || baixa.situacao == Situacao.NA_FILA) TextButton(onClick = { acoes.pausar(id) }) { Text(stringResource(R.string.baixa_pausar)) }
            else TextButton(onClick = { acoes.continuar(id) }) { Text(stringResource(R.string.baixa_continuar)) }
            TextButton(onClick = { acoes.desistir(id) }) { Text(stringResource(R.string.baixa_desistir)) }
        }
    }
}

/** Fica com o catálogo na mão, ou explica por que ainda não tem. */
@Composable
private fun ComCatalogo(estado: EstadoCatalogo, aoTentar: () -> Unit, conteudo: @Composable (EstadoCatalogo.Pronto) -> Unit) = when (estado) {
    EstadoCatalogo.Lendo -> Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(28.dp))
        Text(stringResource(R.string.catalogo_lendo), Modifier.padding(start = 16.dp))
    }
    EstadoCatalogo.SemInternet -> Cartao {
        Text(stringResource(R.string.catalogo_sem_internet))
        BotaoContorno(stringResource(R.string.catalogo_tentar), aoTocar = aoTentar)
    }
    is EstadoCatalogo.Pronto -> conteudo(estado)
}

private const val GIGA = 1_000_000_000L

@Composable
fun TelaKit(estado: EstadoCatalogo, livre: Long, jaTem: Set<String>, aoVoltar: () -> Unit, aoTentar: () -> Unit, mapas: ListaDeMapas? = null, onde: Lugar? = null, aoBaixar: (List<Pacote>) -> Unit) = Tela(titulo = stringResource(R.string.kit_titulo), aoVoltar = aoVoltar) {
    val contexto = LocalContext.current
    ComCatalogo(estado, aoTentar) { pronto ->
        val opcoes = remember(livre) { listOf(1L, 3L, 10L, 20L).map { it * GIGA }.filter { it < livre }.ifEmpty { listOf(GIGA) } }
        // Começa pelo kit padrão: 10 GB levam a Wikipédia inteira em texto.
        var espaco by rememberSaveable(opcoes) { mutableStateOf(opcoes.lastOrNull { it <= 10 * GIGA } ?: opcoes.first()) }
        Text(stringResource(R.string.kit_quanto), style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            opcoes.forEach { opcao -> FilterChip(selected = opcao == espaco, onClick = { espaco = opcao }, label = { Text(contexto.tamanhoLegivel(opcao)) }) }
        }
        Text(stringResource(R.string.kit_livre, contexto.tamanhoLegivel(livre)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val siglas = if (mapas == null) emptyList() else EscolherEstados(mapas, onde)
        val doMapa = mapas?.estados.orEmpty().filter { it.sigla in siglas }.flatMap { mapas!!.essencial(it) }.distinctBy { it.id }
        val cabe = remember(pronto, espaco, doMapa) { Kit.montar(pronto.pacotes, espaco, doMapa) }
        val faltam = cabe.filter { it.id !in jaTem }
        if (cabe.isEmpty()) Text(stringResource(R.string.kit_nada)) else Cartao(stringResource(R.string.kit_leva)) {
            val (mapasQueCabem, livros) = cabe.partition { it in doMapa }
            if (mapasQueCabem.isNotEmpty()) ItemDoKit(stringResource(R.string.kit_mapas_nome, mapas!!.estados.filter { it.sigla in siglas }.joinToString(", ") { it.nome }), contexto.tamanhoLegivel(mapasQueCabem.sumOf { it.tamanho }), if (mapasQueCabem.all { it.id in jaTem }) R.drawable.ic_pronto else R.drawable.ic_mapa)
            livros.forEach { ItemDoKit(it.nome, it.detalhe(), if (it.id in jaTem) R.drawable.ic_pronto else R.drawable.ic_biblioteca) }
        }
        if (doMapa.isNotEmpty() && cabe.none { it in doMapa }) Text(stringResource(R.string.kit_mapas_nao_cabem, contexto.tamanhoLegivel(doMapa.sumOf { it.tamanho })), color = MaterialTheme.colorScheme.error)
        if (faltam.isNotEmpty()) BotaoCheio(stringResource(R.string.kit_baixar, contexto.tamanhoLegivel(faltam.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { aoBaixar(faltam) }
        else if (cabe.isNotEmpty()) Text(stringResource(R.string.kit_tudo_aqui))
    }
}

@Composable
private fun ItemDoKit(nome: String, detalhe: String, @DrawableRes icone: Int) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icone), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
    androidx.compose.foundation.layout.Column(Modifier.padding(start = 12.dp)) {
        Text(nome, style = MaterialTheme.typography.titleSmall)
        Text(detalhe, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Os estados que vão no kit. Com a posição já liberada, começa pelo da pessoa. */
@Composable
private fun EscolherEstados(mapas: ListaDeMapas, onde: Lugar?): List<String> {
    var escolhidos by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val sugerido = remember(mapas, onde) { onde?.let(mapas::perto)?.firstOrNull()?.sigla }
    val siglas = escolhidos ?: listOfNotNull(sugerido)
    Text(stringResource(R.string.kit_mapas), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.kit_mapas_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        mapas.estados.sortedBy { it.sigla }.forEach { e ->
            FilterChip(selected = e.sigla in siglas, onClick = { escolhidos = if (e.sigla in siglas) siglas - e.sigla else siglas + e.sigla }, label = { Text(e.sigla, Modifier.semantics { contentDescription = e.nome }) })
        }
    }
    return siglas
}

@Composable
fun TelaCatalogo(estado: EstadoCatalogo, naPasta: Set<String>, naFila: Set<String>, aoVoltar: () -> Unit, aoTentar: () -> Unit, aoBaixar: (Pacote) -> Unit) = Tela(titulo = stringResource(R.string.catalogo_titulo), aoVoltar = aoVoltar) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var quantos by rememberSaveable { mutableIntStateOf(POR_VEZ) }
    ComCatalogo(estado, aoTentar) { pronto ->
        OutlinedTextField(
            value = consulta, onValueChange = { consulta = it; quantos = POR_VEZ }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.catalogo_procurar)) }, leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
        )
        val achados = remember(pronto, consulta) {
            val termos = consulta.semAcento().split(' ').filter { it.isNotBlank() }
            // Os do kit vêm primeiro; o resto, em ordem de nome.
            val preferidos = Kit.montar(pronto.pacotes, Long.MAX_VALUE).map { it.id }
            pronto.pacotes.filter { p -> val texto = "${p.nome} ${p.resumo} ${p.id}".semAcento(); termos.all { it in texto } }
                .sortedWith(compareBy({ p -> preferidos.indexOf(p.id).let { if (it < 0) Int.MAX_VALUE else it } }, { it.nome.semAcento() }, { it.tamanho }))
        }
        if (achados.isEmpty()) Text(stringResource(R.string.catalogo_nada))
        val (portugues, ingles) = achados.partition { "por" in it.idioma }
        @Composable fun linha(p: Pacote) = LinhaDeCatalogo(p, if (p.id in naPasta) R.string.catalogo_na_pasta else if (p.id in naFila) R.string.catalogo_na_fila else null) { aoBaixar(p) }
        if (ingles.isNotEmpty() && consulta.isNotBlank()) { Parte(stringResource(R.string.catalogo_ingles)); ingles.forEach { linha(it) } }
        if (portugues.isNotEmpty()) {
            Parte(stringResource(R.string.catalogo_portugues))
            portugues.take(quantos).forEach { linha(it) }
            if (portugues.size > quantos) BotaoContorno(stringResource(R.string.catalogo_mostrar_mais)) { quantos += POR_VEZ }
        }
        if (ingles.isNotEmpty() && consulta.isBlank()) { Parte(stringResource(R.string.catalogo_ingles)); Text(stringResource(R.string.catalogo_ingles_aviso)); ingles.forEach { linha(it) } }
        Text(stringResource(R.string.catalogo_data, DateFormat.getDateInstance(DateFormat.SHORT).format(Date(pronto.consultadoEm))), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val POR_VEZ = 15

@Composable
private fun LinhaDeCatalogo(pacote: Pacote, @StringRes situacao: Int?, aoBaixar: () -> Unit) = Cartao(pacote.nome) {
    if (pacote.resumo.isNotBlank()) Text(pacote.resumo, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(pacote.detalhe(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (situacao != null) Text(stringResource(situacao), color = MaterialTheme.colorScheme.primary)
        else IconButton(onClick = aoBaixar) { Icon(painterResource(R.drawable.ic_baixar), stringResource(R.string.kit_baixar, pacote.nome), tint = MaterialTheme.colorScheme.primary) }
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
    Tela(
        titulo = livro.nome, aoVoltar = aoVoltar,
        acoes = {
            acoes()
            if (aoApagar != null) IconButton(onClick = { apagando = true }) { Icon(painterResource(R.drawable.ic_apagar), stringResource(R.string.livro_apagar)) }
        },
    ) {
        if (dados.estragado) {
            Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.livro_estragado)) }
            return@Tela
        }
        OutlinedTextField(
            value = consulta, onValueChange = aoProcurar, singleLine = true, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.livro_procurar)) }, leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
            trailingIcon = { if (consulta.isNotEmpty()) IconButton(onClick = { aoProcurar("") }) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.busca_limpar)) } },
        )
        if (consulta.isNotBlank()) {
            dados.achados?.forEach { achado -> Linha(achado.titulo) { aoAbrir(achado.caminho) } }
            if (dados.achados?.isEmpty() == true) Text(stringResource(R.string.busca_nada))
            return@Tela
        }
        if (!dados.buscaNoTexto) Text(stringResource(R.string.livro_sem_indice), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Linha(stringResource(R.string.livro_inicio), icone = R.drawable.ic_casa) { aoAbrir(null) }
        if (dados.artigos > 1) Linha(stringResource(R.string.livro_acaso), icone = R.drawable.ic_acaso, aoTocar = aoAcaso)
        if (dados.marcadas.isNotEmpty()) {
            Parte(stringResource(R.string.livro_marcadas))
            dados.marcadas.forEach { marca -> Linha(marca.titulo, icone = R.drawable.ic_marcador) { aoAbrir(marca.caminho) } }
        }
        Text(
            listOfNotNull(if (dados.artigos > 0 && livro.versao.isNotEmpty()) stringResource(R.string.livro_quantos, java.text.NumberFormat.getIntegerInstance().format(dados.artigos), livro.versao.mesEAno()) else null, livro.detalhe()).joinToString("\n"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (apagando && aoApagar != null) AlertDialog(
        onDismissRequest = { apagando = false },
        title = { Text(stringResource(R.string.livro_apagar_pergunta, livro.nome)) },
        text = { Text(stringResource(R.string.livro_apagar_texto, LocalContext.current.tamanhoLegivel(livro.tamanho))) },
        confirmButton = { TextButton(onClick = { apagando = false; aoApagar() }) { Text(stringResource(R.string.notas_apagar), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { apagando = false }) { Text(stringResource(R.string.cancelar)) } },
    )
}

/** O que cada sugestão é, para quem nunca ouviu falar. */
private val SOBRE = mapOf("torvalds/linux" to R.string.codigo_linux, "git/git" to R.string.codigo_git, "python/cpython" to R.string.codigo_python, "victorchavespc/bornal" to R.string.codigo_bornal)

@Composable
fun TelaBaixarCodigo(aoVoltar: () -> Unit, aoBaixar: (String) -> Unit) = Tela(titulo = stringResource(R.string.codigo_titulo), aoVoltar = aoVoltar) {
    var digitado by rememberSaveable { mutableStateOf("") }
    var errado by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.codigo_texto))
    Parte(stringResource(R.string.codigo_sugeridos))
    Projeto.SUGERIDOS.forEach { projeto -> Linha(projeto, SOBRE[projeto]?.let { stringResource(it) }, R.drawable.ic_baixar) { aoBaixar(projeto) } }
    Parte(stringResource(R.string.codigo_endereco))
    OutlinedTextField(
        digitado, { digitado = it; errado = false }, Modifier.fillMaxWidth(), singleLine = true, isError = errado, placeholder = { Text(stringResource(R.string.codigo_exemplo)) },
        supportingText = if (errado) ({ Text(stringResource(R.string.codigo_invalido)) }) else null,
    )
    BotaoCheio(stringResource(R.string.codigo_baixar), habilitado = digitado.isNotBlank(), icone = R.drawable.ic_baixar) { Projeto.ler(digitado)?.let(aoBaixar) ?: run { errado = true } }
}

@StringRes
fun FalhaDeDownload?.texto(): Int = when (this) {
    FalhaDeDownload.SEM_ESPACO -> R.string.falha_baixa_espaco
    FalhaDeDownload.NAO_EXISTE -> R.string.falha_baixa_sumiu
    FalhaDeDownload.INSEGURO -> R.string.falha_baixa_insegura
    FalhaDeDownload.NAO_CONFERE, null -> R.string.falha_baixa_confere
}
