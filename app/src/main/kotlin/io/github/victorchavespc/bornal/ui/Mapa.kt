package io.github.victorchavespc.bornal.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.Servicos
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Marcador
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.dados.Risco
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.mapa.DadosDosLugares
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.TipoDeSoro
import io.github.victorchavespc.bornal.mapa.Viagem
import io.github.victorchavespc.bornal.mapa.guardada
import io.github.victorchavespc.bornal.nucleo.EstiloDoMapa
import io.github.victorchavespc.bornal.nucleo.GeoJson
import io.github.victorchavespc.bornal.nucleo.Gpx
import io.github.victorchavespc.bornal.nucleo.LeituraDeLugar
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Navegacao
import io.github.victorchavespc.bornal.nucleo.PontoDeTrilha
import io.github.victorchavespc.bornal.nucleo.PontoMarcado
import io.github.victorchavespc.bornal.nucleo.RotaPronta
import io.github.victorchavespc.bornal.nucleo.Transporte
import io.github.victorchavespc.bornal.nucleo.Trilha
import io.github.victorchavespc.bornal.nucleo.aFrente
import io.github.victorchavespc.bornal.nucleo.comoRota
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.nucleo.semAcento
import io.github.victorchavespc.bornal.servicos
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

/** Endereço da lista dos mais perto: hospitais com soro, para um acidente ou para todos, ou os tipos de lugar escolhidos. */
fun rotaDoSoro(tipo: TipoDeSoro? = null) = "${Rota.PERTO}?soro=${tipo?.nome ?: "todos"}&tipos="

private fun rotaDosMaisPerto(tipos: Set<TipoDeLugar>) = "${Rota.PERTO}?soro=&tipos=${tipos.joinToString("-") { "${it.codigo}" }}"

fun NavGraphBuilder.telasDoMapa(voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    aba(Aba.MAPA) { UsarMapa(abrir) }
    tela("${Rota.PERTO}?soro={soro}&tipos={tipos}") { entrada ->
        val soro = entrada.arguments?.getString("soro").orEmpty()
        val tipos = entrada.arguments?.getString("tipos").orEmpty().split('-').mapNotNull { it.toIntOrNull()?.let(TipoDeLugar::de) }.toSet()
        UsarPerto(soro.isNotEmpty(), TipoDeSoro.de(soro), tipos, voltar, abrir, abrirMapa)
    }
    tela(Rota.BAIXAR_MAPAS) { UsarBaixarMapas(voltar) }
    tela(Rota.MEUS_LUGARES) { UsarMeusLugares(voltar, abrirMapa) }
    tela(Rota.CAMINHO_ESCRITO) { UsarCaminhoEscrito(voltar) }
}

/** As figuras do mapa nas cores da aparência atual. Desenhar todas toma dois quadros da tela: o app as deixa prontas antes da primeira visita, e elas ficam guardadas para as outras. */
@Composable
internal fun lembrarFiguras(): Map<String, Bitmap> {
    val contexto = LocalContext.current
    val paleta = LocalPaleta.current
    return remember(paleta, contexto) { FigurasDoMapa.de(paleta, contexto) }
}

internal object FigurasDoMapa {
    private var chave: Any? = null
    private var guardadas = emptyMap<String, Bitmap>()

    @Synchronized fun de(paleta: Paleta, contexto: Context): Map<String, Bitmap> {
        val nova = paleta to contexto.resources.displayMetrics.densityDpi
        if (nova != chave) { guardadas = desenhar(paleta, contexto); chave = nova }
        return guardadas
    }

    private fun desenhar(paleta: Paleta, contexto: Context): Map<String, Bitmap> {
        val c = paleta.esquema; val socorro = paleta.socorro
        fun pino(icone: Int, fundo: Color, frente: Color, tamanho: Int = 34) =
            Pinos.circulo(contexto, icone, fundo.toArgb(), frente.toArgb(), c.background.toArgb(), tamanho)
        return buildMap {
            TipoDeLugar.entries.forEach { tipo ->
                val grave = tipo == TipoDeLugar.HOSPITAL || tipo == TipoDeLugar.UPA
                put("lugar-${tipo.codigo}", if (grave) pino(tipo.icone, socorro.fundo, socorro.frente) else pino(tipo.icone, c.secondary, c.onSecondary))
            }
            put("soro", pino(R.drawable.ic_soro, socorro.fundo, socorro.frente, 38))
            put("marcador", pino(R.drawable.ic_marcador, c.primary, c.onPrimary))
            put("gente", pino(R.drawable.ic_familia, c.tertiary, c.onTertiary, 38))
            put("escolhido", pino(R.drawable.ic_marcador, c.onBackground, c.background, 46))
            put("chegada", pino(R.drawable.ic_chegada, c.primary, c.onPrimary, 42))
            put("pessoa", Pinos.pessoa(contexto, c.primary.toArgb(), c.background.toArgb(), false))
            put("pessoa-seta", Pinos.pessoa(contexto, c.primary.toArgb(), c.background.toArgb(), true))
        }
    }
}

@Composable
private fun UsarMapa(abrir: (String) -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val mesa = servicos.mesaDoMapa
    val navegador = servicos.navegador
    val escopo = rememberCoroutineScope()
    val densidade = LocalDensity.current.density
    val controle = remember { ControleDoMapa(densidade) }
    val (local, pedirLocal) = lembrarLocal()
    val posicao = local.posicao
    val mapas by servicos.mapas.naPasta.collectAsStateWithLifecycle()
    val viagem by navegador.viagem.collectAsStateWithLifecycle()
    val gravando by servicos.gravador.emCurso.collectAsStateWithLifecycle()
    val filtros by mesa.filtros.collectAsStateWithLifecycle()
    val comSoro by mesa.soro.collectAsStateWithLifecycle()
    val escolhido by mesa.escolhido.collectAsStateWithLifecycle()
    val destino by mesa.destino.collectAsStateWithLifecycle()
    val olhar by mesa.olhar.collectAsStateWithLifecycle()
    val trilha by mesa.trilha.collectAsStateWithLifecycle()
    val marcadores by remember { servicos.pessoais.observar(Tipo.MARCADOR) }.collectAsStateWithLifecycle(emptyList())
    // Quem mandou a posição pela conversa por perto, com a hora: uma posição velha não pode passar por nova.
    val gente by remember { servicos.conversas.pessoas.map { lista -> lista.filter { it.valor.situacao == Pessoa.Situacao.ACEITA && it.valor.ponto != null } } }.collectAsStateWithLifecycle(emptyList())
    val riscos by remember { servicos.pessoais.observar(Tipo.RISCO) }.collectAsStateWithLifecycle(emptyList())

    var vista by remember { mutableStateOf(mesa.vista) }
    var seguindo by rememberSaveable { mutableStateOf(false) }
    var satelite by remember { mutableStateOf(servicos.ajustes.vistaDeSatelite) }
    var comVoz by remember { mutableStateOf(!servicos.ajustes.rotaSemVoz) }
    var consulta by rememberSaveable { mutableStateOf("") }
    var marcando by remember { mutableStateOf<LugarNoMapa?>(null) }
    var escolhendoSaida by rememberSaveable { mutableStateOf(false) }
    var desenhando by rememberSaveable { mutableStateOf(false) }
    var comDedo by rememberSaveable { mutableStateOf(false) }
    var cor by rememberSaveable { mutableStateOf(CORES_DA_CANETA.first().first) }
    var emTraco by remember { mutableStateOf<List<Lugar>>(emptyList()) }
    val textos = LocalResources.current
    val pontoNoMapa = stringResource(R.string.mapa_ponto)
    val marcado = marcadores.firstOrNull { it.valor.lugar() == escolhido?.lugar }

    val pontoDePartida = stringResource(R.string.rota_partida)
    fun planejar(de: Lugar, alvo: LugarNoMapa, transporte: Transporte = servicos.transporteAte(de.metrosAte(alvo.lugar)), deOnde: String? = null) {
        mesa.destino.value = null
        seguindo = false; escolhendoSaida = false
        navegador.planejar(de, alvo.lugar, alvo.nome.ifEmpty { pontoNoMapa }, transporte, deOnde)
    }
    fun Viagem.comoLugar() = LugarNoMapa(this.nome, TipoDeLugar.OUTRO, this.destino)
    fun sairDe(lugar: LugarNoMapa) {
        val alvo = viagem?.comoLugar() ?: destino ?: return
        planejar(lugar.lugar, alvo, viagem?.transporte ?: servicos.transporteAte(lugar.lugar.metrosAte(alvo.lugar)), lugar.nome.ifEmpty { pontoNoMapa })
    }
    // Quem pediu o caminho antes de o GPS responder só espera: ele aparece sozinho.
    LaunchedEffect(destino, posicao != null, escolhendoSaida) {
        val alvo = destino.takeUnless { escolhendoSaida } ?: return@LaunchedEffect
        if (posicao != null) planejar(posicao.lugar, alvo) else if (!local.permitida) pedirLocal()
    }
    // O que deve aparecer inteiro. Os cartões mudam de altura logo depois do pedido, e o quadro se ajeita com eles.
    var emFoco by remember { mutableStateOf<List<Lugar>>(emptyList()) }
    LaunchedEffect(emFoco) {
        if (emFoco.isEmpty()) return@LaunchedEffect
        withTimeoutOrNull(ESPERA_DOS_CARTOES) { snapshotFlow { controle.coberto }.filterNotNull().collect { controle.enquadrar(emFoco) } }
        emFoco = emptyList()
    }
    LaunchedEffect(viagem?.rota, viagem?.andando) { emFoco = viagem?.takeIf { !it.andando && !it.chegou }?.aVista.orEmpty() }
    LaunchedEffect(mapas) {
        val ruas = mapas?.ruas ?: return@LaunchedEffect
        val cantos = mesa.cantosDoQueChegou(ruas, servicos.ajustes.mapasMostrados.orEmpty().lines().toSet())
        servicos.ajustes.mapasMostrados = ruas.joinToString("\n") { it.caminho }
        if (cantos.isNotEmpty() && viagem == null) emFoco = cantos
    }
    LaunchedEffect(olhar) {
        if (olhar.isEmpty()) return@LaunchedEffect
        seguindo = false
        emFoco = olhar
        mesa.olhar.value = emptyList()
    }
    val guiado = viagem?.takeIf { it.andando }
    val passo = guiado?.andamento
    LaunchedEffect(passo ?: posicao, guiado != null, seguindo, controle.coberto) {
        when {
            !seguindo -> controle.soltar()
            passo != null -> controle.acompanhar(zoomAndando(guiado, posicao), INCLINACAO, andando = true, onde = passo::daquiA)
            guiado == null && posicao != null -> controle.acompanhar(maxOf(vista.zoom, 14.0)) { posicao.daquiA(it) to null }
        }
    }
    LaunchedEffect(guiado != null) { if (guiado == null) controle.endireitar() }
    if (guiado != null) TelaAcesa()
    val barra = LocalControleDaBarra.current
    DisposableEffect(guiado != null) { barra.recolhida = guiado != null; onDispose { barra.recolhida = false } }

    val lugares by produceState(emptyList<LugarNoMapa>() to false, filtros, vista, mapas) {
        value = when {
            filtros.isEmpty() || vista.caixa.isEmpty() -> emptyList<LugarNoMapa>() to false
            vista.zoom < 7.5 -> emptyList<LugarNoMapa>() to true
            else -> servicos.lugares.naCaixa(filtros, vista.caixa, MAXIMO_NA_TELA).let { it to (it.size >= MAXIMO_NA_TELA) }
        }
    }
    val hospitaisComSoro by produceState(emptyList<LugarNoMapa>(), comSoro, mapas) { value = if (comSoro) servicos.lugares.comSoro() else emptyList() }
    val achados by produceState<List<LugarNoMapa>?>(null, consulta, mapas) {
        value = null
        if (consulta.isBlank()) return@produceState
        val coordenada = LeituraDeLugar.ler(consulta)
        if (coordenada != null) { value = listOf(LugarNoMapa(coordenada.decimal(), TipoDeLugar.OUTRO, coordenada)); return@produceState }
        delay(ESPERA_DA_DIGITACAO)
        val termo = consulta.semAcento()
        value = marcadores.filter { termo in it.valor.nome.semAcento() }.map { it.valor.comoLugar() } + servicos.lugares.procurar(consulta, posicao?.lugar ?: vista.centro.takeIf { vista.zoom > 6 })
    }

    val cores = LocalCoresDoMapa.current
    val soVermelho = LocalLuzVermelha.current
    val estilo = remember(mapas, satelite, cores) { mapas?.let { servicos.mapas.estilo(it, satelite, cores) } }
    val figuras = lembrarFiguras()
    val porId = remember(lugares, hospitaisComSoro, marcadores, gente) {
        buildMap {
            lugares.first.forEachIndexed { i, lugar -> put("l$i", lugar) }
            hospitaisComSoro.forEachIndexed { i, lugar -> put("s$i", lugar) }
            marcadores.forEach { put("m${it.id}", it.valor.comoLugar()) }
            gente.forEach { put("g${it.id}", it.valor.comoLugar(contexto)) }
        }
    }
    val fixos = remember(porId) {
        fun pontos(letras: String, icone: (String, LugarNoMapa) -> String) = GeoJson.colecao(porId.filterKeys { it[0] in letras }.map { (id, l) -> GeoJson.ponto(l.lugar, mapOf("id" to id, "nome" to l.nome, "icone" to icone(id, l), "ordem" to l.tipo.codigo)) })
        mapOf(EstiloDoMapa.LUGARES to pontos("l") { _, l -> "lugar-${l.tipo.codigo}" }, EstiloDoMapa.SORO to pontos("s") { _, _ -> "soro" }, EstiloDoMapa.MARCADORES to pontos("mg") { id, _ -> if (id[0] == 'g') "gente" else "marcador" })
    }
    val desenhos = remember(riscos, emTraco, cor, soVermelho) {
        fun risco(pontos: List<Lugar>, tinta: String) = GeoJson.linha(pontos, mapOf("cor" to tinta.takeUnless { soVermelho }, "largura" to 4))
        GeoJson.colecao(riscos.flatMap { r -> Trilha.abrir(r.valor.pontos).partes.map { parte -> risco(parte.map { it.lugar }, r.valor.cor) } } + listOfNotNull(emTraco.takeIf { it.size > 1 }?.let { risco(it, cor) }))
    }
    val caminhada = remember(trilha, gravando) { GeoJson.colecao(listOfNotNull(trilha, gravando?.trilha).flatMap { it.partes }.filter { it.size > 1 }.map { parte -> GeoJson.linha(parte.map { it.lugar }) }) }
    val rota = remember(viagem?.rota) { GeoJson.colecao(listOfNotNull(viagem?.rota?.let { GeoJson.linha(it.pontos) })) }
    val andado = remember(passo) { GeoJson.colecao(listOfNotNull(passo?.let { feito(guiado.rota!!, it.faltam, it.lugar) })) }
    val alvo = remember(escolhido, viagem?.destino, viagem?.saida, viagem?.deOnde) {
        GeoJson.colecao(listOfNotNull(escolhido?.let { GeoJson.ponto(it.lugar, mapOf("icone" to "escolhido", "nome" to it.nome)) }, viagem?.let { GeoJson.ponto(it.destino, mapOf("icone" to "chegada", "nome" to it.nome)) },
            viagem?.let { v -> v.deOnde?.let { nome -> GeoJson.ponto(v.saida!!, mapOf("icone" to "escolhido", "nome" to nome)) } }))
    }
    val rumoDaPessoa = passo?.rumo ?: posicao?.rumo?.takeIf { posicao.velocidade > 0.7f }?.toDouble()
    val noMapa = controle.pessoa == null
    val pessoa = remember(posicao, passo, noMapa) { GeoJson.colecao(posicao?.let { desenhoDaPessoa(it, passo?.lugar ?: it.lugar, rumoDaPessoa, noMapa) }.orEmpty()) }
    val olhadaEm = remember { longArrayOf(0) }

    val pedirAvisos = lembrarPedidoDeAvisos()
    TelaMapa(
        DadosMapa(
            semMapa = mapas?.vazia == true, filtros = filtros, soro = comSoro, posicao = posicao?.lugar,
            gps = when { !local.permitida -> SituacaoDoGps.SEM_PERMISSAO; !local.ligada -> SituacaoDoGps.DESLIGADO; posicao == null -> SituacaoDoGps.PROCURANDO; else -> SituacaoDoGps.ACHOU },
            seguindo = seguindo, rumoDoMapa = vista.rumo, satelite = satelite.takeIf { mapas?.satelites?.isNotEmpty() == true },
            escolhido = escolhido, marcado = marcado != null, viagem = viagem, esperandoGps = destino != null, escolhendoSaida = escolhendoSaida && (viagem != null || destino != null), comVoz = comVoz, gravando = gravando,
            desenho = if (desenhando) Desenho(cor, comDedo, riscos.isNotEmpty()) else null, consulta = consulta, achados = achados, aproximar = lugares.second,
        ),
        AcoesMapa(
            procurar = { consulta = it },
            escolher = { consulta = ""; if (escolhendoSaida) sairDe(it) else { navegador.parar(); mesa.mostrar(it) } },
            fechar = { if (escolhendoSaida) escolhendoSaida = false else if (viagem != null) navegador.parar() else if (destino != null) mesa.destino.value = null else mesa.escolhido.value = null },
            filtrar = { tipo -> mesa.filtros.value = if (tipo in filtros) filtros - tipo else filtros + tipo },
            mudarSoro = { mesa.soro.value = !comSoro },
            verLista = { abrir(if (filtros.isEmpty()) rotaDoSoro() else rotaDosMaisPerto(filtros)) },
            minhaPosicao = { if (!local.permitida || !local.ligada) pedirLocal(); emFoco = emptyList(); seguindo = !seguindo || posicao == null },
            norte = controle::norte,
            mudarSatelite = { satelite = !satelite; servicos.ajustes.vistaDeSatelite = satelite },
            baixar = { abrir(Rota.BAIXAR_MAPAS) },
            ir = mesa::irAte,
            irDoCentro = { sairDe(LugarNoMapa("", TipoDeLugar.OUTRO, controle.meio() ?: vista.centro)) },
            mudarSaida = { escolhendoSaida = true },
            sairDaqui = { (viagem?.comoLugar() ?: destino)?.let { alvo -> escolhendoSaida = false; navegador.parar(); mesa.irAte(alvo) } },
            inverter = { viagem?.let { v -> v.saida?.let { saida -> planejar(v.destino, LugarNoMapa(v.deOnde ?: pontoDePartida, TipoDeLugar.OUTRO, saida), v.transporte, v.nome.takeIf { it != pontoDePartida }) } } },
            lerCaminho = { abrir(Rota.CAMINHO_ESCRITO) },
            transporte = { novo -> servicos.ajustes.transporte = novo.name; viagem?.let { v -> v.saida?.let { planejar(it, v.comoLugar(), novo, v.deOnde) } } },
            comecar = { if (local.permitida && local.ligada) { pedirAvisos(); seguindo = true; navegador.comecar() } else pedirLocal() },
            parar = { seguindo = false; navegador.parar() },
            mudarVoz = { comVoz = !comVoz; navegador.mudarVoz(comVoz) },
            ligar = { contexto.discar(it.primeiroTelefone()) },
            marcar = { marcando = it },
            enviar = { l -> contexto.enviarTexto(textos.getString(R.string.lugar_mensagem, l.nome.ifEmpty { pontoNoMapa }, l.lugar.decimal(), l.lugar.decimal().replace(" ", ""))) },
            ligarGps = pedirLocal,
            meusLugares = { abrir(Rota.MEUS_LUGARES) },
            pausarTrilha = { if (gravando?.emPausa == true) servicos.gravador.continuar() else servicos.gravador.pausar() },
            terminarTrilha = { servicos.gravador.terminar(); abrir(Rota.MEUS_LUGARES) },
            aoCobrir = { controle.coberto = it },
            desenhar = { desenhando = true; mesa.escolhido.value = null },
            mudarCor = { cor = it }, mudarDedo = { comDedo = !comDedo },
            desfazer = { riscos.maxByOrNull { it.alteradoEm }?.let { ultimo -> servicos.escopo.launch { servicos.pessoais.apagar(ultimo.id) } } },
            terminarDesenho = { desenhando = false },
        ),
    ) { modifier ->
        if (estilo == null) Box(modifier) else MapaDesenhado(
            estilo, figuras,
            fixos + mapOf(EstiloDoMapa.RISCOS to desenhos, EstiloDoMapa.TRILHA to caminhada, EstiloDoMapa.ROTA to rota, EstiloDoMapa.ANDADO to andado, EstiloDoMapa.ESCOLHIDO to alvo, EstiloDoMapa.POSICAO to pessoa),
            mesa, controle, modifier, guiado != null,
            ModoDeDesenho(desenhando, comDedo) { pontos, terminou ->
                emTraco = if (terminou) emptyList() else pontos
                if (terminou && pontos.size > 1) escopo.launch { servicos.pessoais.gravar(Tipo.RISCO, Risco(cor, Trilha(listOf(pontos.map { PontoDeTrilha(it) })).compactar())) }
            },
            aoTocar = { _, id -> if (escolhendoSaida) id?.let(porId::get)?.let(::sairDe) else if (viagem == null && !desenhando) mesa.escolhido.value = id?.let(porId::get) },
            aoSegurar = { lugar -> LugarNoMapa(pontoNoMapa, TipoDeLugar.OUTRO, lugar).let { if (escolhendoSaida) sairDe(it) else if (viagem == null && !desenhando) mesa.escolhido.value = it } },
            aoParar = { nova ->
                // Acompanhando a pessoa, o mapa "para" a cada leitura do GPS: olhar em volta de vez em quando basta.
                val agora = SystemClock.elapsedRealtime()
                if (controle.pessoa == null || agora - olhadaEm[0] > ENTRE_OLHADAS) { olhadaEm[0] = agora; vista = nova; mesa.vista = nova; servicos.ajustes.ultimaVista = nova.paraTexto() }
            },
            aoArrastar = { seguindo = false; emFoco = emptyList(); controle.soltar() },
        )
        controle.pessoa?.let { ponto ->
            // Guiando, o mapa gira com a pessoa, e a frente dela é sempre o alto da tela.
            PessoaParada(figuras.getValue(if (rumoDaPessoa == null) "pessoa" else "pessoa-seta"), ponto, if (passo != null || rumoDaPessoa == null) 0f else (rumoDaPessoa - vista.rumo).toFloat(), if (passo != null) INCLINACAO else 0.0)
        }
    }
    marcando?.let { lugar ->
        PedirNome(
            stringResource(if (marcado == null) R.string.marcador_novo else R.string.marcador_mudar), lugar.nome.takeIf { it != pontoNoMapa }.orEmpty(), marcado?.valor?.nota.orEmpty(), { marcando = null },
            aoApagar = marcado?.let { m -> { marcando = null; mesa.escolhido.value = null; servicos.escopo.launch { servicos.pessoais.apagar(m.id) } } },
        ) { nome, nota ->
            marcando = null
            mesa.escolhido.value = lugar.copy(nome = nome)
            servicos.escopo.launch { servicos.pessoais.gravar(Tipo.MARCADOR, Marcador(nome, lugar.lugar.latitude, lugar.lugar.longitude, nota), marcado?.id) }
        }
    }
}

private fun Marcador.lugar() = Lugar(latitude, longitude)

private fun Pessoa.comoLugar(contexto: Context) = ponto!!.let { LugarNoMapa("$nome, ${it.hora(contexto)}", TipoDeLugar.OUTRO, it.lugar()) }

private fun Marcador.comoLugar() = LugarNoMapa(nome, TipoDeLugar.OUTRO, lugar())

/** O que a pessoa escolheu da última vez; sem escolha, a pé quando é perto. */
private fun Servicos.transporteAte(metros: Double) = Transporte.entries.firstOrNull { it.name == ajustes.transporte } ?: if (metros < 2_500) Transporte.PE else Transporte.CARRO

/** Listas trazem "(75) 3251-0000 / 3251-0001": o discador recebe só o primeiro. */
internal fun String.primeiroTelefone() = split('/', ';', ',').first().filter { it.isDigit() || it == '+' }

/** Quanto mais rápido, mais longe a pessoa precisa enxergar. Muda aos poucos: por degraus, o mapa ficaria indo e voltando perto de cada um. */
internal fun zoomAndando(viagem: Viagem, posicao: Localizacao.Posicao?): Double =
    if (viagem.transporte != Transporte.CARRO) 17.0 else 16.7 - 2.2 * ((posicao?.velocidade ?: 0f) / 28.0).coerceIn(0.0, 1.0)

/** Sem rota, em frente no rumo do GPS. Devagar, o rumo dele balança demais, e leitura velha não diz para onde a pessoa vai: vale o lugar lido. */
internal fun Localizacao.Posicao.daquiA(segundos: Double): Lugar = rumo?.takeIf { velocidade > 3 && idade < Navegacao.LEITURA_VELHA }?.let { lugar.aFrente(velocidade * (idade + segundos), it.toDouble()) } ?: lugar

/** Graus de inclinação do mapa enquanto guia. */
private const val INCLINACAO = 45.0
private const val ENTRE_OLHADAS = 4_000L

/** O círculo da precisão e, se não é a tela que a desenha, a pessoa. */
private fun desenhoDaPessoa(p: Localizacao.Posicao, lugar: Lugar, rumo: Double?, comPessoa: Boolean): List<JsonObject> = listOfNotNull(
    if (p.erro > 10) GeoJson.circulo(p.lugar, p.erro.toDouble()) else null,
    if (comPessoa) GeoJson.ponto(lugar, mapOf("icone" to if (rumo == null) "pessoa" else "pessoa-seta", "rumo" to rumo)) else null,
)

/** A parte da rota que já ficou para trás. */
private fun feito(rota: RotaPronta, faltam: Double, ate: Lugar): JsonObject? {
    val andado = rota.total - faltam
    val pontos = rota.pontos.filterIndexed { i, _ -> rota.metros[i] < andado } + ate
    return if (pontos.size > 1) GeoJson.linha(pontos) else null
}

@Composable
private fun UsarPerto(soro: Boolean, tipoInicial: TipoDeSoro?, tipos: Set<TipoDeLugar>, voltar: () -> Unit, abrir: (String) -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val (local, pedirLocal) = lembrarLocal()
    val mapas by servicos.mapas.naPasta.collectAsStateWithLifecycle()
    var tipo by rememberSaveable { mutableStateOf(tipoInicial) }
    var querGps by rememberSaveable { mutableStateOf(true) }
    var cidade by remember { mutableStateOf<Partida?>(null) }
    var digitada by remember { mutableStateOf("") }
    // Dez metros a mais ou a menos não mudam a lista: refazer a cada leitura do GPS faria a tela pular.
    var fixa by remember { mutableStateOf<Lugar?>(null) }
    LaunchedEffect(local.posicao) { local.posicao?.lugar?.let { novo -> if (fixa?.let { it.metrosAte(novo) < 200 } != true) fixa = novo } }
    val partida = cidade ?: fixa?.let { Partida(it, null) }
    val achados by produceState<List<LugarNoMapa>?>(null, tipo, partida, mapas) {
        if (mapas == null) return@produceState
        value = when {
            !soro -> partida?.let { servicos.lugares.maisPerto(tipos, it.lugar) }
            partida == null -> servicos.lugares.comSoro(tipo).sortedBy { it.cidade.semAcento() }
            else -> servicos.lugares.comSoro(tipo).sortedBy { it.lugar.metrosAte(partida.lugar) }
        }
    }
    val dados by produceState<DadosDosLugares?>(null, mapas) { if (soro) value = servicos.lugares.dados() }
    val cidades by produceState(emptyList<LugarNoMapa>(), digitada) {
        delay(ESPERA_DA_DIGITACAO)
        value = if (digitada.isBlank()) emptyList() else servicos.lugares.procurar(digitada, null, 60).filter { it.tipo == TipoDeLugar.CIDADE || it.tipo == TipoDeLugar.POVOADO }.take(6)
    }
    TelaPerto(
        DadosPerto(
            soro, tipo, tipos, achados, partida, procurandoGps = querGps && local.permitida && local.ligada && local.posicao == null,
            semMapa = mapas?.lugares?.isEmpty() == true, dados = dados, cidades = cidades,
        ),
        AcoesPerto(
            voltar = voltar, escolherSoro = { tipo = it },
            usarGps = { querGps = true; cidade = null; if (!local.permitida || !local.ligada) pedirLocal() },
            digitarCidade = { digitada = it }, escolherCidade = { cidade = Partida(it.lugar, it.nome) },
            ligar = { contexto.discar(it.primeiroTelefone()) },
            verNoMapa = { servicos.mesaDoMapa.mostrar(it); abrirMapa() },
            ir = { servicos.mesaDoMapa.irAte(it); abrirMapa() },
            baixar = { abrir(Rota.BAIXAR_MAPAS) },
        ),
    )
}

@Composable
private fun UsarBaixarMapas(voltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val lista by servicos.mapas.lista.collectAsStateWithLifecycle()
    val pasta by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    // Sem pedir nada: só vale se a posição já foi liberada antes.
    val (local, _) = lembrarLocal()
    LaunchedEffect(Unit) { servicos.mapas.consultar() }
    val avisos = lembrarPedidoDeAvisos()
    TelaBaixarMapas(
        DadosBaixarMapas(lista, pasta?.indice?.itens.orEmpty(), fila, soWifi, local.posicao?.lugar), voltar, { escopo.launch { servicos.mapas.consultar(obrigar = true) } }, { servicos.downloads.pedir(it); avisos() },
        AcoesBiblioteca(pausar = servicos.downloads::pausar, continuar = servicos.downloads::continuar, desistir = { servicos.escopo.launch { servicos.downloads.cancelar(it) } }, mudarSoWifi = servicos.downloads::mudarSoWifi),
    )
}

/** As curvas por escrito, para ler antes de sair, mandar a alguém ou copiar em papel. */
@Composable
private fun UsarCaminhoEscrito(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val viagem by contexto.servicos.navegador.viagem.collectAsStateWithLifecycle()
    val imprimir = lembrarImprimir()
    TelaCaminhoEscrito(viagem, voltar, imprimir?.let { { titulo, resumo, linhas -> it { passos(titulo, resumo, linhas) } } }) { contexto.enviarTexto(it) }
}

@Composable
private fun UsarMeusLugares(voltar: () -> Unit, abrirMapa: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val mesa = servicos.mesaDoMapa
    val marcadores by remember { servicos.pessoais.observar(Tipo.MARCADOR) }.collectAsStateWithLifecycle(emptyList())
    val trilhas by remember { servicos.pessoais.observar(Tipo.TRILHA) }.collectAsStateWithLifecycle(emptyList())
    val riscos by remember { servicos.pessoais.observar(Tipo.RISCO) }.collectAsStateWithLifecycle(emptyList())
    val gravando by servicos.gravador.emCurso.collectAsStateWithLifecycle()
    val (local, pedirLocal) = lembrarLocal()
    val pedirAvisos = lembrarPedidoDeAvisos()
    val escopo = rememberCoroutineScope()
    val textos = LocalResources.current
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { aviso = null; escopo.launch { aviso = servicos.trazerGpx(uri, contexto) } }
    }
    TelaMeusLugares(
        marcadores, trilhas, riscos.size, gravando != null, aviso,
        AcoesMeusLugares(
            voltar = voltar,
            abrirMarcador = { mesa.mostrar(it.valor.comoLugar()); abrirMapa() },
            abrirTrilha = { mesa.mostrar(Trilha.abrir(it.valor.pontos)); abrirMapa() },
            voltarPelaTrilha = { guardada -> Trilha.abrir(guardada.valor.pontos).comoRota()?.let { servicos.navegador.seguirTrilha(it, guardada.valor.nome); mesa.escolhido.value = null; abrirMapa() } },
            renomear = { guardada, nome -> servicos.escopo.launch { servicos.pessoais.gravar(Tipo.TRILHA, guardada.valor.copy(nome = nome), guardada.id) } },
            apagar = { id -> mesa.trilha.value = null; servicos.escopo.launch { servicos.pessoais.apagar(id) } },
            gravar = { if (local.permitida && local.ligada) { pedirAvisos(); servicos.gravador.comecar(); abrirMapa() } else pedirLocal() },
            exportar = { escopo.launch { aviso = textos.getString(R.string.gpx_guardado, servicos.exportarGpx(marcadores, trilhas.map { it.valor.nome to Trilha.abrir(it.valor.pontos) })) } },
            importar = { escolher.launch(arrayOf("*/*")) },
            apagarDesenhos = { servicos.escopo.launch { riscos.forEach { servicos.pessoais.apagar(it.id) } } },
        ),
    )
}

/** Fica em exportados/, que não entra no índice: o Farol e o Passar adiante não têm como entregar. */
private suspend fun Servicos.exportarGpx(marcadores: List<Guardado<Marcador>>, trilhas: List<Pair<String, Trilha>>): String = withContext(Dispatchers.IO) {
    val caminho = "exportados/lugares-${SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(Date())}.gpx"
    val texto = Gpx(marcadores.map { PontoMarcado(it.valor.nome, it.valor.lugar(), it.valor.nota) }, trilhas).paraTexto()
    armazenamento.pasta().arquivos.gravarTexto(caminho, texto)
    caminho
}

private suspend fun Servicos.trazerGpx(uri: Uri, contexto: Context): String = withContext(Dispatchers.IO) {
    try {
        val gpx = contexto.contentResolver.openInputStream(uri)?.use { Gpx.ler(it.buffered()) } ?: throw IOException("Arquivo não abriu")
        val ja = pessoais.observar(Tipo.MARCADOR).map { lista -> lista.map { it.valor.lugar() }.toSet() }.first()
        val novos = gpx.pontos.filter { it.lugar !in ja }
        novos.forEach { pessoais.gravar(Tipo.MARCADOR, Marcador(it.nome.ifBlank { it.lugar.decimal() }, it.lugar.latitude, it.lugar.longitude, it.nota)) }
        gpx.trilhas.forEach { (nome, trilha) -> pessoais.gravar(Tipo.TRILHA, trilha.guardada(nome.ifBlank { "GPX" }, trilha.partes.flatten().firstOrNull()?.quando ?: 0)) }
        contexto.getString(R.string.gpx_trazido, novos.size, gpx.trilhas.size)
    } catch (erro: IOException) {
        Log.i("BornalMapa", "GPX recusado", erro)
        contexto.getString(R.string.gpx_ruim)
    } catch (erro: SecurityException) {
        Log.i("BornalMapa", "GPX sem acesso", erro)
        contexto.getString(R.string.gpx_ruim)
    }
}

private const val MAXIMO_NA_TELA = 400
private const val ESPERA_DOS_CARTOES = 3_000L
