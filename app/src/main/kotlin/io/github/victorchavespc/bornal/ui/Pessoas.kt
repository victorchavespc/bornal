package io.github.victorchavespc.bornal.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.nfc.NfcAdapter
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.atualizacao.Avisos
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.farol.RedeLocal
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.nucleo.Aproximacao
import io.github.victorchavespc.bornal.nucleo.Cartao as CartaoDePessoa
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.pessoas.EstadoDaBusca
import io.github.victorchavespc.bornal.pessoas.EtiquetaNfc
import io.github.victorchavespc.bornal.pessoas.RadioBluetooth
import io.github.victorchavespc.bornal.pessoas.UwbDoAndroid
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun NavGraphBuilder.telasDasPessoas(voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    composable(Ferramenta.CONVERSAS.rota) { UsarConversas(voltar, abrir) }
    composable(Rota.SALA) { UsarSala(voltar, abrir, abrirMapa) }
    composable("${Rota.CONVERSA}?id={id}") { entrada -> UsarConversa(entrada.arguments?.getString("id").orEmpty(), voltar, abrir, abrirMapa) }
    composable("${Rota.PESSOA}?id={id}") { entrada -> UsarPessoa(entrada.arguments?.getString("id").orEmpty(), voltar, abrir, abrirMapa) }
    composable(Rota.MEU_CODIGO) { UsarMeuCodigo(voltar) }
    composable(Rota.LER_CODIGO) { UsarLerCodigo(voltar) { id -> voltar(); abrir(Rota.conversaCom(id)) } }
    composable("${Rota.ENCONTRAR}?id={id}") { entrada -> UsarEncontrar(entrada.arguments?.getString("id").orEmpty(), voltar) }
    composable(Ferramenta.SINAL_RADIO.rota) { UsarSinal(voltar, abrir, abrirMapa) }
    composable(Ferramenta.ETIQUETA.rota) { UsarEtiqueta(voltar) { abrir(Ferramenta.FICHA.rota) } }
}

private val ANTIGO = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

/** Pede o que falta e segue de qualquer jeito: negar uma permissão tira só a parte que depende dela. */
@Composable
private fun lembrarPedido(faltam: () -> List<String>, seguir: () -> Unit): () -> Unit {
    val pedido = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { seguir() }
    return { faltam().let { if (it.isEmpty()) seguir() else pedido.launch(it.toTypedArray()) } }
}

private fun Context.semPermissao(vararg quais: String) = quais.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

private fun Context.faltamParaConversar() = RadioBluetooth.faltam(this) + RedeLocal.permissoesDaRede(this) +
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Avisos.permitidos(this)) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

/** Permissão do rádio. Negada de vez, o Android não pergunta mais: só a tela do app resolve. */
@Composable
private fun lembrarLiberarRadio(): () -> Unit {
    val contexto = LocalContext.current
    val radio = contexto.servicos.radio
    return lembrarPedido({ RadioBluetooth.faltam(contexto) }) { radio.revisar(); if (RadioBluetooth.faltam(contexto).isNotEmpty()) contexto.abrir(contexto.telaDoApp()) }
}

@Composable
private fun lembrarLigarBluetooth(): () -> Unit {
    val contexto = LocalContext.current
    val pedido = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { contexto.servicos.radio.revisar() }
    return { if (runCatching { pedido.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.isFailure) contexto.abrir(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
}

/** Liga a conversa, pedindo as permissões na primeira vez. */
@Composable
private fun lembrarLigarConversa(): () -> Unit {
    val contexto = LocalContext.current
    return lembrarPedido(contexto::faltamParaConversar) { contexto.servicos.conversas.ligar() }
}

@Composable
private fun ComConversaNaTela() {
    val conversas = LocalContext.current.servicos.conversas
    LifecycleResumeEffect(Unit) { conversas.naTela(true); conversas.radio.revisar(); onPauseOrDispose { conversas.naTela(false) } }
}

/** Nomes de quem pediu para me achar e de quem está me achando. */
@Composable
private fun lembrarBusca(pessoas: List<Guardado<Pessoa>>?): Pair<Guardado<Pessoa>?, Guardado<Pessoa>?> {
    val achador = LocalContext.current.servicos.conversas.achador
    val pedido by achador.pedido.collectAsStateWithLifecycle()
    val estado by achador.estado.collectAsStateWithLifecycle()
    fun quem(id: String?) = pessoas?.firstOrNull { it.id == id }
    return quem(pedido?.first) to quem((estado as? EstadoDaBusca.SendoAchado)?.pessoa)
}

@Composable
private fun UsarConversas(voltar: () -> Unit, abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val conversas = servicos.conversas
    ComConversaNaTela()
    val estado by conversas.estado.collectAsStateWithLifecycle()
    val radio by servicos.radio.situacao.collectAsStateWithLifecycle()
    val pessoas by remember { conversas.pessoas }.collectAsStateWithLifecycle(emptyList())
    val sala by conversas.sala.collectAsStateWithLifecycle()
    val perfil by remember { conversas.perfil }.collectAsStateWithLifecycle(null)
    var nome by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(nome) { nome?.let { delay(ESPERA_DO_NOME); conversas.mudarNome(it) } }
    val (querAchar, sendoAchado) = lembrarBusca(pessoas)
    TelaConversas(
        DadosConversas(
            estado, radio, nome ?: perfil?.nome.orEmpty(), pessoas, sala.lastOrNull()?.let { ultima -> listOf(ultima.nome, ultima.texto).filter { it.isNotBlank() }.joinToString(": ").take(80) }, ANTIGO,
            querAchar?.valor?.nome, sendoAchado?.valor?.nome,
        ),
        AcoesConversas(
            voltar, lembrarLigarConversa(), conversas::desligar, lembrarLiberarRadio(), lembrarLigarBluetooth(), { nome = it }, { abrir(Rota.SALA) }, { abrir(Rota.conversaCom(it)) },
            { id -> servicos.escopo.launch { aceitar(pessoas, id, conversas::adicionar) } }, { id -> servicos.escopo.launch { conversas.apagarPessoa(id) } }, { abrir(Rota.MEU_CODIGO) }, { abrir(Rota.LER_CODIGO) },
            conversas.achador::permitir, conversas.achador::recusar, conversas.achador::parar,
        ),
    )
}

private const val ESPERA_DO_NOME = 500L

private suspend fun aceitar(pessoas: List<Guardado<Pessoa>>, id: String, adicionar: suspend (CartaoDePessoa, String, Boolean) -> String?) {
    val pessoa = pessoas.firstOrNull { it.id == id }?.valor ?: return
    CartaoDePessoa.ler(pessoa.cartao)?.let { adicionar(it, pessoa.nome, false) }
}

private fun Balao.noMapa() = LugarNoMapa(autor, TipoDeLugar.OUTRO, ponto!!.lugar())

/** O pedido de posição para mandar numa mensagem: permissão, GPS ligado e espera pelos satélites. */
@Composable
private fun lembrarMandarPosicao(mandar: suspend (Ponto) -> Unit): Triple<Boolean, Boolean, () -> Unit> {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val escopo = rememberCoroutineScope()
    var procurando by remember { mutableStateOf(false) }
    var falhou by remember { mutableStateOf(false) }
    val pedir = lembrarPedido({ if (servicos.localizacao.permitida()) emptyList() else Localizacao.PERMISSOES.toList() }) {
        when {
            !servicos.localizacao.permitida() -> contexto.abrir(contexto.telaDoApp())
            !servicos.localizacao.ligada() -> contexto.abrir(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> escopo.launch {
                procurando = true; falhou = false
                val ponto = servicos.conversas.ondeEstou()
                procurando = false; falhou = ponto == null
                if (ponto != null) mandar(ponto)
            }
        }
    }
    return Triple(procurando, falhou, pedir)
}

@Composable
private fun UsarSala(voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val conversas = servicos.conversas
    ComConversaNaTela()
    val estado by conversas.estado.collectAsStateWithLifecycle()
    val sala by conversas.sala.collectAsStateWithLifecycle()
    val semNome = stringResource(R.string.mensagem_sem_nome)
    val (procurando, falhou, mandarPosicao) = lembrarMandarPosicao { conversas.escreverNaSala("", it) }
    TelaConversa(
        DadosConversa(stringResource(R.string.sala_titulo), sala.map { Balao(it.id, it.nome.ifBlank { semNome.format(it.de.codigo.take(4)) }, it.texto, it.ponto, it.quando, it.minha, de = it.de) }, estado.ligada, sala = true, procurandoPosicao = procurando, semPosicao = falhou),
        AcoesConversa(
            voltar, { servicos.escopo.launch { conversas.escreverNaSala(it) } }, mandarPosicao, { servicos.mesaDoMapa.mostrar(it.noMapa()); abrirMapa() }, lembrarLigarConversa(),
            apagar = { conversas.apagarDaSala(it.id) },
            chamar = { balao -> servicos.escopo.launch { conversas.adicionar(balao.de!!, balao.autor, conferida = false)?.let { id -> withContext(Dispatchers.Main) { abrir(Rota.conversaCom(id)) } } } },
            bloquear = { balao -> servicos.escopo.launch { conversas.bloquear(balao.de!!, balao.autor) } },
        ),
    )
}

@Composable
private fun UsarConversa(id: String, voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val conversas = servicos.conversas
    ComConversaNaTela()
    val estado by conversas.estado.collectAsStateWithLifecycle()
    val pessoas by remember { conversas.pessoas.map<_, List<Guardado<Pessoa>>?> { it } }.collectAsStateWithLifecycle(null)
    val mensagens by remember(id) { conversas.particular(id) }.collectAsStateWithLifecycle(emptyList())
    LifecycleResumeEffect(id) { conversas.aberta = id; onPauseOrDispose { conversas.aberta = null } }
    LaunchedEffect(id, mensagens.size) { conversas.lida(id) }
    val lista = pessoas ?: return
    val pessoa = lista.firstOrNull { it.id == id }?.valor
    // Contato apagado na tela dele: não há mais conversa para mostrar.
    if (pessoa == null) { LaunchedEffect(Unit) { voltar() }; return }
    val (procurando, falhou, mandarPosicao) = lembrarMandarPosicao { conversas.escreverPara(id, "", it) }
    val (querAchar, sendoAchado) = lembrarBusca(lista)
    TelaConversa(
        DadosConversa(
            pessoa.nome, mensagens.map { Balao(it.id, pessoa.nome, it.texto, it.ponto, it.quando, it.minha, it.estado.takeIf { _ -> it.minha }) }, estado.ligada,
            pedido = pessoa.takeIf { it.situacao == Pessoa.Situacao.PEDIU }, bloqueada = pessoa.situacao == Pessoa.Situacao.BLOQUEADA, procurandoPosicao = procurando, semPosicao = falhou,
            querAchar = querAchar?.takeIf { it.id == id }?.valor?.nome, sendoAchadoPor = sendoAchado?.takeIf { it.id == id }?.valor?.nome,
        ),
        AcoesConversa(
            voltar, { servicos.escopo.launch { conversas.escreverPara(id, it) } }, mandarPosicao, { servicos.mesaDoMapa.mostrar(it.noMapa()); abrirMapa() }, lembrarLigarConversa(), verPessoa = { abrir("${Rota.PESSOA}?id=$id") },
            aceitar = { servicos.escopo.launch { aceitar(lista, id, conversas::adicionar) } }, recusar = { servicos.escopo.launch { conversas.apagarPessoa(id) } },
            permitirBusca = conversas.achador::permitir, recusarBusca = conversas.achador::recusar, pararBusca = conversas.achador::parar,
        ),
    )
}

@Composable
private fun UsarPessoa(id: String, voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val conversas = servicos.conversas
    val pessoas by remember { conversas.pessoas }.collectAsStateWithLifecycle(null)
    val pessoa = (pessoas ?: return).firstOrNull { it.id == id }?.valor
    if (pessoa == null) { LaunchedEffect(Unit) { voltar() }; return }
    fun mudar(como: (Pessoa) -> Pessoa) { servicos.escopo.launch { conversas.mudarPessoa(id, como) } }
    val darPosicao = lembrarPedido({ if (servicos.localizacao.permitida()) emptyList() else Localizacao.PERMISSOES.toList() }) {
        if (servicos.localizacao.permitida()) mudar { it.copy(daFamilia = true) } else contexto.abrir(contexto.telaDoApp())
    }
    TelaPessoa(
        pessoa,
        AcoesPessoa(
            voltar, { nome -> mudar { it.copy(nome = nome) } }, { mudar { it.copy(conferida = true) } }, { sim -> if (sim) darPosicao() else mudar { it.copy(daFamilia = false) } },
            { pessoa.ponto?.let { servicos.mesaDoMapa.mostrar(LugarNoMapa(pessoa.nome, TipoDeLugar.OUTRO, it.lugar())); abrirMapa() } }, { abrir("${Rota.ENCONTRAR}?id=$id") },
            { servicos.escopo.launch { CartaoDePessoa.ler(pessoa.cartao)?.let { conversas.bloquear(it, pessoa.nome) } } }, { mudar { it.copy(situacao = Pessoa.Situacao.ACEITA) } }, { servicos.escopo.launch { conversas.apagarPessoa(id) } },
        ),
    )
}

@Composable
private fun UsarMeuCodigo(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val conversas = contexto.servicos.conversas
    val cartao by produceState<CartaoDePessoa?>(null) { value = conversas.meuCartao() }
    val perfil by remember { conversas.perfil }.collectAsStateWithLifecycle(null)
    ComConversaNaTela()
    TelaMeuCodigo(cartao, perfil?.nome.orEmpty(), voltar, contexto::enviarTexto)
}

@Composable
private fun UsarLerCodigo(voltar: () -> Unit, aoAchar: (String) -> Unit) {
    val contexto = LocalContext.current
    val conversas = contexto.servicos.conversas
    val escopo = rememberCoroutineScope()
    var erro by remember { mutableStateOf<Int?>(null) }
    var terminou by remember { mutableStateOf(false) }
    var falhou by remember { mutableStateOf(false) }
    var liberada by remember { mutableStateOf(contexto.semPermissao(Manifest.permission.CAMERA).isEmpty()) }
    val pedir = lembrarPedido({ contexto.semPermissao(Manifest.permission.CAMERA) }) {
        liberada = contexto.semPermissao(Manifest.permission.CAMERA).isEmpty(); falhou = false
        if (!liberada) contexto.abrir(contexto.telaDoApp())
    }
    LifecycleResumeEffect(Unit) { liberada = contexto.semPermissao(Manifest.permission.CAMERA).isEmpty(); onPauseOrDispose { } }
    fun usar(texto: String, conferida: Boolean) {
        if (terminou) return
        val (cartao, nome) = CartaoDePessoa.lerQr(texto) ?: run { erro = R.string.codigo_ruim; return }
        terminou = true
        escopo.launch {
            val id = conversas.adicionar(cartao, nome, conferida)
            if (id == null) { erro = R.string.codigo_proprio; terminou = false } else aoAchar(id)
        }
    }
    // O código lido da tela do outro prova quem ele é; o que veio por mensagem pode ter sido trocado no caminho.
    TelaLerCodigo(erro, voltar, { usar(it, conferida = false) }, pedir, if (liberada && !falhou) ({ modifier -> LeitorDeQr(modifier, { falhou = true }) { usar(it, conferida = true) } }) else null)
}

@Composable
private fun UsarEncontrar(id: String, voltar: () -> Unit) {
    val contexto = LocalContext.current
    val conversas = contexto.servicos.conversas
    val achador = conversas.achador
    ComConversaNaTela(); TelaAcesa()
    val ligada by conversas.estado.collectAsStateWithLifecycle()
    val estado by achador.estado.collectAsStateWithLifecycle()
    val pessoas by remember { conversas.pessoas }.collectAsStateWithLifecycle(null)
    val agora = lembrarRelogio()
    val pessoa = (pessoas ?: return).firstOrNull { it.id == id }?.valor ?: return
    DisposableEffect(id) { onDispose { if (achador.estado.value.let { it is EstadoDaBusca.Pedindo || it is EstadoDaBusca.Achando }) achador.parar() } }
    val comecar = lembrarPedido({ if (Build.VERSION.SDK_INT >= 36) contexto.semPermissao(UwbDoAndroid.PERMISSAO) else emptyList() }) { achador.procurar(id) }
    TelaEncontrar(DadosEncontrar(pessoa.nome, estado, ligada.ligada, agora), voltar, comecar, achador::parar, lembrarLigarConversa())
}

/** O relógio que não volta, de meio em meio segundo. */
@Composable
private fun lembrarRelogio(): Long {
    var agora by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { agora = SystemClock.elapsedRealtime(); delay(500) } }
    return agora
}

@Composable
private fun UsarSinal(voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val radio = servicos.radio
    LifecycleResumeEffect(Unit) {
        radio.revisar(); radio.escutar(RadioBluetooth.Motivo.SINAIS, true); radio.apressar(true)
        onPauseOrDispose { radio.escutar(RadioBluetooth.Motivo.SINAIS, false); radio.apressar(false) }
    }
    val situacao by radio.situacao.collectAsStateWithLifecycle()
    val sinais by radio.sinais.collectAsStateWithLifecycle()
    val mandando by servicos.sinal.mandando.collectAsStateWithLifecycle()
    val conversa by servicos.conversas.estado.collectAsStateWithLifecycle()
    val medidores = remember { mutableMapOf<Int, Aproximacao>() }
    val leituras = remember { mutableStateMapOf<Int, Pair<Long, Aproximacao.Leitura>>() }
    LaunchedEffect(sinais) { sinais.values.forEach { s -> if (leituras[s.sinal.numero]?.first != s.visto) leituras[s.sinal.numero] = s.visto to medidores.getOrPut(s.sinal.numero) { Aproximacao() }.medir(s.forca, s.visto) } }
    val nome = stringResource(R.string.sinal_marcador)
    val pedir = lembrarPedido({ RadioBluetooth.faltam(contexto) + if (servicos.localizacao.permitida()) emptyList() else Localizacao.PERMISSOES.toList() }) { servicos.sinal.ligar() }
    TelaSinal(
        DadosSinal(
            mandando, situacao, sinais.values.sortedByDescending { it.visto }.mapNotNull { s -> leituras[s.sinal.numero]?.let { s to it.second } }, lembrarRelogio(), servicos.localizacao.permitida(), conversa.ligada, ANTIGO,
        ),
        AcoesSinal(
            voltar, pedir, servicos.sinal::desligar, lembrarLiberarRadio(), lembrarLigarBluetooth(),
            { sinal -> if (sinal.latitude != null && sinal.longitude != null) { servicos.mesaDoMapa.irAte(LugarNoMapa(nome, TipoDeLugar.OUTRO, Lugar(sinal.latitude!!, sinal.longitude!!))); abrirMapa() } },
            { abrir(Ferramenta.CONVERSAS.rota) },
        ),
    )
}

@Composable
private fun UsarEtiqueta(voltar: () -> Unit, abrirFichas: () -> Unit) {
    val contexto = LocalContext.current
    val janela = LocalActivity.current
    val textos = LocalResources.current
    val adaptador = remember { NfcAdapter.getDefaultAdapter(contexto) }
    var ligado by remember { mutableStateOf(adaptador?.isEnabled == true) }
    val fichas by remember { contexto.servicos.pessoais.observar(Tipo.FICHA) }.collectAsStateWithLifecycle(null)
    var escolhida by rememberSaveable { mutableStateOf<String?>(null) }
    var acao by remember { mutableStateOf<EtiquetaNfc.Acao?>(null) }
    var resultado by remember { mutableStateOf<EtiquetaNfc.Resultado?>(null) }
    val ficha = fichas?.let { lista -> lista.firstOrNull { it.id == escolhida } ?: lista.firstOrNull() }
    val partes = remember(ficha) { ficha?.valor?.let { partesDaEtiqueta(it, textos) }.orEmpty() }
    LifecycleResumeEffect(acao, partes) {
        ligado = adaptador?.isEnabled == true
        val agir = acao
        if (agir != null && adaptador != null && janela != null) adaptador.enableReaderMode(
            janela,
            { etiqueta -> val saiu = EtiquetaNfc.tratar(etiqueta, agir, partes); janela.runOnUiThread { resultado = saiu; if (saiu != EtiquetaNfc.Resultado.Afastou) acao = null } },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null,
        )
        onPauseOrDispose { if (agir != null && janela != null) adaptador?.disableReaderMode(janela) }
    }
    TelaEtiqueta(
        DadosEtiqueta(fichas, ficha?.id, partes, when { adaptador == null -> SituacaoDoNfc.SEM; ligado -> SituacaoDoNfc.PRONTO; else -> SituacaoDoNfc.DESLIGADO }, acao, resultado),
        AcoesEtiqueta(voltar, { escolhida = it }, { acao = it; resultado = null }, abrirFichas) { contexto.abrir(Intent(Settings.ACTION_NFC_SETTINGS)) },
    )
}

/** Do que o socorrista precisa primeiro ao que pode ficar de fora. */
internal fun partesDaEtiqueta(ficha: Ficha, textos: Resources): List<String> {
    fun linha(frase: Int, valor: String) = valor.trim().takeIf { it.isNotEmpty() }?.let { textos.getString(frase, it) }
    val contatos = ficha.contatos.map { listOf(it.nome, it.telefone).filter(String::isNotBlank).joinToString(" ") }.filter { it.isNotEmpty() }
    val partes = listOfNotNull(
        ficha.nome.trim().takeIf { it.isNotEmpty() }, linha(R.string.etiqueta_alergias, ficha.alergias), linha(R.string.etiqueta_sangue, ficha.sangue), contatos.firstOrNull()?.let { linha(R.string.etiqueta_contato, it) },
        linha(R.string.etiqueta_remedios, ficha.remedios), linha(R.string.etiqueta_doencas, ficha.doencas), linha(R.string.ficha_nasceu, ficha.nascimento),
    ) + contatos.drop(1).mapNotNull { linha(R.string.etiqueta_contato, it) } + listOfNotNull(ficha.observacoes.trim().takeIf { it.isNotEmpty() })
    return if (partes.isEmpty()) partes else listOf(textos.getString(R.string.etiqueta_cabecalho)) + partes
}
