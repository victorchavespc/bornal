package io.github.victorchavespc.bornal.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
import io.github.victorchavespc.bornal.nucleo.LinhaLivre
import io.github.victorchavespc.bornal.nucleo.IaDoLeque
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Tradutor
import io.github.victorchavespc.bornal.som.Ditado
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class EstadoDoMicrofone(@param:StringRes val aviso: Int) {
    FECHADO(0), PREPARANDO(R.string.microfone_preparando), OUVINDO(R.string.microfone_ouvindo), OUVINDO_PELA_IA(R.string.microfone_ouvindo_ia), TERMINANDO(R.string.microfone_terminando);

    companion object {
        /** [pelaIa]: o texto não sai enquanto a pessoa fala, e sim a cada pausa. */
        fun de(estado: Ditado.Estado, pelaIa: Boolean = false) = when (estado) { Ditado.Estado.PREPARANDO -> PREPARANDO; Ditado.Estado.OUVINDO -> if (pelaIa) OUVINDO_PELA_IA else OUVINDO; Ditado.Estado.TERMINANDO -> TERMINANDO }
    }
}

/** [microfone] nulo quando o aparelho não reconhece fala sem internet; [lendo] nulo quando não tem voz em português. */
data class DadosPerguntar(
    val ia: EstadoDaIa, val conversa: Conversa? = null, val recomendado: Pacote = ModelosDeIa.E4B, val baixa: Baixa? = null, val soWifi: Boolean = true,
    val texto: String = "", val microfone: EstadoDoMicrofone? = null, val lendo: Boolean? = null, @param:StringRes val avisoDaVoz: Int? = null, val forca: () -> Float = { 0f },
    /** O ditado do Bornal, enquanto não está no celular. */
    val ditado: PacoteNaTela? = null,
)

class AcoesPerguntar(
    val escrever: (String) -> Unit = {}, val perguntar: (String) -> Unit = {}, val ouvir: () -> Unit = {}, val parar: () -> Unit = {}, val nova: () -> Unit = {}, val soltar: () -> Unit = {}, val ler: () -> Unit = {},
    val abrirFonte: (Procedencia) -> Unit = {}, val seguirGuia: (Guia) -> Unit = {}, val ligar: (String) -> Unit = {}, val baixar: (Pacote) -> Unit = {}, val tentar: () -> Unit = {},
    val historico: () -> Unit = {}, val modelos: () -> Unit = {}, val traduzir: () -> Unit = {}, val foto: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca(),
)

/** A pergunta fica embaixo, no polegar, tanto antes quanto depois da resposta. */
@Composable
fun TelaPerguntar(dados: DadosPerguntar, acoes: AcoesPerguntar) = Tela(
    titulo = stringResource(R.string.aba_perguntar),
    acoes = { BotaoRedondo(R.drawable.ic_historico, stringResource(R.string.perguntar_historico), aoTocar = acoes.historico) },
    rodape = {
        dados.avisoDaVoz?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        val vale = dados.texto.any(Char::isLetterOrDigit)
        AvisoDoMicrofone(dados.microfone, dados.forca)
        CampoDeConversa(dados.texto, stringResource(if (dados.conversa == null) R.string.perguntar_campo else R.string.perguntar_continuar), aoEnviar = { if (vale) acoes.perguntar(dados.texto) }, aoMudar = acoes.escrever) {
            dados.microfone?.let { BotaoDeFala(it, R.string.perguntar_falar, acoes.ouvir) }
            BotaoRedondo(R.drawable.ic_mandar, stringResource(R.string.perguntar_botao), habilitado = vale, cheio = true) { acoes.perguntar(dados.texto) }
        }
    },
    botoesAoLado = false,
) {
    val conversa = dados.conversa
    if (conversa != null) { Respondida(conversa, dados, acoes); return@Tela }

    Capa(stringResource(R.string.perguntar_capa), stringResource(R.string.perguntar_explica), R.drawable.gravura_lampiao, Papel.FLOR) {}
    LembreteDeRiscos(R.string.riscos_resposta, alerta = true)
    SituacaoDaIa(dados, acoes)
    // Quem ainda vai baixar a IA vê uma oferta de cada vez.
    dados.ditado?.takeIf { dados.ia != EstadoDaIa.SemModelo || it.baixa != null }?.let { OfertaDeDitado(it, acoes.baixas) { acoes.baixar(it.pacote) } }
    Parte(stringResource(R.string.perguntar_exemplos))
    Grupo { stringArrayResource(R.array.perguntas_de_exemplo).forEach { exemplo -> Linha(exemplo) { acoes.perguntar(exemplo) } } }
    Parte(stringResource(R.string.perguntar_mais))
    Grupo {
        Linha(stringResource(R.string.tradutor_titulo), stringResource(R.string.tradutor_texto_curto), R.drawable.ic_traduzir, Papel.RUMO, aoTocar = acoes.traduzir)
        Linha(stringResource(R.string.foto_titulo), stringResource(R.string.foto_texto_curto), R.drawable.ic_camera, Papel.SOL, aoTocar = acoes.foto)
        Linha(stringResource(R.string.ia_ver_modelos), stringResource(R.string.ia_ver_modelos_texto), R.drawable.ic_ia, Papel.FLOR, aoTocar = acoes.modelos)
    }
}

@Composable
private fun BotaoDeFala(estado: EstadoDoMicrofone, @StringRes falar: Int, aoTocar: () -> Unit) {
    val aberto = estado != EstadoDoMicrofone.FECHADO
    BotaoRedondo(if (aberto) R.drawable.ic_parar else R.drawable.ic_microfone, stringResource(if (aberto) R.string.perguntar_parar_de_ouvir else falar), ligado = aberto, aoTocar = aoTocar)
}

/** Diz a hora certa de falar: antes de o microfone abrir, o que se diz se perde. As barras mostram que o som está chegando. */
@Composable
private fun AvisoDoMicrofone(estado: EstadoDoMicrofone?, forca: () -> Float) {
    if (estado == null || estado == EstadoDoMicrofone.FECHADO) return
    val ouvindo = estado == EstadoDoMicrofone.OUVINDO || estado == EstadoDoMicrofone.OUVINDO_PELA_IA
    val cor by animateColorAsState(if (ouvindo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "microfone")
    val altura by animateFloatAsState(if (ouvindo) forca() else 0f, label = "som")
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(34.dp, 24.dp).drawBehind {
            val largura = 4.dp.toPx(); val passo = (size.width - largura) / (BARRAS.size - 1)
            BARRAS.forEachIndexed { i, parte ->
                val alta = (size.height * (0.18f + 0.82f * altura * parte)).coerceAtLeast(largura)
                drawRoundRect(cor, Offset(passo * i, (size.height - alta) / 2), Size(largura, alta), CornerRadius(largura / 2))
            }
        })
        Text(stringResource(estado.aviso), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.titleSmall)
    }
}

private val BARRAS = floatArrayOf(0.5f, 0.85f, 1f, 0.7f, 0.45f)

/** O que impede a IA de responder agora, e o que fazer. Não mostra nada quando está tudo certo. */
@Composable
private fun SituacaoDaIa(dados: DadosPerguntar, acoes: AcoesPerguntar) {
    when (val ia = dados.ia) {
        EstadoDaIa.SemModelo -> if (dados.baixa != null) CartaoDeBaixa(dados.baixa, false, dados.soWifi, acoes.baixas) else Cartao(stringResource(R.string.ia_sem_modelo_titulo)) {
            Text(stringResource(R.string.ia_sem_modelo))
            BotaoCheio(stringResource(R.string.ia_baixar, dados.recomendado.nome, LocalContext.current.tamanhoLegivel(dados.recomendado.tamanho)), icone = R.drawable.ic_baixar) { acoes.baixar(dados.recomendado) }
        }
        EstadoDaIa.Ligando -> Trabalhando(stringResource(R.string.ia_ligando))
        is EstadoDaIa.Descansando -> Cartao(tom = Tom.AVISO) { Text(stringResource(ia.texto())) }
        EstadoDaIa.Falhou, EstadoDaIa.Pesada -> Cartao(tom = Tom.ERRO) {
            Text(stringResource(ia.porQueNao()))
            PeDoCartao {
                BotaoLeve(stringResource(R.string.ia_tentar), icone = R.drawable.ic_atualizar, aoTocar = acoes.tentar)
                BotaoLeve(stringResource(R.string.ia_ver_modelos), icone = R.drawable.ic_ia, aoTocar = acoes.modelos)
            }
        }
        else -> Unit
    }
}

@StringRes private fun EstadoDaIa.porQueNao() = if (this == EstadoDaIa.Pesada) R.string.ia_pesada else R.string.ia_falhou
@StringRes private fun EstadoDaIa.Descansando.texto() = if (motivo == EstadoDaIa.Motivo.BATERIA) R.string.ia_bateria else R.string.ia_quente

@Composable
private fun Respondida(conversa: Conversa, dados: DadosPerguntar, acoes: AcoesPerguntar) {
    Text(conversa.pergunta, Modifier.padding(horizontal = 2.dp, vertical = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    conversa.emergencia?.let { guia ->
        Cartao(stringResource(R.string.resposta_primeiro), Tom.ERRO) {
            Text(guia.resumo)
            BotaoSocorro(stringResource(R.string.resposta_seguir, guia.titulo), icone = R.drawable.ic_socorro) { acoes.seguirGuia(guia) }
            guia.ligar?.let { numero -> BotaoContorno(ligarPara(numero), icone = R.drawable.ic_ligar) { acoes.ligar(numero) } }
        }
    }
    val resposta = conversa.resposta
    val abrirNumero = { n: Int -> conversa.trechos.getOrNull(n - 1)?.let { acoes.abrirFonte(it.de) } ?: Unit }
    if (resposta.achou) {
        Cartao {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.resposta_da_ia), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (conversa.terminou) BotaoDeVoz(dados.lendo, aoTocar = acoes.ler)
            }
            Linhas(resposta.linhas, abrirNumero)
        }
    }
    if (conversa.pedeInternet && conversa.passo != Passo.SEM_IA && conversa.passo != Passo.DO_GUIA) Miudo(stringResource(R.string.resposta_muda_todo_dia))
    if (conversa.livre.isNotEmpty()) {
        Cartao {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (conversa.emergencia == null) R.string.resposta_da_ia else R.string.resposta_livre), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (conversa.terminou && !resposta.achou) BotaoDeVoz(dados.lendo, aoTocar = acoes.ler)
            }
            LinhasLivres(conversa.livre, abrirNumero)
        }
    }
    when (conversa.passo) {
        Passo.BUSCANDO -> Trabalhando(stringResource(R.string.resposta_buscando))
        Passo.LIGANDO -> Trabalhando(stringResource(R.string.ia_ligando))
        Passo.PENSANDO -> Trabalhando(
            if (conversa.solta) stringResource(if (conversa.livre.isEmpty()) R.string.resposta_pensando else R.string.resposta_escrevendo) else pluralStringResource(R.plurals.resposta_lendo, conversa.trechos.size, conversa.trechos.size),
        )
        Passo.PRONTA -> when {
            conversa.solta && conversa.livre.isEmpty() -> Vazio(R.drawable.gravura_lampiao, stringResource(R.string.resposta_livre_nada))
            !conversa.achou -> Vazio(R.drawable.gravura_lampiao, stringResource(R.string.resposta_nada) + "\n" + stringResource(R.string.resposta_nada_dica))
        }
        Passo.PAROU -> Text(
            stringResource(if (conversa.livre.isNotEmpty()) R.string.resposta_livre_parou else if (resposta.achou && !conversa.solta) R.string.resposta_parou else R.string.resposta_parou_vazia), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Passo.SEM_IA -> SituacaoDaIa(dados, acoes)
        Passo.DO_GUIA -> Text(stringResource(R.string.resposta_do_guia))
    }
    if (!conversa.terminou) { if (conversa.passo != Passo.BUSCANDO) BotaoContorno(stringResource(R.string.perguntar_parar), icone = R.drawable.ic_parar, aoTocar = acoes.parar); return }

    if (conversa.achou) {
        if (resposta.cortadas > 0) Miudo(pluralStringResource(R.plurals.resposta_cortadas, resposta.cortadas, resposta.cortadas))
        val aviso = when { conversa.livre.isEmpty() -> R.string.resposta_aviso; conversa.fontes.isEmpty() -> R.string.resposta_livre_memoria; else -> R.string.resposta_livre_fontes }
        Miudo(stringResource(aviso), R.drawable.ic_ia)
        if (conversa.podeSoltar && conversa.passo == Passo.PRONTA) BotaoContorno(stringResource(R.string.perguntar_soltar), icone = R.drawable.ic_ia, aoTocar = acoes.soltar)
        Fontes(conversa.fontes, acoes.abrirFonte)
        LembreteDeRiscos(R.string.riscos_resposta)
    } else if (conversa.trechos.isNotEmpty()) {
        val semIa = conversa.passo == Passo.SEM_IA || conversa.passo == Passo.DO_GUIA
        Parte(stringResource(if (semIa) R.string.resposta_trechos else R.string.resposta_parecidos))
        conversa.trechos.take(if (semIa) TRECHOS_SEM_IA else 2).forEach { Trecho(it, acoes.abrirFonte) }
        if (conversa.podeSoltar && conversa.passo != Passo.SEM_IA) BotaoContorno(stringResource(R.string.perguntar_soltar), icone = R.drawable.ic_ia, aoTocar = acoes.soltar)
    }
    if (conversa.passo == Passo.PAROU || conversa.passo == Passo.SEM_IA) BotaoContorno(stringResource(R.string.perguntar_de_novo), icone = R.drawable.ic_atualizar) { acoes.perguntar(conversa.pergunta) }
    BotaoContorno(stringResource(R.string.perguntar_nova), icone = R.drawable.ic_mais, aoTocar = acoes.nova)
    if (conversa.antes.isNotEmpty()) {
        Parte(stringResource(R.string.perguntar_antes))
        conversa.antes.asReversed().forEach { Anterior(it, acoes) }
    }
}

/** O que já foi respondido nesta conversa. Fechado ocupa uma linha: a resposta nova é sempre a primeira da tela. */
@Composable
private fun Anterior(conversa: Conversa, acoes: AcoesPerguntar) {
    var aberta by rememberSaveable(conversa.numero) { mutableStateOf(false) }
    val abrirNumero = { n: Int -> conversa.trechos.getOrNull(n - 1)?.let { acoes.abrirFonte(it.de) } ?: Unit }
    if (aberta) Cartao(conversa.pergunta) {
        Linhas(conversa.resposta.linhas, abrirNumero); LinhasLivres(conversa.livre, abrirNumero)
        if (!conversa.achou) conversa.trechos.take(TRECHOS_SEM_IA).forEach { Trecho(it, acoes.abrirFonte) }
    }
    else Grupo { Linha(conversa.pergunta) { aberta = true } }
}

/** A conversa livre: títulos, listas e negrito, com o número só no que saiu da biblioteca. */
@Composable
private fun LinhasLivres(linhas: List<LinhaLivre>, abrir: (Int) -> Unit) = linhas.forEach { linha ->
    val perigo = MaterialTheme.colorScheme.error
    if (linha.jeito == LinhaLivre.Jeito.TITULO) Text(linha.texto, Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    else Column {
        if (linha.texto.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(vertical = 3.dp).semantics(mergeDescendants = true) {}) {
                linha.marca?.let { Text(it, Modifier.widthIn(min = 26.dp).padding(end = 6.dp), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold) }
                Text(linha.texto.comNegrito(), style = MaterialTheme.typography.bodyLarge)
            }
            linha.fontes.forEach { Numero(it) { abrir(it) } }
        }
        linha.alerta?.let {
            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_alerta), null, Modifier.size(18.dp), tint = perigo)
                Text(stringResource(it.texto), Modifier.padding(start = 8.dp), color = perigo, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@get:StringRes internal val LinhaLivre.Alerta.texto get() = when (this) {
    LinhaLivre.Alerta.DOSE -> R.string.resposta_dose
    LinhaLivre.Alerta.TELEFONE -> R.string.resposta_telefone
    LinhaLivre.Alerta.DOSE_ERRADA -> R.string.resposta_dose_errada
}

private fun String.comNegrito() = buildAnnotatedString { split("**").forEachIndexed { i, parte -> if (i % 2 == 0) append(parte) else withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(parte) } } }

@Composable
private fun Linhas(linhas: List<LinhaConferida>, abrir: (Int) -> Unit) = linhas.forEach { linha ->
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(linha.texto, Modifier.weight(1f).padding(vertical = 4.dp), style = MaterialTheme.typography.bodyLarge)
            linha.fontes.forEach { Numero(it) { abrir(it) } }
        }
        linha.literal?.let { Marcado(stringResource(R.string.resposta_na_fonte, it), Modifier.padding(top = 4.dp), estilo = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Numero(numero: Int, aoTocar: () -> Unit) {
    val descricao = stringResource(R.string.resposta_abrir_fonte, numero)
    Surface(onClick = aoTocar, shape = CircleShape, color = Color.Transparent, modifier = Modifier.semantics { contentDescription = descricao }) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Text(
                "$numero", Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)).padding(horizontal = 11.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Composable
private fun Procedencia.tipo() = when (this) {
    is Procedencia.DeGuia -> stringResource(R.string.fonte_guia)
    is Procedencia.DeLivro -> stringResource(R.string.fonte_livro)
    is Procedencia.DeDocumento -> stringResource(R.string.fonte_documento, pagina + 1)
}

private val Procedencia.icone get() = when (this) {
    is Procedencia.DeGuia -> R.drawable.ic_socorros
    is Procedencia.DeLivro -> R.drawable.ic_biblioteca
    is Procedencia.DeDocumento -> R.drawable.ic_documento
}

private val Procedencia.papel get() = when (this) {
    is Procedencia.DeGuia -> Papel.MANDACARU
    is Procedencia.DeLivro -> TipoItem.BIBLIOTECA.papel
    is Procedencia.DeDocumento -> TipoItem.DOCUMENTO.papel
}

@Composable
private fun Fontes(fontes: List<FonteCitada>, abrir: (Procedencia) -> Unit) {
    if (fontes.isEmpty()) return
    Parte(stringResource(R.string.resposta_fontes))
    Grupo { fontes.forEach { fonte -> Linha("${fonte.numero}. ${fonte.titulo}", fonte.de.tipo(), fonte.de.icone, fonte.de.papel) { abrir(fonte.de) } } }
}

@Composable
private fun Trecho(trecho: Passagem, abrir: (Procedencia) -> Unit) {
    val doGuia = trecho.de is Procedencia.DeGuia
    val proibido = doGuia && trecho.titulo.substringAfterLast(": ").proibe()
    Cartao(trecho.titulo, if (proibido) Tom.ERRO else Tom.NEUTRO) {
        if (doGuia) SecaoEmTexto(trecho.texto, proibido) else Text(trecho.texto)
        Text(trecho.de.tipo(), style = MaterialTheme.typography.bodySmall, color = if (proibido) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant)
        PeDoCartao { BotaoLeve(stringResource(R.string.fonte_abrir), icone = trecho.de.icone) { abrir(trecho.de) } }
    }
}

private const val TRECHOS_SEM_IA = 5
/** Disque-Intoxicação da Anvisa, o mesmo número dos guias de picada e de intoxicação. */
internal const val DISQUE_INTOXICACAO = "0800 722 6001"

@Composable
fun TelaHistorico(perguntas: List<Guardado<PerguntaFeita>>?, aoVoltar: () -> Unit, aoAbrirFonte: (Procedencia) -> Unit, aoPerguntar: (String) -> Unit, aoApagar: (List<String>) -> Unit) {
    var aberta by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmando by rememberSaveable { mutableStateOf(false) }
    val idioma = LocalLocale.current.platformLocale
    val data = remember(idioma) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, idioma) }
    TelaLista(titulo = stringResource(R.string.perguntar_historico), aoVoltar = aoVoltar, entre = 3.dp) {
        item(contentType = "aviso") { NaLargura(Modifier.padding(bottom = 9.dp)) { Miudo(stringResource(R.string.historico_aviso), R.drawable.ic_tranca) } }
        if (perguntas == null) return@TelaLista
        if (perguntas.isEmpty()) item { NaLargura { Vazio(R.drawable.gravura_lampiao, stringResource(R.string.historico_vazio)) } }
        itemsIndexed(perguntas, key = { _, feita -> feita.id }, contentType = { _, feita -> feita.id == aberta }) { i, feita ->
            val solta = { j: Int -> perguntas.getOrNull(j)?.let { it.id == aberta } ?: true }
            NaLargura(Modifier.animateItem()) {
                if (feita.id != aberta) Linha(feita.valor.pergunta, data.format(Date(feita.alteradoEm)), forma = formaEntre(solta(i - 1), solta(i + 1))) { aberta = feita.id }
                else Column(Modifier.padding(vertical = 6.dp)) {
                    Cartao(feita.valor.pergunta) {
                        Text(data.format(Date(feita.alteradoEm)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val abrirNumero = { n: Int -> feita.valor.fontes.firstOrNull { it.numero == n }?.let { aoAbrirFonte(it.de) } ?: Unit }
                        if (feita.valor.linhas.isEmpty() && feita.valor.livre.isEmpty()) Text(stringResource(R.string.resposta_nada))
                        Linhas(feita.valor.linhas, abrirNumero)
                        LinhasLivres(feita.valor.livre, abrirNumero)
                        PeDoCartao {
                            BotaoLeve(stringResource(R.string.perguntar_de_novo), icone = R.drawable.ic_atualizar) { aoPerguntar(feita.valor.pergunta) }
                            BotaoLeve(stringResource(R.string.historico_apagar), perigo = true, icone = R.drawable.ic_apagar) { aberta = null; aoApagar(listOf(feita.id)) }
                        }
                    }
                }
            }
        }
        if (perguntas.isNotEmpty()) item(contentType = "fim da lista") { NaLargura(Modifier.padding(top = 14.dp)) { BotaoContorno(stringResource(R.string.historico_apagar_tudo), perigo = true, icone = R.drawable.ic_apagar) { confirmando = true } } }
    }
    if (confirmando && perguntas != null) Confirmar(stringResource(R.string.historico_confirma), stringResource(R.string.historico_apagar), { confirmando = false }) { confirmando = false; aoApagar(perguntas.map { it.id }) }
}

data class DadosModelos(
    val naPasta: List<Modelo>, val emUso: Modelo?, val memoria: Long, val recomendado: Pacote, val livre: Long, val ia: EstadoDaIa, val fila: List<Baixa> = emptyList(), val soWifi: Boolean = true,
    val trazendo: Float? = null, @param:StringRes val erro: Int? = null, val medindo: Boolean = false, val medida: Medida? = null, val medicaoFalhou: Boolean = false, val semPlaca: Boolean = false,
    val ditado: PacoteNaTela? = null,
)

class AcoesModelos(
    val voltar: () -> Unit = {}, val baixar: (Pacote) -> Unit = {}, val usar: (Modelo) -> Unit = {}, val apagar: (Modelo) -> Unit = {}, val trazer: () -> Unit = {}, val medir: () -> Unit = {},
    val tentarPlaca: () -> Unit = {}, val apagarDitado: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca(),
)

@Composable
fun TelaModelos(dados: DadosModelos, acoes: AcoesModelos) = Tela(titulo = stringResource(R.string.modelos_titulo), aoVoltar = acoes.voltar) {
    val contexto = LocalContext.current
    var apagando by remember { mutableStateOf<Modelo?>(null) }
    var apagandoDitado by remember { mutableStateOf(false) }
    Text(stringResource(R.string.modelos_memoria, contexto.tamanhoLegivel(dados.memoria), dados.recomendado.nome))
    if (ModelosDeIa.apertado(dados.memoria)) Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.modelos_apertado)) }
    // Primeiro a deste celular e as que já estão nele; depois as outras, da mais leve à mais forte.
    val (perto, outras) = ModelosDeIa.LEQUE.partition { it.pacote.id == dados.recomendado.id || dados.naPasta.any { m -> m.pacote == it.pacote.id } || dados.fila.any { b -> b.pacote.id == it.pacote.id } }
    perto.sortedByDescending { it.pacote.id == dados.recomendado.id }.forEach { DoLeque(it, dados, acoes) { modelo -> apagando = modelo } }
    if (outras.isNotEmpty()) { Parte(stringResource(R.string.modelos_outras)); Text(stringResource(R.string.modelos_outras_texto)) }
    outras.forEach { DoLeque(it, dados, acoes) { modelo -> apagando = modelo } }
    dados.naPasta.filter { modelo -> ModelosDeIa.TODOS.none { it.id == modelo.pacote } }.forEach { modelo ->
        CartaoDeModelo(modelo.nome, null) { Text(stringResource(R.string.modelo_de_fora)); NoCelular(modelo, modelo == dados.emUso, { acoes.usar(modelo) }) { apagando = modelo } }
    }
    if (dados.trazendo != null) Trabalhando(stringResource(R.string.modelos_trazendo, (dados.trazendo * 100).toInt())) else BotaoContorno(stringResource(R.string.modelos_trazer), icone = R.drawable.ic_pasta, aoTocar = acoes.trazer)
    dados.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }

    if (dados.emUso != null) Cartao(stringResource(R.string.modelos_velocidade)) {
        when (val ia = dados.ia) {
            is EstadoDaIa.Pronta -> {
                Text(stringResource(when (ia.modo) { Modo.PLACA_COM_RASCUNHO -> R.string.modo_rascunho; Modo.PLACA -> R.string.modo_placa; Modo.PROCESSADOR -> R.string.modo_processador }))
                dados.medida?.let { Text(stringResource(R.string.modelos_medida, umaCasa(it.primeira), umaCasa(it.porSegundo)), style = MaterialTheme.typography.titleMedium) }
                if (dados.medicaoFalhou) Text(stringResource(R.string.modelos_medir_falhou), color = MaterialTheme.colorScheme.error)
                if (dados.medindo) Trabalhando(stringResource(R.string.modelos_medindo)) else BotaoContorno(stringResource(R.string.modelos_medir), icone = R.drawable.ic_velocidade, aoTocar = acoes.medir)
            }
            is EstadoDaIa.Descansando -> Text(stringResource(ia.texto()))
            EstadoDaIa.Falhou -> Text(stringResource(ia.porQueNao()), color = MaterialTheme.colorScheme.error)
            EstadoDaIa.Pesada -> { Text(stringResource(ia.porQueNao()), color = MaterialTheme.colorScheme.error); BotaoContorno(stringResource(R.string.ia_tentar), icone = R.drawable.ic_atualizar, aoTocar = acoes.tentarPlaca) }
            else -> Trabalhando(stringResource(R.string.ia_ligando))
        }
        if (dados.semPlaca) BotaoContorno(stringResource(R.string.modo_tentar_placa), icone = R.drawable.ic_atualizar, aoTocar = acoes.tentarPlaca)
    }
    dados.ditado?.let { ditado ->
        Parte(stringResource(R.string.ditado_titulo))
        if (ditado.guardado) Cartao { Text(stringResource(R.string.ditado_guardado)); BotaoLeve(stringResource(R.string.ditado_apagar, contexto.tamanhoLegivel(ditado.pacote.tamanho)), perigo = true, icone = R.drawable.ic_apagar) { apagandoDitado = true } }
        else OfertaDeDitado(ditado, acoes.baixas) { acoes.baixar(ditado.pacote) }
    }
    Miudo(stringResource(R.string.modelos_origem))
    apagando?.let { modelo -> Confirmar(stringResource(R.string.modelo_apagar_confirma, modelo.nome), stringResource(R.string.modelo_apagar), { apagando = null }) { apagando = null; acoes.apagar(modelo) } }
    if (apagandoDitado) Confirmar(stringResource(R.string.ditado_apagar_pergunta), stringResource(R.string.modelo_apagar), { apagandoDitado = false }) { apagandoDitado = false; acoes.apagarDitado() }
}

@Composable
private fun OfertaDeDitado(ditado: PacoteNaTela, baixas: AcoesBiblioteca, baixar: () -> Unit) = when {
    ditado.baixa != null -> CartaoDeBaixa(ditado.baixa, false, ditado.soWifi, baixas)
    else -> Cartao(stringResource(R.string.ditado_oferta)) {
        Text(stringResource(R.string.ditado_texto))
        val tamanho = LocalContext.current.tamanhoLegivel(ditado.pacote.tamanho)
        if (ditado.cabe) BotaoCheio(stringResource(R.string.modelo_baixar, tamanho), icone = R.drawable.ic_baixar, aoTocar = baixar)
        else Text(stringResource(R.string.modelo_sem_espaco, tamanho), color = MaterialTheme.colorScheme.error)
    }
}

private const val FOLGA = 300L shl 20
private fun umaCasa(valor: Double) = "%.1f".format(Locale.forLanguageTag("pt-BR"), valor)

@Composable
private fun DoLeque(ia: IaDoLeque, dados: DadosModelos, acoes: AcoesModelos, apagar: (Modelo) -> Unit) {
    val contexto = LocalContext.current
    val pacote = ia.pacote
    val guardado = dados.naPasta.firstOrNull { it.pacote == pacote.id }
    val baixa = dados.fila.firstOrNull { it.pacote.id == pacote.id }
    val recomendada = pacote.id == dados.recomendado.id
    CartaoDeModelo(pacote.nome, if (recomendada) stringResource(R.string.modelo_recomendado) else stringResource(R.string.modelo_celular, ia.celular)) {
        Text(stringResource(ia.texto))
        Text(stringResource(R.string.modelo_acertos, ia.acertos), style = MaterialTheme.typography.titleSmall)
        if (!recomendada && !ia.cabeEm(dados.memoria)) Text(stringResource(R.string.modelo_pesada, ia.celular), color = MaterialTheme.colorScheme.error)
        when {
            guardado != null -> NoCelular(guardado, guardado == dados.emUso, { acoes.usar(guardado) }) { apagar(guardado) }
            baixa != null -> Unit
            dados.livre < pacote.tamanho + FOLGA -> Text(stringResource(R.string.modelo_sem_espaco, contexto.tamanhoLegivel(pacote.tamanho + FOLGA)), color = MaterialTheme.colorScheme.error)
            else -> stringResource(R.string.modelo_baixar, contexto.tamanhoLegivel(pacote.tamanho)).let { texto ->
                if (recomendada) BotaoCheio(texto, icone = R.drawable.ic_baixar) { acoes.baixar(pacote) } else BotaoContorno(texto, icone = R.drawable.ic_baixar) { acoes.baixar(pacote) }
            }
        }
    }
    if (baixa != null) CartaoDeBaixa(baixa, dados.fila.any { it.situacao == Situacao.BAIXANDO && it !== baixa }, dados.soWifi, acoes.baixas)
}

private val IaDoLeque.texto: Int @StringRes get() = when (pacote.id) {
    ModelosDeIa.LFM3.id -> R.string.modelo_lfm3
    ModelosDeIa.E2B.id -> R.string.modelo_e2b
    ModelosDeIa.E4B.id -> R.string.modelo_e4b
    else -> R.string.modelo_12b
}

@Composable
private fun CartaoDeModelo(nome: String, etiqueta: String?, conteudo: @Composable ColumnScope.() -> Unit) = Cartao {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Selo(R.drawable.ic_ia, TipoItem.IA.papel)
        Column(Modifier.padding(start = 14.dp)) {
            Text(nome, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            if (etiqueta != null) Text(etiqueta, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
    conteudo()
}

@Composable
private fun NoCelular(modelo: Modelo, emUso: Boolean, usar: () -> Unit, apagar: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f).heightIn(min = 48.dp).selectable(emUso, role = Role.RadioButton, onClick = usar), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(emUso, onClick = null)
        Text(stringResource(if (emUso) R.string.modelo_em_uso else R.string.modelo_usar) + ", " + LocalContext.current.tamanhoLegivel(modelo.tamanho), Modifier.padding(start = 12.dp))
    }
    BotaoLeve(stringResource(R.string.modelo_apagar), perigo = true, aoTocar = apagar)
}

data class DadosTradutor(
    val ia: EstadoDaIa, val de: Tradutor.Idioma, val para: Tradutor.Idioma, val texto: String = "", val traducao: String = "", val traduzindo: Boolean = false, val falhou: Boolean = false,
    val microfone: EstadoDoMicrofone? = null, @param:StringRes val avisoDaVoz: Int? = null, val semVoz: Boolean = false, val numerosDiferentes: Boolean = false, val forca: () -> Float = { 0f },
)

class AcoesTradutor(
    val voltar: () -> Unit = {}, val escolherDe: (Tradutor.Idioma) -> Unit = {}, val escolherPara: (Tradutor.Idioma) -> Unit = {}, val trocar: () -> Unit = {}, val escrever: (String) -> Unit = {},
    val falar: () -> Unit = {}, val traduzir: () -> Unit = {}, val ouvir: () -> Unit = {}, val mostrar: () -> Unit = {}, val frases: () -> Unit = {}, val modelos: () -> Unit = {},
)

@Composable
fun TelaTradutor(dados: DadosTradutor, acoes: AcoesTradutor) = Tela(titulo = stringResource(R.string.tradutor_titulo), aoVoltar = acoes.voltar) {
    if (!IaPronta(dados.ia, R.string.tradutor_sem_ia, acoes.modelos)) { BotaoContorno(stringResource(R.string.tradutor_frases), icone = R.drawable.ic_frases, aoTocar = acoes.frases); return@Tela }
    // Com letra grande, um idioma embaixo do outro: lado a lado, o nome quebraria no meio.
    val trocar: @Composable () -> Unit = { BotaoRedondo(R.drawable.ic_trocar, stringResource(R.string.tradutor_trocar), aoTocar = acoes.trocar) }
    if (LocalDensity.current.fontScale > 1.3f) {
        EscolhaDeIdioma(R.string.tradutor_de, dados.de, Modifier.fillMaxWidth(), acoes.escolherDe)
        trocar()
        EscolhaDeIdioma(R.string.tradutor_para, dados.para, Modifier.fillMaxWidth(), acoes.escolherPara)
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EscolhaDeIdioma(R.string.tradutor_de, dados.de, Modifier.weight(1f), acoes.escolherDe)
        trocar()
        EscolhaDeIdioma(R.string.tradutor_para, dados.para, Modifier.weight(1f), acoes.escolherPara)
    }
    CampoDeConversa(dados.texto, stringResource(R.string.tradutor_campo), linhas = 8, aoMudar = acoes.escrever) {
        dados.microfone?.let { BotaoDeFala(it, R.string.tradutor_falar, acoes.falar) }
    }
    AvisoDoMicrofone(dados.microfone, dados.forca)
    dados.avisoDaVoz?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    BotaoCheio(stringResource(R.string.tradutor_botao), habilitado = !dados.traduzindo && dados.texto.any(Char::isLetterOrDigit), icone = R.drawable.ic_traduzir, aoTocar = acoes.traduzir)
    if (dados.traducao.isNotEmpty()) Cartao(tom = Tom.AVISO) {
        SelectionContainer { Text(dados.traducao, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall.deQualquerLado(dados.para.etiqueta)) }
        if (dados.semVoz) Text(stringResource(R.string.tradutor_sem_voz))
        if (!dados.traduzindo) PeDoCartao {
            BotaoLeve(stringResource(R.string.tradutor_ouvir), icone = R.drawable.ic_voz, aoTocar = acoes.ouvir)
            BotaoLeve(stringResource(R.string.frases_mostrar), icone = R.drawable.ic_letra, aoTocar = acoes.mostrar)
        }
    }
    if (dados.numerosDiferentes) Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.tradutor_numeros), style = MaterialTheme.typography.titleMedium) }
    if (dados.traduzindo && dados.traducao.isEmpty()) Costurando()
    if (dados.falhou) Text(stringResource(R.string.tradutor_falhou), color = MaterialTheme.colorScheme.error)
    Miudo(stringResource(R.string.tradutor_aviso))
    BotaoContorno(stringResource(R.string.tradutor_frases), icone = R.drawable.ic_frases, aoTocar = acoes.frases)
}

@Composable
private fun EscolhaDeIdioma(@StringRes rotulo: Int, escolhido: Tradutor.Idioma, modifier: Modifier, escolher: (Tradutor.Idioma) -> Unit) = Box(modifier) {
    val idioma = LocalLocale.current.platformLocale
    val nome = { opcao: Tradutor.Idioma -> Locale.forLanguageTag(opcao.etiqueta).getDisplayLanguage(idioma).replaceFirstChar { it.titlecase(idioma) } }
    var aberto by remember { mutableStateOf(false) }
    Surface(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(rotulo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(nome(escolhido), style = MaterialTheme.typography.titleMedium)
            }
            Icon(painterResource(R.drawable.ic_descer), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
    DropdownMenu(aberto, { aberto = false }, shape = MaterialTheme.shapes.medium) {
        Tradutor.Idioma.entries.forEach { opcao ->
            DropdownMenuItem(
                text = { Text(nome(opcao), style = MaterialTheme.typography.titleMedium) }, onClick = { aberto = false; escolher(opcao) },
                trailingIcon = if (opcao == escolhido) ({ Icon(painterResource(R.drawable.ic_pronto), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }) else null,
            )
        }
    }
}

/** Mostra o que falta para a IA trabalhar. Verdadeiro quando ela está pronta. */
@Composable
private fun IaPronta(ia: EstadoDaIa, @StringRes semModelo: Int, verModelos: () -> Unit): Boolean {
    when (ia) {
        is EstadoDaIa.Pronta -> return true
        EstadoDaIa.SemModelo -> Vazio(R.drawable.gravura_lampiao, stringResource(semModelo)) { BotaoCheio(stringResource(R.string.ia_ver_modelos), icone = R.drawable.ic_baixar, aoTocar = verModelos) }
        is EstadoDaIa.Descansando -> Cartao(tom = Tom.AVISO) { Text(stringResource(ia.texto())) }
        EstadoDaIa.Falhou, EstadoDaIa.Pesada -> Cartao(tom = Tom.ERRO) { Text(stringResource(ia.porQueNao())); PeDoCartao { BotaoLeve(stringResource(R.string.ia_ver_modelos), icone = R.drawable.ic_ia, aoTocar = verModelos) } }
        EstadoDaIa.Desligada, EstadoDaIa.Ligando -> Trabalhando(stringResource(R.string.ia_ligando))
    }
    return false
}

data class DadosFoto(val ia: EstadoDaIa, val foto: ImageBitmap? = null, val lendo: Boolean = false, val lida: LeituraDeFoto.Lida? = null, @param:StringRes val erro: Int? = null, val voz: Boolean? = null)

class AcoesFoto(
    val voltar: () -> Unit = {}, val tirar: () -> Unit = {}, val escolher: () -> Unit = {}, val ouvir: () -> Unit = {}, val traduzir: (String) -> Unit = {}, val ligar: (String) -> Unit = {}, val modelos: () -> Unit = {}, val plantas: () -> Unit = {},
)

@Composable
fun TelaFoto(dados: DadosFoto, acoes: AcoesFoto) {
    val ligada = dados.ia as? EstadoDaIa.Pronta
    val pronta = ligada?.ve == true
    Tela(
        titulo = stringResource(R.string.foto_titulo), aoVoltar = acoes.voltar,
        rodape = if (dados.lendo || !pronta) null else ({
            LadoALado(
                { BotaoCheio(stringResource(R.string.foto_tirar), icone = R.drawable.ic_camera, aoTocar = acoes.tirar) },
                { BotaoContorno(stringResource(R.string.foto_escolher), aoTocar = acoes.escolher) },
            )
        }),
        novidade = dados.foto,
    ) {
        if (IaPronta(dados.ia, R.string.foto_sem_ia, acoes.modelos) && !pronta) Cartao(stringResource(R.string.foto_ia_cega_titulo), Tom.AVISO) {
            Text(stringResource(R.string.foto_ia_cega, ligada?.modelo?.nome.orEmpty()))
            BotaoCheio(stringResource(R.string.ia_ver_modelos), icone = R.drawable.ic_ia, aoTocar = acoes.modelos)
        }
        if (!pronta && dados.foto == null) return@Tela
        dados.foto?.let { Image(it, stringResource(R.string.foto_descricao), Modifier.align(Alignment.CenterHorizontally).heightIn(max = 260.dp).clip(MaterialTheme.shapes.large)) }
        if (dados.lendo) Trabalhando(stringResource(R.string.foto_lendo))
        dados.lida?.let { lida ->
            if (lida.identificar) Cartao(stringResource(R.string.foto_recusa_titulo), Tom.ERRO) {
                Text(stringResource(R.string.foto_recusa))
                BotaoSocorro(ligarPara("192")) { acoes.ligar("192") }
                BotaoContorno(stringResource(R.string.foto_disque_intoxicacao), icone = R.drawable.ic_ligar) { acoes.ligar(DISQUE_INTOXICACAO) }
                PeDoCartao { BotaoLeve(stringResource(R.string.planta_titulo), icone = R.drawable.ic_planta, aoTocar = acoes.plantas) }
            }
            if (lida.texto.isNotEmpty()) {
                Cartao {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.foto_escrito), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        BotaoDeVoz(dados.voz, aoTocar = acoes.ouvir)
                    }
                    SelectionContainer { Text(lida.texto, style = MaterialTheme.typography.bodyLarge) }
                    PeDoCartao { BotaoLeve(stringResource(R.string.foto_traduzir), icone = R.drawable.ic_traduzir) { acoes.traduzir(lida.texto) } }
                }
                Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.foto_confira), style = MaterialTheme.typography.titleSmall) }
            } else if (!lida.identificar) Text(stringResource(R.string.foto_nada))
        }
        dados.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        if (dados.foto == null) { Text(stringResource(R.string.foto_explica)); Ligacao(stringResource(R.string.planta_titulo), aoTocar = acoes.plantas) }
    }
}
