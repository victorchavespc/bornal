package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Guardando
import io.github.victorchavespc.bornal.nucleo.Faxina
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mudanca
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.UltimaLimpeza
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

data class NoDisco(val disco: Disco, val itens: List<ItemIndice>)

data class DadosEspaco(val usado: Long, val livre: Long, val itens: List<ItemIndice>, val discos: List<NoDisco> = emptyList(), val copiando: Guardando? = null,
    /** Por caminho: o que funciona, mas talvez não faça falta. */
    val parados: Map<String, Faxina.Parado> = emptyMap(), val limpeza: UltimaLimpeza? = null,
)

/** Ver o que ocupa espaço, apagar, e mover pacotes entre o celular e um disco USB-C. */
@Composable
fun TelaEspaco(dados: DadosEspaco, aoVoltar: () -> Unit, aoApagar: (ItemIndice) -> Unit, aoLevar: (ItemIndice, Disco) -> Unit, aoTrazer: (ItemIndice, Disco) -> Unit, aoParar: () -> Unit) {
    val contexto = LocalContext.current
    var apagando by remember { mutableStateOf<ItemIndice?>(null) }
    val livre = dados.copiando?.parte == null
    TelaLista(titulo = stringResource(R.string.espaco_titulo), aoVoltar = aoVoltar, entre = 3.dp) {
        item {
            NaLargura {
                Cartao(stringResource(R.string.espaco_resumo, contexto.tamanhoLegivel(dados.usado), contexto.tamanhoLegivel(dados.livre))) {
                    if (dados.itens.isEmpty()) Text(stringResource(R.string.espaco_vazio)) else Ocupado(dados.itens.groupBy { it.tipo }.mapValues { (_, itens) -> itens.sumOf { it.tamanho } })
                    Miudo(stringResource(R.string.espaco_limpeza), R.drawable.ic_certo, Modifier.padding(top = 14.dp))
                    dados.limpeza?.let { Miudo(stringResource(R.string.espaco_limpeza_ultima, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it.em)), contexto.tamanhoLegivel(it.liberado)), R.drawable.ic_historico, Modifier.padding(top = 8.dp)) }
                }
            }
        }
        dados.itens.groupBy { it.tipo }.toSortedMap().forEach { (tipo, itens) ->
            parte(tipo.nome())
            itemsIndexed(itens.sortedByDescending { it.tamanho }, key = { _, item -> item.caminho }, contentType = { _, _ -> "item" }) { i, item ->
                NaLargura(Modifier.animateItem()) {
                    ItemGuardado(item, formaNaLista(i, itens.size), dados.copiando, aoParar, dados.parados[item.caminho]) {
                        if (livre) {
                            dados.discos.forEach { (disco) -> BotaoLeve(stringResource(R.string.espaco_mover), icone = R.drawable.ic_usb) { aoLevar(item, disco) } }
                            BotaoLeve(stringResource(R.string.espaco_apagar), perigo = true, icone = R.drawable.ic_apagar) { apagando = item }
                        }
                    }
                }
            }
        }
        if (dados.discos.isEmpty()) item { NaLargura(Modifier.padding(top = 14.dp)) { Miudo(stringResource(R.string.espaco_sem_disco), R.drawable.ic_usb) } }
        dados.discos.forEach { (disco, itens) ->
            item(contentType = "parte") {
                NaLargura(Modifier.padding(bottom = 6.dp)) {
                    Parte(stringResource(R.string.espaco_no_disco, disco.nome))
                    Text(stringResource(R.string.espaco_disco_livre, contexto.tamanhoLegivel(disco.livre)), Modifier.padding(start = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val soLa = itens.filter { la -> dados.itens.none { it.caminho == la.caminho } }
            itemsIndexed(soLa, contentType = { _, _ -> "item" }) { i, item ->
                NaLargura { ItemGuardado(item, formaNaLista(i, soLa.size), dados.copiando, aoParar) { if (livre) BotaoLeve(stringResource(R.string.espaco_trazer), icone = R.drawable.ic_baixar) { aoTrazer(item, disco) } } }
            }
        }
    }
    apagando?.let { item ->
        Confirmar(stringResource(R.string.espaco_apagar_pergunta, item.nome), stringResource(R.string.espaco_apagar), { apagando = null }, stringResource(R.string.livro_apagar_texto, contexto.tamanhoLegivel(item.tamanho))) { apagando = null; aoApagar(item) }
    }
}

@Composable
private fun ItemGuardado(item: ItemIndice, forma: Shape, copiando: Guardando?, aoParar: () -> Unit, parado: Faxina.Parado? = null, acoes: @Composable () -> Unit) = Surface(Modifier.fillMaxWidth(), forma, MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 2.dp)) {
        Text(item.nome, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.titleMedium)
        Text(LocalContext.current.tamanhoLegivel(item.tamanho), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        parado?.let { Miudo(stringResource(if (it == Faxina.Parado.SAIU_DA_LISTA) R.string.espaco_saiu_da_lista else R.string.espaco_outro_modelo), modifier = Modifier.padding(top = 8.dp, end = 10.dp)) }
        if (copiando?.chave == item.caminho) {
            copiando.parte?.let { parte ->
                Andamento(parte, Modifier.padding(top = 10.dp, end = 10.dp))
                BotaoLeve(stringResource(R.string.espaco_cancelar), Modifier.offset(x = (-12).dp), aoTocar = aoParar)
            }
            copiando.erro?.let { Text(stringResource(it), Modifier.padding(top = 6.dp, end = 10.dp), color = MaterialTheme.colorScheme.error) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { acoes() }
    }
}

@Composable
fun UsarEspaco(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val estado by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val copiando by servicos.guardador.estado.collectAsStateWithLifecycle()
    val modelos by servicos.modelos.naPasta.collectAsStateWithLifecycle()
    val limpeza by servicos.limpeza.ultima.collectAsStateWithLifecycle()
    val dados by produceState<DadosEspaco?>(null, estado, acervo, modelos, copiando?.parte == null) {
        val pasta = estado ?: return@produceState
        while (isActive) {
            value = withContext(Dispatchers.IO) {
                val indice = pasta.indice.itens.filter { it.tipo != TipoItem.APP }
                // Arquivo que a pessoa copiou à mão para a pasta também ocupa espaço.
                val avulsos = pasta.pasta.arquivos.listar().filter { caminho -> '/' in caminho && !PastaBornal.ehPessoal(caminho) && !caminho.endsWith(".parcial") && !caminho.startsWith("exportados/") && indice.none { it.caminho == caminho } }
                    .map { ItemIndice(it, Mudanca.tipoPeloCaminho(it), "", acervo?.firstOrNull { livro -> livro.caminho == it }?.nome ?: it.substringAfterLast('/'), pasta.pasta.arquivos.tamanho(it), "") }
                val discos = CopiarTudo.discos(contexto).map { NoDisco(it, servicos.guardador.noDisco(it).filter { item -> item.tipo != TipoItem.APP }) }
                DadosEspaco(pasta.tamanhoTotal, pasta.pasta.arquivos.raiz.usableSpace, indice + avulsos, discos, parados = Faxina.parados(pasta.indice, modelos?.emUso?.caminho, servicos.mapas.oferecidos()))
            }
            // O disco pode ser ligado ou tirado com a tela aberta.
            delay(3_000)
        }
    }
    TelaEspaco(
        dados?.copy(copiando = copiando, limpeza = limpeza) ?: return, voltar,
        aoApagar = { servicos.escopo.launch { servicos.armazenamento.apagar(it.caminho) } },
        aoLevar = { item, disco -> servicos.guardador.levar(item.caminho, disco) }, aoTrazer = { item, disco -> servicos.guardador.trazer(item.caminho, disco) }, aoParar = servicos.guardador::parar,
    )
}
