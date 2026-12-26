package io.github.victorchavespc.bornal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
fun TelaPane(dados: DadosPane, acoes: AcoesPane) = Tela(stringResource(R.string.pane_titulo), acoes.voltar, novidade = dados.pane.ligado) {
    if (dados.pane.ligado) PaneLigada(dados, acoes) else PaneDesligada(dados, acoes)
    Grupo(Modifier.padding(top = 4.dp)) { Chave(stringResource(R.string.pane_avisar), stringResource(R.string.pane_avisar_texto), dados.avisar, acoes.mudarAvisar) }
}

@Composable
private fun PaneDesligada(dados: DadosPane, acoes: AcoesPane) {
    if (dados.pane.oferecer) Cartao(stringResource(R.string.pane_oferta), Tom.AVISO) { Text(stringResource(R.string.pane_oferta_texto)) }
    Capa(stringResource(R.string.pane_capa), stringResource(R.string.pane_intro), R.drawable.gravura_lampiao, Papel.BRASA) {}
    Cartao(stringResource(R.string.pane_o_que_muda)) {
        listOf(R.string.pane_muda_tela, R.string.pane_muda_bateria, R.string.pane_muda_posicao, R.string.pane_muda_rede, R.string.pane_muda_passos).forEach { Marcado(stringResource(it)) }
    }
    BotaoCheio(stringResource(R.string.pane_ligar), icone = R.drawable.ic_pane, aoTocar = acoes.ligar)
    BotaoContorno(stringResource(R.string.ensaio_titulo), icone = R.drawable.ic_ensaio, aoTocar = acoes.ensaiar)
}

@Composable
private fun PaneLigada(dados: DadosPane, acoes: AcoesPane) {
    if (dados.pane.voltou) CartaoVoltou(acoes.desligar, acoes.dispensar)
    Cartao(stringResource(R.string.pane_ligado), Tom.AVISO) {
        Text(stringResource(R.string.pane_ligado_desde, haQuantasHoras(dados.pane.ligadoEm, dados.agora)))
        Text(textoDaBateria(dados.bateria, dados.pane.medidas.lastOrNull()?.carregando == true), style = MaterialTheme.typography.titleMedium)
    }
    val atual = RoteiroDaPane.atual(dados.etapas, dados.pane.ligadoEm, dados.agora)
    // A etapa em que se está vem primeiro; as que já passaram ficam embaixo, porque ainda pode faltar algo nelas.
    (listOf(atual) + (atual + 1..dados.etapas.lastIndex) + (0 until atual)).forEach { i -> Etapa(dados, i, aberta = i == atual, futura = i > atual, acoes) }
    Miudo(stringResource(R.string.guia_nao_revisado))
    Grupo(Modifier.padding(top = 4.dp)) {
        Linha(stringResource(R.string.pane_economia), icone = R.drawable.ic_bateria, papel = Papel.MANDACARU, aoTocar = acoes.economia)
        Linha(stringResource(R.string.pane_aviao), stringResource(R.string.pane_aviao_texto), R.drawable.ic_sem_rede, Papel.RIO, aoTocar = acoes.aviao)
    }
    BotaoContorno(stringResource(R.string.pane_desligar), icone = R.drawable.ic_parar, aoTocar = acoes.desligar)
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
    val feitos = etapa.passos.count { it.id in dados.pane.feitos }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 12.dp)) { Parte(etapa.titulo) }
        AroDeCostura(feitos.toFloat() / etapa.passos.size, 44.dp, pontos = etapa.passos.size.coerceAtLeast(6)) { Text("$feitos", style = MaterialTheme.typography.labelLarge) }
    }
    Grupo {
        etapa.passos.forEach { passo ->
            val feito = passo.id in dados.pane.feitos
            Marcavel(passo.texto, null, feito, riscado = feito, aoLado = {
                IconButton({ acoes.abrirGuia(passo.guia) }, Modifier.padding(end = 6.dp)) { Icon(painterResource(R.drawable.ic_biblioteca), stringResource(R.string.pane_abrir_guia), tint = MaterialTheme.colorScheme.secondary) }
            }) { acoes.marcar(passo, it) }
        }
    }
}

@Composable
fun CartaoVoltou(aoDesligar: () -> Unit, aoContinuar: () -> Unit) = Cartao(stringResource(R.string.pane_voltou), Tom.AVISO) {
    Text(stringResource(R.string.pane_voltou_texto))
    BotaoCheio(stringResource(R.string.pane_desligar), icone = R.drawable.ic_certo, aoTocar = aoDesligar)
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
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        AroDeCostura(dados.nota.nota / 100f, 196.dp, pontos = 25) {
            Column(Modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
                val maior = MaterialTheme.typography.displayLarge
                Text("${dados.nota.nota}", Modifier.padding(horizontal = 34.dp), style = maior, maxLines = 1, autoSize = TextAutoSize.StepBased(28.sp, maior.fontSize))
                Text(stringResource(R.string.guardiao_de_cem), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, MaterialTheme.typography.labelLarge.fontSize))
            }
        }
        Text(stringResource(R.string.guardiao_nota_texto), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    val falta = dados.nota.falta
    if (falta.isNotEmpty()) Parte(stringResource(R.string.guardiao_falta))
    if (falta.isNotEmpty()) Grupo { falta.forEach { item -> Linha(stringResource(item.preparo.titulo()), textoDoQueFalta(item.preparo, item.parte, dados), item.preparo.icone(), item.preparo.papel()) { acoes.resolver(item.preparo) } } }
    val pronto = dados.nota.itens.filter { it.parte >= 1 }
    if (pronto.isNotEmpty()) {
        Parte(stringResource(R.string.guardiao_pronto))
        Grupo { pronto.forEach { Feito(stringResource(it.preparo.titulo())) } }
    }
    Parte(stringResource(R.string.guardiao_arquivos))
    Text(dados.feitaEm?.let { stringResource(R.string.guardiao_feita, it) } ?: stringResource(R.string.guardiao_nunca))
    if (dados.problemas.isEmpty()) Text(stringResource(R.string.guardiao_sem_problema)) else Cartao(tom = Tom.ERRO) {
        dados.problemas.forEach { problema ->
            Text(stringResource(when (problema.defeito) { Defeito.AUSENTE -> R.string.guardiao_ausente; Defeito.TAMANHO -> R.string.guardiao_incompleto; Defeito.CONTEUDO -> R.string.guardiao_estragado }, problema.item.nome))
        }
    }
    if (dados.consertos > 0) BotaoCheio(stringResource(R.string.guardiao_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
    if (dados.trocando.isNotEmpty()) Text(stringResource(R.string.guardiao_trocando, dados.trocando.joinToString(", ")))
    if (dados.semEspaco.isNotEmpty()) Text(stringResource(R.string.guardiao_sem_espaco, dados.semEspaco.joinToString(", ")))
    if (dados.andamento != null) Cartao {
        Text(stringResource(R.string.guardiao_conferindo, (dados.andamento * 100).toInt()), style = MaterialTheme.typography.titleMedium)
        Andamento(dados.andamento)
    } else BotaoContorno(stringResource(R.string.guardiao_conferir), icone = R.drawable.ic_guardiao, aoTocar = acoes.conferir)
    Grupo(Modifier.padding(top = 4.dp)) { Chave(stringResource(R.string.guardiao_trocar), stringResource(R.string.guardiao_trocar_texto), dados.troca, acoes.mudarTroca) }
}

@Composable
private fun Feito(texto: String) {
    val dito = stringResource(R.string.preparo_pronto, texto)
    Surface(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = dito }, shape = formaDaLinha, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_pronto), null, tint = MaterialTheme.colorScheme.primary)
            Text(texto, style = MaterialTheme.typography.bodyLarge)
        }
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

private fun Preparo.papel() = when (this) {
    Preparo.AGUA, Preparo.VOZ -> Papel.RIO
    Preparo.COMIDA, Preparo.VALIDADE, Preparo.ENCICLOPEDIA -> Papel.MILHO
    Preparo.MAPA, Preparo.PASTA -> Papel.MANDACARU
    Preparo.MEDICINA, Preparo.FICHA -> Papel.BARRO
    Preparo.PLANO, Preparo.COPIA -> Papel.RUMO
    Preparo.INTEGRIDADE, Preparo.DOCUMENTOS -> Papel.TEMPORAL
    Preparo.ENSAIO -> Papel.BRASA
    Preparo.IA -> Papel.FLOR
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
fun TelaEnsaio(estado: Ensaio.Estado, feitoEm: String?, temSolucao: (Ensaio.Linha) -> Boolean, acoes: AcoesEnsaio) = Tela(stringResource(R.string.ensaio_titulo), acoes.voltar, novidade = estado.agora == null) {
    val agora = estado.agora
    val ultimo = estado.ultimo
    when {
        agora != null -> {
            val prova = agora.ordinal; val provas = Ensaio.Prova.entries.size
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                AroDeCostura(prova.toFloat() / provas, 176.dp, pontos = 2 * provas) { Gravura(R.drawable.gravura_energia, MaterialTheme.colorScheme.secondary, 104.dp) }
                Text(stringResource(R.string.ensaio_testando, stringResource(agora.titulo)), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
            BotaoContorno(stringResource(R.string.ensaio_parar), icone = R.drawable.ic_parar, aoTocar = acoes.parar)
            if (estado.prontas.isNotEmpty()) Grupo { estado.prontas.forEach { Resposta(it, temSolucao, acoes.resolver) } }
        }
        ultimo == null -> {
            Capa(stringResource(R.string.ensaio_capa), stringResource(R.string.ensaio_intro), R.drawable.gravura_energia, Papel.BRASA) {}
            Miudo(stringResource(R.string.ensaio_intro_tempo), R.drawable.ic_cronometro)
            BotaoCheio(stringResource(R.string.ensaio_comecar), icone = R.drawable.ic_ensaio, aoTocar = acoes.comecar)
        }
        else -> {
            val ruins = ultimo.falhariam
            Cartao(if (ruins.isEmpty()) stringResource(R.string.ensaio_tudo_certo) else pluralStringResource(R.plurals.ensaio_falhariam, ruins.size, ruins.size), if (ruins.isEmpty()) Tom.NEUTRO else Tom.AVISO) {
                if (feitoEm != null) Text(stringResource(R.string.ensaio_feito, feitoEm))
            }
            BotaoContorno(stringResource(R.string.ensaio_de_novo), icone = R.drawable.ic_atualizar, aoTocar = acoes.comecar)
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
    Grupo { linhas.forEach { Resposta(it, temSolucao, aoResolver) } }
}

@Composable
private fun Resposta(linha: Ensaio.Linha, temSolucao: (Ensaio.Linha) -> Boolean, aoResolver: (Ensaio.Linha) -> Unit) {
    val titulo = stringResource(linha.prova.titulo)
    if (linha.situacao == Ensaio.Situacao.PASSOU) return Feito(titulo)
    val motivo = linha.motivo?.let { stringResource(it.texto) }.orEmpty().let { if (linha.nome.isEmpty()) it else stringResource(R.string.ensaio_com_nome, it, linha.nome) }
    if (temSolucao(linha)) Linha(titulo, motivo, R.drawable.ic_alerta, Papel.BRASA) { aoResolver(linha) }
    else Surface(Modifier.fillMaxWidth(), shape = formaDaLinha, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            Fraco(motivo)
        }
    }
}
