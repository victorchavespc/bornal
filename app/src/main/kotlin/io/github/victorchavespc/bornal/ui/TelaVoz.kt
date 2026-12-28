package io.github.victorchavespc.bornal.ui

import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.VozGravada
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.som.Ritmo
import io.github.victorchavespc.bornal.som.VozDoAparelho
import io.github.victorchavespc.bornal.som.VozNatural
import io.github.victorchavespc.bornal.som.VozesDoAparelho
import kotlinx.coroutines.launch

/** Um pacote do próprio Bornal, como a voz e o ditado: baixado ou não, e se há espaço para ele. */
data class PacoteNaTela(val pacote: Pacote, val guardado: Boolean, val baixa: Baixa? = null, val cabe: Boolean = true, val soWifi: Boolean = true)

/** [natural] nula enquanto não há gravação publicada. [vozes] nulas enquanto o aparelho responde. [falando]: o código da voz que está dando a amostra. */
data class DadosVoz(val vozes: List<VozDoAparelho>?, val escolhida: String?, val falando: String? = null, val ritmo: Ritmo = Ritmo.NORMAL, val natural: PacoteNaTela? = null)

data class AcoesVoz(val voltar: () -> Unit = {}, val escolher: (VozDoAparelho) -> Unit = {}, val mudarRitmo: (Ritmo) -> Unit = {}, val maisVozes: () -> Unit = {},
    val baixar: () -> Unit = {}, val usarNatural: () -> Unit = {}, val apagarNatural: () -> Unit = {}, val baixas: AcoesBiblioteca = AcoesBiblioteca())

/** Qual voz lê os passos e as respostas. Tocar numa voz escolhe e já dá uma amostra: é de ouvido que se decide. */
@Composable
fun TelaVoz(dados: DadosVoz, acoes: AcoesVoz) = Tela(titulo = stringResource(R.string.voz_titulo), aoVoltar = acoes.voltar) {
    Text(stringResource(R.string.voz_texto))
    dados.natural?.let { Natural(it, dados, acoes) }
    val vozes = dados.vozes
    if (vozes == null) Trabalhando(stringResource(R.string.voz_procurando))
    else if (vozes.isEmpty()) Cartao(tom = Tom.AVISO) { Text(stringResource(R.string.voz_nenhuma)) }
    else vozes.groupBy { it.pacote }.values.forEach { doMotor ->
        Parte(doMotor.first().motor)
        Grupo { doMotor.forEachIndexed { i, voz ->
            LinhaDeTocar(stringResource(R.string.voz_numero, i + 1), stringResource(if (voz.codigo == dados.escolhida) R.string.voz_em_uso else R.string.voz_ouvir), voz.codigo == dados.falando) { acoes.escolher(voz) }
        } }
    }
    Parte(stringResource(R.string.voz_ritmo))
    Seletor(Ritmo.entries.map { stringResource(it.nome) }, dados.ritmo.ordinal) { acoes.mudarRitmo(Ritmo.entries[it]) }
    BotaoContorno(stringResource(R.string.voz_mais), icone = R.drawable.ic_baixar, aoTocar = acoes.maisVozes)
    Miudo(stringResource(R.string.voz_mais_texto))
}

@Composable
fun UsarVoz(voltar: () -> Unit) {
    val contexto = LocalContext.current
    val servicos = contexto.servicos
    val fala = servicos.fala
    val falando by fala.falando.collectAsStateWithLifecycle()
    var escolhida by remember { mutableStateOf(servicos.ajustes.vozEscolhida) }
    var ritmo by remember { mutableStateOf(servicos.ajustes.ritmoDaVoz) }
    // Quem foi instalar uma voz nos ajustes do Android a encontra aqui na volta.
    var visita by remember { mutableIntStateOf(0) }
    val vozes by produceState<List<VozDoAparelho>?>(null, visita) { value = VozesDoAparelho(contexto).listar() }
    LifecycleResumeEffect(Unit) { visita++; onPauseOrDispose { fala.calar() } }
    val emUso = vozes?.let { todas -> todas.firstOrNull { it.codigo == escolhida } ?: todas.firstOrNull() }
    fun provar() { fala.recomecar(); fala.falar(VozGravada.AMOSTRA) }
    val gravada by servicos.vozNatural.estado.collectAsStateWithLifecycle()
    val fila by servicos.downloads.fila.collectAsStateWithLifecycle()
    val soWifi by servicos.ajustes.soWifi.collectAsStateWithLifecycle()
    val livre by produceState(Long.MAX_VALUE, gravada) { value = servicos.armazenamento.livre() }
    val natural = VozGravada.ATUAL?.let { pacote -> PacoteNaTela(pacote, gravada is VozNatural.Estado.Pronta, fila.firstOrNull { it.pacote.id == pacote.id }, livre > pacote.tamanho * 2, soWifi) }
    val usando = if (escolhida == null && natural?.guardado == true) NATURAL else emUso?.codigo
    val avisos = lembrarPedidoDeAvisos()
    TelaVoz(
        DadosVoz(vozes, usando, usando.takeIf { falando }, ritmo, natural),
        AcoesVoz(
            voltar,
            escolher = { voz -> if (falando && voz.codigo == usando) fala.calar() else { escolhida = voz.codigo; servicos.ajustes.vozEscolhida = voz.codigo; provar() } },
            mudarRitmo = { ritmo = it; servicos.ajustes.ritmoDaVoz = it; provar() },
            // Quem baixa quer ouvi-la: a voz do celular que estava escolhida deixa de valer.
            baixar = { avisos(); escolhida = null; servicos.ajustes.vozEscolhida = null; natural?.let { servicos.downloads.pedir(listOf(it.pacote)) } },
            usarNatural = { if (falando && usando == NATURAL) fala.calar() else { escolhida = null; servicos.ajustes.vozEscolhida = null; provar() } },
            apagarNatural = { fala.calar(); servicos.escopo.launch { servicos.armazenamento.apagar(VozGravada.CAMINHO) } },
            baixas = servicos.acoesDeBaixa(),
            maisVozes = { contexto.abrir(Intent(AJUSTES_DE_VOZ)) },
        ),
    )
}

/** O código da voz gravada, que não é de motor nenhum do Android. */
private const val NATURAL = "natural"

@Composable
private fun Natural(natural: PacoteNaTela, dados: DadosVoz, acoes: AcoesVoz) {
    val contexto = LocalContext.current
    var apagando by rememberSaveable { mutableStateOf(false) }
    Parte(stringResource(R.string.voz_natural))
    when {
        natural.guardado -> {
            Grupo { LinhaDeTocar(stringResource(R.string.voz_natural_nome), stringResource(if (dados.escolhida == NATURAL) R.string.voz_em_uso else R.string.voz_ouvir), dados.falando == NATURAL, acoes.usarNatural) }
            BotaoLeve(stringResource(R.string.voz_natural_apagar, contexto.tamanhoLegivel(natural.pacote.tamanho)), perigo = true) { apagando = true }
        }
        natural.baixa != null -> CartaoDeBaixa(natural.baixa, false, natural.soWifi, acoes.baixas)
        else -> Cartao {
            Text(stringResource(R.string.voz_natural_texto))
            if (natural.cabe) BotaoCheio(stringResource(R.string.modelo_baixar, contexto.tamanhoLegivel(natural.pacote.tamanho)), icone = R.drawable.ic_baixar, aoTocar = acoes.baixar)
            else Text(stringResource(R.string.modelo_sem_espaco, contexto.tamanhoLegivel(natural.pacote.tamanho)), color = MaterialTheme.colorScheme.error)
        }
    }
    if (apagando) Confirmar(stringResource(R.string.voz_natural_apagar_pergunta), stringResource(R.string.modelo_apagar), { apagando = false }) { apagando = false; acoes.apagarNatural() }
}

/** A tela do Android onde se baixam vozes. O endereço existe em todo aparelho, mas não tem nome público no SDK. */
private const val AJUSTES_DE_VOZ = "com.android.settings.TTS_SETTINGS"
