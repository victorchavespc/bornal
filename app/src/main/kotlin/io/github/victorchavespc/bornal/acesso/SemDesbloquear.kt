package io.github.victorchavespc.bornal.acesso

import android.content.Context
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.victorchavespc.bornal.Janela
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.ui.FichaParaLer
import io.github.victorchavespc.bornal.ui.Rota
import io.github.victorchavespc.bornal.ui.Tela
import io.github.victorchavespc.bornal.ui.discar
import io.github.victorchavespc.bornal.ui.telasDeSocorro

/**
 * SOCORRO e ficha médica por cima da tela de bloqueio. Qualquer um com o celular na mão chega aqui:
 * de dado pessoal, só entra a ficha que a pessoa marcou para isso. Não há caminho daqui para o resto do app.
 */
class SemDesbloquear : Janela() {
    enum class Destino { SOCORRO, FICHA }

    private var destino by mutableStateOf(Destino.SOCORRO)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        ler(intent)
    }

    override fun onNewIntent(pedido: Intent) {
        super.onNewIntent(pedido)
        ler(pedido)
    }

    private fun ler(pedido: Intent) { destino = Destino.entries.firstOrNull { it.name == pedido.getStringExtra(DESTINO) } ?: Destino.SOCORRO }

    @Composable override fun Conteudo() {
        val guias by servicos.guias.collectAsStateWithLifecycle()
        key(destino) {
            val navegacao = rememberNavController()
            val voltar: () -> Unit = { if (!navegacao.popBackStack()) finish() }
            NavHost(navegacao, startDestination = if (destino == Destino.FICHA) FICHA else Rota.SOCORRO) {
                telasDeSocorro({ guias }, voltar, abrir = { navegacao.navigate(it) { launchSingleTop = true } })
                composable(FICHA) { FichasLiberadas(voltar) }
            }
        }
    }

    companion object {
        private const val DESTINO = "destino"
        private const val FICHA = "ficha-liberada"

        fun tela(contexto: Context, destino: Destino): Intent =
            Intent(contexto, SemDesbloquear::class.java).putExtra(DESTINO, destino.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

@Composable
private fun FichasLiberadas(aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val fichas by remember { contexto.servicos.pessoais.observar(Tipo.FICHA) }.collectAsStateWithLifecycle(null)
    fichas?.let { guardadas -> TelaFichasLiberadas(guardadas.map { it.valor }, aoVoltar, contexto::discar) }
}

/** Recebe todas e mostra só as que a pessoa liberou. */
@Composable
fun TelaFichasLiberadas(fichas: List<Ficha>, aoVoltar: () -> Unit, aoLigar: (String) -> Unit) = Tela(titulo = stringResource(R.string.ficha_titulo), aoVoltar = aoVoltar) {
    val liberadas = fichas.filter { it.naTelaBloqueada }
    if (liberadas.isEmpty()) Text(stringResource(R.string.ficha_nenhuma_liberada))
    liberadas.forEach { FichaParaLer(it, aoLigar) }
}
