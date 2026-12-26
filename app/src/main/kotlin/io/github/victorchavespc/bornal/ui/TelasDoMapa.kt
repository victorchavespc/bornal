package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
fun TelaPerto(dados: DadosPerto, acoes: AcoesPerto) = TelaLista(titulo = stringResource(if (dados.soro) R.string.soro_titulo else R.string.perto_titulo), aoVoltar = acoes.voltar) {
    if (dados.semMapa) {
        item {
            NaLargura {
                Vazio(R.drawable.gravura_orientacao, stringResource(if (dados.soro) R.string.soro_sem_mapa else R.string.mapa_vazio)) { BotaoCheio(stringResource(R.string.mapa_baixar), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar) }
            }
        }
        return@TelaLista
    }
    if (dados.soro) item {
        NaLargura {
            Cartao(tom = Tom.ERRO) { Text(stringResource(R.string.soro_ligue_antes), style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
            FichasQueCorrem {
                Ficha(stringResource(R.string.soro_todos), dados.tipoDeSoro == null) { acoes.escolherSoro(null) }
                TipoDeSoro.entries.forEach { tipo -> Ficha(stringResource(tipo.titulo).replaceFirstChar { it.uppercase() }, dados.tipoDeSoro == tipo) { acoes.escolherSoro(tipo) } }
            }
        }
    }
    item { NaLargura { DeOnde(dados, acoes) } }
    val lugares = dados.lugares
    when {
        dados.partida == null && !dados.soro -> Unit
        lugares == null -> item { Costurando(Modifier.padding(16.dp)) }
        lugares.isEmpty() -> item { NaLargura { Text(stringResource(R.string.perto_nada)) } }
        else -> items(lugares, contentType = { "lugar" }) { lugar -> NaLargura { CartaoPerto(lugar, dados.partida?.lugar, acoes) } }
    }
    if (dados.soro && dados.dados != null) item {
        NaLargura {
            Cartao(stringResource(R.string.guia_fontes)) {
                Text(stringResource(R.string.soro_fonte, dados.dados.listaDoSoro.split("-").reversed().joinToString("/")))
                Text(dados.dados.enderecoDaLista, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CartaoPerto(lugar: LugarNoMapa, de: Lugar?, acoes: AcoesPerto) = Cartao {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Selo(if (lugar.soro != null) R.drawable.ic_soro else lugar.tipo.icone, lugar.tipo.papel)
        Text(lugar.nome.ifEmpty { stringResource(lugar.tipo.nome) }, Modifier.padding(start = 14.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
    DadosDoLugar(lugar, de)
    LadoALado(
        if (lugar.telefone.isBlank()) null else ({ BotaoCheio(stringResource(R.string.lugar_ligar), icone = R.drawable.ic_ligar) { acoes.ligar(lugar.telefone) } }),
        { if (lugar.telefone.isBlank()) BotaoCheio(stringResource(R.string.lugar_ir), icone = R.drawable.ic_rota) { acoes.ir(lugar) } else BotaoContorno(stringResource(R.string.lugar_ir), icone = R.drawable.ic_rota) { acoes.ir(lugar) } },
    )
    PeDoCartao { BotaoLeve(stringResource(R.string.lugar_ver), icone = R.drawable.ic_mapa) { acoes.verNoMapa(lugar) } }
}

@Composable
private fun DeOnde(dados: DadosPerto, acoes: AcoesPerto) {
    var cidade by rememberSaveable { mutableStateOf("") }
    var trocando by rememberSaveable { mutableStateOf(false) }
    val partida = dados.partida
    if (partida != null && !trocando) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_posicao), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.secondary)
            Text(if (partida.nome == null) stringResource(R.string.perto_de_voce) else stringResource(R.string.perto_de, partida.nome), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
            BotaoLeve(stringResource(R.string.perto_trocar)) { trocando = true }
        }
        return
    }
    Cartao(stringResource(R.string.perto_onde)) {
        if (dados.procurandoGps) Trabalhando(stringResource(R.string.gps_procurando))
        else BotaoCheio(stringResource(R.string.perto_gps), icone = R.drawable.ic_posicao) { trocando = false; acoes.usarGps() }
        Campo(cidade, { cidade = it; acoes.digitarCidade(it) }, rotulo = stringResource(R.string.perto_cidade), teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        if (cidade.isNotBlank()) dados.cidades.forEach { achada -> Ligacao(listOf(achada.nome, achada.cidade).filter { it.isNotBlank() }.distinct().joinToString(", ")) { trocando = false; cidade = ""; acoes.escolherCidade(achada) } }
    }
}

/** [onde]: a posição, se a pessoa já deu a permissão. Serve só para pôr o estado dela no alto. */
data class DadosBaixarMapas(val lista: EstadoDaLista, val naPasta: List<ItemIndice>, val fila: List<Baixa>, val soWifi: Boolean, val onde: Lugar? = null)

/** Os que a pessoa já tem vêm abertos; depois os de perto dela e, por fim, os outros, que abrem com um toque. */
@Composable
fun TelaBaixarMapas(dados: DadosBaixarMapas, aoVoltar: () -> Unit, aoTentar: () -> Unit, aoBaixar: (List<Pacote>) -> Unit, baixas: AcoesBiblioteca) {
    var abertos by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val mapas = dados.fila.filter { it.pacote.parte.isNotEmpty() }
    val baixando = dados.fila.any { it.situacao == Situacao.BAIXANDO }
    TelaLista(titulo = stringResource(R.string.baixar_mapas_titulo), aoVoltar = aoVoltar, entre = 0.dp) {
        items(mapas, key = { "baixa ${it.pacote.id}" }, contentType = { "baixa" }) { NaLargura(Modifier.padding(bottom = 12.dp).animateItem()) { CartaoDeBaixa(it, baixando, dados.soWifi, baixas) } }
        when (val estado = dados.lista) {
            EstadoDaLista.Lendo -> item { Costurando(Modifier.padding(16.dp)) }
            EstadoDaLista.SemInternet -> item { NaLargura(Modifier.padding(bottom = 12.dp)) { Cartao { Text(stringResource(R.string.baixar_mapas_sem_internet)); BotaoContorno(stringResource(R.string.catalogo_tentar), aoTocar = aoTentar) } } }
            is EstadoDaLista.Pronta -> {
                val lista = estado.lista
                val meus = lista.estados.filter { e -> lista.estados.size == 1 || lista.de(e, ListaDeMapas.BASE).any { p -> dados.naPasta.any { it.pacote == p.id } || dados.fila.any { it.pacote.id == p.id } } }
                val perto = dados.onde?.let(lista::perto).orEmpty() - meus.toSet()
                items(meus, key = { it.sigla }, contentType = { "aberto" }) { NaLargura(Modifier.padding(bottom = 12.dp)) { EstadoParaBaixar(it, lista, dados, aoBaixar) } }
                for ((titulo, estados) in listOf(R.string.baixar_mapas_perto to perto, (if (meus.isEmpty() && perto.isEmpty()) R.string.baixar_mapas_estados else R.string.baixar_mapas_outros) to lista.estados - meus.toSet() - perto.toSet())) {
                    if (estados.isEmpty()) continue
                    item(contentType = "parte") { NaLargura(Modifier.padding(bottom = 10.dp)) { Parte(stringResource(titulo)) } }
                    itemsIndexed(estados, key = { _, e -> e.sigla }, contentType = { _, e -> if (e.sigla in abertos) "aberto" else "fechado" }) { i, e ->
                        NaLargura(Modifier.padding(bottom = 3.dp).animateItem()) {
                            if (e.sigla in abertos) Column(Modifier.padding(vertical = 6.dp)) { EstadoParaBaixar(e, lista, dados, aoBaixar) }
                            else {
                                val solto = { j: Int -> estados.getOrNull(j)?.let { it.sigla in abertos } ?: true }
                                Linha(e.nome, LocalContext.current.tamanhoLegivel(lista.essencial(e).sumOf { it.tamanho }), forma = formaEntre(solto(i - 1), solto(i + 1))) { abertos = abertos + e.sigla }
                            }
                        }
                    }
                }
            }
        }
        item { NaLargura(Modifier.padding(top = 12.dp)) { Grupo { Chave(stringResource(R.string.so_wifi), stringResource(R.string.so_wifi_texto), dados.soWifi, baixas.mudarSoWifi) } } }
        item { NaLargura(Modifier.padding(top = 12.dp)) { Miudo(stringResource(R.string.baixar_mapas_origem)) } }
    }
}

/** Tudo de um estado num cartão só: o botão que leva o essencial e, embaixo, cada parte com a situação dela. */
@Composable
private fun EstadoParaBaixar(estado: EstadoNoMapa, lista: ListaDeMapas, dados: DadosBaixarMapas, aoBaixar: (List<Pacote>) -> Unit) {
    fun falta(pacotes: List<Pacote>) = pacotes.filter { p -> dados.naPasta.none { it.pacote == p.id && it.versao >= p.versao } && dados.fila.none { it.pacote.id == p.id } }
    val falta = falta(lista.essencial(estado))
    val nada = lista.de(estado, ListaDeMapas.BASE).none { p -> dados.naPasta.any { it.pacote == p.id } }
    Cartao(estado.nome) {
        if (falta.isNotEmpty() && nada) BotaoCheio(stringResource(R.string.baixar_mapas_tudo, LocalContext.current.tamanhoLegivel(falta.sumOf { it.tamanho })), icone = R.drawable.ic_baixar) { aoBaixar(falta) }
        ParteDoMapa(stringResource(R.string.baixar_mapas_ruas), stringResource(R.string.baixar_mapas_ruas_texto), R.drawable.ic_mapa, lista.de(estado, ListaDeMapas.BASE), ::falta, dados, aoBaixar)
        ParteDoMapa(stringResource(R.string.baixar_mapas_rotas), stringResource(R.string.baixar_mapas_rotas_texto), R.drawable.ic_rota, lista.de(estado, ListaDeMapas.ROTAS), ::falta, dados, aoBaixar)
        lista.de(estado, ListaDeMapas.SATELITE).forEach { ParteDoMapa(it.nome, stringResource(R.string.baixar_mapas_satelite_texto), R.drawable.ic_satelite, listOf(it), ::falta, dados, aoBaixar) }
    }
}

@Composable
private fun ParteDoMapa(titulo: String, texto: String, @DrawableRes icone: Int, pacotes: List<Pacote>, falta: (List<Pacote>) -> List<Pacote>, dados: DadosBaixarMapas, aoBaixar: (List<Pacote>) -> Unit) {
    if (pacotes.isEmpty()) return
    val contexto = LocalContext.current
    val faltam = falta(pacotes)
    val tem = pacotes.any { p -> dados.naPasta.any { it.pacote == p.id } }
    val naFila = pacotes.any { p -> dados.fila.any { it.pacote.id == p.id } }
    Row(Modifier.padding(top = 6.dp)) {
        Selo(icone, Papel.RUMO)
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                faltam.isNotEmpty() -> BotaoContorno(stringResource(if (tem) R.string.baixar_mapas_atualizar else R.string.baixar_mapas_botao, contexto.tamanhoLegivel(faltam.sumOf { it.tamanho }))) { aoBaixar(faltam) }
                naFila -> Text(stringResource(R.string.baixar_mapas_na_fila), style = MaterialTheme.typography.titleSmall)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_pronto), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.baixar_mapas_pronto, pacotes.maxOf { it.versao }.mesEAno()), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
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
    Tela(
        titulo = stringResource(R.string.meus_titulo), aoVoltar = acoes.voltar,
        rodape = if (gravando) null else ({ BotaoCheio(stringResource(R.string.trilha_gravar), icone = R.drawable.ic_gravar, aoTocar = acoes.gravar) }),
        novidade = aviso,
    ) {
        if (aviso != null) Resultado(aviso, Tom.AVISO)
        if (marcadores.isEmpty() && trilhas.isEmpty()) Vazio(R.drawable.gravura_orientacao, stringResource(R.string.meus_sem_marcadores) + " " + stringResource(R.string.meus_sem_trilhas))
        if (marcadores.isNotEmpty()) {
            Parte(stringResource(R.string.meus_marcadores))
            Grupo { marcadores.sortedBy { it.valor.nome.lowercase() }.forEach { Linha(it.valor.nome, it.valor.nota.ifBlank { null }, R.drawable.ic_marcador, Papel.RUMO) { acoes.abrirMarcador(it) } } }
        }
        if (trilhas.isNotEmpty()) Parte(stringResource(R.string.meus_trilhas))
        trilhas.sortedByDescending { it.valor.comecou }.forEach { guardada ->
            val t = guardada.valor
            Cartao(t.nome) {
                Text(stringResource(R.string.trilha_andado, distanciaLegivel(t.metros), duracaoLegivel(t.milissegundos / 1000f)) + if (t.subida >= 10) ", " + stringResource(R.string.rota_subida, t.subida.toInt()) else "")
                BotaoCheio(stringResource(R.string.trilha_voltar), icone = R.drawable.ic_retorno) { acoes.voltarPelaTrilha(guardada) }
                PeDoCartao {
                    BotaoLeve(stringResource(R.string.lugar_ver)) { acoes.abrirTrilha(guardada) }
                    BotaoLeve(stringResource(R.string.trilha_renomear)) { renomeando = guardada.id }
                    BotaoLeve(stringResource(R.string.notas_apagar), perigo = true) { apagando = guardada.id }
                }
            }
        }
        if (desenhos > 0) {
            Parte(stringResource(R.string.meus_desenhos))
            Text(pluralStringResource(R.plurals.desenhos_quantos, desenhos, desenhos))
            BotaoContorno(stringResource(R.string.desenho_apagar_tudo), perigo = true) { apagando = "" }
        }
        Parte(stringResource(R.string.gpx_titulo))
        Text(stringResource(R.string.gpx_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (marcadores.isNotEmpty() || trilhas.isNotEmpty()) BotaoContorno(stringResource(R.string.gpx_exportar), aoTocar = acoes.exportar)
        BotaoContorno(stringResource(R.string.gpx_importar), aoTocar = acoes.importar)
    }
    trilhas.firstOrNull { it.id == renomeando }?.let { trilha ->
        PedirNome(stringResource(R.string.trilha_renomear), trilha.valor.nome, aoFechar = { renomeando = null }) { nome, _ -> renomeando = null; acoes.renomear(trilha, nome) }
    }
    apagando?.let { id ->
        Confirmar(stringResource(if (id.isEmpty()) R.string.desenho_apagar_pergunta else R.string.trilha_apagar_pergunta), stringResource(R.string.notas_apagar), { apagando = null }) { apagando = null; if (id.isEmpty()) acoes.apagarDesenhos() else acoes.apagar(id) }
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
                Campo(nome, { nome = it }, rotulo = stringResource(R.string.marcador_nome), teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), naPergunta = true)
                if (notaAtual != null) Campo(nota, { nota = it }, rotulo = stringResource(R.string.marcador_nota), linhas = 1..4, teclas = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), naPergunta = true)
                if (aoApagar != null) BotaoLeve(stringResource(R.string.marcador_apagar), perigo = true, icone = R.drawable.ic_apagar, aoTocar = aoApagar)
            }
        },
        confirmButton = { BotaoLeve(stringResource(R.string.notas_salvar), habilitado = nome.isNotBlank()) { aoGuardar(nome.trim(), nota.trim()) } },
        dismissButton = { BotaoLeve(stringResource(R.string.cancelar), aoTocar = aoFechar) },
    )
}
