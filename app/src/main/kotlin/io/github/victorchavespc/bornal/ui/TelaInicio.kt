package io.github.victorchavespc.bornal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem

data class ResumoPasta(val unica: Boolean, val tamanho: Long, val porTipo: Map<TipoItem, Long>, val problemas: Int)

data class DadosInicio(
    val versao: String,
    val pasta: ResumoPasta?,
    val atualizacao: EstadoAtualizacao,
    val guias: GuiasDoApp?,
    /** Preenchido só na primeira abertura depois de uma atualização. */
    val novidades: List<String> = emptyList(),
    val haCopia: Boolean = false,
    val senhaErrada: Boolean = false,
)

data class AcoesInicio(
    val socorro: () -> Unit = {},
    val abrirGuia: (Guia) -> Unit = {},
    val abrirTema: (Tema) -> Unit = {},
    val abrirFerramenta: (Ferramenta) -> Unit = {},
    val ativarPasta: () -> Unit = {},
    val atualizar: () -> Unit = {},
    val fecharNovidades: () -> Unit = {},
    val restaurar: (String) -> Unit = {},
    val dispensarCopia: () -> Unit = {},
    val abrirAjustes: () -> Unit = {},
)

@Composable
fun TelaInicio(dados: DadosInicio, acoes: AcoesInicio, barra: @Composable () -> Unit = {}) {
    var consulta by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = consulta.isNotEmpty()) { consulta = "" }
    Tela(
        titulo = stringResource(R.string.app_nome),
        barra = barra,
        acoes = { IconButton(onClick = acoes.abrirAjustes) { Icon(painterResource(R.drawable.ic_ajustes), stringResource(R.string.ajustes_titulo)) } },
    ) {
        BotaoGrandeDeSocorro(acoes.socorro)
        CampoDeBusca(consulta) { consulta = it }
        if (consulta.isNotBlank()) Resultados(consulta, dados.guias, acoes) else Kit(dados, acoes)
    }
}

@Composable
private fun BotaoGrandeDeSocorro(aoTocar: () -> Unit) {
    val cores = LocalCorDeSocorro.current
    Surface(onClick = aoTocar, shape = MaterialTheme.shapes.large, color = cores.fundo, contentColor = cores.frente, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 104.dp).padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_socorro), null, Modifier.size(48.dp))
            Column(Modifier.padding(start = 20.dp)) {
                Text(stringResource(R.string.socorro_titulo), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                Text(stringResource(R.string.socorro_explica), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun CampoDeBusca(consulta: String, aoMudar: (String) -> Unit) = OutlinedTextField(
    value = consulta, onValueChange = aoMudar, singleLine = true, modifier = Modifier.fillMaxWidth(),
    placeholder = { Text(stringResource(R.string.busca_dica)) },
    leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
    trailingIcon = {
        if (consulta.isNotEmpty()) IconButton(onClick = { aoMudar("") }) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.busca_limpar)) }
    },
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
)

@Composable
private fun Resultados(consulta: String, guias: GuiasDoApp?, acoes: AcoesInicio) {
    val nomes = Ferramenta.entries.associateWith { stringResource(it.titulo) + " " + stringResource(it.palavras) }
    val achados = remember(consulta, guias) { guias?.procurar(consulta).orEmpty() }
    val ferramentas = remember(consulta, nomes) { Ferramenta.procurar(consulta, nomes) }
    // Primeiros socorros sempre no topo; depois as ferramentas; depois os outros guias.
    val (urgentes, outros) = achados.partition { it.tema == Tema.PRIMEIROS_SOCORROS }
    urgentes.forEach { LinhaDeGuia(it) { acoes.abrirGuia(it) } }
    ferramentas.forEach { Linha(stringResource(it.titulo), stringResource(R.string.ferramenta), it.icone) { acoes.abrirFerramenta(it) } }
    outros.forEach { LinhaDeGuia(it) { acoes.abrirGuia(it) } }
    if (guias != null && achados.isEmpty() && ferramentas.isEmpty()) Text(stringResource(R.string.busca_nada))
}

@Composable
private fun Kit(dados: DadosInicio, acoes: AcoesInicio) {
    if (dados.novidades.isNotEmpty()) Cartao(stringResource(R.string.inicio_novidades, dados.versao), Tom.AVISO) {
        dados.novidades.forEach { Text("• $it") }
        TextButton(onClick = acoes.fecharNovidades) { Text(stringResource(R.string.fechar)) }
    }
    if (dados.haCopia) CartaoRestaurar(dados.senhaErrada, acoes)
    if (dados.pasta != null && (!dados.pasta.unica || dados.pasta.problemas > 0)) CartaoPasta(dados.pasta, acoes.ativarPasta)
    // Em dia ou sem internet não é notícia: só aparece aqui o que pede atenção.
    when (dados.atualizacao) {
        is EstadoAtualizacao.Baixando, is EstadoAtualizacao.Pronta, is EstadoAtualizacao.Instalando, is EstadoAtualizacao.Falhou ->
            Cartao(stringResource(R.string.ajustes_atualizacao), if (dados.atualizacao is EstadoAtualizacao.Falhou) Tom.ERRO else Tom.NEUTRO) {
                SituacaoAtualizacao(dados.atualizacao, acoes.atualizar)
            }
        else -> Unit
    }
    Atalhos(acoes.abrirFerramenta)
    Parte(stringResource(R.string.inicio_guias))
    Tema.entries.forEach { tema ->
        val quantos = dados.guias?.doTema(tema)?.size
        Linha(stringResource(tema.nome()), quantos?.let { pluralStringResource(R.plurals.guias_quantos, it, it) }, tema.icone()) { acoes.abrirTema(tema) }
    }
    if (dados.pasta != null && dados.pasta.unica && dados.pasta.problemas == 0) CartaoPasta(dados.pasta, acoes.ativarPasta)
}

@Composable
private fun Atalhos(aoAbrir: (Ferramenta) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Ferramenta.ATALHOS.forEach { ferramenta ->
        Surface(
            onClick = { aoAbrir(ferramenta) }, shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Column(Modifier.heightIn(min = 84.dp).padding(horizontal = 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(ferramenta.icone), null, Modifier.size(28.dp))
                Text(stringResource(ferramenta.curto ?: ferramenta.titulo), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun CartaoPasta(pasta: ResumoPasta, aoAtivar: () -> Unit) {
    val contexto = LocalContext.current
    if (!pasta.unica) Cartao(stringResource(R.string.inicio_pasta_desativada), Tom.ERRO) {
        Text(stringResource(R.string.inicio_pasta_desativada_texto))
        BotaoCheio(stringResource(R.string.inicio_ativar), aoTocar = aoAtivar)
    } else Cartao(stringResource(R.string.inicio_pasta), if (pasta.problemas > 0) Tom.ERRO else Tom.NEUTRO) {
        Text(
            if (pasta.problemas > 0) pluralStringResource(R.plurals.inicio_pasta_problemas, pasta.problemas, pasta.problemas)
            else stringResource(R.string.inicio_pasta_ok, contexto.tamanhoLegivel(pasta.tamanho)),
        )
        pasta.porTipo.forEach { (tipo, tamanho) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(tipo.nome()))
                Text(contexto.tamanhoLegivel(tamanho))
            }
        }
    }
}

@Composable
private fun CartaoRestaurar(senhaErrada: Boolean, acoes: AcoesInicio) {
    var senha by remember { mutableStateOf("") }
    Cartao(stringResource(R.string.restaurar_titulo), Tom.AVISO) {
        Text(stringResource(R.string.restaurar_texto))
        CampoSenha(senha, stringResource(R.string.senha), if (senhaErrada) stringResource(R.string.restaurar_errada) else null) { senha = it }
        BotaoCheio(stringResource(R.string.restaurar_botao), habilitado = senha.isNotEmpty()) { acoes.restaurar(senha) }
        TextButton(onClick = acoes.dispensarCopia) { Text(stringResource(R.string.agora_nao)) }
    }
}

/** Situação da atualização, usada em Início e em Ajustes. */
@Composable
fun SituacaoAtualizacao(estado: EstadoAtualizacao, aoAtualizar: () -> Unit) {
    when (estado) {
        EstadoAtualizacao.Parado -> Text(stringResource(R.string.atualizacao_parada))
        EstadoAtualizacao.Consultando -> Text(stringResource(R.string.atualizacao_consultando))
        EstadoAtualizacao.EmDia -> Text(stringResource(R.string.atualizacao_em_dia))
        EstadoAtualizacao.SemInternet -> Text(stringResource(R.string.atualizacao_sem_internet))
        is EstadoAtualizacao.Baixando -> {
            Text(stringResource(R.string.atualizacao_baixando, estado.versao))
            LinearProgressIndicator(progress = { estado.parte }, modifier = Modifier.fillMaxWidth())
        }
        is EstadoAtualizacao.Pronta -> {
            Text(stringResource(R.string.atualizacao_pronta, estado.versao))
            BotaoCheio(stringResource(R.string.atualizacao_instalar), aoTocar = aoAtualizar)
        }
        is EstadoAtualizacao.Instalando -> Text(stringResource(R.string.atualizacao_instalando, estado.versao))
        is EstadoAtualizacao.Falhou -> {
            Text(stringResource(estado.falha.motivo), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(estado.falha.caminho))
            BotaoContorno(stringResource(R.string.tentar_de_novo), aoTocar = aoAtualizar)
        }
    }
}

private fun TipoItem.nome() = when (this) {
    TipoItem.APP -> R.string.tipo_app
    TipoItem.BIBLIOTECA -> R.string.tipo_biblioteca
    TipoItem.MAPA -> R.string.tipo_mapa
    TipoItem.ROTA -> R.string.tipo_rota
    TipoItem.IA -> R.string.tipo_ia
    TipoItem.OUTRO -> R.string.tipo_outro
}
