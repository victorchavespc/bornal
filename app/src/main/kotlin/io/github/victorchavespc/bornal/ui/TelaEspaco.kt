package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Guardando
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mudanca
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NoDisco(val disco: Disco, val itens: List<ItemIndice>)

data class DadosEspaco(val usado: Long, val livre: Long, val itens: List<ItemIndice>, val discos: List<NoDisco> = emptyList(), val copiando: Guardando? = null)

/** Ver o que ocupa espaço, apagar, e mover pacotes entre o celular e um disco USB-C. */
@Composable
fun TelaEspaco(dados: DadosEspaco, aoVoltar: () -> Unit, aoApagar: (ItemIndice) -> Unit, aoLevar: (ItemIndice, Disco) -> Unit, aoTrazer: (ItemIndice, Disco) -> Unit, aoParar: () -> Unit) =
    Tela(titulo = stringResource(R.string.espaco_titulo), aoVoltar = aoVoltar) {
        val contexto = LocalContext.current
        var apagando by remember { mutableStateOf<ItemIndice?>(null) }
        val livre = dados.copiando?.parte == null
        Text(stringResource(R.string.espaco_resumo, contexto.tamanhoLegivel(dados.usado), contexto.tamanhoLegivel(dados.livre)), style = MaterialTheme.typography.titleMedium)
        if (dados.itens.isEmpty()) Text(stringResource(R.string.espaco_vazio))
        dados.itens.groupBy { it.tipo }.toSortedMap().forEach { (tipo, itens) ->
            Parte(stringResource(tipo.nome()) + ", " + contexto.tamanhoLegivel(itens.sumOf { it.tamanho }))
            itens.sortedByDescending { it.tamanho }.forEach { item ->
                Cartao(item.nome) {
                    Text(contexto.tamanhoLegivel(item.tamanho), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Andamento(dados.copiando, item.caminho, aoParar)
                    if (livre) Row(Modifier.fillMaxWidth()) {
                        TextButton(onClick = { apagando = item }) { Text(stringResource(R.string.espaco_apagar), color = MaterialTheme.colorScheme.error) }
                        dados.discos.forEach { (disco) -> TextButton(onClick = { aoLevar(item, disco) }) { Text(stringResource(R.string.espaco_mover)) } }
                    }
                }
            }
        }
        if (dados.discos.isEmpty()) Text(stringResource(R.string.espaco_sem_disco), color = MaterialTheme.colorScheme.onSurfaceVariant)
        dados.discos.forEach { (disco, itens) ->
            Parte(stringResource(R.string.espaco_no_disco, disco.nome))
            Text(stringResource(R.string.espaco_disco_livre, contexto.tamanhoLegivel(disco.livre)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            itens.filter { la -> dados.itens.none { it.caminho == la.caminho } }.forEach { item ->
                Cartao(item.nome) {
                    Text(contexto.tamanhoLegivel(item.tamanho), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Andamento(dados.copiando, item.caminho, aoParar)
                    if (livre) TextButton(onClick = { aoTrazer(item, disco) }) { Text(stringResource(R.string.espaco_trazer)) }
                }
            }
        }
        apagando?.let { item ->
            AlertDialog(
                onDismissRequest = { apagando = null }, title = { Text(stringResource(R.string.espaco_apagar_pergunta, item.nome)) },
                text = { Text(stringResource(R.string.livro_apagar_texto, contexto.tamanhoLegivel(item.tamanho))) },
                confirmButton = { TextButton(onClick = { apagando = null; aoApagar(item) }) { Text(stringResource(R.string.espaco_apagar), color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { apagando = null }) { Text(stringResource(R.string.cancelar)) } },
            )
        }
    }

@Composable
private fun Andamento(copiando: Guardando?, caminho: String, aoParar: () -> Unit) {
    if (copiando?.chave != caminho) return
    copiando.parte?.let { parte ->
        LinearProgressIndicator(progress = { parte }, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = aoParar) { Text(stringResource(R.string.espaco_cancelar)) }
    }
    copiando.erro?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
}

@Composable
fun UsarEspaco(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val estado by servicos.armazenamento.estado.collectAsStateWithLifecycle()
    val acervo by servicos.biblioteca.acervo.collectAsStateWithLifecycle()
    val copiando by servicos.guardador.estado.collectAsStateWithLifecycle()
    val dados by produceState<DadosEspaco?>(null, estado, acervo, copiando?.parte == null) {
        val pasta = estado ?: return@produceState
        while (isActive) {
            value = withContext(Dispatchers.IO) {
                val indice = pasta.indice.itens.filter { it.tipo != TipoItem.APP }
                // Arquivo que a pessoa copiou à mão para a pasta também ocupa espaço.
                val avulsos = pasta.pasta.arquivos.listar().filter { caminho -> '/' in caminho && !PastaBornal.ehPessoal(caminho) && !caminho.endsWith(".parcial") && !caminho.startsWith("exportados/") && indice.none { it.caminho == caminho } }
                    .map { ItemIndice(it, Mudanca.tipoPeloCaminho(it), "", acervo?.firstOrNull { livro -> livro.caminho == it }?.nome ?: it.substringAfterLast('/'), pasta.pasta.arquivos.tamanho(it), "") }
                val discos = CopiarTudo.discos(contexto).map { NoDisco(it, servicos.guardador.noDisco(it).filter { item -> item.tipo != TipoItem.APP }) }
                DadosEspaco(pasta.tamanhoTotal, pasta.pasta.arquivos.raiz.usableSpace, indice + avulsos, discos)
            }
            // O disco pode ser ligado ou tirado com a tela aberta.
            delay(3_000)
        }
    }
    TelaEspaco(
        dados?.copy(copiando = copiando) ?: return, voltar,
        aoApagar = { servicos.escopo.launch { servicos.armazenamento.apagar(it.caminho) } },
        aoLevar = { item, disco -> servicos.guardador.levar(item.caminho, disco) }, aoTrazer = { item, disco -> servicos.guardador.trazer(item.caminho, disco) }, aoParar = servicos.guardador::parar,
    )
}
