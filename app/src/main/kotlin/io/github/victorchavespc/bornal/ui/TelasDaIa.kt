package io.github.victorchavespc.bornal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.dados.FonteCitada
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.PerguntaFeita
import io.github.victorchavespc.bornal.ia.Conversa
import io.github.victorchavespc.bornal.ia.EstadoDaIa
import io.github.victorchavespc.bornal.ia.Medida
import io.github.victorchavespc.bornal.ia.Modelo
import io.github.victorchavespc.bornal.ia.Modo
import io.github.victorchavespc.bornal.ia.Passo
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.LeituraDeFoto
import io.github.victorchavespc.bornal.nucleo.LinhaConferida
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.Tradutor
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** [ouvindo] nulo quando o aparelho não reconhece fala sem internet; [lendo] nulo quando não tem voz em português. */
data class DadosPerguntar(
    val ia: EstadoDaIa, val conversa: Conversa? = null, val recomendado: Pacote = ModelosDeIa.E4B, val baixa: Baixa? = null, val soWifi: Boolean = true,
    val texto: String = "", val ouvindo: Boolean? = null, val lendo: Boolean? = null, @param:StringRes val avisoDaVoz: Int? = null,
)

class AcoesPerguntar(
    val escrever: (String) -> Unit = {}, val perguntar: (String) -> Unit = {}, val ouvir: () -> Unit = {}, val parar: () -> Unit = {}, val nova: () -> Unit = {}, val ler: () -> Unit = {},
    val abrirFonte: (Procedencia) -> Unit = {}, val seguirGuia: (Guia) -> Unit = {}, val ligar: (String) -> Unit = {}, val baixar: (Pacote) -> Unit = {}, val tentar: () -> Unit = {},
    val historico: () -> Unit = {}, val modelos: () -> Unit = {}, val traduzir: () -> Unit = {}, val foto: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca(),
)

@Composable
fun TelaPerguntar(dados: DadosPerguntar, acoes: AcoesPerguntar, barra: @Composable () -> Unit = {}) = Tela(
    titulo = stringResource(R.string.aba_perguntar), barra = barra,
    acoes = { IconButton(onClick = acoes.historico) { Icon(painterResource(R.drawable.ic_historico), stringResource(R.string.perguntar_historico)) } },
) {
    OutlinedTextField(
        value = dados.texto, onValueChange = acoes.escrever, label = { Text(stringResource(if (dados.ouvindo == true) R.string.perguntar_ouvindo else R.string.perguntar_campo)) },
        modifier = Modifier.fillMaxWidth(), maxLines = 4,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { acoes.perguntar(dados.texto) }),
        trailingIcon = dados.ouvindo?.let { ouvindo -> { IconButton(onClick = acoes.ouvir) { Icon(painterResource(if (ouvindo) R.drawable.ic_parar else R.drawable.ic_microfone), stringResource(if (ouvindo) R.string.perguntar_parar_de_ouvir else R.string.perguntar_falar)) } } },
    )
    dados.avisoDaVoz?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    val conversa = dados.conversa
    if (conversa == null || dados.texto.isNotBlank()) BotaoCheio(stringResource(R.string.perguntar_botao), habilitado = dados.texto.any(Char::isLetterOrDigit), icone = R.drawable.ic_perguntar) { acoes.perguntar(dados.texto) }
    if (conversa != null) { Respondida(conversa, dados, acoes); return@Tela }

    SituacaoDaIa(dados, acoes)
    Text(stringResource(R.string.perguntar_explica), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Parte(stringResource(R.string.perguntar_exemplos))
    stringArrayResource(R.array.perguntas_de_exemplo).forEach { exemplo -> BotaoContorno(exemplo) { acoes.perguntar(exemplo) } }
    Parte(stringResource(R.string.perguntar_mais))
    Linha(stringResource(R.string.tradutor_titulo), stringResource(R.string.tradutor_texto_curto), R.drawable.ic_traduzir, acoes.traduzir)
    Linha(stringResource(R.string.foto_titulo), stringResource(R.string.foto_texto_curto), R.drawable.ic_camera, acoes.foto)
    Linha(stringResource(R.string.ia_ver_modelos), stringResource(R.string.ia_ver_modelos_texto), R.drawable.ic_ia, acoes.modelos)
}

/** O que impede a IA de responder agora, e o que fazer. Não mostra nada quando está tudo certo. */
@Composable
private fun SituacaoDaIa(dados: DadosPerguntar, acoes: AcoesPerguntar) {
    when (val ia = dados.ia) {
        EstadoDaIa.SemModelo -> if (dados.baixa != null) CartaoDeBaixa(dados.baixa, false, dados.soWifi, acoes.baixas) else Cartao(stringResource(R.string.ia_sem_modelo_titulo), Tom.AVISO) {
            Text(stringResource(R.string.ia_sem_modelo))
            BotaoCheio(stringResource(R.string.ia_baixar, dados.recomendado.nome, LocalContext.current.tamanhoLegivel(dados.recomendado.tamanho)), icone = R.drawable.ic_baixar) { acoes.baixar(dados.recomendado) }
            TextButton(onClick = acoes.modelos) { Text(stringResource(R.string.ia_ver_modelos)) }
        }
        EstadoDaIa.Ligando -> Trabalhando(stringResource(R.string.ia_ligando))
        is EstadoDaIa.Descansando -> Cartao(tom = Tom.AVISO) { Text(stringResource(ia.texto())) }
        EstadoDaIa.Falhou -> Cartao(tom = Tom.ERRO) {
            Text(stringResource(R.string.ia_falhou))
            TextButton(onClick = acoes.modelos) { Text(stringResource(R.string.ia_ver_modelos)) }
            TextButton(onClick = acoes.tentar) { Text(stringResource(R.string.ia_tentar)) }
        }
        else -> Unit
    }
}

@StringRes private fun EstadoDaIa.Descansando.texto() = if (motivo == EstadoDaIa.Motivo.BATERIA) R.string.ia_bateria else R.string.ia_quente

@Composable
private fun Trabalhando(texto: String) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(26.dp))
    Text(texto, Modifier.padding(start = 16.dp))
}

@Composable
private fun Respondida(conversa: Conversa, dados: DadosPerguntar, acoes: AcoesPerguntar) {
    Text(conversa.pergunta, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    conversa.emergencia?.let { guia ->
        Cartao(stringResource(R.string.resposta_primeiro), Tom.ERRO) {
            Text(guia.resumo)
            BotaoSocorro(stringResource(R.string.resposta_seguir, guia.titulo), icone = R.drawable.ic_socorro) { acoes.seguirGuia(guia) }
            guia.ligar?.let { numero -> BotaoContorno(ligarPara(numero)) { acoes.ligar(numero) } }
        }
    }
    val resposta = conversa.resposta
    if (resposta.achou) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Parte(stringResource(R.string.resposta_da_ia)) }
            if (dados.lendo != null && conversa.terminou) IconButton(onClick = acoes.ler) {
                Icon(painterResource(if (dados.lendo) R.drawable.ic_parar else R.drawable.ic_voz), stringResource(if (dados.lendo) R.string.parar_leitura else R.string.ler_em_voz_alta))
            }
        }
        Linhas(resposta.linhas) { n -> conversa.trechos.getOrNull(n - 1)?.let { acoes.abrirFonte(it.de) } }
    }
    when (conversa.passo) {
        Passo.BUSCANDO -> Trabalhando(stringResource(R.string.resposta_buscando))
        Passo.LIGANDO -> Trabalhando(stringResource(R.string.ia_ligando))
        Passo.PENSANDO -> Trabalhando(pluralStringResource(R.plurals.resposta_lendo, conversa.trechos.size, conversa.trechos.size))
        Passo.PRONTA -> if (!resposta.achou) {
            Cartao { Text(stringResource(R.string.resposta_nada), fontWeight = FontWeight.SemiBold); Text(stringResource(R.string.resposta_nada_dica)) }
        }
        Passo.PAROU -> Text(stringResource(if (resposta.achou) R.string.resposta_parou else R.string.resposta_parou_vazia), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Passo.SEM_IA -> SituacaoDaIa(dados, acoes)
    }
    if (!conversa.terminou) { if (conversa.passo != Passo.BUSCANDO) BotaoContorno(stringResource(R.string.perguntar_parar), aoTocar = acoes.parar); return }

    if (resposta.achou) {
        if (resposta.cortadas > 0) Text(pluralStringResource(R.plurals.resposta_cortadas, resposta.cortadas, resposta.cortadas), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.resposta_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Fontes(conversa.fontes, acoes.abrirFonte)
    } else if (conversa.trechos.isNotEmpty()) {
        Parte(stringResource(if (conversa.passo == Passo.SEM_IA) R.string.resposta_trechos else R.string.resposta_parecidos))
        conversa.trechos.take(if (conversa.passo == Passo.SEM_IA) TRECHOS_SEM_IA else 2).forEach { Trecho(it, acoes.abrirFonte) }
    }
    if (resposta.achou || conversa.trechos.isNotEmpty()) Text(stringResource(R.string.guia_nao_revisado), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (conversa.passo == Passo.PAROU || conversa.passo == Passo.SEM_IA) BotaoContorno(stringResource(R.string.perguntar_de_novo)) { acoes.perguntar(conversa.pergunta) }
    BotaoContorno(stringResource(R.string.perguntar_nova), aoTocar = acoes.nova)
}

@Composable
private fun Linhas(linhas: List<LinhaConferida>, abrir: (Int) -> Unit) = linhas.forEach { linha ->
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(linha.texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            linha.fontes.forEach { Numero(it) { abrir(it) } }
        }
        linha.literal?.let { Text(stringResource(R.string.resposta_na_fonte, it), Modifier.padding(start = 12.dp, top = 4.dp), fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Numero(numero: Int, aoTocar: () -> Unit) {
    val descricao = stringResource(R.string.resposta_abrir_fonte, numero)
    Surface(onClick = aoTocar, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.semantics { contentDescription = descricao }) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Text("$numero", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Procedencia.tipo() = when (this) {
    is Procedencia.DeGuia -> stringResource(R.string.fonte_guia)
    is Procedencia.DeLivro -> stringResource(R.string.fonte_livro)
    is Procedencia.DeDocumento -> stringResource(R.string.fonte_documento, pagina + 1)
}

@Composable
private fun Fontes(fontes: List<FonteCitada>, abrir: (Procedencia) -> Unit) {
    if (fontes.isEmpty()) return
    Parte(stringResource(R.string.resposta_fontes))
    fontes.forEach { fonte -> Linha("${fonte.numero}. ${fonte.titulo}", fonte.de.tipo()) { abrir(fonte.de) } }
}

@Composable
private fun Trecho(trecho: Passagem, abrir: (Procedencia) -> Unit) = Cartao(trecho.titulo) {
    Text(trecho.texto)
    Text(trecho.de.tipo(), style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = { abrir(trecho.de) }) { Text(stringResource(R.string.fonte_abrir)) }
}

private const val TRECHOS_SEM_IA = 5
/** Disque-Intoxicação da Anvisa, o mesmo número dos guias de picada e de intoxicação. */
private const val DISQUE_INTOXICACAO = "0800 722 6001"

@Composable
fun TelaHistorico(perguntas: List<Guardado<PerguntaFeita>>?, aoVoltar: () -> Unit, aoAbrirFonte: (Procedencia) -> Unit, aoPerguntar: (String) -> Unit, aoApagar: (List<String>) -> Unit) =
    Tela(titulo = stringResource(R.string.perguntar_historico), aoVoltar = aoVoltar) {
        var aberta by rememberSaveable { mutableStateOf<String?>(null) }
        var confirmando by rememberSaveable { mutableStateOf(false) }
        val idioma = LocalLocale.current.platformLocale
        val data = remember(idioma) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, idioma) }
        Text(stringResource(R.string.historico_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (perguntas == null) return@Tela
        if (perguntas.isEmpty()) Text(stringResource(R.string.historico_vazio))
        perguntas.forEach { feita ->
            if (feita.id != aberta) Linha(feita.valor.pergunta, data.format(Date(feita.alteradoEm))) { aberta = feita.id }
            else Cartao(feita.valor.pergunta) {
                Text(data.format(Date(feita.alteradoEm)), style = MaterialTheme.typography.bodySmall)
                if (feita.valor.linhas.isEmpty()) Text(stringResource(R.string.resposta_nada))
                else Linhas(feita.valor.linhas) { n -> feita.valor.fontes.firstOrNull { it.numero == n }?.let { aoAbrirFonte(it.de) } }
                FlowRow {
                    TextButton(onClick = { aoPerguntar(feita.valor.pergunta) }) { Text(stringResource(R.string.perguntar_de_novo)) }
                    TextButton(onClick = { aberta = null; aoApagar(listOf(feita.id)) }) { Text(stringResource(R.string.historico_apagar), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        if (perguntas.isNotEmpty()) BotaoContorno(stringResource(R.string.historico_apagar_tudo), perigo = true) { confirmando = true }
        if (confirmando) Confirmar(stringResource(R.string.historico_confirma), stringResource(R.string.historico_apagar), { confirmando = false }) { confirmando = false; aoApagar(perguntas.map { it.id }) }
    }

@Composable
private fun Confirmar(texto: String, botao: String, aoDesistir: () -> Unit, aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = aoDesistir, text = { Text(texto) },
    confirmButton = { TextButton(onClick = aoConfirmar) { Text(botao, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = aoDesistir) { Text(stringResource(R.string.cancelar)) } },
)

data class DadosModelos(
    val naPasta: List<Modelo>, val emUso: Modelo?, val memoria: Long, val recomendado: Pacote, val livre: Long, val ia: EstadoDaIa, val fila: List<Baixa> = emptyList(), val soWifi: Boolean = true,
    val trazendo: Float? = null, @param:StringRes val erro: Int? = null, val medindo: Boolean = false, val medida: Medida? = null, val medicaoFalhou: Boolean = false, val semPlaca: Boolean = false,
)

class AcoesModelos(
    val voltar: () -> Unit = {}, val baixar: (Pacote) -> Unit = {}, val usar: (Modelo) -> Unit = {}, val apagar: (Modelo) -> Unit = {}, val trazer: () -> Unit = {}, val medir: () -> Unit = {},
    val tentarPlaca: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca(),
)

@Composable
fun TelaModelos(dados: DadosModelos, acoes: AcoesModelos) = Tela(titulo = stringResource(R.string.modelos_titulo), aoVoltar = acoes.voltar) {
    val contexto = LocalContext.current
    var apagando by remember { mutableStateOf<Modelo?>(null) }
    Text(stringResource(R.string.modelos_memoria, contexto.tamanhoLegivel(dados.memoria), dados.recomendado.nome))
    if (ModelosDeIa.apertado(dados.memoria)) Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.modelos_apertado)) }
    ModelosDeIa.TODOS.sortedByDescending { it.id == dados.recomendado.id }.forEach { pacote ->
        val guardado = dados.naPasta.firstOrNull { it.pacote == pacote.id }
        val baixa = dados.fila.firstOrNull { it.pacote.id == pacote.id }
        Cartao(pacote.nome) {
            if (pacote.id == dados.recomendado.id) Text(stringResource(R.string.modelo_recomendado), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(stringResource(if (pacote.id == ModelosDeIa.E4B.id) R.string.modelo_e4b else R.string.modelo_e2b))
            when {
                guardado != null -> Guardado(guardado, guardado == dados.emUso, { acoes.usar(guardado) }) { apagando = guardado }
                baixa != null -> Unit
                dados.livre < pacote.tamanho + FOLGA -> Text(stringResource(R.string.modelo_sem_espaco, contexto.tamanhoLegivel(pacote.tamanho + FOLGA)), color = MaterialTheme.colorScheme.error)
                else -> BotaoCheio(stringResource(R.string.modelo_baixar, contexto.tamanhoLegivel(pacote.tamanho)), icone = R.drawable.ic_baixar) { acoes.baixar(pacote) }
            }
        }
        if (baixa != null) CartaoDeBaixa(baixa, dados.fila.any { it.situacao == Situacao.BAIXANDO && it !== baixa }, dados.soWifi, acoes.baixas)
    }
    dados.naPasta.filter { modelo -> ModelosDeIa.TODOS.none { it.id == modelo.pacote } }.forEach { modelo ->
        Cartao(modelo.nome) { Text(stringResource(R.string.modelo_de_fora)); Guardado(modelo, modelo == dados.emUso, { acoes.usar(modelo) }) { apagando = modelo } }
    }
    if (dados.trazendo != null) Trabalhando(stringResource(R.string.modelos_trazendo, (dados.trazendo * 100).toInt())) else BotaoContorno(stringResource(R.string.modelos_trazer), aoTocar = acoes.trazer)
    dados.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }

    if (dados.emUso != null) {
        Parte(stringResource(R.string.modelos_velocidade))
        when (val ia = dados.ia) {
            is EstadoDaIa.Pronta -> {
                Text(stringResource(when (ia.modo) { Modo.PLACA_COM_RASCUNHO -> R.string.modo_rascunho; Modo.PLACA -> R.string.modo_placa; Modo.PROCESSADOR -> R.string.modo_processador }))
                if (dados.medindo) Trabalhando(stringResource(R.string.modelos_medindo)) else BotaoContorno(stringResource(R.string.modelos_medir), aoTocar = acoes.medir)
                dados.medida?.let { Text(stringResource(R.string.modelos_medida, umaCasa(it.primeira), umaCasa(it.porSegundo)), fontWeight = FontWeight.SemiBold) }
                if (dados.medicaoFalhou) Text(stringResource(R.string.modelos_medir_falhou), color = MaterialTheme.colorScheme.error)
            }
            is EstadoDaIa.Descansando -> Text(stringResource(ia.texto()))
            EstadoDaIa.Falhou -> Text(stringResource(R.string.ia_falhou), color = MaterialTheme.colorScheme.error)
            else -> Trabalhando(stringResource(R.string.ia_ligando))
        }
        if (dados.semPlaca) BotaoContorno(stringResource(R.string.modo_tentar_placa), aoTocar = acoes.tentarPlaca)
    }
    Text(stringResource(R.string.modelos_origem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    apagando?.let { modelo -> Confirmar(stringResource(R.string.modelo_apagar_confirma, modelo.nome), stringResource(R.string.modelo_apagar), { apagando = null }) { apagando = null; acoes.apagar(modelo) } }
}

private const val FOLGA = 300L shl 20
private fun umaCasa(valor: Double) = "%.1f".format(Locale.forLanguageTag("pt-BR"), valor)

@Composable
private fun Guardado(modelo: Modelo, emUso: Boolean, usar: () -> Unit, apagar: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f).heightIn(min = 48.dp).selectable(emUso, role = Role.RadioButton, onClick = usar), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(emUso, onClick = null)
        Text(stringResource(if (emUso) R.string.modelo_em_uso else R.string.modelo_usar) + ", " + LocalContext.current.tamanhoLegivel(modelo.tamanho), Modifier.padding(start = 12.dp))
    }
    TextButton(onClick = apagar) { Text(stringResource(R.string.modelo_apagar), color = MaterialTheme.colorScheme.error) }
}

data class DadosTradutor(
    val ia: EstadoDaIa, val de: Tradutor.Idioma, val para: Tradutor.Idioma, val texto: String = "", val traducao: String = "", val traduzindo: Boolean = false, val falhou: Boolean = false,
    val ouvindo: Boolean? = null, @param:StringRes val avisoDaVoz: Int? = null, val semVoz: Boolean = false, val numerosDiferentes: Boolean = false,
)

class AcoesTradutor(
    val voltar: () -> Unit = {}, val escolherDe: (Tradutor.Idioma) -> Unit = {}, val escolherPara: (Tradutor.Idioma) -> Unit = {}, val trocar: () -> Unit = {}, val escrever: (String) -> Unit = {},
    val falar: () -> Unit = {}, val traduzir: () -> Unit = {}, val ouvir: () -> Unit = {}, val frases: () -> Unit = {}, val modelos: () -> Unit = {},
)

@Composable
fun TelaTradutor(dados: DadosTradutor, acoes: AcoesTradutor) = Tela(titulo = stringResource(R.string.tradutor_titulo), aoVoltar = acoes.voltar) {
    if (!IaPronta(dados.ia, R.string.tradutor_sem_ia, acoes.modelos)) { BotaoContorno(stringResource(R.string.tradutor_frases), aoTocar = acoes.frases); return@Tela }
    Idiomas(R.string.tradutor_de, dados.de, acoes.escolherDe)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Idiomas(R.string.tradutor_para, dados.para, acoes.escolherPara) }
        IconButton(onClick = acoes.trocar) { Icon(painterResource(R.drawable.ic_trocar), stringResource(R.string.tradutor_trocar)) }
    }
    OutlinedTextField(
        value = dados.texto, onValueChange = acoes.escrever, label = { Text(stringResource(if (dados.ouvindo == true) R.string.perguntar_ouvindo else R.string.tradutor_campo)) }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 8,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        trailingIcon = dados.ouvindo?.let { ouvindo -> { IconButton(onClick = acoes.falar) { Icon(painterResource(if (ouvindo) R.drawable.ic_parar else R.drawable.ic_microfone), stringResource(if (ouvindo) R.string.perguntar_parar_de_ouvir else R.string.tradutor_falar)) } } },
    )
    dados.avisoDaVoz?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    BotaoCheio(stringResource(R.string.tradutor_botao), habilitado = !dados.traduzindo && dados.texto.any(Char::isLetterOrDigit), icone = R.drawable.ic_traduzir, aoTocar = acoes.traduzir)
    if (dados.traducao.isNotEmpty()) Cartao(tom = Tom.AVISO) {
        SelectionContainer { Text(dados.traducao, style = MaterialTheme.typography.headlineSmall) }
        if (!dados.traduzindo) TextButton(onClick = acoes.ouvir) { Icon(painterResource(R.drawable.ic_voz), null); Text(stringResource(R.string.tradutor_ouvir), Modifier.padding(start = 8.dp)) }
        if (dados.semVoz) Text(stringResource(R.string.tradutor_sem_voz))
    }
    if (dados.numerosDiferentes) Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.tradutor_numeros), fontWeight = FontWeight.SemiBold) }
    if (dados.traduzindo && dados.traducao.isEmpty()) CircularProgressIndicator(Modifier.size(28.dp))
    if (dados.falhou) Text(stringResource(R.string.tradutor_falhou), color = MaterialTheme.colorScheme.error)
    Text(stringResource(R.string.tradutor_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant)
    BotaoContorno(stringResource(R.string.tradutor_frases), aoTocar = acoes.frases)
}

@Composable
private fun Idiomas(@StringRes titulo: Int, escolhido: Tradutor.Idioma, escolher: (Tradutor.Idioma) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val idioma = LocalLocale.current.platformLocale
    Text(stringResource(titulo), Modifier.padding(end = 12.dp), fontWeight = FontWeight.SemiBold)
    // O escolhido vem primeiro: assim ele nunca fica escondido fora da tela.
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tradutor.Idioma.entries.sortedByDescending { it == escolhido }.forEach { opcao ->
            FilterChip(opcao == escolhido, { escolher(opcao) }, { Text(Locale.forLanguageTag(opcao.etiqueta).getDisplayLanguage(idioma).replaceFirstChar { it.titlecase(idioma) }) })
        }
    }
}

/** Mostra o que falta para a IA trabalhar. Verdadeiro quando ela está pronta. */
@Composable
private fun IaPronta(ia: EstadoDaIa, @StringRes semModelo: Int, verModelos: () -> Unit): Boolean {
    when (ia) {
        is EstadoDaIa.Pronta -> return true
        EstadoDaIa.SemModelo -> Cartao(stringResource(R.string.ia_sem_modelo_titulo), Tom.AVISO) { Text(stringResource(semModelo)); BotaoCheio(stringResource(R.string.ia_ver_modelos), icone = R.drawable.ic_baixar, aoTocar = verModelos) }
        is EstadoDaIa.Descansando -> Cartao(tom = Tom.AVISO) { Text(stringResource(ia.texto())) }
        EstadoDaIa.Falhou -> Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.ia_falhou)); TextButton(onClick = verModelos) { Text(stringResource(R.string.ia_ver_modelos)) } }
        EstadoDaIa.Desligada, EstadoDaIa.Ligando -> Trabalhando(stringResource(R.string.ia_ligando))
    }
    return false
}

data class DadosFoto(val ia: EstadoDaIa, val foto: ImageBitmap? = null, val lendo: Boolean = false, val lida: LeituraDeFoto.Lida? = null, @param:StringRes val erro: Int? = null, val voz: Boolean? = null)

class AcoesFoto(
    val voltar: () -> Unit = {}, val tirar: () -> Unit = {}, val escolher: () -> Unit = {}, val ouvir: () -> Unit = {}, val traduzir: (String) -> Unit = {}, val ligar: (String) -> Unit = {}, val modelos: () -> Unit = {},
)

@Composable
fun TelaFoto(dados: DadosFoto, acoes: AcoesFoto) = Tela(titulo = stringResource(R.string.foto_titulo), aoVoltar = acoes.voltar) {
    val pronta = IaPronta(dados.ia, R.string.foto_sem_ia, acoes.modelos)
    if (!pronta && dados.foto == null) return@Tela
    dados.foto?.let { Image(it, stringResource(R.string.foto_descricao), Modifier.fillMaxWidth().heightIn(max = 260.dp)) }
    if (dados.lendo) Trabalhando(stringResource(R.string.foto_lendo))
    dados.lida?.let { lida ->
        if (lida.identificar) Cartao(stringResource(R.string.foto_recusa_titulo), Tom.ERRO) {
            Text(stringResource(R.string.foto_recusa))
            BotaoSocorro(ligarPara("192")) { acoes.ligar("192") }
            BotaoContorno(stringResource(R.string.foto_disque_intoxicacao)) { acoes.ligar(DISQUE_INTOXICACAO) }
        }
        if (lida.texto.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Parte(stringResource(R.string.foto_escrito)) }
                if (dados.voz != null) IconButton(onClick = acoes.ouvir) { Icon(painterResource(if (dados.voz) R.drawable.ic_parar else R.drawable.ic_voz), stringResource(if (dados.voz) R.string.parar_leitura else R.string.ler_em_voz_alta)) }
            }
            Cartao { SelectionContainer { Text(lida.texto, style = MaterialTheme.typography.bodyLarge) } }
            Text(stringResource(R.string.foto_confira), fontWeight = FontWeight.SemiBold)
            BotaoContorno(stringResource(R.string.foto_traduzir)) { acoes.traduzir(lida.texto) }
        } else if (!lida.identificar) Text(stringResource(R.string.foto_nada))
    }
    dados.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    if (dados.foto == null) Text(stringResource(R.string.foto_explica))
    if (!dados.lendo && pronta) {
        BotaoCheio(stringResource(R.string.foto_tirar), icone = R.drawable.ic_camera, aoTocar = acoes.tirar)
        BotaoContorno(stringResource(R.string.foto_escolher), aoTocar = acoes.escolher)
    }
}
