package io.github.victorchavespc.bornal.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.ferramentas.Sirene
import io.github.victorchavespc.bornal.nucleo.Apito
import io.github.victorchavespc.bornal.nucleo.LeitorDeToques
import io.github.victorchavespc.bornal.nucleo.Morse
import io.github.victorchavespc.bornal.servicos

/** Opção com chave, usada nas ferramentas. */
@Composable
fun Interruptor(titulo: String, ligado: Boolean, texto: String? = null, aoMudar: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(value = ligado, role = Role.Switch, onValueChange = aoMudar).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(titulo, style = MaterialTheme.typography.bodyLarge)
        if (texto != null) Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = ligado, onCheckedChange = null)
}

data class EstadoLanterna(val existe: Boolean, val niveis: Int, val modo: Lanterna.Modo?)

@Composable
fun TelaLanterna(estado: EstadoLanterna, aoVoltar: () -> Unit, aoLigar: (Lanterna.Modo) -> Unit, aoDesligar: () -> Unit, aoMudarForca: (Float) -> Unit, aoUsarTela: (Color) -> Unit) =
    Tela(titulo = stringResource(R.string.lanterna_titulo), aoVoltar = aoVoltar) {
        if (estado.existe) {
            listOf(Lanterna.Modo.FIXA to R.string.lanterna_luz, Lanterna.Modo.SOS to R.string.lanterna_sos, Lanterna.Modo.ESTROBO to R.string.lanterna_estrobo).forEach { (modo, nome) ->
                val ligado = estado.modo == modo
                GrandeBotao(if (ligado) stringResource(R.string.desligar_nome, stringResource(nome)) else stringResource(nome), cheio = ligado) { if (ligado) aoDesligar() else aoLigar(modo) }
            }
            if (estado.niveis > 1) {
                var forca by rememberSaveable { mutableFloatStateOf(1f) }
                Text(stringResource(R.string.lanterna_forca))
                Slider(value = forca, onValueChange = { forca = it; aoMudarForca(it) })
            }
            Text(stringResource(R.string.lanterna_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(stringResource(R.string.lanterna_sem_flash))
        }
        Parte(stringResource(R.string.lanterna_tela))
        BotaoContorno(stringResource(R.string.lanterna_tela_branca)) { aoUsarTela(Color.White) }
        BotaoContorno(stringResource(R.string.lanterna_tela_vermelha)) { aoUsarTela(Color.Red) }
    }

/** A tela inteira acesa; um toque em qualquer lugar apaga. */
@Composable
fun TelaLampada(cor: Color, aoApagar: () -> Unit) = Box(
    Modifier.fillMaxSize().background(cor).toggleable(value = true, role = Role.Button, onValueChange = { aoApagar() }), contentAlignment = Alignment.BottomCenter,
) { Text(stringResource(R.string.lampada_apagar), Modifier.padding(bottom = 48.dp), color = Color.Black.copy(alpha = 0.6f), textAlign = TextAlign.Center) }

@Composable
fun UsarLanterna(aoVoltar: () -> Unit) {
    val lanterna = LocalContext.current.servicos.lanterna
    val modo by lanterna.modo.collectAsStateWithLifecycle()
    var lampada by remember { mutableStateOf<Color?>(null) }
    val cor = lampada
    if (cor == null) TelaLanterna(EstadoLanterna(lanterna.existe, lanterna.niveis, modo), aoVoltar, { lanterna.ligar(it) }, lanterna::desligar, lanterna::intensidade) { lampada = it }
    else {
        androidx.activity.compose.BackHandler { lampada = null }
        TelaAcesa()
        BrilhoMaximo()
        TelaLampada(cor) { lampada = null }
    }
}

@Composable
private fun BrilhoMaximo() {
    val janela = androidx.activity.compose.LocalActivity.current?.window ?: return
    DisposableEffect(janela) {
        val antes = janela.attributes.screenBrightness
        janela.attributes = janela.attributes.apply { screenBrightness = 1f }
        onDispose { janela.attributes = janela.attributes.apply { screenBrightness = antes } }
    }
}

@Composable
fun TelaApito(tocando: Apito?, aoVoltar: () -> Unit, aoTocar: (Apito) -> Unit, aoParar: () -> Unit) = Tela(titulo = stringResource(R.string.apito_titulo), aoVoltar = aoVoltar) {
    listOf(
        Triple(Apito.SOCORRO, R.string.apito_socorro, R.string.apito_socorro_texto), Triple(Apito.MONTANHA, R.string.apito_montanha, R.string.apito_montanha_texto),
        Triple(Apito.SIRENE, R.string.apito_sirene, null), Triple(Apito.CONTINUO, R.string.apito_continuo, null),
    ).forEach { (tipo, nome, texto) ->
        val este = tocando == tipo
        GrandeBotao(if (este) stringResource(R.string.desligar_nome, stringResource(nome)) else stringResource(nome), cheio = este) { if (este) aoParar() else aoTocar(tipo) }
        if (texto != null) Text(stringResource(texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(stringResource(R.string.apito_aviso), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun UsarApito(aoVoltar: () -> Unit) {
    val sirene = LocalContext.current.servicos.sirene
    val toque by sirene.toque.collectAsStateWithLifecycle()
    TelaApito((toque as? Sirene.Toque.DoApito)?.tipo, aoVoltar, sirene::apitar, sirene::parar)
}

data class AcoesMorse(val voltar: () -> Unit = {}, val transmitir: (texto: String, luz: Boolean, som: Boolean, repetir: Boolean) -> Unit = { _, _, _, _ -> }, val parar: () -> Unit = {})

@Composable
fun TelaMorse(transmitindo: Boolean, temLuz: Boolean, acoes: AcoesMorse) {
    var texto by rememberSaveable { mutableStateOf("SOS") }
    var luz by rememberSaveable { mutableStateOf(temLuz) }
    var som by rememberSaveable { mutableStateOf(true) }
    var repetir by rememberSaveable { mutableStateOf(true) }
    val leitor = remember { LeitorDeToques() }
    var lido by remember { mutableStateOf("" to "") }
    val codigo = remember(texto) { Morse.codificar(texto) }
    Tela(titulo = stringResource(R.string.morse_titulo), aoVoltar = acoes.voltar) {
        Parte(stringResource(R.string.morse_enviar))
        OutlinedTextField(value = texto, onValueChange = { texto = it }, label = { Text(stringResource(R.string.morse_texto)) }, modifier = Modifier.fillMaxWidth())
        Text(codigo.replace('.', '•').replace('-', '—'), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
        if (temLuz) Interruptor(stringResource(R.string.morse_luz), luz) { luz = it }
        Interruptor(stringResource(R.string.morse_som), som) { som = it }
        Interruptor(stringResource(R.string.morse_repetir), repetir) { repetir = it }
        if (transmitindo) GrandeBotao(stringResource(R.string.parar), cheio = false, aoTocar = acoes.parar)
        else GrandeBotao(stringResource(R.string.morse_transmitir), habilitado = codigo.isNotEmpty() && (luz || som)) { acoes.transmitir(texto, luz, som, repetir) }

        Parte(stringResource(R.string.morse_ler))
        Text(stringResource(R.string.morse_ler_texto), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.fillMaxWidth().height(160.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.large).pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val inicio = SystemClock.elapsedRealtime()
                    waitForUpOrCancellation()
                    leitor.toque(inicio, SystemClock.elapsedRealtime())
                    lido = leitor.sinais() to leitor.texto()
                }
            },
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.morse_toque_aqui), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.titleLarge) }
        if (lido.first.isNotEmpty()) {
            Text(lido.second, style = MaterialTheme.typography.headlineMedium)
            Text(lido.first.replace('.', '•').replace('-', '—'), fontFamily = FontFamily.Monospace)
            BotaoContorno(stringResource(R.string.morse_limpar)) { leitor.limpar(); lido = "" to "" }
        }
    }
}

@Composable
fun UsarMorse(aoVoltar: () -> Unit) {
    val servicos = LocalContext.current.servicos
    val toque by servicos.sirene.toque.collectAsStateWithLifecycle()
    val modo by servicos.lanterna.modo.collectAsStateWithLifecycle()
    TelaMorse(
        transmitindo = toque == Sirene.Toque.DoMorse || modo == Lanterna.Modo.MORSE, temLuz = servicos.lanterna.existe,
        AcoesMorse(
            voltar = aoVoltar,
            transmitir = { texto, luz, som, repetir ->
                val pausa = listOf(Morse.Pulso(false, 7))
                if (luz) servicos.lanterna.ligar(Lanterna.Modo.MORSE, Morse.pulsos(texto) + pausa, repetir = repetir)
                if (som) servicos.sirene.morse(texto, Lanterna.UNIDADE_SOS, repetir)
            },
            parar = { servicos.sirene.parar(); if (servicos.lanterna.modo.value == Lanterna.Modo.MORSE) servicos.lanterna.desligar() },
        ),
    )
}
