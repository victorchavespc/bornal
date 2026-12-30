package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.acesso.Bloco
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.atualizacao.Instalador
import io.github.victorchavespc.bornal.dados.CopiaPessoal
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.EstadoCopia

data class DadosAjustes(
    val versao: String,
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
    val porBloco: ((Bloco) -> Unit)? = {},
    val porWidget: (() -> Unit)? = null,
    val abrirBateria: () -> Unit = {},
    val velocidade: () -> Unit = {},
    val voz: () -> Unit = {},
    val creditos: () -> Unit = {},
    val privacidade: () -> Unit = {},
    val riscos: () -> Unit = {},
    val apresentacao: () -> Unit = {},
    val seguir: () -> Unit = {},
)

@Composable
fun TelaAjustes(dados: DadosAjustes, acoes: AcoesAjustes) {
    val contexto = LocalContext.current
    var escolhendoSenha by rememberSaveable { mutableStateOf(false) }
    var removendo by rememberSaveable { mutableStateOf(false) }
    Tela(titulo = stringResource(R.string.ajustes_titulo), aoVoltar = acoes.voltar, largura = if (cabemDuas()) LARGURA_LARGA else LARGURA_MAXIMA) {
        EmDuas({
            Parte(stringResource(R.string.ajustes_aparencia))
            Aparencias(dados.aparencia, acoes.mudarAparencia)
            Parte(stringResource(R.string.acesso_titulo))
            Text(stringResource(R.string.acesso_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (acoes.porBloco == null) Text(stringResource(R.string.acesso_a_mao), style = MaterialTheme.typography.bodyMedium)
            if (acoes.porBloco != null || acoes.porWidget != null) Grupo {
                acoes.porBloco?.let { por -> Bloco.entries.forEach { bloco -> Linha(stringResource(R.string.acesso_bloco, stringResource(bloco.nome)), icone = bloco.icone, papel = Papel.SOL) { por(bloco) } } }
                if (acoes.porWidget != null) Linha(stringResource(R.string.acesso_widget), icone = R.drawable.ic_kit, papel = Papel.SOL, aoTocar = acoes.porWidget)
            }
            Cartao(stringResource(R.string.ajustes_atualizacao)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.ajustes_versao, dados.versao), style = MaterialTheme.typography.titleSmall)
                    EtiquetaBeta()
                }
                Text(stringResource(R.string.ajustes_beta), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SituacaoAtualizacao(dados.atualizacao, acoes.atualizar)
                Chave(stringResource(R.string.ajustes_atualizar_sozinho), stringResource(if (Instalador.semConfirmar) R.string.ajustes_atualizar_sozinho_texto else R.string.ajustes_atualizar_sozinho_texto_antigo), dados.atualizarSozinho, acoes.mudarAtualizarSozinho)
                BotaoContorno(stringResource(R.string.ajustes_procurar), icone = R.drawable.ic_atualizar, aoTocar = acoes.procurar)
                if (!dados.avisosLigados) BotaoContorno(stringResource(R.string.ajustes_avisar), aoTocar = acoes.ligarAvisos)
            }
        }, {
            Cartao(stringResource(R.string.ajustes_copia)) {
                Text(stringResource(R.string.ajustes_copia_texto))
                if (dados.copiaLigada && dados.copiaFeitaEm != null) Text(stringResource(R.string.ajustes_copia_feita, dados.copiaFeitaEm), style = MaterialTheme.typography.titleSmall)
                BotaoContorno(stringResource(if (dados.copiaLigada) R.string.ajustes_copia_trocar else R.string.ajustes_copia_criar), icone = R.drawable.ic_tranca) { escolhendoSenha = true }
            }
            Cartao(stringResource(R.string.ajustes_pasta)) {
                Text(stringResource(R.string.ajustes_pasta_local, dados.caminhoPasta, contexto.tamanhoLegivel(dados.tamanhoPasta)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (dados.pastaUnica) {
                    Text(stringResource(R.string.copiar_texto))
                    BotaoContorno(stringResource(R.string.copiar_titulo), icone = R.drawable.ic_usb, aoTocar = acoes.copiarTudo)
                }
                Text(stringResource(R.string.remover_texto), Modifier.padding(top = 6.dp))
                BotaoContorno(stringResource(R.string.remover_titulo), perigo = true, icone = R.drawable.ic_apagar) { removendo = true }
            }
            Cartao(stringResource(R.string.bateria_titulo)) {
                Text(stringResource(R.string.bateria_texto))
                BotaoContorno(stringResource(R.string.bateria_botao), icone = R.drawable.ic_bateria, aoTocar = acoes.abrirBateria)
            }
            Grupo(Modifier.padding(top = 8.dp)) {
                Linha(stringResource(R.string.voz_titulo), icone = R.drawable.ic_voz, aoTocar = acoes.voz)
                Linha(stringResource(R.string.velocidade_titulo), icone = R.drawable.ic_velocidade, aoTocar = acoes.velocidade)
                Linha(stringResource(R.string.riscos_titulo), icone = R.drawable.ic_alerta, aoTocar = acoes.riscos)
                Linha(stringResource(R.string.privacidade_titulo), icone = R.drawable.ic_privacidade, aoTocar = acoes.privacidade)
                Linha(stringResource(R.string.creditos_titulo), icone = R.drawable.ic_info, aoTocar = acoes.creditos)
                Linha(stringResource(R.string.apresentacao_de_novo), icone = R.drawable.ic_noite, aoTocar = acoes.apresentacao)
            }
            CartaoDeQuemFez(acoes.seguir)
        })
    }
    if (escolhendoSenha) DialogoSenha(aoCancelar = { escolhendoSenha = false }) {
        escolhendoSenha = false
        acoes.definirSenha(it)
    }
    if (removendo) Confirmar(stringResource(R.string.remover_pergunta, contexto.tamanhoLegivel(dados.tamanhoPasta)), stringResource(R.string.remover_botao), { removendo = false }, stringResource(R.string.remover_aviso)) { removendo = false; acoes.removerTudo() }
}

/** Cada aparência mostrada como ela é. Duas a duas; com letra grande, uma embaixo da outra. */
@Composable
private fun Aparencias(escolhida: Aparencia, aoEscolher: (Aparencia) -> Unit) {
    val porLinha = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
    val roda = LocalRodaDeCores.current
    val lugares = remember { arrayOfNulls<LayoutCoordinates>(Aparencia.entries.size) }
    fun escolher(opcao: Aparencia) {
        val onde = lugares[opcao.ordinal]?.takeIf { it.isAttached }?.boundsInRoot()?.center
        if (roda == null || onde == null || opcao == escolhida) aoEscolher(opcao) else roda.trocar(onde) { aoEscolher(opcao) }
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Aparencia.entries.chunked(porLinha).forEach { fila ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { opcao -> OpcaoDeAparencia(opcao, opcao == escolhida, Modifier.weight(1f).fillMaxHeight().onPlaced { lugares[opcao.ordinal] = it }) { escolher(opcao) } }
            }
        }
    }
}

@Composable
private fun OpcaoDeAparencia(opcao: Aparencia, escolhida: Boolean, modifier: Modifier, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    Surface(
        selected = escolhida, onClick = aoTocar, modifier = modifier.semantics { role = Role.RadioButton }, shape = MaterialTheme.shapes.large, color = cores.surfaceContainer,
        border = if (escolhida) BorderStroke(3.dp, cores.primary) else null,
    ) {
        Column(Modifier.padding(12.dp)) {
            MiniTela(if (opcao == Aparencia.AUTOMATICA) listOf(Paleta.CLARA, Paleta.ESCURA) else listOf(when (opcao) { Aparencia.SOL_FORTE -> Paleta.SOL; Aparencia.VERMELHA -> Paleta.LUZ_VERMELHA; else -> Paleta.ESCURA }))
            Row(Modifier.padding(start = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(opcao.nome()), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (escolhida) Icon(painterResource(R.drawable.ic_pronto), null, Modifier.size(22.dp), tint = cores.primary)
            }
            Text(stringResource(opcao.explica()), Modifier.padding(start = 4.dp, bottom = 2.dp), style = MaterialTheme.typography.bodySmall, color = cores.onSurfaceVariant)
        }
    }
}

/** Um pedaço da tela de início em miniatura, com as cores de verdade. Com duas paletas, metade de cada. */
@Composable
private fun MiniTela(paletas: List<Paleta>) {
    val borda = MaterialTheme.colorScheme.outlineVariant
    Spacer(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, borda, RoundedCornerShape(16.dp)).drawBehind {
        paletas.forEachIndexed { i, paleta ->
            val cores = paleta.esquema; val corte = size.width / paletas.size
            clipRect(left = corte * i, right = corte * (i + 1)) {
                val m = 12.dp.toPx(); val canto = CornerRadius(7.dp.toPx()); val meio = (size.width - 2 * m - 6.dp.toPx()) / 2
                drawRect(cores.background)
                drawRoundRect(cores.onBackground, Offset(m, m), Size(size.width * 0.42f, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
                drawRoundRect(paleta.socorro.fundo, Offset(m, m + 15.dp.toPx()), Size(size.width - 2 * m, 18.dp.toPx()), canto)
                drawRoundRect(cores.surfaceContainerHigh, Offset(m, m + 39.dp.toPx()), Size(meio, 40.dp.toPx()), canto)
                drawRoundRect(cores.primary, Offset(m + meio + 6.dp.toPx(), m + 39.dp.toPx()), Size(meio, 40.dp.toPx()), canto)
            }
        }
    })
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.senha_aviso))
                CampoSenha(senha, stringResource(R.string.senha), if (senha.isNotEmpty() && curta) stringResource(R.string.senha_curta, CopiaPessoal.SENHA_MINIMA) else null, naPergunta = true) { senha = it }
                CampoSenha(repetida, stringResource(R.string.senha_repetir), if (repetida.isNotEmpty() && repetida != senha) stringResource(R.string.senha_diferente) else null, naPergunta = true) { repetida = it }
            }
        },
        confirmButton = { BotaoLeve(stringResource(R.string.senha_salvar), habilitado = !curta && senha == repetida) { aoSalvar(senha) } },
        dismissButton = { BotaoLeve(stringResource(R.string.cancelar), aoTocar = aoCancelar) },
    )
}

@Composable
fun TelaCopiar(discos: List<Disco>, estado: EstadoCopia, aoVoltar: () -> Unit, aoProcurar: () -> Unit, aoCopiar: (Disco) -> Unit, aoCancelar: () -> Unit) {
    val contexto = LocalContext.current
    Tela(titulo = stringResource(R.string.copiar_titulo), aoVoltar = aoVoltar) {
        Text(stringResource(R.string.copiar_texto))
        when (estado) {
            is EstadoCopia.Copiando -> Cartao(stringResource(R.string.copiar_andamento)) {
                Andamento(estado.parte)
                PeDoCartao { BotaoLeve(stringResource(R.string.cancelar), icone = R.drawable.ic_fechar, aoTocar = aoCancelar) }
            }
            EstadoCopia.Pronta -> Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.copiar_pronta)) }
            EstadoCopia.DiscoFat32 -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_fat32)) }
            is EstadoCopia.SemEspaco -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_sem_espaco, contexto.tamanhoLegivel(estado.falta))) }
            is EstadoCopia.Falhou -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.copiar_falhou, estado.motivo)) }
            EstadoCopia.Parada -> Unit
        }
        if (estado !is EstadoCopia.Copiando) {
            if (discos.isEmpty()) Vazio(R.drawable.gravura_bornal, stringResource(R.string.copiar_sem_disco))
            discos.forEach { disco -> BotaoCheio(stringResource(R.string.copiar_para, disco.nome, contexto.tamanhoLegivel(disco.livre)), icone = R.drawable.ic_usb) { aoCopiar(disco) } }
            BotaoContorno(stringResource(R.string.copiar_procurar), icone = R.drawable.ic_buscar, aoTocar = aoProcurar)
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
fun TelaVelocidade(estado: EstadoVelocidade, aoVoltar: () -> Unit, aoComecar: () -> Unit, aoEnviar: (String) -> Unit, aoVerIa: () -> Unit = {}) {
    // No pé, para o resultado, que é comprido, não empurrar os botões para fora da vista.
    val pe: (@Composable ColumnScope.() -> Unit)? = when (estado) {
        is EstadoVelocidade.Medindo -> null
        is EstadoVelocidade.Pronto -> ({
            LadoALado(
                { BotaoContorno(stringResource(R.string.velocidade_de_novo), icone = R.drawable.ic_velocidade, aoTocar = aoComecar) },
                { BotaoCheio(stringResource(R.string.velocidade_compartilhar), icone = R.drawable.ic_enviar) { aoEnviar(estado.texto) } },
            )
        })
        is EstadoVelocidade.Falhou, EstadoVelocidade.Parado -> ({ BotaoCheio(stringResource(R.string.velocidade_botao), icone = R.drawable.ic_velocidade, aoTocar = aoComecar) })
    }
    Tela(titulo = stringResource(R.string.velocidade_titulo), aoVoltar = aoVoltar, rodape = pe) {
        Text(stringResource(R.string.velocidade_texto))
        Column {
            Column(Modifier.fillMaxWidth().acomoda()) {
                if (estado != EstadoVelocidade.Parado) Box(Modifier.padding(bottom = 12.dp).chega(estado::class)) {
                    when (estado) {
                        is EstadoVelocidade.Medindo -> Andamento(estado.parte)
                        is EstadoVelocidade.Pronto -> Cartao { estado.texto.lines().forEach { Text(it) } }
                        is EstadoVelocidade.Falhou -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.velocidade_falhou, estado.motivo)) }
                        EstadoVelocidade.Parado -> Unit
                    }
                }
            }
            Linha(stringResource(R.string.velocidade_da_ia), stringResource(R.string.velocidade_da_ia_texto), R.drawable.ic_ia, aoTocar = aoVerIa)
        }
    }
}
