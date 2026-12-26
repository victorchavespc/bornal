package io.github.victorchavespc.bornal.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.farol.Copia
import io.github.victorchavespc.bornal.farol.Entregador
import io.github.victorchavespc.bornal.farol.EstadoFarol
import io.github.victorchavespc.bornal.farol.RedeLocal
import io.github.victorchavespc.bornal.farol.Visita
import io.github.victorchavespc.bornal.farol.Vizinho
import io.github.victorchavespc.bornal.farol.paraQr
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mural
import io.github.victorchavespc.bornal.nucleo.Recado
import io.github.victorchavespc.bornal.servicos
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

fun NavGraphBuilder.telasDoFarol(voltar: () -> Unit, abrir: (String) -> Unit) {
    composable(Ferramenta.FAROL.rota) { UsarFarol(voltar) { abrir(Rota.MURAL) } }
    composable(Rota.MURAL) { UsarMural(voltar) }
    composable(Ferramenta.PASSAR.rota) { UsarPassar(voltar, { abrir(Ferramenta.FAROL.rota) }, { abrir(Rota.RECEBER) }) }
    composable(Rota.RECEBER) { UsarReceber(voltar) }
}

data class AcoesFarol(
    val voltar: () -> Unit = {}, val ligar: () -> Unit = {}, val criarRede: () -> Unit = {}, val desligar: () -> Unit = {},
    val verMural: () -> Unit = {}, val mudarDocumentos: (Boolean) -> Unit = {}, val abrirPermissoes: () -> Unit = {},
)

@Composable
fun TelaFarol(estado: EstadoFarol, comDocumentos: Boolean, acoes: AcoesFarol) = Tela(titulo = stringResource(R.string.farol_titulo), aoVoltar = acoes.voltar, novidade = estado.falha ?: estado.ligado) {
    estado.falha?.let { falha ->
        Cartao(tom = Tom.ERRO) {
            Text(stringResource(falha))
            if (falha == R.string.farol_sem_permissao || falha == R.string.farol_sem_permissao_local) PeDoCartao { BotaoLeve(stringResource(R.string.farol_abrir_permissoes), aoTocar = acoes.abrirPermissoes) }
        }
    }
    if (estado.ligado) {
        CodigosDoFarol(estado, stringResource(if (estado.rede != null) R.string.farol_abrir else R.string.farol_abrir_so)) { it }
        if (estado.visitas > 0) Text(pluralStringResource(R.plurals.farol_visitas, estado.visitas, estado.visitas), style = MaterialTheme.typography.titleMedium)
        BotaoContorno(stringResource(R.string.farol_desligar), perigo = true, icone = R.drawable.ic_parar, aoTocar = acoes.desligar)
        Fraco(stringResource(R.string.farol_tela))
    } else {
        Capa(stringResource(R.string.farol_capa), stringResource(R.string.farol_explica), R.drawable.gravura_farol, Papel.RUMO) {}
        BotaoCheio(stringResource(R.string.farol_ligar_na_rede), habilitado = !estado.criandoRede && estado.enderecos.isNotEmpty(), icone = R.drawable.ic_farol, aoTocar = acoes.ligar)
        BotaoContorno(stringResource(if (estado.criandoRede) R.string.farol_criando else R.string.farol_criar_rede), icone = R.drawable.ic_rede) { if (!estado.criandoRede) acoes.criarRede() }
        if (estado.enderecos.isEmpty()) Miudo(stringResource(R.string.farol_sem_rede), R.drawable.ic_sem_rede)
    }
    Grupo(Modifier.padding(top = 4.dp)) {
        Linha(stringResource(R.string.mural_titulo), stringResource(R.string.mural_texto), R.drawable.ic_mural, Papel.MILHO, aoTocar = acoes.verMural)
        Chave(stringResource(R.string.farol_documentos), stringResource(R.string.farol_documentos_texto), comDocumentos, acoes.mudarDocumentos)
    }
    Fraco(stringResource(R.string.farol_mostra))
}

/** Primeiro a rede, depois a página: um código para cada, na ordem de uso. */
@Composable
private fun CodigosDoFarol(estado: EstadoFarol, titulo: String, pagina: (String) -> String) {
    estado.rede?.let { rede ->
        Cartao(stringResource(R.string.farol_rede), Tom.AVISO) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { CodigoQr(rede.paraQr(), stringResource(R.string.farol_qr_rede, rede.nome)) }
            SelectionContainer { Text(stringResource(R.string.farol_rede_dados, rede.nome, rede.senha), style = MaterialTheme.typography.titleMedium) }
        }
    }
    val endereco = estado.enderecos.firstOrNull()
    if (endereco == null) Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.farol_sem_rede)) }
    else Cartao(titulo, Tom.AVISO) {
        Text(stringResource(R.string.farol_abrir_texto))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { CodigoQr(pagina(endereco), stringResource(R.string.farol_qr_pagina, endereco)) }
        SelectionContainer(Modifier.align(Alignment.CenterHorizontally)) { Text(endereco.removePrefix("http://"), style = MaterialTheme.typography.headlineSmall) }
        if (estado.rede == null) Text(stringResource(R.string.farol_mesma_rede))
    }
    Fraco(stringResource(R.string.farol_dica))
}

/** Pede o que falta e segue; negada, [aoNegar] explica e o resto do app continua igual. */
@Composable
private fun lembrarPermissoes(faltam: () -> List<String>, aoNegar: () -> Unit, seguir: () -> Unit): () -> Unit {
    val pedido = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (faltam().isEmpty()) seguir() else aoNegar() }
    return { faltam().let { if (it.isEmpty()) seguir() else pedido.launch(it.toTypedArray()) } }
}

/** O Farol e as redes disponíveis, mesmo desligado. */
@Composable
private fun lembrarFarol(negada: Int?): EstadoFarol {
    val contexto = LocalContext.current
    val estado by contexto.servicos.farol.estado.collectAsStateWithLifecycle()
    val redes by produceState(emptyList<String>()) {
        val rede = RedeLocal(contexto)
        while (true) {
            value = kotlinx.coroutines.withContext(Dispatchers.IO) { rede.enderecos().map { it.hostAddress.orEmpty() } }
            kotlinx.coroutines.delay(2_000)
        }
    }
    return (if (estado.ligado) estado else estado.copy(enderecos = redes)).let { if (it.falha == null) it.copy(falha = negada) else it }
}

@Composable
private fun UsarFarol(voltar: () -> Unit, verMural: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val documentos by servicos.ajustes.farolDocumentos.collectAsStateWithLifecycle()
    var negada by remember { mutableStateOf<Int?>(null) }
    val ligar = lembrarPermissoes({ RedeLocal.permissoesDaRede(contexto) }, { negada = R.string.farol_sem_permissao }) { negada = null; servicos.escopo.launch(Dispatchers.IO) { servicos.farol.ligar() } }
    val criar = lembrarPermissoes({ RedeLocal.permissoesParaCriar(contexto) }, { negada = if (RedeLocal.permissoesDaRede(contexto).isEmpty()) R.string.farol_sem_permissao_local else R.string.farol_sem_permissao }) { negada = null; servicos.farol.ligarComRedePropria() }
    TelaFarol(
        lembrarFarol(negada), documentos,
        AcoesFarol(voltar, ligar, criar, { servicos.escopo.launch(Dispatchers.IO) { servicos.farol.desligar() } }, verMural, servicos.ajustes::mudarFarolDocumentos) { contexto.abrir(contexto.telaDoApp()) },
    )
}

@Composable
fun TelaMural(recados: List<Recado>, aoVoltar: () -> Unit, aoEscrever: (String, String) -> Boolean, aoApagar: (Recado) -> Unit) = Tela(titulo = stringResource(R.string.mural_titulo), aoVoltar = aoVoltar) {
    var nome by rememberSaveable { mutableStateOf("") }
    var texto by rememberSaveable { mutableStateOf("") }
    var cheio by remember { mutableStateOf(false) }
    Text(stringResource(R.string.mural_texto))
    Campo(nome, { nome = it.take(Mural.MAIOR_NOME) }, rotulo = stringResource(R.string.mural_nome), teclas = NOMES)
    Campo(texto, { texto = it.take(Mural.MAIOR_TEXTO); cheio = false }, rotulo = stringResource(R.string.mural_recado), apoio = if (cheio) stringResource(R.string.mural_cheio) else null, erro = cheio, linhas = 2..8, teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    BotaoCheio(stringResource(R.string.mural_enviar), habilitado = texto.isNotBlank(), icone = R.drawable.ic_mural) { if (aoEscrever(nome, texto)) texto = "" else cheio = true }
    if (recados.isEmpty()) Vazio(R.drawable.gravura_pombo, stringResource(R.string.mural_vazio))
    val datas = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    recados.forEach { recado ->
        // Bilhete preso no mural: papel de cordel, com quem escreveu e quando.
        val papel = Papel.MILHO.cores
        Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, papel.papel, papel.texto) {
            Row(Modifier.padding(start = 18.dp, top = 12.dp, end = 8.dp, bottom = 14.dp)) {
                Column(Modifier.weight(1f).padding(top = 4.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(recado.quem.ifEmpty { stringResource(R.string.mural_sem_nome) } + ", " + datas.format(Date(recado.quando)), style = MaterialTheme.typography.labelLarge, color = papel.tinta)
                    SelectionContainer { Text(recado.texto) }
                }
                IconButton(onClick = { aoApagar(recado) }) { Icon(painterResource(R.drawable.ic_apagar), stringResource(R.string.mural_apagar), tint = papel.tinta) }
            }
        }
    }
}

@Composable
private fun UsarMural(voltar: () -> Unit) {
    val farol = LocalContext.current.servicos.farol
    LaunchedEffect(Unit) { farol.abrirMural() }
    val recados by farol.recados.collectAsStateWithLifecycle()
    TelaMural(recados, voltar, { nome, texto -> farol.mural.escrever(nome, texto, "dono", System.currentTimeMillis()) != Mural.Resultado.DEPRESSA_DEMAIS }) { farol.mural.apagar(it.id) }
}

data class AcoesPassar(val voltar: () -> Unit = {}, val porApps: () -> Unit = {}, val porRede: () -> Unit = {}, val porFarol: () -> Unit = {}, val desligar: () -> Unit = {}, val receber: () -> Unit = {}, val abrirPermissoes: () -> Unit = {})

@Composable
fun TelaPassar(estado: EstadoFarol, acoes: AcoesPassar) = Tela(titulo = stringResource(R.string.passar_titulo), aoVoltar = acoes.voltar, novidade = estado.falha ?: estado.ligado) {
    if (estado.rede != null) {
        // O código leva direto ao app: quem recebe não precisa achar o caminho na página.
        CodigosDoFarol(estado, stringResource(R.string.passar_baixar_app)) { "$it/instalar" }
        BotaoContorno(stringResource(R.string.farol_desligar), perigo = true, icone = R.drawable.ic_parar, aoTocar = acoes.desligar)
    } else {
        Capa(stringResource(R.string.passar_capa), stringResource(R.string.passar_texto), R.drawable.gravura_pessoas, Papel.MANDACARU) {}
        estado.falha?.let { falha ->
            Cartao(tom = Tom.ERRO) {
                Text(stringResource(falha))
                PeDoCartao { BotaoLeve(stringResource(R.string.farol_abrir_permissoes), aoTocar = acoes.abrirPermissoes) }
            }
        }
        Parte(stringResource(R.string.passar_app))
        Grupo {
            Linha(stringResource(R.string.passar_por_apps), stringResource(R.string.passar_por_apps_texto), R.drawable.ic_passar, Papel.MANDACARU, aoTocar = acoes.porApps)
            Linha(stringResource(R.string.passar_por_rede), stringResource(if (estado.criandoRede) R.string.farol_criando else R.string.passar_por_rede_texto), R.drawable.ic_qr, Papel.RIO) { if (!estado.criandoRede) acoes.porRede() }
            Linha(stringResource(R.string.passar_por_farol), stringResource(R.string.passar_por_farol_texto), R.drawable.ic_farol, Papel.RUMO, aoTocar = acoes.porFarol)
        }
    }
    Cartao(stringResource(R.string.passar_permitir)) {
        listOf(R.string.passar_permitir_1, R.string.passar_permitir_2, R.string.passar_permitir_3).forEachIndexed { i, passo -> Numerado(i + 1, stringResource(passo)) }
    }
    Cartao(stringResource(R.string.passar_limite)) { Text(stringResource(R.string.passar_limite_texto)) }
    Parte(stringResource(R.string.passar_pacotes))
    Text(stringResource(R.string.passar_pacotes_texto))
    BotaoCheio(stringResource(R.string.passar_receber), icone = R.drawable.ic_baixar, aoTocar = acoes.receber)
}

@Composable
private fun UsarPassar(voltar: () -> Unit, abrirFarol: () -> Unit, receber: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    var negada by remember { mutableStateOf<Int?>(null) }
    val criar = lembrarPermissoes({ RedeLocal.permissoesParaCriar(contexto) }, { negada = if (RedeLocal.permissoesDaRede(contexto).isEmpty()) R.string.farol_sem_permissao_local else R.string.farol_sem_permissao }) { negada = null; servicos.farol.ligarComRedePropria() }
    TelaPassar(
        lembrarFarol(negada),
        AcoesPassar(
            voltar, porApps = { Entregador.enviarApp(contexto)?.let(contexto::abrir) ?: Toast.makeText(contexto, R.string.passar_sem_instalador, Toast.LENGTH_LONG).show() },
            porRede = criar, porFarol = abrirFarol, desligar = { servicos.escopo.launch(Dispatchers.IO) { servicos.farol.desligar() } }, receber = receber, abrirPermissoes = { contexto.abrir(contexto.telaDoApp()) },
        ),
    )
}

data class DadosReceber(
    val achados: List<Vizinho> = emptyList(), val aberto: Vizinho? = null, val jaTenho: Set<String> = emptySet(), val livre: Long = 0,
    val copia: Copia? = null, val naoAbriu: Boolean = false, val abrindo: Boolean = false, val versaoDaqui: Long = 0, val atualizando: Boolean = false, val semPermissao: Boolean = false,
)

data class AcoesReceber(val voltar: () -> Unit = {}, val abrir: (Vizinho) -> Unit = {}, val digitar: (String) -> Unit = {}, val copiar: (List<ItemIndice>) -> Unit = {}, val parar: () -> Unit = {}, val atualizar: () -> Unit = {}, val abrirPermissoes: () -> Unit = {})

@Composable
fun TelaReceber(dados: DadosReceber, acoes: AcoesReceber) = Tela(titulo = stringResource(R.string.receber_titulo), aoVoltar = acoes.voltar, novidade = (dados.copia != null) to dados.aberto?.endereco) {
    if (dados.copia != null) { AndamentoDaCopia(dados.copia, acoes.parar) }
    val aberto = dados.aberto
    when {
        dados.semPermissao -> Cartao(tom = Tom.ERRO) {
            Text(stringResource(R.string.farol_sem_permissao))
            PeDoCartao { BotaoLeve(stringResource(R.string.farol_abrir_permissoes), aoTocar = acoes.abrirPermissoes) }
        }
        aberto == null -> EscolherVizinho(dados, acoes)
        else -> {
            if (aberto.vitrine.codigo > dados.versaoDaqui && aberto.vitrine.instalador != null) Cartao(stringResource(R.string.receber_atualizar, aberto.vitrine.versao), Tom.AVISO) {
                BotaoCheio(stringResource(R.string.receber_atualizar_botao), habilitado = !dados.atualizando, icone = R.drawable.ic_atualizar, aoTocar = acoes.atualizar)
            }
            EscolherPacotes(aberto, dados, acoes.copiar)
        }
    }
}

@Composable
private fun EscolherVizinho(dados: DadosReceber, acoes: AcoesReceber) {
    var digitado by rememberSaveable { mutableStateOf("") }
    Capa(stringResource(R.string.receber_capa), stringResource(R.string.receber_texto), R.drawable.gravura_farol, Papel.RUMO) {}
    if (dados.achados.isEmpty()) Trabalhando(stringResource(R.string.receber_procurando))
    else Grupo { dados.achados.forEach { Linha(stringResource(R.string.receber_achou, it.vitrine.versao, it.endereco.removePrefix("http://")), icone = R.drawable.ic_farol, papel = Papel.RUMO) { acoes.abrir(it) } } }
    Campo(
        digitado, { digitado = it }, rotulo = stringResource(R.string.receber_endereco), dica = "192.168.0.5:8080", apoio = if (dados.naoAbriu) stringResource(R.string.receber_nao_abriu) else null, erro = dados.naoAbriu,
        teclas = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    BotaoCheio(stringResource(R.string.receber_abrir), habilitado = digitado.isNotBlank() && !dados.abrindo, icone = R.drawable.ic_abrir) { acoes.digitar(digitado) }
}

@Composable
private fun EscolherPacotes(vizinho: Vizinho, dados: DadosReceber, aoCopiar: (List<ItemIndice>) -> Unit) {
    val contexto = LocalContext.current
    var escolhidos by rememberSaveable(vizinho.endereco) { mutableStateOf(emptyList<String>()) }
    if (vizinho.vitrine.itens.isEmpty()) { Text(stringResource(R.string.receber_vazio)); return }
    Text(stringResource(R.string.receber_livre, contexto.tamanhoLegivel(dados.livre)))
    val ocupado = dados.copia != null && !dados.copia.terminou
    vizinho.vitrine.itens.groupBy { it.tipo }.toSortedMap().forEach { (tipo, itens) ->
        Parte(stringResource(tipo.nome()))
        Grupo { itens.forEach { item ->
            val tenho = item.sha256 in dados.jaTenho
            val marcado = item.caminho in escolhidos && !tenho
            Marcavel(item.nome, if (tenho) stringResource(R.string.receber_ja_tem) else contexto.tamanhoLegivel(item.tamanho), marcado || tenho, habilitado = !tenho && !ocupado) {
                escolhidos = if (it) escolhidos + item.caminho else escolhidos - item.caminho
            }
        } }
    }
    val lista = vizinho.vitrine.itens.filter { it.caminho in escolhidos && it.sha256 !in dados.jaTenho }
    val soma = lista.sumOf { it.tamanho }
    if (soma > dados.livre) Text(stringResource(R.string.receber_nao_cabe), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
    BotaoCheio(if (lista.isEmpty()) stringResource(R.string.receber_escolha) else stringResource(R.string.receber_copiar, contexto.tamanhoLegivel(soma)), habilitado = lista.isNotEmpty() && soma <= dados.livre && !ocupado, icone = R.drawable.ic_baixar) { aoCopiar(lista) }
}

@Composable
private fun AndamentoDaCopia(copia: Copia, aoParar: () -> Unit) {
    val contexto = LocalContext.current
    Cartao(stringResource(R.string.receber_copiando), if (copia.falhas.isEmpty()) Tom.AVISO else Tom.ERRO) {
        if (!copia.terminou) {
            copia.itens.firstOrNull { it.caminho == copia.atual }?.let { Text(it.nome, style = MaterialTheme.typography.titleMedium) }
            Andamento(if (copia.total > 0) copia.jaVeio.toFloat() / copia.total else 0f)
            Text(stringResource(R.string.receber_andamento, contexto.tamanhoLegivel(copia.jaVeio), contexto.tamanhoLegivel(copia.total)))
            if (copia.esperando) Text(stringResource(R.string.receber_espera))
        } else if (copia.prontos.isNotEmpty()) Text(stringResource(R.string.receber_pronto))
        copia.falhas.forEach { (caminho, falha) -> Text(stringResource(R.string.receber_falhou, copia.itens.firstOrNull { it.caminho == caminho }?.nome.orEmpty()) + ". " + stringResource(falha.texto())) }
        PeDoCartao { BotaoLeve(stringResource(if (copia.terminou) R.string.fechar else R.string.receber_parar), icone = if (copia.terminou) R.drawable.ic_fechar else R.drawable.ic_parar, aoTocar = aoParar) }
    }
}

@Composable
private fun UsarReceber(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val escopo = rememberCoroutineScope()
    val copia by servicos.visita.copia.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val atualizacao by servicos.atualizador.estado.collectAsStateWithLifecycle()
    var permitido by remember { mutableStateOf(RedeLocal.permissoesDaRede(contexto).isEmpty()) }
    var negada by remember { mutableStateOf(false) }
    var aberto by remember { mutableStateOf<Vizinho?>(null) }
    var naoAbriu by remember { mutableStateOf(false) }
    var abrindo by remember { mutableStateOf(false) }
    val pedir = lembrarPermissoes({ RedeLocal.permissoesDaRede(contexto) }, { negada = true }) { permitido = true; negada = false }
    LaunchedEffect(Unit) { if (!permitido) pedir() }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (RedeLocal.permissoesDaRede(contexto).isEmpty()) { permitido = true; negada = false }
        onPauseOrDispose { }
    }
    val achados by produceState(emptyList<Vizinho>(), permitido) { if (permitido) servicos.visita.procurar().collect { value = it } }
    val livre by produceState(0L, pasta, copia?.terminou) { value = servicos.armazenamento.livre() }
    androidx.activity.compose.BackHandler(enabled = aberto != null) { aberto = null }
    TelaReceber(
        DadosReceber(
            achados, aberto, pasta?.indice?.itens.orEmpty().map { it.sha256 }.toSet(), livre, copia, naoAbriu, abrindo, BuildConfig.VERSION_CODE.toLong(),
            atualizacao is EstadoAtualizacao.Baixando || atualizacao is EstadoAtualizacao.Instalando, negada,
        ),
        AcoesReceber(
            voltar = { if (aberto != null) aberto = null else voltar() }, abrir = { aberto = it },
            digitar = { texto ->
                naoAbriu = false; abrindo = true
                escopo.launch {
                    aberto = Visita.ler(texto)?.let { servicos.visita.visitar(it) }
                    naoAbriu = aberto == null; abrindo = false
                }
            },
            copiar = { itens -> aberto?.let { servicos.visita.copiar(it, itens) } }, parar = { if (copia?.terminou == true) servicos.visita.fechar() else servicos.visita.parar() },
            atualizar = { aberto?.let { vizinho -> servicos.escopo.launch { servicos.visita.atualizarApp(vizinho) } } }, abrirPermissoes = { contexto.abrir(contexto.telaDoApp()) },
        ),
    )
}
