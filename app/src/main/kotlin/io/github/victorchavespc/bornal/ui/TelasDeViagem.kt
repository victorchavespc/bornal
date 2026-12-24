package io.github.victorchavespc.bornal.ui

import android.telephony.TelephonyManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Idioma
import io.github.victorchavespc.bornal.nucleo.PaisDeViagem
import io.github.victorchavespc.bornal.nucleo.semAcento
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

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
    var semVoz by remember(idioma) { mutableStateOf(false) }
    Tela(titulo = stringResource(R.string.frases_titulo), aoVoltar = aoVoltar) {
        Box {
            BotaoContorno(stringResource(R.string.frases_idioma, idioma.nome)) { aberto = true }
            DropdownMenu(aberto, { aberto = false }) { (idiomas - portugues).sortedBy { it.nome.semAcento() }.forEach { DropdownMenuItem({ Text(it.nome) }, { aoEscolher(it.codigo); aberto = false }) } }
        }
        Text(stringResource(R.string.frases_nao_revisadas), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (semVoz) Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.frases_sem_voz, idioma.nome)) }
        portugues.frases.zip(idioma.frases).forEach { (nossa, deles) ->
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().clickable { aoMostrar(idioma, deles) }.padding(vertical = 8.dp)) {
                Text(nossa, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(deles, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge.deQualquerLado())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Box(Modifier.weight(1f)) { BotaoContorno(stringResource(R.string.frases_falar)) { semVoz = !aoFalar(idioma, deles) } }
                    Box(Modifier.weight(1f)) { BotaoContorno(stringResource(R.string.frases_mostrar)) { aoMostrar(idioma, deles) } }
                }
            }
            HorizontalDivider()
        }
    }
}

/** Árabe e hebraico começam pela direita, seja qual for o idioma do celular. */
private fun TextStyle.deQualquerLado() = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

/** A frase sozinha, enorme, para virar o celular para a outra pessoa. */
@Composable
fun TelaFraseGrande(frase: String, aoVoltar: () -> Unit) = Tela(titulo = stringResource(R.string.frases_titulo), aoVoltar = aoVoltar) {
    Text(frase, Modifier.fillMaxWidth().padding(vertical = 24.dp), style = MaterialTheme.typography.displayMedium.deQualquerLado(), fontWeight = FontWeight.Bold)
}

@Composable
fun UsarFrases(aoVoltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val idiomas = lerDosAssets("frases.txt", Idioma::ler) ?: return
    var escolhido by remember { mutableStateOf(servicos.ajustes.idiomaDasFrases ?: "es") }
    var grande by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { servicos.fala.preparar() }
    val frase = grande
    if (frase != null) {
        androidx.activity.compose.BackHandler { grande = null }
        TelaAcesa()
        TelaFraseGrande(frase) { grande = null }
    } else TelaFrases(
        idiomas, escolhido, aoVoltar, aoEscolher = { escolhido = it; servicos.ajustes.idiomaDasFrases = it },
        aoFalar = { idioma, texto -> servicos.fala.falarEm(Locale.forLanguageTag(idioma.codigo), texto) }, aoMostrar = { _, texto -> grande = texto },
    )
}

@Composable
fun TelaTelefones(paises: List<PaisDeViagem>, aqui: String?, aoVoltar: () -> Unit, aoLigar: (String) -> Unit) = Tela(titulo = stringResource(R.string.telefones_titulo), aoVoltar = aoVoltar) {
    val idioma = LocalLocale.current.platformLocale
    val nomes = remember(paises, idioma) { paises.map { it to nomeDoPais(it.codigo, idioma) }.sortedBy { it.second.semAcento() } }
    var consulta by rememberSaveable { mutableStateOf("") }
    var aberto by rememberSaveable { mutableStateOf(aqui) }
    Text(stringResource(R.string.telefones_brasil), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(value = consulta, onValueChange = { consulta = it }, label = { Text(stringResource(R.string.telefones_procurar)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    val procurado = consulta.semAcento().trim()
    val lista = nomes.filter { procurado.isEmpty() || it.second.semAcento().contains(procurado) }.sortedByDescending { it.first.codigo == aqui }
    if (lista.isEmpty()) Text(stringResource(R.string.telefones_nada))
    lista.forEach { (pais, nome) ->
        if (pais.codigo == aberto || lista.size == 1) Cartao(nome, Tom.AVISO) {
            if (pais.codigo == aqui) Text(stringResource(R.string.telefones_aqui))
            NumerosDoPais(pais, aoLigar)
        } else Text(nome, Modifier.fillMaxWidth().clickable { aberto = pais.codigo }.padding(vertical = 10.dp), style = MaterialTheme.typography.titleMedium)
    }
    Fontes(R.string.fonte_fcdo)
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
