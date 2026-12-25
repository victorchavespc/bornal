package io.github.victorchavespc.bornal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.autonomia.Ensaio
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.autonomia.Preparacao
import io.github.victorchavespc.bornal.nucleo.Defeito
import io.github.victorchavespc.bornal.nucleo.EtapaDaPane
import io.github.victorchavespc.bornal.nucleo.PassoDaPane
import io.github.victorchavespc.bornal.nucleo.Preparo
import io.github.victorchavespc.bornal.nucleo.Problema
import io.github.victorchavespc.bornal.nucleo.Prontidao
import io.github.victorchavespc.bornal.nucleo.RoteiroDaPane
import kotlin.math.roundToInt

// Modo Pane

/** [bateria] em horas, ou nulo se ainda não dá para saber. */
data class DadosPane(val pane: ModoPane.Estado, val etapas: List<EtapaDaPane>, val agora: Long, val bateria: Double?, val avisar: Boolean)

data class AcoesPane(
    val voltar: () -> Unit = {}, val ligar: () -> Unit = {}, val desligar: () -> Unit = {}, val dispensar: () -> Unit = {}, val mudarAvisar: (Boolean) -> Unit = {},
    val marcar: (PassoDaPane, Boolean) -> Unit = { _, _ -> }, val abrirGuia: (String) -> Unit = {}, val economia: () -> Unit = {}, val aviao: () -> Unit = {}, val ensaiar: () -> Unit = {},
)

private const val HORA = 3_600_000L

@Composable
fun haQuantasHoras(desde: Long, agora: Long): String =
    ((agora - desde) / HORA).toInt().let { if (it < 1) stringResource(R.string.ha_pouco) else pluralStringResource(R.plurals.ha_horas, it, it) }

@Composable
fun TelaPane(dados: DadosPane, acoes: AcoesPane) = Tela(stringResource(R.string.pane_titulo), acoes.voltar) {
    if (dados.pane.ligado) PaneLigada(dados, acoes) else PaneDesligada(dados, acoes)
    Interruptor(stringResource(R.string.pane_avisar), dados.avisar, stringResource(R.string.pane_avisar_texto), acoes.mudarAvisar)
}

@Composable
private fun PaneDesligada(dados: DadosPane, acoes: AcoesPane) {
    Text(stringResource(R.string.pane_intro), style = MaterialTheme.typography.bodyLarge)
    if (dados.pane.oferecer) Cartao(stringResource(R.string.pane_oferta), Tom.AVISO) { Text(stringResource(R.string.pane_oferta_texto)) }
    Cartao(stringResource(R.string.pane_o_que_muda)) {
        listOf(R.string.pane_muda_tela, R.string.pane_muda_bateria, R.string.pane_muda_posicao, R.string.pane_muda_rede, R.string.pane_muda_passos).forEach { Text("• ${stringResource(it)}") }
    }
    BotaoCheio(stringResource(R.string.pane_ligar), aoTocar = acoes.ligar)
    BotaoContorno(stringResource(R.string.ensaio_titulo), aoTocar = acoes.ensaiar)
}

@Composable
private fun PaneLigada(dados: DadosPane, acoes: AcoesPane) {
    if (dados.pane.voltou) CartaoVoltou(acoes.desligar, acoes.dispensar)
    Cartao(stringResource(R.string.pane_ligado), Tom.AVISO) {
        Text(stringResource(R.string.pane_ligado_desde, haQuantasHoras(dados.pane.ligadoEm, dados.agora)))
        Text(textoDaBateria(dados.bateria, dados.pane.medidas.lastOrNull()?.carregando == true), fontWeight = FontWeight.SemiBold)
    }
    BotaoContorno(stringResource(R.string.pane_economia), aoTocar = acoes.economia)
    BotaoContorno(stringResource(R.string.pane_aviao), aoTocar = acoes.aviao)
    Text(stringResource(R.string.pane_aviao_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val atual = RoteiroDaPane.atual(dados.etapas, dados.pane.ligadoEm, dados.agora)
    // A etapa em que se está vem primeiro; as que já passaram ficam embaixo, porque ainda pode faltar algo nelas.
    (listOf(atual) + (atual + 1..dados.etapas.lastIndex) + (0 until atual)).forEach { i -> Etapa(dados, i, aberta = i == atual, futura = i > atual, acoes) }
    Text(stringResource(R.string.guia_nao_revisado), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BotaoContorno(stringResource(R.string.pane_desligar), aoTocar = acoes.desligar)
}

@Composable
private fun textoDaBateria(horas: Double?, carregando: Boolean): String = when {
    carregando -> stringResource(R.string.pane_bateria_carregando)
    horas == null -> stringResource(R.string.pane_bateria_medindo)
    horas >= 48 -> stringResource(R.string.pane_bateria_dias, (horas / 24).escrito(1))
    else -> horas.roundToInt().coerceAtLeast(1).let { pluralStringResource(R.plurals.pane_bateria_horas, it, it) }
}

@Composable
private fun Etapa(dados: DadosPane, numero: Int, aberta: Boolean, futura: Boolean, acoes: AcoesPane) {
    val etapa = dados.etapas[numero]
    var mostrar by rememberSaveable(aberta) { mutableStateOf(aberta) }
    if (!mostrar) {
        val feitos = etapa.passos.count { it.id in dados.pane.feitos }
        val faltam = ((dados.pane.ligadoEm + etapa.hora * HORA - dados.agora + HORA - 1) / HORA).toInt()
        Linha(etapa.titulo, if (futura) pluralStringResource(R.plurals.daqui_horas, faltam, faltam) else stringResource(R.string.pane_feitos, feitos, etapa.passos.size)) { mostrar = true }
        return
    }
    Parte(etapa.titulo)
    etapa.passos.forEach { passo -> Passo(passo, passo.id in dados.pane.feitos, { acoes.marcar(passo, it) }) { acoes.abrirGuia(passo.guia) } }
}

@Composable
private fun Passo(passo: PassoDaPane, feito: Boolean, aoMarcar: (Boolean) -> Unit, aoAbrir: () -> Unit) = Surface(
    shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth(),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).toggleable(feito, role = Role.Checkbox, onValueChange = aoMarcar).heightIn(min = 60.dp).padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(feito, null)
            Text(passo.texto, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge, textDecoration = if (feito) TextDecoration.LineThrough else null)
        }
        IconButton(aoAbrir) { Icon(painterResource(R.drawable.ic_abrir), stringResource(R.string.pane_abrir_guia)) }
    }
}

@Composable
fun CartaoVoltou(aoDesligar: () -> Unit, aoContinuar: () -> Unit) = Cartao(stringResource(R.string.pane_voltou), Tom.AVISO) {
    Text(stringResource(R.string.pane_voltou_texto))
    BotaoCheio(stringResource(R.string.pane_desligar), aoTocar = aoDesligar)
    BotaoContorno(stringResource(R.string.pane_continuar), aoTocar = aoContinuar)
}

// Guardião do kit

/** [consertos]: quantos dos problemas o app sabe baixar de novo. [andamento] de 0 a 1 durante uma conferência. */
data class DadosGuardiao(
    val preparacao: Preparacao, val nota: Prontidao, val diasDeAgua: Int, val diasDeComida: Int, val problemas: List<Problema>, val consertos: Int, val andamento: Float?,
    val feitaEm: String?, val trocando: List<String>, val semEspaco: List<String>, val troca: Boolean,
)

data class AcoesGuardiao(val voltar: () -> Unit = {}, val resolver: (Preparo) -> Unit = {}, val conferir: () -> Unit = {}, val baixar: () -> Unit = {}, val mudarTroca: (Boolean) -> Unit = {})

@Composable
fun TelaGuardiao(dados: DadosGuardiao, acoes: AcoesGuardiao) = Tela(stringResource(R.string.guardiao_titulo), acoes.voltar) {
    Cartao {
        Text(stringResource(R.string.guardiao_nota, dados.nota.nota), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        LinearProgressIndicator({ dados.nota.nota / 100f }, Modifier.fillMaxWidth())
        Text(stringResource(R.string.guardiao_nota_texto))
    }
    val falta = dados.nota.falta
    if (falta.isNotEmpty()) Parte(stringResource(R.string.guardiao_falta))
    falta.forEach { item -> Linha(stringResource(item.preparo.titulo()), textoDoQueFalta(item.preparo, item.parte, dados), item.preparo.icone()) { acoes.resolver(item.preparo) } }
    val pronto = dados.nota.itens.filter { it.parte >= 1 }
    if (pronto.isNotEmpty()) {
        Parte(stringResource(R.string.guardiao_pronto))
        pronto.forEach { Feito(stringResource(it.preparo.titulo())) }
    }
    Parte(stringResource(R.string.guardiao_arquivos))
    Text(dados.feitaEm?.let { stringResource(R.string.guardiao_feita, it) } ?: stringResource(R.string.guardiao_nunca))
    if (dados.problemas.isEmpty()) Text(stringResource(R.string.guardiao_sem_problema)) else Cartao(tom = Tom.ERRO) {
        dados.problemas.forEach { problema ->
            Text(stringResource(when (problema.defeito) { Defeito.AUSENTE -> R.string.guardiao_ausente; Defeito.TAMANHO -> R.string.guardiao_incompleto; Defeito.CONTEUDO -> R.string.guardiao_estragado }, problema.item.nome))
        }
    }
    if (dados.consertos > 0) BotaoCheio(stringResource(R.string.guardiao_baixar), aoTocar = acoes.baixar)
    if (dados.trocando.isNotEmpty()) Text(stringResource(R.string.guardiao_trocando, dados.trocando.joinToString(", ")))
    if (dados.semEspaco.isNotEmpty()) Text(stringResource(R.string.guardiao_sem_espaco, dados.semEspaco.joinToString(", ")))
    if (dados.andamento != null) {
        Text(stringResource(R.string.guardiao_conferindo, (dados.andamento * 100).toInt()))
        LinearProgressIndicator({ dados.andamento }, Modifier.fillMaxWidth())
    } else BotaoContorno(stringResource(R.string.guardiao_conferir), aoTocar = acoes.conferir)
    Interruptor(stringResource(R.string.guardiao_trocar), dados.troca, stringResource(R.string.guardiao_trocar_texto), acoes.mudarTroca)
}

@Composable
private fun Feito(texto: String) {
    val dito = stringResource(R.string.preparo_pronto, texto)
    Row(Modifier.clearAndSetSemantics { contentDescription = dito }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.ic_pronto), null, tint = MaterialTheme.colorScheme.primary)
        Text(texto, style = MaterialTheme.typography.bodyLarge)
    }
}

@StringRes
fun Preparo.titulo() = when (this) {
    Preparo.AGUA -> R.string.preparo_agua
    Preparo.COMIDA -> R.string.preparo_comida
    Preparo.MAPA -> R.string.preparo_mapa
    Preparo.MEDICINA -> R.string.preparo_medicina
    Preparo.FICHA -> R.string.preparo_ficha
    Preparo.PLANO -> R.string.preparo_plano
    Preparo.PASTA -> R.string.preparo_pasta
    Preparo.INTEGRIDADE -> R.string.preparo_integridade
    Preparo.COPIA -> R.string.preparo_copia
    Preparo.ENSAIO -> R.string.preparo_ensaio
    Preparo.VALIDADE -> R.string.preparo_validade
    Preparo.ENCICLOPEDIA -> R.string.preparo_enciclopedia
    Preparo.IA -> R.string.preparo_ia
    Preparo.DOCUMENTOS -> R.string.preparo_documentos
    Preparo.VOZ -> R.string.preparo_voz
}

private fun Preparo.icone() = when (this) {
    Preparo.AGUA -> R.drawable.ic_agua
    Preparo.COMIDA, Preparo.VALIDADE -> R.drawable.ic_mantimentos
    Preparo.MAPA -> R.drawable.ic_mapa
    Preparo.MEDICINA -> R.drawable.ic_socorros
    Preparo.FICHA -> R.drawable.ic_ficha
    Preparo.PLANO -> R.drawable.ic_familia
    Preparo.PASTA -> R.drawable.ic_pasta
    Preparo.INTEGRIDADE -> R.drawable.ic_guardiao
    Preparo.COPIA -> R.drawable.ic_enviar
    Preparo.ENSAIO -> R.drawable.ic_ensaio
    Preparo.ENCICLOPEDIA -> R.drawable.ic_biblioteca
    Preparo.IA -> R.drawable.ic_ia
    Preparo.DOCUMENTOS -> R.drawable.ic_cofre
    Preparo.VOZ -> R.drawable.ic_voz
}

@Composable
private fun textoDoQueFalta(preparo: Preparo, parte: Double, dados: DadosGuardiao): String = when (preparo) {
    Preparo.AGUA -> diasQueDuram(dados.diasDeAgua, dados.preparacao)
    Preparo.COMIDA -> diasQueDuram(dados.diasDeComida, dados.preparacao)
    else -> stringResource(
        when (preparo) {
            Preparo.MAPA -> if (parte > 0) R.string.preparo_mapa_parte else R.string.preparo_mapa_falta
            Preparo.MEDICINA -> R.string.preparo_medicina_falta
            Preparo.FICHA -> R.string.preparo_ficha_falta
            Preparo.PLANO -> R.string.preparo_plano_falta
            Preparo.PASTA -> R.string.preparo_pasta_falta
            Preparo.INTEGRIDADE -> R.string.preparo_integridade_falta
            Preparo.COPIA -> R.string.preparo_copia_falta
            Preparo.ENSAIO -> if (parte > 0) R.string.preparo_ensaio_parte else R.string.preparo_ensaio_falta
            Preparo.ENCICLOPEDIA -> R.string.preparo_enciclopedia_falta
            Preparo.IA -> R.string.preparo_ia_falta
            Preparo.DOCUMENTOS -> R.string.preparo_documentos_falta
            Preparo.VOZ -> R.string.preparo_voz_falta
            Preparo.AGUA, Preparo.COMIDA, Preparo.VALIDADE -> R.string.preparo_validade_falta
        },
    )
}

@Composable
private fun diasQueDuram(dias: Int, preparacao: Preparacao) =
    if (preparacao.mantimentos.isEmpty()) stringResource(R.string.preparo_nada) else pluralStringResource(R.plurals.preparo_dias, dias, dias)

// Ensaio de pane

data class AcoesEnsaio(val voltar: () -> Unit = {}, val comecar: () -> Unit = {}, val parar: () -> Unit = {}, val resolver: (Ensaio.Linha) -> Unit = {})

/** [feitoEm] já escrito. [temSolucao]: há uma tela que resolve esta linha. */
@Composable
fun TelaEnsaio(estado: Ensaio.Estado, feitoEm: String?, temSolucao: (Ensaio.Linha) -> Boolean, acoes: AcoesEnsaio) = Tela(stringResource(R.string.ensaio_titulo), acoes.voltar) {
    val agora = estado.agora
    val ultimo = estado.ultimo
    when {
        agora != null -> {
            Text(stringResource(R.string.ensaio_testando, stringResource(agora.titulo)), style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator({ agora.ordinal.toFloat() / Ensaio.Prova.entries.size }, Modifier.fillMaxWidth())
            BotaoContorno(stringResource(R.string.ensaio_parar), aoTocar = acoes.parar)
            estado.prontas.forEach { Resposta(it, temSolucao, acoes.resolver) }
        }
        ultimo == null -> {
            Text(stringResource(R.string.ensaio_intro), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.ensaio_intro_tempo))
            BotaoCheio(stringResource(R.string.ensaio_comecar), aoTocar = acoes.comecar)
        }
        else -> {
            val ruins = ultimo.falhariam
            Cartao(if (ruins.isEmpty()) stringResource(R.string.ensaio_tudo_certo) else pluralStringResource(R.plurals.ensaio_falhariam, ruins.size, ruins.size), if (ruins.isEmpty()) Tom.NEUTRO else Tom.AVISO) {
                if (feitoEm != null) Text(stringResource(R.string.ensaio_feito, feitoEm))
            }
            BotaoCheio(stringResource(R.string.ensaio_de_novo), aoTocar = acoes.comecar)
            Bloco(R.string.ensaio_o_que_falharia, ruins, temSolucao, acoes.resolver)
            Bloco(R.string.ensaio_funciona, ultimo.linhas.filter { it.situacao == Ensaio.Situacao.PASSOU }, temSolucao, acoes.resolver)
            Bloco(R.string.ensaio_nao_se_aplica, ultimo.linhas.filter { it.situacao == Ensaio.Situacao.NAO_SE_APLICA }, temSolucao, acoes.resolver)
        }
    }
}

@Composable
private fun Bloco(@StringRes titulo: Int, linhas: List<Ensaio.Linha>, temSolucao: (Ensaio.Linha) -> Boolean, aoResolver: (Ensaio.Linha) -> Unit) {
    if (linhas.isEmpty()) return
    Parte(stringResource(titulo))
    linhas.forEach { Resposta(it, temSolucao, aoResolver) }
}

@Composable
private fun Resposta(linha: Ensaio.Linha, temSolucao: (Ensaio.Linha) -> Boolean, aoResolver: (Ensaio.Linha) -> Unit) {
    val titulo = stringResource(linha.prova.titulo)
    if (linha.situacao == Ensaio.Situacao.PASSOU) return Feito(titulo)
    val motivo = linha.motivo?.let { stringResource(it.texto) }.orEmpty().let { if (linha.nome.isEmpty()) it else stringResource(R.string.ensaio_com_nome, it, linha.nome) }
    if (temSolucao(linha)) Linha(titulo, motivo, R.drawable.ic_alerta) { aoResolver(linha) }
    else Cartao(titulo) { Text(motivo) }
}
