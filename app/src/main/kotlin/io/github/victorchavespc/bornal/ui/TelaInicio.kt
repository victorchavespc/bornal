package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.nucleo.TipoItem

data class ResumoPasta(val unica: Boolean, val tamanho: Long, val porTipo: Map<TipoItem, Long>, val problemas: Int)

data class DadosInicio(
    val versao: String,
    val pasta: ResumoPasta?,
    val atualizacao: EstadoAtualizacao,
    /** Preenchido só na primeira abertura depois de uma atualização. */
    val novidades: List<String> = emptyList(),
    val haCopia: Boolean = false,
    val senhaErrada: Boolean = false,
)

data class AcoesInicio(
    val ativarPasta: () -> Unit = {},
    val atualizar: () -> Unit = {},
    val fecharNovidades: () -> Unit = {},
    val restaurar: (String) -> Unit = {},
    val dispensarCopia: () -> Unit = {},
    val abrirNotas: () -> Unit = {},
    val abrirAjustes: () -> Unit = {},
)

@Composable
fun TelaInicio(dados: DadosInicio, acoes: AcoesInicio) {
    Tela(
        titulo = stringResource(R.string.app_nome),
        rodape = {
            BotaoCheio(stringResource(R.string.inicio_notas), aoTocar = acoes.abrirNotas)
            BotaoContorno(stringResource(R.string.inicio_ajustes), aoTocar = acoes.abrirAjustes)
        },
    ) {
        if (dados.novidades.isNotEmpty()) Cartao(stringResource(R.string.inicio_novidades, dados.versao), Tom.AVISO) {
            dados.novidades.forEach { Text("• $it") }
            TextButton(onClick = acoes.fecharNovidades) { Text(stringResource(R.string.fechar)) }
        }
        if (dados.haCopia) CartaoRestaurar(dados.senhaErrada, acoes)
        CartaoPasta(dados.pasta, acoes.ativarPasta)
        Cartao(stringResource(R.string.inicio_versao, dados.versao), if (dados.atualizacao is EstadoAtualizacao.Falhou) Tom.ERRO else Tom.NEUTRO) {
            SituacaoAtualizacao(dados.atualizacao, acoes.atualizar)
        }
    }
}

@Composable
private fun CartaoPasta(pasta: ResumoPasta?, aoAtivar: () -> Unit) {
    val contexto = LocalContext.current
    when {
        pasta == null -> Cartao(stringResource(R.string.inicio_pasta)) { Text(stringResource(R.string.inicio_pasta_preparando)) }
        !pasta.unica -> Cartao(stringResource(R.string.inicio_pasta_desativada), Tom.ERRO) {
            Text(stringResource(R.string.inicio_pasta_desativada_texto))
            BotaoCheio(stringResource(R.string.inicio_ativar), aoTocar = aoAtivar)
        }
        else -> Cartao(stringResource(R.string.inicio_pasta), if (pasta.problemas > 0) Tom.ERRO else Tom.NEUTRO) {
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
