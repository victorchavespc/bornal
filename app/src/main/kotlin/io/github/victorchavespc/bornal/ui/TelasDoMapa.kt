package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Marcador
import io.github.victorchavespc.bornal.dados.TrilhaGuardada
import io.github.victorchavespc.bornal.mapa.DadosDosLugares
import io.github.victorchavespc.bornal.mapa.EstadoDaLista
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.TipoDeSoro
import io.github.victorchavespc.bornal.nucleo.EstadoNoMapa
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ListaDeMapas
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.distanciaLegivel
import io.github.victorchavespc.bornal.nucleo.duracaoLegivel

/** De onde se medem as distâncias: do GPS ou de uma cidade que a pessoa escolheu. */
data class Partida(val lugar: Lugar, val nome: String?)

data class DadosPerto(
    val soro: Boolean, val tipoDeSoro: TipoDeSoro? = null, val tipos: Set<TipoDeLugar> = emptySet(),
    val lugares: List<LugarNoMapa>? = null, val partida: Partida? = null, val procurandoGps: Boolean = false, val semMapa: Boolean = false, val dados: DadosDosLugares? = null,
    val cidades: List<LugarNoMapa> = emptyList(),
)

class AcoesPerto(
    val voltar: () -> Unit = {}, val escolherSoro: (TipoDeSoro?) -> Unit = {}, val usarGps: () -> Unit = {}, val digitarCidade: (String) -> Unit = {}, val escolherCidade: (LugarNoMapa) -> Unit = {},
    val ligar: (String) -> Unit = {}, val verNoMapa: (LugarNoMapa) -> Unit = {}, val ir: (LugarNoMapa) -> Unit = {}, val baixar: () -> Unit = {},
)

/** Lista dos mais perto, que funciona mesmo sem abrir o mapa. */
@Composable
fun TelaPerto(dados: DadosPerto, acoes: AcoesPerto) = Tela(titulo = stringResource(if (dados.soro) R.string.soro_titulo else R.string.perto_titulo), aoVoltar = acoes.voltar) {
    if (dados.semMapa) {
        Cartao(stringResource(R.string.mapa_vazio_titulo), Tom.AVISO) {
            Text(stringResource(if (dados.soro) R.string.soro_sem_mapa else R.string.mapa_vazio))
            BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
        }
        return@Tela
    }
    if (dados.soro) {
        Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.soro_ligue_antes), fontWeight = FontWeight.SemiBold) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(dados.tipoDeSoro == null, { acoes.escolherSoro(null) }, { Text(stringResource(R.string.soro_todos)) })
            TipoDeSoro.entries.forEach { tipo -> FilterChip(dados.tipoDeSoro == tipo, { acoes.escolherSoro(tipo) }, { Text(stringResource(tipo.titulo).replaceFirstChar { it.uppercase() }) }) }
        }
    }
    DeOnde(dados, acoes)
    when {
        dados.partida == null && !dados.soro -> Unit
        dados.lugares == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(28.dp))
        dados.lugares.isEmpty() -> Text(stringResource(R.string.perto_nada))
        else -> dados.lugares.forEach { lugar ->
            Cartao(lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) }) {
                DadosDoLugar(lugar, dados.partida?.lugar)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lugar.telefone.isNotBlank()) Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.lugar_ligar), icone = R.drawable.ic_ligar) { acoes.ligar(lugar.telefone) } }
                    Box(Modifier.weight(1f)) { BotaoCheio(stringResource(R.string.lugar_ir), icone = R.drawable.ic_rota) { acoes.ir(lugar) } }
                }
                TextButton(onClick = { acoes.verNoMapa(lugar) }) { Text(stringResource(R.string.lugar_ver)) }
            }
        }
    }
    if (dados.soro && dados.dados != null) Cartao(stringResource(R.string.guia_fontes)) {
        Text(stringResource(R.string.soro_fonte, dados.dados.listaDoSoro.split("-").reversed().joinToString("/")))
        Text(dados.dados.enderecoDaLista, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DeOnde(dados: DadosPerto, acoes: AcoesPerto) {
    var cidade by rememberSaveable { mutableStateOf("") }
    var trocando by rememberSaveable { mutableStateOf(false) }
    val partida = dados.partida
    if (partida != null && !trocando) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (partida.nome == null) stringResource(R.string.perto_de_voce) else stringResource(R.string.perto_de, partida.nome), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { trocando = true }) { Text(stringResource(R.string.perto_trocar)) }
        }
        return
    }
    Cartao(stringResource(R.string.perto_onde)) {
        if (dados.procurandoGps) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp)); Text(stringResource(R.string.gps_procurando), Modifier.padding(start = 12.dp)) }
        else BotaoCheio(stringResource(R.string.perto_gps), icone = R.drawable.ic_posicao) { trocando = false; acoes.usarGps() }
        OutlinedTextField(
            cidade, { cidade = it; acoes.digitarCidade(it) }, label = { Text(stringResource(R.string.perto_cidade)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        if (cidade.isNotBlank()) dados.cidades.forEach { achada -> TextButton(onClick = { trocando = false; cidade = ""; acoes.escolherCidade(achada) }) { Text(listOf(achada.nome, achada.cidade).filter { it.isNotBlank() }.distinct().joinToString(", ")) } }
    }
}

/** [onde]: a posição, se a pessoa já deu a permissão. Serve só para pôr o estado dela no alto. */
data class DadosBaixarMapas(val lista: EstadoDaLista, val naPasta: List<ItemIndice>, val fila: List<Baixa>, val soWifi: Boolean, val onde: Lugar? = null)

@Composable
fun TelaBaixarMapas(dados: DadosBaixarMapas, aoVoltar: () -> Unit, aoTentar: () -> Unit, aoBaixar: (List<Pacote>) -> Unit, baixas: AcoesBiblioteca) = Tela(titulo = stringResource(R.string.baixar_mapas_titulo), aoVoltar = aoVoltar) {
    val mapas = dados.fila.filter { it.pacote.parte.isNotEmpty() }
    val baixando = dados.fila.any { it.situacao == Situacao.BAIXANDO }
    mapas.forEach { CartaoDeBaixa(it, baixando, dados.soWifi, baixas) }
    when (val lista = dados.lista) {
        EstadoDaLista.Lendo -> CircularProgressIndicator(Modifier.padding(16.dp).size(28.dp))
        EstadoDaLista.SemInternet -> Cartao { Text(stringResource(R.string.baixar_mapas_sem_internet)); BotaoContorno(stringResource(R.string.catalogo_tentar), aoTocar = aoTentar) }
        is EstadoDaLista.Pronta -> EstadosParaBaixar(lista.lista, dados, aoBaixar)
    }
    Text(stringResource(R.string.baixar_mapas_origem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Cartao { Chave(stringResource(R.string.so_wifi), stringResource(R.string.so_wifi_texto), dados.soWifi, baixas.mudarSoWifi) }
}

/** Os que a pessoa já tem vêm abertos; depois os de perto dela e, por fim, os outros, que abrem com um toque. */
@Composable
private fun EstadosParaBaixar(lista: ListaDeMapas, dados: DadosBaixarMapas, aoBaixar: (List<Pacote>) -> Unit) {
    var abertos by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val meus = lista.estados.filter { e -> lista.estados.size == 1 || lista.de(e, ListaDeMapas.BASE).any { p -> dados.naPasta.any { it.pacote == p.id } || dados.fila.any { it.pacote.id == p.id } } }
    val perto = dados.onde?.let(lista::perto).orEmpty() - meus.toSet()
    val contexto = LocalContext.current
    meus.forEach { EstadoParaBaixar(it, lista, dados, aoBaixar) }
    for ((titulo, estados) in listOf(R.string.baixar_mapas_perto to perto, (if (meus.isEmpty() && perto.isEmpty()) R.string.baixar_mapas_estados else R.string.baixar_mapas_outros) to lista.estados - meus.toSet() - perto.toSet())) {
        if (estados.isEmpty()) continue
        Parte(stringResource(titulo))
        estados.forEach { estado ->
            if (estado.sigla in abertos) EstadoParaBaixar(estado, lista, dados, aoBaixar)
            else Linha(estado.nome, contexto.tamanhoLegivel(lista.essencial(estado).sumOf { it.tamanho })) { abertos = abertos + estado.sigla }
        }
    }
}

@Composable
private fun EstadoParaBaixar(estado: EstadoNoMapa, lista: ListaDeMapas, dados: DadosBaixarMapas, aoBaixar: (List<Pacote>) -> Unit) {
    fun falta(pacotes: List<Pacote>) = pacotes.filter { p -> dados.naPasta.none { it.pacote == p.id && it.versao >= p.versao } && dados.fila.none { it.pacote.id == p.id } }
    val essencial = lista.essencial(estado)
    Parte(estado.nome)
    val falta = falta(essencial)
    if (falta.isNotEmpty() && lista.de(estado, ListaDeMapas.BASE).none { p -> dados.naPasta.any { it.pacote == p.id } }) BotaoCheio(stringResource(R.string.baixar_mapas_tudo, LocalContext.current.tamanhoLegivel(falta.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { aoBaixar(falta) }
    LinhaDePacote(stringResource(R.string.baixar_mapas_ruas), stringResource(R.string.baixar_mapas_ruas_texto), lista.de(estado, ListaDeMapas.BASE), ::falta, dados, aoBaixar)
    LinhaDePacote(stringResource(R.string.baixar_mapas_rotas), stringResource(R.string.baixar_mapas_rotas_texto), lista.de(estado, ListaDeMapas.ROTAS), ::falta, dados, aoBaixar)
    lista.de(estado, ListaDeMapas.SATELITE).forEach { LinhaDePacote(it.nome, stringResource(R.string.baixar_mapas_satelite_texto), listOf(it), ::falta, dados, aoBaixar) }
}

@Composable
private fun LinhaDePacote(titulo: String, texto: String, pacotes: List<Pacote>, falta: (List<Pacote>) -> List<Pacote>, dados: DadosBaixarMapas, aoBaixar: (List<Pacote>) -> Unit) {
    if (pacotes.isEmpty()) return
    val contexto = LocalContext.current
    val faltam = falta(pacotes)
    val tem = pacotes.any { p -> dados.naPasta.any { it.pacote == p.id } }
    val naFila = pacotes.any { p -> dados.fila.any { it.pacote.id == p.id } }
    Cartao(titulo) {
        Text(texto)
        val versao = pacotes.maxOf { it.versao }.mesEAno()
        when {
            faltam.isNotEmpty() -> BotaoContorno(stringResource(if (tem) R.string.baixar_mapas_atualizar else R.string.baixar_mapas_botao, contexto.tamanhoLegivel(faltam.sumOf { it.tamanho }))) { aoBaixar(faltam) }
            naFila -> Text(stringResource(R.string.baixar_mapas_na_fila))
            else -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(painterResource(R.drawable.ic_pronto), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary); Text(stringResource(R.string.baixar_mapas_pronto, versao), Modifier.padding(start = 8.dp)) }
        }
    }
}

class AcoesMeusLugares(
    val voltar: () -> Unit = {}, val abrirMarcador: (Guardado<Marcador>) -> Unit = {}, val abrirTrilha: (Guardado<TrilhaGuardada>) -> Unit = {}, val voltarPelaTrilha: (Guardado<TrilhaGuardada>) -> Unit = {},
    val renomear: (Guardado<TrilhaGuardada>, String) -> Unit = { _, _ -> }, val apagar: (String) -> Unit = {}, val gravar: () -> Unit = {}, val exportar: () -> Unit = {}, val importar: () -> Unit = {}, val apagarDesenhos: () -> Unit = {},
)

@Composable
fun TelaMeusLugares(marcadores: List<Guardado<Marcador>>, trilhas: List<Guardado<TrilhaGuardada>>, desenhos: Int, gravando: Boolean, aviso: String?, acoes: AcoesMeusLugares) {
    var renomeando by rememberSaveable { mutableStateOf<String?>(null) }
    var apagando by rememberSaveable { mutableStateOf<String?>(null) }
    Tela(titulo = stringResource(R.string.meus_titulo), aoVoltar = acoes.voltar) {
        if (aviso != null) Cartao(tom = Tom.AVISO) { Text(aviso) }
        if (!gravando) BotaoCheio(stringResource(R.string.trilha_gravar), icone = R.drawable.ic_gravar, aoTocar = acoes.gravar)
        Parte(stringResource(R.string.meus_marcadores))
        if (marcadores.isEmpty()) Text(stringResource(R.string.meus_sem_marcadores), color = MaterialTheme.colorScheme.onSurfaceVariant)
        marcadores.sortedBy { it.valor.nome.lowercase() }.forEach { Linha(it.valor.nome, it.valor.nota.ifBlank { null }, R.drawable.ic_marcador) { acoes.abrirMarcador(it) } }
        Parte(stringResource(R.string.meus_trilhas))
        if (trilhas.isEmpty()) Text(stringResource(R.string.meus_sem_trilhas), color = MaterialTheme.colorScheme.onSurfaceVariant)
        trilhas.sortedByDescending { it.valor.comecou }.forEach { guardada ->
            val t = guardada.valor
            Cartao(t.nome) {
                Text(stringResource(R.string.trilha_andado, distanciaLegivel(t.metros), duracaoLegivel(t.milissegundos / 1000f)) + if (t.subida >= 10) ", " + stringResource(R.string.rota_subida, t.subida.toInt()) else "")
                BotaoCheio(stringResource(R.string.trilha_voltar)) { acoes.voltarPelaTrilha(guardada) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { acoes.abrirTrilha(guardada) }) { Text(stringResource(R.string.lugar_ver)) }
                    TextButton(onClick = { renomeando = guardada.id }) { Text(stringResource(R.string.trilha_renomear)) }
                    TextButton(onClick = { apagando = guardada.id }) { Text(stringResource(R.string.notas_apagar)) }
                }
            }
        }
        if (desenhos > 0) {
            Parte(stringResource(R.string.meus_desenhos))
            Text(pluralStringResource(R.plurals.desenhos_quantos, desenhos, desenhos))
            BotaoContorno(stringResource(R.string.desenho_apagar_tudo), perigo = true) { apagando = "" }
        }
        Parte(stringResource(R.string.gpx_titulo))
        Text(stringResource(R.string.gpx_texto))
        if (marcadores.isNotEmpty() || trilhas.isNotEmpty()) BotaoContorno(stringResource(R.string.gpx_exportar), aoTocar = acoes.exportar)
        BotaoContorno(stringResource(R.string.gpx_importar), aoTocar = acoes.importar)
    }
    trilhas.firstOrNull { it.id == renomeando }?.let { trilha ->
        PedirNome(stringResource(R.string.trilha_renomear), trilha.valor.nome, aoFechar = { renomeando = null }) { nome, _ -> renomeando = null; acoes.renomear(trilha, nome) }
    }
    apagando?.let { id ->
        AlertDialog(
            onDismissRequest = { apagando = null }, text = { Text(stringResource(if (id.isEmpty()) R.string.desenho_apagar_pergunta else R.string.trilha_apagar_pergunta)) },
            confirmButton = { TextButton(onClick = { apagando = null; if (id.isEmpty()) acoes.apagarDesenhos() else acoes.apagar(id) }) { Text(stringResource(R.string.notas_apagar)) } },
            dismissButton = { TextButton(onClick = { apagando = null }) { Text(stringResource(R.string.cancelar)) } },
        )
    }
}

/** Nome e, se couber, anotação. Com [aoApagar], mostra também o botão de apagar. */
@Composable
fun PedirNome(titulo: String, nomeAtual: String, notaAtual: String? = null, aoFechar: () -> Unit, aoApagar: (() -> Unit)? = null, aoGuardar: (String, String) -> Unit) {
    var nome by rememberSaveable { mutableStateOf(nomeAtual) }
    var nota by rememberSaveable { mutableStateOf(notaAtual.orEmpty()) }
    AlertDialog(
        onDismissRequest = aoFechar, title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nome, { nome = it }, label = { Text(stringResource(R.string.marcador_nome)) }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                if (notaAtual != null) OutlinedTextField(nota, { nota = it }, label = { Text(stringResource(R.string.marcador_nota)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                if (aoApagar != null) TextButton(onClick = aoApagar) { Text(stringResource(R.string.marcador_apagar), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { aoGuardar(nome.trim(), nota.trim()) }, enabled = nome.isNotBlank()) { Text(stringResource(R.string.notas_salvar)) } },
        dismissButton = { TextButton(onClick = aoFechar) { Text(stringResource(R.string.cancelar)) } },
    )
}
