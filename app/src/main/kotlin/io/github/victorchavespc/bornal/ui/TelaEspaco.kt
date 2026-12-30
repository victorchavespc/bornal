package io.github.victorchavespc.bornal.ui

import android.os.Build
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Guardador
import io.github.victorchavespc.bornal.biblioteca.Guardando
import io.github.victorchavespc.bornal.nucleo.Faxina
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Mudanca
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.CartaoPresente
import io.github.victorchavespc.bornal.pasta.CopiarTudo
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.EstadoPasta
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

/** O cartão de memória, para a tela. [presente] nulo: está fora do celular, com os arquivos de [fora]. [escolhido]: o que for baixado vai para ele. */
data class DadosDoCartao(val presente: CartaoPresente?, val escolhido: Boolean, val fora: List<ItemIndice> = emptyList())

data class DadosEspaco(val usado: Long, val livre: Long, val itens: List<ItemIndice>, val discos: List<NoDisco> = emptyList(), val copiando: Guardando? = null,
    /** Por caminho: o que funciona, mas talvez não faça falta. */
    val parados: Map<String, Faxina.Parado> = emptyMap(), val limpeza: UltimaLimpeza? = null,
    /** Nulo em celular sem cartão de memória. */
    val cartao: DadosDoCartao? = null,
)

/** O que se faz com o cartão de memória. */
class AcoesDoCartao(val guardarNele: (Boolean) -> Unit = {}, val mudar: (List<ItemIndice>, paraOCartao: Boolean) -> Unit = { _, _ -> }, val esquecer: () -> Unit = {})

/** Ver o que ocupa espaço, apagar, e mover pacotes entre o celular, o cartão de memória e um disco USB-C. */
@Composable
fun TelaEspaco(dados: DadosEspaco, aoVoltar: () -> Unit, aoApagar: (ItemIndice) -> Unit, aoLevar: (ItemIndice, Disco) -> Unit, aoTrazer: (ItemIndice, Disco) -> Unit, aoParar: () -> Unit, doCartao: AcoesDoCartao = AcoesDoCartao()) {
    val contexto = LocalContext.current
    var apagando by remember { mutableStateOf<ItemIndice?>(null) }
    val livre = dados.copiando?.parte == null
    val (noCartao, noCelular) = dados.itens.partition { it.cartao.isNotEmpty() }
    TelaLista(titulo = stringResource(R.string.espaco_titulo), aoVoltar = aoVoltar, entre = 3.dp) {
        item {
            NaLargura {
                Cartao(stringResource(R.string.espaco_resumo, contexto.tamanhoLegivel(dados.usado), contexto.tamanhoLegivel(dados.livre))) {
                    if (noCelular.isEmpty()) Text(stringResource(if (noCartao.isEmpty() && dados.cartao?.fora.isNullOrEmpty()) R.string.espaco_vazio else R.string.espaco_no_cartao)) else Ocupado(noCelular.groupBy { it.tipo }.mapValues { (_, itens) -> itens.sumOf { it.tamanho } })
                    Miudo(stringResource(R.string.espaco_limpeza), R.drawable.ic_certo, Modifier.padding(top = 14.dp))
                    dados.limpeza?.let { Miudo(stringResource(R.string.espaco_limpeza_ultima, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it.em)), contexto.tamanhoLegivel(it.liberado)), R.drawable.ic_historico, Modifier.padding(top = 8.dp)) }
                }
            }
        }
        dados.cartao?.let { cartao ->
            if (cartao.presente != null) item(key = "cartao") { NaLargura(Modifier.padding(top = 11.dp)) { CartaoDeMemoria(cartao.presente, cartao.escolhido, noCelular.filter { PastaBornal.podeIrAoCartao(it.caminho) }, noCartao, dados.copiando, aoParar, doCartao) } }
            if (cartao.fora.isNotEmpty() || cartao.presente == null) item(key = "cartao-fora") { NaLargura(Modifier.padding(top = 11.dp)) { CartaoFora(cartao.fora, cartao.escolhido && cartao.presente == null, doCartao.esquecer) } }
        }
        dados.itens.groupBy { it.tipo }.toSortedMap().forEach { (tipo, itens) ->
            parte(tipo.nome())
            itemsIndexed(itens.sortedByDescending { it.tamanho }, key = { _, item -> item.caminho }, contentType = { _, _ -> "item" }) { i, item ->
                NaLargura(Modifier.animateItem()) {
                    ItemGuardado(item, formaNaLista(i, itens.size), dados.copiando, aoParar, dados.parados[item.caminho]) {
                        if (livre) {
                            if (item.cartao.isNotEmpty()) BotaoLeve(stringResource(R.string.cartao_passar_ao_celular), icone = R.drawable.ic_baixar) { doCartao.mudar(listOf(item), false) }
                            else if (dados.cartao?.presente != null && PastaBornal.podeIrAoCartao(item.caminho)) BotaoLeve(stringResource(R.string.cartao_passar), icone = R.drawable.ic_cartao_sd) { doCartao.mudar(listOf(item), true) }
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
        Text(LocalContext.current.tamanhoLegivel(item.tamanho).let { if (item.cartao.isEmpty()) it else stringResource(R.string.cartao_no_cartao, it) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun CartaoDeMemoria(cartao: CartaoPresente, escolhido: Boolean, doCelular: List<ItemIndice>, nele: List<ItemIndice>, copiando: Guardando?, aoParar: () -> Unit, acoes: AcoesDoCartao) = Cartao(stringResource(R.string.cartao_titulo)) {
    val contexto = LocalContext.current
    val daqui = doCelular.sumOf { it.tamanho }; val dele = nele.sumOf { it.tamanho }
    Text(contexto.tamanhoLegivel(cartao.livre).let { livre -> if (dele > 0) stringResource(R.string.cartao_resumo, cartao.nome, contexto.tamanhoLegivel(dele), livre) else stringResource(R.string.cartao_resumo_vazio, cartao.nome, livre) })
    Text(stringResource(R.string.cartao_onde), Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
    Seletor(listOf(stringResource(R.string.cartao_onde_celular), stringResource(R.string.cartao_onde_cartao)), if (escolhido) 1 else 0) { acoes.guardarNele(it == 1) }
    Miudo(stringResource(R.string.cartao_o_que_vai), modifier = Modifier.padding(top = 14.dp))
    Miudo(stringResource(R.string.cartao_lento), modifier = Modifier.padding(top = 8.dp))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Miudo(stringResource(R.string.cartao_android_10), modifier = Modifier.padding(top = 8.dp))
    if (copiando?.chave == Guardador.TODOS) {
        copiando.parte?.let { parte ->
            Andamento(parte, Modifier.padding(top = 14.dp))
            BotaoLeve(stringResource(R.string.espaco_cancelar), Modifier.offset(x = (-12).dp), aoTocar = aoParar)
        }
        copiando.erro?.let { Text(stringResource(it), Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error) }
    }
    if (copiando?.parte == null) PeDoCartao {
        if (daqui > 0) BotaoLeve(stringResource(R.string.cartao_passar_tudo, contexto.tamanhoLegivel(daqui)), icone = R.drawable.ic_cartao_sd) { acoes.mudar(doCelular, true) }
        if (dele > 0) BotaoLeve(stringResource(R.string.cartao_trazer_tudo, contexto.tamanhoLegivel(dele)), icone = R.drawable.ic_baixar) { acoes.mudar(nele, false) }
    }
}

/** O cartão saiu do celular. Nada se perdeu: quem decide não contar mais com ele é a pessoa. */
@Composable
private fun CartaoFora(itens: List<ItemIndice>, esperado: Boolean, aoEsquecer: () -> Unit) = Cartao(stringResource(R.string.cartao_fora_titulo), Tom.AVISO) {
    val contexto = LocalContext.current
    var perguntando by remember { mutableStateOf(false) }
    if (itens.isNotEmpty()) Text(pluralStringResource(R.plurals.cartao_fora_itens, itens.size, itens.size, contexto.tamanhoLegivel(itens.sumOf { it.tamanho })))
    if (esperado) Text(stringResource(R.string.cartao_fora_baixar), Modifier.padding(top = if (itens.isEmpty()) 0.dp else 8.dp))
    PeDoCartao { BotaoLeve(stringResource(R.string.cartao_esquecer)) { if (itens.isEmpty()) aoEsquecer() else perguntando = true } }
    if (perguntando) Confirmar(stringResource(R.string.cartao_esquecer_pergunta), stringResource(R.string.cartao_esquecer), { perguntando = false }, stringResource(R.string.cartao_esquecer_texto)) { perguntando = false; aoEsquecer() }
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
                    .map { ItemIndice(it, Mudanca.tipoPeloCaminho(it), "", acervo?.firstOrNull { livro -> livro.caminho == it }?.nome ?: it.substringAfterLast('/'), pasta.pasta.arquivos.tamanho(it), "", cartao = pasta.pasta.cartao?.id?.takeIf { _ -> pasta.pasta.arquivos.noAnexo(it) }.orEmpty()) }
                val discos = CopiarTudo.discos(contexto).map { NoDisco(it, servicos.guardador.noDisco(it).filter { item -> item.tipo != TipoItem.APP }) }
                DadosEspaco(pasta.tamanhoTotal, pasta.pasta.arquivos.raiz.usableSpace, indice + avulsos, discos, parados = Faxina.parados(pasta.indice, modelos?.emUso?.caminho, servicos.mapas.oferecidos()), cartao = pasta.doCartao())
            }
            // O disco pode ser ligado ou tirado com a tela aberta.
            delay(3_000)
        }
    }
    TelaEspaco(
        dados?.copy(copiando = copiando, limpeza = limpeza) ?: return, voltar,
        aoApagar = { servicos.escopo.launch { servicos.armazenamento.apagar(it.caminho) } },
        aoLevar = { item, disco -> servicos.guardador.levar(item.caminho, disco) }, aoTrazer = { item, disco -> servicos.guardador.trazer(item.caminho, disco) }, aoParar = servicos.guardador::parar,
        doCartao = AcoesDoCartao(
            guardarNele = { sim -> servicos.escopo.launch { servicos.armazenamento.guardarEm(dados?.cartao?.presente?.cartao?.id.takeIf { sim }) } },
            mudar = servicos.guardador::mudarDeLugar, esquecer = { servicos.escopo.launch { servicos.armazenamento.esquecerCartao() } },
        ),
    )
}

/** O cartão que interessa: o que está em uso ou, se nenhum está, o primeiro que o celular tem. */
private fun EstadoPasta.doCartao(): DadosDoCartao? {
    val usado = guardarNo ?: pasta.cartao?.id
    val presente = cartoes.firstOrNull { it.cartao.id == usado } ?: cartoes.firstOrNull { it.cartao.id == pasta.cartao?.id } ?: cartoes.firstOrNull()
    if (presente == null && fora.isEmpty() && guardarNo == null) return null
    return DadosDoCartao(presente, escolhido = guardarNo != null && (presente == null || presente.cartao.id == guardarNo), fora = fora)
}
