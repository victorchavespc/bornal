package io.github.victorchavespc.bornal.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mensagem
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.nucleo.Aproximacao
import io.github.victorchavespc.bornal.nucleo.Carta
import io.github.victorchavespc.bornal.nucleo.Cartao as CartaoDePessoa
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.SinalDeSocorro
import io.github.victorchavespc.bornal.pessoas.EstadoDaBusca
import io.github.victorchavespc.bornal.pessoas.EstadoDaConversa
import io.github.victorchavespc.bornal.pessoas.EtiquetaNfc
import io.github.victorchavespc.bornal.pessoas.RadioBluetooth
import io.github.victorchavespc.bornal.pessoas.SinalOuvido
import kotlin.math.abs

internal fun Ponto.lugar() = Lugar(latitude, longitude)

internal fun Ponto.hora(contexto: Context) = contexto.hora(quando)

/** "14:32" hoje, "23 de dez., 14:32" antes. */
private fun Context.hora(instante: Long): String = DateUtils.formatDateTime(this, instante, DateUtils.FORMAT_SHOW_TIME or if (DateUtils.isToday(instante)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)

@Composable
private fun quando(instante: Long): String = LocalContext.current.hora(instante)

/** Os 16 números em grupos de quatro, para ler em voz alta. */
@Composable
private fun Numeros(codigo: String) = Text(
    codigo, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
)

@Composable
private fun Fraco(texto: String) = Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Perguntar(pergunta: String, @StringRes acao: Int, aoFechar: () -> Unit, aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = aoFechar, text = { Text(pergunta) },
    confirmButton = { TextButton(onClick = { aoFechar(); aoConfirmar() }) { Text(stringResource(acao)) } },
    dismissButton = { TextButton(onClick = aoFechar) { Text(stringResource(R.string.cancelar)) } },
)

// Lista

data class DadosConversas(
    val estado: EstadoDaConversa, val radio: RadioBluetooth.Situacao, val nome: String, val pessoas: List<Guardado<Pessoa>>, val ultimaDaSala: String? = null,
    /** Até o Android 11 a permissão pedida é outra, e a explicação também. */
    val androidAntigo: Boolean = false,
    /** Quem pediu para me encontrar e espera resposta. */
    val querAchar: String? = null, val sendoAchadoPor: String? = null,
)

class AcoesConversas(
    val voltar: () -> Unit = {}, val ligar: () -> Unit = {}, val desligar: () -> Unit = {}, val liberar: () -> Unit = {}, val ligarBluetooth: () -> Unit = {}, val mudarNome: (String) -> Unit = {},
    val sala: () -> Unit = {}, val abrir: (String) -> Unit = {}, val aceitar: (String) -> Unit = {}, val recusar: (String) -> Unit = {}, val meuCodigo: () -> Unit = {}, val lerCodigo: () -> Unit = {},
    val permitirBusca: () -> Unit = {}, val recusarBusca: () -> Unit = {}, val pararBusca: () -> Unit = {},
)

@Composable
fun TelaConversas(dados: DadosConversas, acoes: AcoesConversas) = Tela(titulo = stringResource(R.string.conversas_titulo), aoVoltar = acoes.voltar) {
    if (!dados.estado.ligada) {
        Text(stringResource(R.string.conversas_explica), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.conversas_como))
    }
    OutlinedTextField(
        dados.nome, { acoes.mudarNome(it.take(Mural.MAIOR_NOME)) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.conversas_nome)) }, supportingText = { Text(stringResource(R.string.conversas_nome_texto)) },
    )
    if (dados.estado.ligada) Alcance(dados, acoes) else {
        BotaoCheio(stringResource(R.string.conversas_ligar), aoTocar = acoes.ligar)
        Fraco(stringResource(R.string.conversas_desligada))
    }
    PedidosDeBusca(dados.querAchar, dados.sendoAchadoPor, acoes.permitirBusca, acoes.recusarBusca, acoes.pararBusca)
    val porSituacao = dados.pessoas.groupBy { it.valor.situacao }
    porSituacao[Pessoa.Situacao.PEDIU].orEmpty().forEach { (id, pessoa) -> PedidoDeContato(pessoa, { acoes.aceitar(id) }) { acoes.recusar(id) } }
    Linha(stringResource(R.string.sala_titulo), dados.ultimaDaSala ?: stringResource(R.string.sala_texto), R.drawable.ic_conversa, acoes.sala)
    Parte(stringResource(R.string.pessoas_titulo))
    val aceitas = porSituacao[Pessoa.Situacao.ACEITA].orEmpty()
    if (aceitas.isEmpty()) Text(stringResource(R.string.pessoas_vazio), color = MaterialTheme.colorScheme.onSurfaceVariant)
    aceitas.sortedWith(compareByDescending<Guardado<Pessoa>> { it.valor.naoLidas > 0 }.thenBy { it.valor.nome.lowercase() }).forEach { (id, pessoa) ->
        val novas = pessoa.naoLidas.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.conversa_novas, it, it) }
        Linha(pessoa.nome, novas ?: stringResource(R.string.pessoa_familia).takeIf { pessoa.daFamilia }, if (pessoa.daFamilia) R.drawable.ic_familia else R.drawable.ic_pessoas) { acoes.abrir(id) }
    }
    Linha(stringResource(R.string.codigo_meu), icone = R.drawable.ic_qr, aoTocar = acoes.meuCodigo)
    Linha(stringResource(R.string.codigo_ler), icone = R.drawable.ic_ler_qr, aoTocar = acoes.lerCodigo)
    val bloqueadas = porSituacao[Pessoa.Situacao.BLOQUEADA].orEmpty()
    if (bloqueadas.isNotEmpty()) {
        Parte(stringResource(R.string.pessoas_bloqueadas))
        bloqueadas.forEach { (id, pessoa) -> Linha(pessoa.nome, icone = R.drawable.ic_bloquear) { acoes.abrir(id) } }
    }
}

@Composable
private fun Alcance(dados: DadosConversas, acoes: AcoesConversas) {
    val semBluetooth = dados.radio != RadioBluetooth.Situacao.PRONTO
    Cartao(stringResource(R.string.conversa_ligada), if (semBluetooth && !dados.estado.temWifi) Tom.AVISO else Tom.NEUTRO) {
        val quantos = dados.estado.aparelhos
        if (quantos > 0) Text(pluralStringResource(R.plurals.conversas_perto, quantos, quantos), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        else if (!semBluetooth || dados.estado.temWifi) Text(stringResource(R.string.conversas_ninguem))
        when (dados.radio) {
            RadioBluetooth.Situacao.PRONTO -> Unit
            RadioBluetooth.Situacao.SEM_RADIO -> Text(stringResource(R.string.conversas_sem_bluetooth))
            RadioBluetooth.Situacao.SEM_PERMISSAO -> {
                Text(stringResource(if (dados.androidAntigo) R.string.conversas_sem_permissao_antiga else R.string.conversas_sem_permissao))
                BotaoCheio(stringResource(R.string.liberar), aoTocar = acoes.liberar)
            }
            RadioBluetooth.Situacao.DESLIGADO -> {
                Text(stringResource(R.string.conversas_bluetooth_desligado))
                BotaoCheio(stringResource(R.string.ligar_bluetooth), aoTocar = acoes.ligarBluetooth)
            }
        }
        if (semBluetooth && !dados.estado.temWifi) Text(stringResource(R.string.conversas_sem_rede), fontWeight = FontWeight.SemiBold)
        BotaoContorno(stringResource(R.string.conversas_desligar), aoTocar = acoes.desligar)
    }
}

@Composable
private fun PedidoDeContato(pessoa: Pessoa, aoAceitar: () -> Unit, aoRecusar: () -> Unit) = Cartao(stringResource(R.string.pessoa_quer, pessoa.nome), Tom.AVISO) {
    CartaoDePessoa.ler(pessoa.cartao)?.let { Text(stringResource(R.string.pessoa_quer_texto, it.codigo)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { BotaoContorno(stringResource(R.string.recusar), aoTocar = aoRecusar) }
        Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.aceitar), aoTocar = aoAceitar) }
    }
}

@Composable
private fun PedidosDeBusca(querAchar: String?, sendoAchadoPor: String?, aoPermitir: () -> Unit, aoRecusar: () -> Unit, aoParar: () -> Unit) {
    if (querAchar != null) Cartao(stringResource(R.string.achar_pedido, querAchar), Tom.AVISO) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { BotaoContorno(stringResource(R.string.recusar), aoTocar = aoRecusar) }
            Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.achar_permitir), aoTocar = aoPermitir) }
        }
    }
    if (sendoAchadoPor != null) Cartao(tom = Tom.AVISO) {
        Text(stringResource(R.string.achar_sendo, sendoAchadoPor))
        BotaoContorno(stringResource(R.string.achar_sendo_parar), aoTocar = aoParar)
    }
}

// Uma conversa

data class Balao(val id: String, val autor: String, val texto: String, val ponto: Ponto?, val quando: Long, val minha: Boolean, val estado: Mensagem.Estado? = null, val de: CartaoDePessoa? = null)

data class DadosConversa(
    val titulo: String, val baloes: List<Balao>, val ligada: Boolean = true, val sala: Boolean = false, val pedido: Pessoa? = null, val bloqueada: Boolean = false,
    val procurandoPosicao: Boolean = false, val semPosicao: Boolean = false, val querAchar: String? = null, val sendoAchadoPor: String? = null,
)

class AcoesConversa(
    val voltar: () -> Unit = {}, val mandar: (String) -> Unit = {}, val mandarPosicao: () -> Unit = {}, val verNoMapa: (Balao) -> Unit = {}, val ligar: () -> Unit = {},
    /** Nulo na sala aberta. */
    val verPessoa: (() -> Unit)? = null, val apagar: (Balao) -> Unit = {}, val chamar: (Balao) -> Unit = {}, val bloquear: (Balao) -> Unit = {},
    val aceitar: () -> Unit = {}, val recusar: () -> Unit = {}, val permitirBusca: () -> Unit = {}, val recusarBusca: () -> Unit = {}, val pararBusca: () -> Unit = {},
)

@Composable
fun TelaConversa(dados: DadosConversa, acoes: AcoesConversa) = TelaLivre(
    dados.titulo, acoes.voltar,
    acoes = { acoes.verPessoa?.let { IconButton(onClick = it) { Icon(painterResource(R.drawable.ic_pessoas), stringResource(R.string.pessoa_abrir)) } } },
) {
    var texto by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth()) {
        val lista = rememberLazyListState()
        // Quem está lendo o fim da conversa vê a mensagem nova; quem subiu para ler as antigas não é puxado.
        LaunchedEffect(dados.baloes.lastOrNull()?.id) { if (lista.firstVisibleItemIndex <= 1) lista.animateScrollToItem(0) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), lista, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            items(dados.baloes.asReversed(), { it.id }) { BalaoDaConversa(it, dados.sala, acoes) }
            if (dados.baloes.isEmpty()) item { Fraco(stringResource(R.string.conversa_vazia)) }
            if (dados.sala) item { Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.sala_aviso)) } }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PedidosDeBusca(dados.querAchar, dados.sendoAchadoPor, acoes.permitirBusca, acoes.recusarBusca, acoes.pararBusca)
            when {
                dados.pedido != null -> PedidoDeContato(dados.pedido, acoes.aceitar, acoes.recusar)
                dados.bloqueada -> Fraco(stringResource(R.string.conversa_bloqueada))
                else -> {
                    if (!dados.ligada) { Fraco(stringResource(R.string.conversa_desligada)); BotaoCheio(stringResource(R.string.conversas_ligar), aoTocar = acoes.ligar) }
                    if (dados.procurandoPosicao) Fraco(stringResource(R.string.conversa_procurando)) else if (dados.semPosicao) Text(stringResource(R.string.conversa_sem_posicao), color = MaterialTheme.colorScheme.error)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = acoes.mandarPosicao, enabled = !dados.procurandoPosicao) { Icon(painterResource(R.drawable.ic_posicao), stringResource(R.string.conversa_posicao)) }
                        OutlinedTextField(texto, { texto = it.take(Carta.MAIOR_TEXTO) }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.conversa_escrever)) }, maxLines = 4)
                        IconButton(onClick = { acoes.mandar(texto.trim()); texto = "" }, enabled = texto.isNotBlank()) { Icon(painterResource(R.drawable.ic_mandar), stringResource(R.string.conversa_mandar)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalaoDaConversa(balao: Balao, sala: Boolean, acoes: AcoesConversa) {
    val cores = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (balao.minha) Arrangement.End else Arrangement.Start) {
        Surface(
            Modifier.padding(start = if (balao.minha) 40.dp else 0.dp, end = if (balao.minha) 0.dp else 40.dp).widthIn(max = 480.dp), shape = MaterialTheme.shapes.large,
            color = if (balao.minha) cores.primaryContainer else cores.surfaceContainerHigh, contentColor = if (balao.minha) cores.onPrimaryContainer else cores.onSurface,
        ) {
            Column(Modifier.padding(start = 14.dp, top = if (sala) 2.dp else 10.dp, end = 14.dp, bottom = 10.dp)) {
                if (sala) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(balao.autor, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    OpcoesDaMensagem(balao, acoes)
                }
                if (balao.texto.isNotEmpty()) SelectionContainer { Text(balao.texto, style = MaterialTheme.typography.bodyLarge) }
                balao.ponto?.let { ponto ->
                    Text(ponto.erro?.let { stringResource(R.string.conversa_posicao_com_erro, ponto.lugar().decimal(), it) } ?: stringResource(R.string.conversa_posicao_de, ponto.lugar().decimal()))
                    TextButton(onClick = { acoes.verNoMapa(balao) }) { Text(stringResource(R.string.ver_no_mapa)) }
                }
                val estado = when (balao.estado) {
                    null -> null
                    Mensagem.Estado.GUARDADA -> R.string.conversa_guardada
                    Mensagem.Estado.LEVADA -> R.string.conversa_levada
                    Mensagem.Estado.ENTREGUE -> R.string.conversa_entregue
                }
                Text(listOfNotNull(quando(balao.quando), estado?.let { stringResource(it) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OpcoesDaMensagem(balao: Balao, acoes: AcoesConversa) = Box {
    var aberto by remember { mutableStateOf(false) }
    IconButton(onClick = { aberto = true }) {
        Icon(painterResource(R.drawable.ic_lista), if (balao.minha) stringResource(R.string.mensagem_minha_opcoes) else stringResource(R.string.mensagem_opcoes, balao.autor), Modifier.size(20.dp))
    }
    DropdownMenu(aberto, { aberto = false }) {
        if (!balao.minha) {
            DropdownMenuItem({ Text(stringResource(R.string.mensagem_chamar)) }, { aberto = false; acoes.chamar(balao) })
            DropdownMenuItem({ Text(stringResource(R.string.pessoa_bloquear)) }, { aberto = false; acoes.bloquear(balao) })
        }
        DropdownMenuItem({ Text(stringResource(R.string.mensagem_apagar)) }, { aberto = false; acoes.apagar(balao) })
    }
}

// Uma pessoa

class AcoesPessoa(
    val voltar: () -> Unit = {}, val mudarNome: (String) -> Unit = {}, val conferir: () -> Unit = {}, val darPosicao: (Boolean) -> Unit = {}, val verNoMapa: () -> Unit = {},
    val encontrar: () -> Unit = {}, val bloquear: () -> Unit = {}, val desbloquear: () -> Unit = {}, val apagar: () -> Unit = {},
)

@Composable
fun TelaPessoa(pessoa: Pessoa, acoes: AcoesPessoa) = Tela(titulo = pessoa.nome, aoVoltar = acoes.voltar) {
    var nome by rememberSaveable { mutableStateOf(pessoa.nome) }
    var perguntando by rememberSaveable { mutableStateOf<Int?>(null) }
    val bloqueada = pessoa.situacao == Pessoa.Situacao.BLOQUEADA
    OutlinedTextField(nome, { nome = it.take(Mural.MAIOR_NOME); if (nome.isNotBlank()) acoes.mudarNome(nome.trim()) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.pessoa_nome)) })
    if (!bloqueada) {
        BotaoCheio(stringResource(R.string.pessoa_encontrar), icone = R.drawable.ic_encontrar, aoTocar = acoes.encontrar)
        Cartao {
            val ponto = pessoa.ponto
            if (ponto == null) Text(stringResource(R.string.pessoa_sem_posicao)) else {
                Text(stringResource(R.string.pessoa_ultima, quando(ponto.quando)))
                Text(ponto.erro?.let { stringResource(R.string.conversa_posicao_com_erro, ponto.lugar().decimal(), it) } ?: stringResource(R.string.conversa_posicao_de, ponto.lugar().decimal()))
                BotaoContorno(stringResource(R.string.ver_no_mapa), aoTocar = acoes.verNoMapa)
            }
            Chave(stringResource(R.string.pessoa_dar_posicao), stringResource(R.string.pessoa_dar_posicao_texto), pessoa.daFamilia, acoes.darPosicao)
        }
    }
    CartaoDePessoa.ler(pessoa.cartao)?.let { cartao ->
        Cartao(stringResource(R.string.pessoa_codigo)) {
            Numeros(cartao.codigo)
            if (pessoa.conferida) Text(stringResource(R.string.pessoa_conferida)) else {
                Text(stringResource(R.string.pessoa_codigo_texto))
                BotaoContorno(stringResource(R.string.pessoa_conferir), aoTocar = acoes.conferir)
            }
        }
    }
    if (bloqueada) BotaoCheio(stringResource(R.string.pessoa_desbloquear), aoTocar = acoes.desbloquear)
    else BotaoContorno(stringResource(R.string.pessoa_bloquear), perigo = true) { perguntando = R.string.pessoa_bloquear }
    BotaoContorno(stringResource(R.string.pessoa_apagar), perigo = true) { perguntando = R.string.apagar }
    perguntando?.let { acao ->
        val bloquear = acao == R.string.pessoa_bloquear
        Perguntar(stringResource(if (bloquear) R.string.pessoa_bloquear_pergunta else R.string.pessoa_apagar_pergunta, pessoa.nome), acao, { perguntando = null }, if (bloquear) acoes.bloquear else acoes.apagar)
    }
}

@Composable
fun TelaMeuCodigo(cartao: CartaoDePessoa?, nome: String, aoVoltar: () -> Unit, aoEnviar: (String) -> Unit) = Tela(titulo = stringResource(R.string.codigo_meu), aoVoltar = aoVoltar) {
    if (cartao == null) return@Tela
    val texto = remember(cartao, nome) { cartao.paraQr(nome) }
    Text(stringResource(R.string.codigo_meu_texto))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { CodigoQr(texto, stringResource(R.string.codigo_meu_qr)) }
    Text(stringResource(R.string.codigo_numeros))
    Numeros(cartao.codigo)
    BotaoContorno(stringResource(R.string.enviar)) { aoEnviar(texto) }
}

/** [camera]: nulo enquanto a permissão não foi dada. */
@Composable
fun TelaLerCodigo(@StringRes erro: Int?, aoVoltar: () -> Unit, aoUsar: (String) -> Unit, aoLiberar: () -> Unit, camera: (@Composable (Modifier) -> Unit)?) = Tela(titulo = stringResource(R.string.codigo_ler), aoVoltar = aoVoltar) {
    var colado by rememberSaveable { mutableStateOf("") }
    if (camera != null) {
        Text(stringResource(R.string.codigo_ler_texto))
        Box(Modifier.fillMaxWidth(), Alignment.Center) { camera(Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 320.dp, max = 420.dp).clip(MaterialTheme.shapes.large)) }
    } else {
        BotaoCheio(stringResource(R.string.codigo_liberar_camera), icone = R.drawable.ic_camera, aoTocar = aoLiberar)
        Fraco(stringResource(R.string.codigo_sem_camera))
    }
    if (erro != null) Text(stringResource(erro), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.error)
    OutlinedTextField(colado, { colado = it.take(MAIOR_CODIGO) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.codigo_colar)) }, maxLines = 4)
    BotaoCheio(stringResource(R.string.codigo_usar), habilitado = colado.isNotBlank()) { aoUsar(colado) }
}

private const val MAIOR_CODIGO = 400

// Encontrar

/** [agora]: relógio que não volta, para saber se o sinal sumiu. */
data class DadosEncontrar(val nome: String, val estado: EstadoDaBusca, val ligada: Boolean, val agora: Long)

@Composable
fun TelaEncontrar(dados: DadosEncontrar, aoVoltar: () -> Unit, aoComecar: () -> Unit, aoParar: () -> Unit, aoLigar: () -> Unit) = Tela(titulo = stringResource(R.string.achar_titulo, dados.nome), aoVoltar = aoVoltar) {
    val estado = dados.estado
    when {
        !dados.ligada -> { Text(stringResource(R.string.achar_desligada)); BotaoCheio(stringResource(R.string.conversas_ligar), aoTocar = aoLigar) }
        estado is EstadoDaBusca.Pedindo -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.achar_pedindo, dados.nome), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.achar_pedindo_texto))
            BotaoContorno(stringResource(R.string.cancelar), aoTocar = aoParar)
        }
        estado is EstadoDaBusca.Achando -> { Achando(estado, dados.agora); BotaoContorno(stringResource(R.string.achar_parar), aoTocar = aoParar) }
        else -> { Text(stringResource(R.string.achar_como)); GrandeBotao(stringResource(R.string.achar_comecar), aoTocar = aoComecar); Fraco(stringResource(R.string.achar_dica)) }
    }
}

@Composable
private fun Achando(estado: EstadoDaBusca.Achando, agora: Long) {
    val exata = estado.uwb?.takeIf { agora - it.quando < MEDIDA_VALE }
    val leitura = estado.leitura
    val sumiu = agora - estado.ouvidoEm > SUMIU
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        if (exata != null) {
            exata.angulo?.let { angulo ->
                Icon(painterResource(R.drawable.ic_norte), null, Modifier.size(160.dp).rotate(angulo.toFloat()), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(if (abs(angulo) < EM_FRENTE) R.string.achar_frente else if (angulo < 0) R.string.achar_esquerda else R.string.achar_direita), style = MaterialTheme.typography.headlineSmall)
            }
            Text(stringResource(R.string.achar_metros, exata.metros.escrito(if (exata.metros < 10) 1 else 0)), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
        } else if (leitura == null || sumiu) Text(stringResource(if (leitura == null) R.string.achar_ouvindo else R.string.achar_sumiu), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        else {
            Text(stringResource(leitura.distancia.texto()), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            LinearProgressIndicator(progress = { ((leitura.forca + 100) / 60).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().heightIn(min = 16.dp))
            Text(
                stringResource(when (leitura.rumo) { Aproximacao.Rumo.CHEGANDO -> R.string.achar_chegando; Aproximacao.Rumo.AFASTANDO -> R.string.achar_afastando; Aproximacao.Rumo.IGUAL -> R.string.achar_igual }),
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
    if (exata != null) Text(stringResource(R.string.achar_dica_uwb)) else { Text(stringResource(R.string.achar_dica)); if (!estado.temUwb) Fraco(stringResource(R.string.achar_sem_uwb)) }
}

@StringRes
private fun Aproximacao.Distancia.texto() = when (this) {
    Aproximacao.Distancia.MUITO_PERTO -> R.string.achar_muito_perto
    Aproximacao.Distancia.PERTO -> R.string.achar_perto
    Aproximacao.Distancia.LONGE -> R.string.achar_longe
    Aproximacao.Distancia.MUITO_LONGE -> R.string.achar_muito_longe
}

private const val MEDIDA_VALE = 3_000L
private const val SUMIU = 8_000L
private const val EM_FRENTE = 12.0

// Socorro por Bluetooth

/** [ouvidos]: com a força do sinal já suavizada. */
data class DadosSinal(
    val mandando: SinalDeSocorro?, val radio: RadioBluetooth.Situacao, val ouvidos: List<Pair<SinalOuvido, Aproximacao.Leitura>>, val agora: Long, val posicaoLiberada: Boolean = true,
    val conversaLigada: Boolean = false, val androidAntigo: Boolean = false,
)

class AcoesSinal(val voltar: () -> Unit = {}, val pedir: () -> Unit = {}, val parar: () -> Unit = {}, val liberar: () -> Unit = {}, val ligarBluetooth: () -> Unit = {}, val ir: (SinalDeSocorro) -> Unit = {}, val conversas: () -> Unit = {})

@Composable
fun TelaSinal(dados: DadosSinal, acoes: AcoesSinal) = Tela(titulo = stringResource(R.string.sinal_titulo), aoVoltar = acoes.voltar) {
    val sinal = dados.mandando
    if (sinal != null) Cartao(stringResource(R.string.sinal_ligado), Tom.ERRO) {
        Text(if (sinal.latitude != null) sinal.posicao() else stringResource(if (dados.posicaoLiberada) R.string.sinal_esperando else R.string.sinal_sem_permissao))
        sinal.bateria?.let { Text(stringResource(R.string.sinal_bateria, it)) }
        BotaoContorno(stringResource(R.string.sinal_parar), aoTocar = acoes.parar)
    } else {
        Text(stringResource(R.string.sinal_explica))
        Text(stringResource(R.string.sinal_antes), fontWeight = FontWeight.SemiBold)
    }
    when (dados.radio) {
        RadioBluetooth.Situacao.SEM_RADIO -> Text(stringResource(R.string.sinal_sem_radio), color = MaterialTheme.colorScheme.error)
        RadioBluetooth.Situacao.SEM_PERMISSAO -> { Text(stringResource(if (dados.androidAntigo) R.string.sinal_radio_sem_permissao_antiga else R.string.sinal_radio_sem_permissao)); BotaoCheio(stringResource(R.string.liberar), aoTocar = acoes.liberar) }
        RadioBluetooth.Situacao.DESLIGADO -> { Text(stringResource(R.string.sinal_radio_desligado)); BotaoCheio(stringResource(R.string.ligar_bluetooth), aoTocar = acoes.ligarBluetooth) }
        RadioBluetooth.Situacao.PRONTO -> if (sinal == null) BotaoSocorro(stringResource(R.string.sinal_pedir), icone = R.drawable.ic_sinal, aoTocar = acoes.pedir)
    }
    if (dados.radio == RadioBluetooth.Situacao.PRONTO) {
        Parte(stringResource(R.string.sinal_ouvidos))
        if (dados.ouvidos.isEmpty()) Text(stringResource(R.string.sinal_nenhum))
        dados.ouvidos.forEach { (ouvido, leitura) ->
            Cartao(stringResource(R.string.sinal_alguem), Tom.ERRO) {
                Text(stringResource(leitura.distancia.texto()), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                val s = ouvido.sinal
                if (s.latitude != null) {
                    Text(s.posicao())
                    if (s.idade > 1) Text(stringResource(R.string.sinal_posicao_velha, s.idade))
                } else Text(stringResource(R.string.sinal_sem_posicao))
                s.bateria?.let { Text(stringResource(R.string.sinal_bateria, it)) }
                val ha = dados.agora - ouvido.visto
                Text(DateUtils.getRelativeTimeSpanString(-ha, 0, DateUtils.SECOND_IN_MILLIS).toString())
                if (s.latitude != null) BotaoCheio(stringResource(R.string.sinal_ir), icone = R.drawable.ic_rota) { acoes.ir(s) }
            }
        }
        if (!dados.conversaLigada) Linha(stringResource(R.string.conversas_titulo), stringResource(R.string.sinal_vigiar), R.drawable.ic_conversa, acoes.conversas)
    }
}

@Composable
private fun SinalDeSocorro.posicao(): String {
    val onde = Lugar(latitude ?: return "", longitude ?: return "").decimal()
    return erro?.let { stringResource(R.string.sinal_com_posicao, onde, it) } ?: stringResource(R.string.sinal_posicao, onde)
}

// Etiqueta

enum class SituacaoDoNfc { SEM, DESLIGADO, PRONTO }

data class DadosEtiqueta(
    /** Nulo enquanto as fichas são lidas. */
    val fichas: List<Guardado<Ficha>>?, val escolhida: String?, val partes: List<String>, val nfc: SituacaoDoNfc, val acao: EtiquetaNfc.Acao? = null, val resultado: EtiquetaNfc.Resultado? = null,
)

class AcoesEtiqueta(val voltar: () -> Unit = {}, val escolher: (String) -> Unit = {}, val agir: (EtiquetaNfc.Acao?) -> Unit = {}, val fichas: () -> Unit = {}, val ligarNfc: () -> Unit = {})

@Composable
fun TelaEtiqueta(dados: DadosEtiqueta, acoes: AcoesEtiqueta) = Tela(titulo = stringResource(R.string.etiqueta_titulo), aoVoltar = acoes.voltar) {
    Text(stringResource(R.string.etiqueta_explica))
    Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.etiqueta_aviso)) }
    when (dados.nfc) {
        SituacaoDoNfc.SEM -> { Text(stringResource(R.string.etiqueta_sem_nfc), color = MaterialTheme.colorScheme.error); return@Tela }
        SituacaoDoNfc.DESLIGADO -> { Text(stringResource(R.string.etiqueta_nfc_desligado)); BotaoCheio(stringResource(R.string.etiqueta_ligar_nfc), aoTocar = acoes.ligarNfc) }
        SituacaoDoNfc.PRONTO -> Unit
    }
    if (dados.acao != null) {
        Cartao {
            Text(
                stringResource(when (dados.acao) { EtiquetaNfc.Acao.GRAVAR -> R.string.etiqueta_encoste_gravar; EtiquetaNfc.Acao.LER -> R.string.etiqueta_encoste_ler; EtiquetaNfc.Acao.LIMPAR -> R.string.etiqueta_encoste_limpar }),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge,
            )
            BotaoContorno(stringResource(R.string.cancelar)) { acoes.agir(null) }
        }
    }
    dados.resultado?.let { ResultadoDaEtiqueta(it) }
    if (dados.fichas != null && dados.fichas.isEmpty()) Linha(stringResource(R.string.etiqueta_abrir_ficha), stringResource(R.string.etiqueta_sem_ficha), R.drawable.ic_ficha, acoes.fichas)
    if (dados.fichas.orEmpty().size > 1) {
        Parte(stringResource(R.string.etiqueta_de_quem))
        dados.fichas.orEmpty().forEach { FilterChip(it.id == dados.escolhida, { acoes.escolher(it.id) }, { Text(it.valor.nome.ifBlank { stringResource(R.string.ficha_sem_nome) }) }) }
    }
    if (dados.partes.isNotEmpty()) {
        Parte(stringResource(R.string.etiqueta_vai))
        Cartao { dados.partes.forEach { Text(it) } }
        Fraco(stringResource(R.string.etiqueta_corta))
    }
    if (dados.nfc == SituacaoDoNfc.PRONTO && dados.acao == null) {
        BotaoCheio(stringResource(R.string.etiqueta_gravar), habilitado = dados.partes.isNotEmpty(), icone = R.drawable.ic_etiqueta) { acoes.agir(EtiquetaNfc.Acao.GRAVAR) }
        BotaoContorno(stringResource(R.string.etiqueta_ler)) { acoes.agir(EtiquetaNfc.Acao.LER) }
        BotaoContorno(stringResource(R.string.etiqueta_limpar), perigo = true) { acoes.agir(EtiquetaNfc.Acao.LIMPAR) }
    }
}

@Composable
private fun ResultadoDaEtiqueta(resultado: EtiquetaNfc.Resultado) {
    val (frase, texto) = when (resultado) {
        is EtiquetaNfc.Resultado.Gravada -> if (resultado.coubeTudo) R.string.etiqueta_gravada to null else R.string.etiqueta_gravada_parte to resultado.texto
        is EtiquetaNfc.Resultado.Lida -> R.string.etiqueta_lida to resultado.texto
        EtiquetaNfc.Resultado.Limpa -> R.string.etiqueta_limpa to null
        EtiquetaNfc.Resultado.Vazia -> R.string.etiqueta_vazia to null
        EtiquetaNfc.Resultado.Protegida -> R.string.etiqueta_protegida to null
        EtiquetaNfc.Resultado.Pequena -> R.string.etiqueta_pequena to null
        EtiquetaNfc.Resultado.NaoServe -> R.string.etiqueta_nao_serve to null
        EtiquetaNfc.Resultado.Afastou -> R.string.etiqueta_afastou to null
    }
    val deuCerto = resultado is EtiquetaNfc.Resultado.Gravada || resultado is EtiquetaNfc.Resultado.Lida || resultado == EtiquetaNfc.Resultado.Limpa || resultado == EtiquetaNfc.Resultado.Vazia
    Cartao(tom = if (deuCerto) Tom.NEUTRO else Tom.ERRO) {
        Text(stringResource(frase), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, fontWeight = FontWeight.SemiBold)
        if (texto != null) SelectionContainer { Text(texto) }
    }
}
