package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.acesso.Bloco
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.EstadoCopia

data class DadosAjustes(
    val atualizarSozinho: Boolean,
    val atualizacao: EstadoAtualizacao,
    val avisosLigados: Boolean,
    val copiaLigada: Boolean,
    val copiaFeitaEm: String?,
    val caminhoPasta: String,
    val tamanhoPasta: Long,
    val pastaUnica: Boolean,
    val aparencia: Aparencia = Aparencia.AUTOMATICA,
)

data class AcoesAjustes(
    val voltar: () -> Unit = {},
    val mudarAtualizarSozinho: (Boolean) -> Unit = {},
    val procurar: () -> Unit = {},
    val atualizar: () -> Unit = {},
    val ligarAvisos: () -> Unit = {},
    val definirSenha: (String) -> Unit = {},
    val copiarTudo: () -> Unit = {},
    val removerTudo: () -> Unit = {},
    val mudarAparencia: (Aparencia) -> Unit = {},
    /** Nulo onde o Android não deixa o app oferecer: a pessoa põe à mão. */
    val porBloco: ((Bloco) -> Unit)? = null,
    val porWidget: (() -> Unit)? = null,
    val abrirBateria: () -> Unit = {},
    val velocidade: () -> Unit = {},
    val creditos: () -> Unit = {},
    val privacidade: () -> Unit = {},
)

@Composable
fun TelaAjustes(dados: DadosAjustes, acoes: AcoesAjustes) {
    val contexto = LocalContext.current
    var escolhendoSenha by rememberSaveable { mutableStateOf(false) }
    var removendo by rememberSaveable { mutableStateOf(false) }
    Tela(titulo = stringResource(R.string.ajustes_titulo), aoVoltar = acoes.voltar) {
        Cartao(stringResource(R.string.ajustes_aparencia)) {
            Column(Modifier.selectableGroup()) {
                Aparencia.entries.forEach { opcao -> Marcador(stringResource(opcao.nome()), stringResource(opcao.explica()), opcao == dados.aparencia) { acoes.mudarAparencia(opcao) } }
            }
        }
        Cartao(stringResource(R.string.acesso_titulo)) {
            Text(stringResource(R.string.acesso_texto))
            if (acoes.porBloco == null) Text(stringResource(R.string.acesso_a_mao)) else Bloco.entries.forEach { bloco -> BotaoContorno(stringResource(R.string.acesso_bloco, stringResource(bloco.nome))) { acoes.porBloco(bloco) } }
            if (acoes.porWidget != null) BotaoContorno(stringResource(R.string.acesso_widget), aoTocar = acoes.porWidget)
        }
        Cartao(stringResource(R.string.ajustes_atualizacao)) {
            Chave(stringResource(R.string.ajustes_atualizar_sozinho), stringResource(R.string.ajustes_atualizar_sozinho_texto), dados.atualizarSozinho, acoes.mudarAtualizarSozinho)
            SituacaoAtualizacao(dados.atualizacao, acoes.atualizar)
            BotaoContorno(stringResource(R.string.ajustes_procurar), aoTocar = acoes.procurar)
            if (!dados.avisosLigados) BotaoContorno(stringResource(R.string.ajustes_avisar), aoTocar = acoes.ligarAvisos)
        }
        Cartao(stringResource(R.string.ajustes_copia)) {
            Text(stringResource(R.string.ajustes_copia_texto))
            if (dados.copiaLigada && dados.copiaFeitaEm != null) Text(stringResource(R.string.ajustes_copia_feita, dados.copiaFeitaEm))
            BotaoContorno(stringResource(if (dados.copiaLigada) R.string.ajustes_copia_trocar else R.string.ajustes_copia_criar)) { escolhendoSenha = true }
        }
        Cartao(stringResource(R.string.ajustes_pasta)) {
            Text(stringResource(R.string.ajustes_pasta_local, dados.caminhoPasta, contexto.tamanhoLegivel(dados.tamanhoPasta)))
            if (dados.pastaUnica) {
                Text(stringResource(R.string.copiar_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
                BotaoContorno(stringResource(R.string.copiar_titulo), aoTocar = acoes.copiarTudo)
            }
            Text(stringResource(R.string.remover_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
            BotaoContorno(stringResource(R.string.remover_titulo), perigo = true) { removendo = true }
        }
        Cartao(stringResource(R.string.bateria_titulo)) {
            Text(stringResource(R.string.bateria_texto))
            BotaoContorno(stringResource(R.string.bateria_botao), aoTocar = acoes.abrirBateria)
        }
        Cartao(stringResource(R.string.velocidade_titulo)) {
            Text(stringResource(R.string.velocidade_texto))
            BotaoContorno(stringResource(R.string.velocidade_titulo), aoTocar = acoes.velocidade)
        }
        BotaoContorno(stringResource(R.string.privacidade_titulo), aoTocar = acoes.privacidade)
        BotaoContorno(stringResource(R.string.creditos_titulo), aoTocar = acoes.creditos)
    }
    if (escolhendoSenha) DialogoSenha(aoCancelar = { escolhendoSenha = false }) {
        escolhendoSenha = false
        acoes.definirSenha(it)
    }
    if (removendo) AlertDialog(
        onDismissRequest = { removendo = false },
        title = { Text(stringResource(R.string.remover_pergunta, contexto.tamanhoLegivel(dados.tamanhoPasta))) },
        text = { Text(stringResource(R.string.remover_aviso)) },
        confirmButton = {
            TextButton(onClick = { removendo = false; acoes.removerTudo() }) {
                Text(stringResource(R.string.remover_botao), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { removendo = false }) { Text(stringResource(R.string.cancelar)) } },
    )
}

@Composable
fun Chave(titulo: String, texto: String, ligada: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = ligada, role = Role.Switch, onValueChange = aoMudar).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = ligada, onCheckedChange = null)
    }
}

@Composable
private fun Marcador(titulo: String, texto: String, marcado: Boolean, aoMarcar: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(selected = marcado, role = Role.RadioButton, onClick = aoMarcar).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected = marcado, onClick = null, modifier = Modifier.padding(end = 12.dp))
    Column {
        Text(titulo, style = MaterialTheme.typography.bodyLarge)
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Aparencia.nome() = when (this) {
    Aparencia.AUTOMATICA -> R.string.aparencia_automatica
    Aparencia.ESCURA -> R.string.aparencia_escura
    Aparencia.SOL_FORTE -> R.string.aparencia_sol_forte
    Aparencia.VERMELHA -> R.string.aparencia_vermelha
}

private fun Aparencia.explica() = when (this) {
    Aparencia.AUTOMATICA -> R.string.aparencia_automatica_texto
    Aparencia.ESCURA -> R.string.aparencia_escura_texto
    Aparencia.SOL_FORTE -> R.string.aparencia_sol_forte_texto
    Aparencia.VERMELHA -> R.string.aparencia_vermelha_texto
}

@Composable
private fun DialogoSenha(aoCancelar: () -> Unit, aoSalvar: (String) -> Unit) {
    // Senha não vai para o estado salvo do sistema: fica só na memória enquanto o diálogo existe.
    var senha by remember { mutableStateOf("") }
    var repetida by remember { mutableStateOf("") }
    val curta = senha.length < CopiaPessoal.SENHA_MINIMA
    AlertDialog(
        onDismissRequest = aoCancelar,
        title = { Text(stringResource(R.string.ajustes_copia_criar)) },
        text = {
            Column {
                Text(stringResource(R.string.senha_aviso))
                CampoSenha(senha, stringResource(R.string.senha), if (senha.isNotEmpty() && curta) stringResource(R.string.senha_curta, CopiaPessoal.SENHA_MINIMA) else null) { senha = it }
                CampoSenha(repetida, stringResource(R.string.senha_repetir), if (repetida.isNotEmpty() && repetida != senha) stringResource(R.string.senha_diferente) else null) { repetida = it }
            }
        },
        confirmButton = { TextButton(onClick = { aoSalvar(senha) }, enabled = !curta && senha == repetida) { Text(stringResource(R.string.senha_salvar)) } },
        dismissButton = { TextButton(onClick = aoCancelar) { Text(stringResource(R.string.cancelar)) } },
    )
}

@Composable
fun TelaCopiar(discos: List<Disco>, estado: EstadoCopia, aoVoltar: () -> Unit, aoProcurar: () -> Unit, aoCopiar: (Disco) -> Unit, aoCancelar: () -> Unit) {
    val contexto = LocalContext.current
    Tela(titulo = stringResource(R.string.copiar_titulo), aoVoltar = aoVoltar) {
        Text(stringResource(R.string.copiar_texto))
        when (estado) {
            is EstadoCopia.Copiando -> Cartao(stringResource(R.string.copiar_andamento)) {
                LinearProgressIndicator(progress = { estado.parte }, modifier = Modifier.fillMaxWidth())
                BotaoContorno(stringResource(R.string.cancelar), aoTocar = aoCancelar)
            }
            EstadoCopia.Pronta -> Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.copiar_pronta)) }
            EstadoCopia.DiscoFat32 -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_fat32)) }
            is EstadoCopia.SemEspaco -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_sem_espaco, contexto.tamanhoLegivel(estado.falta))) }
            is EstadoCopia.Falhou -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_falhou, estado.motivo)) }
            EstadoCopia.Parada -> Unit
        }
        if (estado !is EstadoCopia.Copiando) {
            if (discos.isEmpty()) Text(stringResource(R.string.copiar_sem_disco))
            discos.forEach { disco -> BotaoCheio(stringResource(R.string.copiar_para, disco.nome, contexto.tamanhoLegivel(disco.livre))) { aoCopiar(disco) } }
            BotaoContorno(stringResource(R.string.copiar_procurar), aoTocar = aoProcurar)
        }
    }
}

sealed interface EstadoVelocidade {
    data object Parado : EstadoVelocidade
    data class Medindo(val parte: Float) : EstadoVelocidade
    data class Pronto(val texto: String) : EstadoVelocidade
    data class Falhou(val motivo: String) : EstadoVelocidade
}

@Composable
fun TelaVelocidade(estado: EstadoVelocidade, aoVoltar: () -> Unit, aoComecar: () -> Unit, aoEnviar: (String) -> Unit, aoVerIa: (() -> Unit)? = null) {
    Tela(titulo = stringResource(R.string.velocidade_titulo), aoVoltar = aoVoltar) {
        Text(stringResource(R.string.velocidade_texto))
        when (estado) {
            is EstadoVelocidade.Medindo -> LinearProgressIndicator(progress = { estado.parte }, modifier = Modifier.fillMaxWidth())
            is EstadoVelocidade.Pronto -> {
                Cartao { Text(estado.texto) }
                BotaoCheio(stringResource(R.string.velocidade_compartilhar)) { aoEnviar(estado.texto) }
            }
            is EstadoVelocidade.Falhou -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.velocidade_falhou, estado.motivo)) }
            EstadoVelocidade.Parado -> Unit
        }
        if (estado !is EstadoVelocidade.Medindo) BotaoContorno(stringResource(R.string.velocidade_botao), aoTocar = aoComecar)
        aoVerIa?.let { Linha(stringResource(R.string.velocidade_da_ia), stringResource(R.string.velocidade_da_ia_texto), R.drawable.ic_ia, it) }
    }
}
