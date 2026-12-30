package io.github.victorchavespc.bornal.ui

import android.telephony.TelephonyManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Idioma
import io.github.victorchavespc.bornal.nucleo.PaisDeViagem
import io.github.victorchavespc.bornal.nucleo.semAcento
import io.github.victorchavespc.bornal.servicos
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun <T> lerDosAssets(arquivo: String, ler: (String) -> T): T? {
    val assets = LocalContext.current.assets
    val valor by produceState<T?>(null, arquivo) { value = withContext(Dispatchers.IO) { ler(assets.open(arquivo).use { it.readBytes().toString(Charsets.UTF_8) }) } }
    return valor
}

@Composable
fun TelaFrases(idiomas: List<Idioma>, escolhido: String, aoVoltar: () -> Unit, aoEscolher: (String) -> Unit, aoFalar: (Idioma, String) -> Boolean, aoMostrar: (Idioma, String) -> Unit) {
    val portugues = idiomas.first { it.codigo == Idioma.PORTUGUES }
    val idioma = idiomas.firstOrNull { it.codigo == escolhido } ?: idiomas[1]
    var aberto by remember { mutableStateOf(false) }
    // A frase em que o celular não tinha voz: o aviso sai nela, e não no alto da lista, onde ninguém veria.
    var semVoz by remember(idioma) { mutableStateOf<Int?>(null) }
    // Nulo mostra todas, cada assunto com seu título.
    var assunto by rememberSaveable { mutableStateOf<String?>(null) }
    TelaLista(stringResource(R.string.frases_titulo), aoVoltar) {
        item { NaLargura { Box {
            BotaoContorno(stringResource(R.string.frases_idioma, idioma.nome), icone = R.drawable.ic_mundo) { aberto = true }
            DropdownMenu(aberto, { aberto = false }, shape = MaterialTheme.shapes.medium) { (idiomas - portugues).sortedBy { it.nome.semAcento() }.forEach { DropdownMenuItem({ Text(it.nome) }, { aoEscolher(it.codigo); aberto = false }) } }
        } } }
        item {
            NaLargura {
                FichasQueCorrem {
                    Ficha(stringResource(R.string.frases_todas), assunto == null) { assunto = null }
                    portugues.assuntos.forEach { a -> Ficha(a.nome, assunto == a.nome) { assunto = a.nome } }
                }
            }
        }
        portugues.assuntos.filter { assunto == null || it.nome == assunto }.forEach { parte ->
            if (assunto == null) item(contentType = "assunto") { NaLargura { Parte(parte.nome) } }
            items(parte.frases.toList(), contentType = { "frase" }) { i ->
                val nossa = portugues.frases[i]; val deles = idioma.frases[i]
                NaLargura { Surface({ aoMostrar(idioma, deles) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(start = 18.dp, top = 14.dp, end = 10.dp, bottom = 4.dp)) {
                        Text(nossa, Modifier.padding(end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(deles, Modifier.fillMaxWidth().padding(top = 2.dp, end = 8.dp), style = MaterialTheme.typography.titleLarge.deQualquerLado(idioma.codigo))
                        if (semVoz == i) Text(stringResource(R.string.frases_sem_voz, idioma.nome), Modifier.padding(top = 8.dp, end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
                        PeDoCartao {
                            BotaoLeve(stringResource(R.string.frases_falar), icone = R.drawable.ic_voz) { semVoz = if (aoFalar(idioma, deles)) null else i }
                            BotaoLeve(stringResource(R.string.frases_mostrar), icone = R.drawable.ic_letra) { aoMostrar(idioma, deles) }
                        }
                    }
                } }
            }
        }
        item { NaLargura { Miudo(stringResource(R.string.frases_podem_errar)) } }
    }
}

/** A frase ocupa a tela, para virar o celular para a outra pessoa. No alto, pequena, fica a nossa: quem mostra confere o que está dizendo. */
@Composable
fun TelaFraseGrande(nossa: String, deles: String, idioma: String, aviso: String?, aoVoltar: () -> Unit, tomDoAviso: Tom = Tom.AVISO, aoFalar: () -> Unit) =
    Moldura(nossa, aoVoltar, acoes = { BotaoRedondo(R.drawable.ic_voz, stringResource(R.string.frases_falar), aoTocar = aoFalar) }) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            TextoEnorme(deles, idioma, Modifier.weight(1f).fillMaxWidth())
            if (aviso != null) Resultado(aviso, tomDoAviso)
        }
    }

@Composable
fun UsarFrases(aoVoltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val idiomas = lerDosAssets("frases.txt", Idioma::ler) ?: return
    var escolhido by remember { mutableStateOf(servicos.ajustes.idiomaDasFrases ?: "es") }
    var grande by rememberSaveable { mutableStateOf<Int?>(null) }
    // Quem mostrou uma frase volta ao mesmo assunto e ao mesmo ponto da lista.
    val lista = rememberSaveableStateHolder()
    LaunchedEffect(Unit) { servicos.fala.preparar() }
    fun falar(idioma: Idioma, texto: String) = servicos.fala.falarEm(Locale.forLanguageTag(idioma.codigo), texto)
    val qual = grande
    val idioma = idiomas.firstOrNull { it.codigo == escolhido }
    if (qual != null && idioma != null) {
        var semVoz by remember { mutableStateOf(false) }
        BackHandler { grande = null }
        TelaAcesa()
        TelaFraseGrande(idiomas.first { it.codigo == Idioma.PORTUGUES }.frases[qual], idioma.frases[qual], idioma.codigo, if (semVoz) stringResource(R.string.frases_sem_voz, idioma.nome) else null, { grande = null }) { semVoz = !falar(idioma, idioma.frases[qual]) }
    } else lista.SaveableStateProvider("lista") {
        TelaFrases(
            idiomas, escolhido, aoVoltar, aoEscolher = { escolhido = it; servicos.ajustes.idiomaDasFrases = it },
            aoFalar = ::falar, aoMostrar = { la, texto -> grande = la.frases.indexOf(texto) },
        )
    }
}

@Composable
fun TelaTelefones(paises: List<PaisDeViagem>, aqui: String?, aoVoltar: () -> Unit, aoLigar: (String) -> Unit) {
    val idioma = LocalLocale.current.platformLocale
    val nomes = remember(paises, idioma) { paises.map { it to nomeDoPais(it.codigo, idioma) }.sortedBy { it.second.semAcento() } }
    var consulta by rememberSaveable { mutableStateOf("") }
    var aberto by rememberSaveable { mutableStateOf(aqui) }
    val procurado = consulta.semAcento().trim()
    val lista = remember(nomes, procurado) { nomes.filter { procurado.isEmpty() || it.second.semAcento().contains(procurado) }.sortedByDescending { it.first.codigo == aqui } }
    TelaLista(stringResource(R.string.telefones_titulo), aoVoltar, entre = 3.dp) {
        item { NaLargura { Text(stringResource(R.string.telefones_brasil), style = MaterialTheme.typography.titleMedium); LembreteDeRiscos(R.string.riscos_telefones) } }
        item { NaLargura(Modifier.padding(vertical = 9.dp)) { CampoDeBusca(consulta, stringResource(R.string.telefones_procurar)) { consulta = it } } }
        if (lista.isEmpty()) item { NaLargura { Vazio(R.drawable.gravura_pombo, stringResource(R.string.telefones_nada)) } }
        itemsIndexed(lista, { _, (pais, _) -> pais.codigo }, { _, (pais, _) -> pais.codigo == aberto }) { i, (pais, nome) ->
            fun abre(n: Int) = lista.getOrNull(n).let { it == null || it.first.codigo == aberto }
            NaLargura(Modifier.animateItem()) {
                if (pais.codigo == aberto || lista.size == 1) Column(Modifier.padding(vertical = 6.dp)) {
                    Cartao(nome, Tom.AVISO) {
                        if (pais.codigo == aqui) Text(stringResource(R.string.telefones_aqui))
                        NumerosDoPais(pais, aoLigar)
                    }
                } else Linha(nome, forma = formaEntre(abre(i - 1), abre(i + 1))) { aberto = pais.codigo }
            }
        }
        item { NaLargura(Modifier.padding(top = 12.dp)) { Fontes(R.string.fonte_fcdo) } }
    }
}

@Composable
private fun NumerosDoPais(pais: PaisDeViagem, aoLigar: (String) -> Unit) {
    listOf(R.string.telefones_geral to pais.geral, R.string.telefones_ambulancia to pais.ambulancia, R.string.telefones_bombeiros to pais.bombeiros, R.string.telefones_policia to pais.policia).filter { it.second.isNotEmpty() }.forEach { (servico, numeros) ->
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            numeros.forEach { BotaoSocorro(stringResource(servico, it), Modifier) { aoLigar(it) } }
        }
    }
    pais.aviso?.let { Text(it) }
}

fun nomeDoPais(codigo: String, idioma: Locale): String = if (codigo == "XK") "Kosovo" else Locale.Builder().setRegion(codigo).build().getDisplayCountry(idioma)

@Composable
fun UsarTelefones(aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val paises = lerDosAssets("telefones.txt", PaisDeViagem::ler) ?: return
    // País da antena em que o chip está. Não precisa de permissão nem de internet.
    val aqui = remember { runCatching { contexto.getSystemService(TelephonyManager::class.java).networkCountryIso.uppercase() }.getOrNull()?.takeIf { c -> paises.any { it.codigo == c } } }
    TelaTelefones(paises, aqui, aoVoltar, contexto::discar)
}
