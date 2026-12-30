package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.semAcento

/** Tudo o que aparece na aba Ferramentas. Só entra aqui o que já funciona. */
enum class Ferramenta(
    val rota: String,
    @param:StringRes val titulo: Int,
    @param:StringRes val palavras: Int,
    @param:DrawableRes val icone: Int,
    val grupo: Grupo,
    /** Nome mais curto, para o atalho. */
    @param:StringRes val curto: Int? = null,
) {
    RCP("rcp", R.string.rcp_titulo, R.string.rcp_palavras, R.drawable.ic_rcp, Grupo.SOCORRO),
    TELEFONES("telefones", R.string.telefones_titulo, R.string.telefones_palavras, R.drawable.ic_mundo, Grupo.SOCORRO),
    HOSPITAL("${Rota.PERTO}?soro=&tipos=1-2", R.string.hospital_titulo, R.string.hospital_palavras, R.drawable.ic_hospital, Grupo.SOCORRO, R.string.hospital_curto),
    SORO("${Rota.PERTO}?soro=todos&tipos=", R.string.soro_titulo, R.string.soro_palavras, R.drawable.ic_soro, Grupo.SOCORRO),
    FRASES("frases", R.string.frases_titulo, R.string.frases_palavras, R.drawable.ic_frases, Grupo.SOCORRO, R.string.frases_curto),
    RESPIRACAO("respiracao", R.string.respiracao_titulo, R.string.respiracao_palavras, R.drawable.ic_respiracao, Grupo.SOCORRO),
    PLANTA("planta", R.string.planta_titulo, R.string.planta_palavras, R.drawable.ic_planta, Grupo.SOCORRO),
    LANTERNA("lanterna", R.string.lanterna_titulo, R.string.lanterna_palavras, R.drawable.ic_lanterna, Grupo.SINAL),
    APITO("apito", R.string.apito_titulo, R.string.apito_palavras, R.drawable.ic_apito, Grupo.SINAL),
    MORSE("morse", R.string.morse_titulo, R.string.morse_palavras, R.drawable.ic_morse, Grupo.SINAL),
    SINAL_RADIO("sinal-por-radio", R.string.sinal_titulo, R.string.sinal_palavras, R.drawable.ic_sinal, Grupo.SINAL, R.string.sinal_curto),
    BUSSOLA("bussola", R.string.bussola_titulo, R.string.bussola_palavras, R.drawable.ic_bussola, Grupo.ORIENTACAO),
    SOL("sol", R.string.sol_titulo, R.string.sol_palavras, R.drawable.ic_sol, Grupo.ORIENTACAO),
    CEU("ceu", R.string.ceu_titulo, R.string.ceu_palavras, R.drawable.ic_ceu, Grupo.ORIENTACAO),
    AGUA("agua", R.string.agua_titulo, R.string.agua_palavras, R.drawable.ic_agua, Grupo.AGUA_E_TEMPO, R.string.agua_curto),
    RAIO("raio", R.string.raio_titulo, R.string.raio_palavras, R.drawable.ic_raio, Grupo.AGUA_E_TEMPO),
    BAROMETRO("barometro", R.string.barometro_titulo, R.string.barometro_palavras, R.drawable.ic_barometro, Grupo.AGUA_E_TEMPO),
    NIVEL("nivel", R.string.nivel_titulo, R.string.nivel_palavras, R.drawable.ic_nivel, Grupo.AGUA_E_TEMPO),
    RADIACAO("radiacao", R.string.radiacao_titulo, R.string.radiacao_palavras, R.drawable.ic_radiacao, Grupo.AGUA_E_TEMPO),
    CONVERSOR("conversor", R.string.conversor_titulo, R.string.conversor_palavras, R.drawable.ic_conversor, Grupo.AGUA_E_TEMPO),
    PANE("modo-pane", R.string.pane_titulo, R.string.pane_palavras, R.drawable.ic_pane, Grupo.PREPARO),
    GUARDIAO("guardiao", R.string.guardiao_titulo, R.string.guardiao_palavras, R.drawable.ic_guardiao, Grupo.PREPARO),
    ENSAIO("ensaio", R.string.ensaio_titulo, R.string.ensaio_palavras, R.drawable.ic_ensaio, Grupo.PREPARO),
    CONVERSAS("conversas", R.string.conversas_titulo, R.string.conversas_palavras, R.drawable.ic_conversa, Grupo.COMPARTILHAR, R.string.conversas_curto),
    FAROL("farol", R.string.farol_titulo, R.string.farol_palavras, R.drawable.ic_farol, Grupo.COMPARTILHAR),
    PASSAR("passar", R.string.passar_titulo, R.string.passar_palavras, R.drawable.ic_passar, Grupo.COMPARTILHAR),
    FICHA("ficha", R.string.ficha_titulo, R.string.ficha_palavras, R.drawable.ic_ficha, Grupo.PESSOAL),
    COFRE("cofre", R.string.cofre_titulo, R.string.cofre_palavras, R.drawable.ic_cofre, Grupo.PESSOAL, R.string.cofre_curto),
    ETIQUETA("etiqueta", R.string.etiqueta_titulo, R.string.etiqueta_palavras, R.drawable.ic_etiqueta, Grupo.PESSOAL, R.string.etiqueta_curto),
    PLANO("plano", R.string.plano_titulo, R.string.plano_palavras, R.drawable.ic_familia, Grupo.PESSOAL),
    MANTIMENTOS("mantimentos", R.string.mantimentos_titulo, R.string.mantimentos_palavras, R.drawable.ic_mantimentos, Grupo.PESSOAL),
    NOTAS("notas", R.string.notas_titulo, R.string.notas_palavras, R.drawable.ic_notas, Grupo.PESSOAL),
    PACIENCIA("paciencia", R.string.paciencia_titulo, R.string.paciencia_palavras, R.drawable.ic_paciencia, Grupo.JOGOS),
    SUDOKU("sudoku", R.string.sudoku_titulo, R.string.sudoku_palavras, R.drawable.ic_sudoku, Grupo.JOGOS),
    XADREZ("xadrez", R.string.xadrez_titulo, R.string.xadrez_palavras, R.drawable.ic_xadrez, Grupo.JOGOS),
    DAMAS("damas", R.string.damas_titulo, R.string.damas_palavras, R.drawable.ic_damas, Grupo.JOGOS),
    ;

    enum class Grupo(@param:StringRes val titulo: Int) {
        SOCORRO(R.string.grupo_socorro), SINAL(R.string.grupo_sinal), ORIENTACAO(R.string.grupo_orientacao),
        AGUA_E_TEMPO(R.string.grupo_agua_e_tempo), PREPARO(R.string.grupo_preparo), COMPARTILHAR(R.string.grupo_compartilhar), PESSOAL(R.string.grupo_pessoal), JOGOS(R.string.grupo_jogos),
    }

    companion object {
        /** A que um guia cita. O teste cobra que exista. */
        fun daRota(nome: String) = entries.first { it.rota.substringBefore('?') == nome || it.name.lowercase() == nome }

        val ATALHOS = listOf(LANTERNA, BUSSOLA, AGUA, HOSPITAL, FRASES)

        fun procurar(consulta: String, nomes: Map<Ferramenta, String>): List<Ferramenta> {
            val termos = consulta.semAcento().split(Regex("[^a-z0-9]+")).filter { it.length > 2 }
            if (termos.isEmpty()) return emptyList()
            return entries.filter { ferramenta ->
                val palavras = nomes[ferramenta].orEmpty().semAcento().split(Regex("[^a-z0-9]+"))
                termos.all { termo -> palavras.any { it.startsWith(termo) } }
            }
        }
    }
}

private val Ferramenta.Grupo.papel get() = when (this) {
    Ferramenta.Grupo.SOCORRO -> Papel.BARRO
    Ferramenta.Grupo.SINAL -> Papel.MILHO
    Ferramenta.Grupo.ORIENTACAO -> Papel.RUMO
    Ferramenta.Grupo.AGUA_E_TEMPO -> Papel.RIO
    Ferramenta.Grupo.PREPARO -> Papel.MANDACARU
    Ferramenta.Grupo.COMPARTILHAR -> Papel.TEMPORAL
    Ferramenta.Grupo.PESSOAL -> Papel.FLOR
    Ferramenta.Grupo.JOGOS -> Papel.COURO
}

@Composable
fun TelaFerramentas(aoAbrir: (Ferramenta) -> Unit) {
    val letra = LocalDensity.current.fontScale
    val livre = minOf(LocalWindowInfo.current.containerDpSize.width - LocalEspacoDoTrilho.current, LARGURA_LARGA)
    val porLinha = (livre / (200.dp * letra.coerceAtLeast(1f))).toInt().coerceIn(if (letra > 1.3f) 1 else 2, 4)
    val grupos = remember { Ferramenta.entries.groupBy { it.grupo }.toSortedMap() }
    TelaLista(titulo = stringResource(R.string.aba_ferramentas), entre = 10.dp, largura = if (telaDeTablet()) LARGURA_LARGA else LARGURA_MAXIMA) {
        grupos.forEach { (grupo, ferramentas) ->
            item(key = grupo.name, contentType = "parte") { NaLargura { Parte(stringResource(grupo.titulo)) } }
            items(ferramentas.chunked(porLinha), key = { it.first().name }, contentType = { "linha" }) { linha ->
                NaLargura {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        linha.forEach { Peca(it, Modifier.weight(1f).fillMaxHeight()) { aoAbrir(it) } }
                        repeat(porLinha - linha.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Peca(ferramenta: Ferramenta, modifier: Modifier, aoTocar: () -> Unit) = Surface(
    onClick = aoTocar, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface, modifier = modifier,
) {
    Row(Modifier.heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Selo(ferramenta.icone, ferramenta.grupo.papel)
        Text(stringResource(ferramenta.titulo), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleSmall)
    }
}
