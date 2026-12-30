package io.github.victorchavespc.bornal.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.impressao.Impressora
import io.github.victorchavespc.bornal.impressao.Impresso
import io.github.victorchavespc.bornal.impressao.Impressos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Manda ao papel o que a tela pedir. Nulo onde o aparelho não imprime: lá o botão some. */
@Composable
internal fun lembrarImprimir(): ((Impressos.() -> Impresso) -> Unit)? {
    val janela = LocalActivity.current ?: return null
    val escopo = rememberCoroutineScope()
    return remember(janela) {
        var montando = false
        if (!Impressora.existe(janela)) null else { montar ->
            if (!montando) escopo.launch {
                montando = true
                // Um assunto inteiro tem dezenas de folhas: montar aqui travaria a tela.
                try {
                    val impresso = withContext(Dispatchers.Default) { Impressos(janela).montar() }
                    if (!Impressora.imprimir(janela, impresso)) Toast.makeText(janela, R.string.leitor_sem_webview, Toast.LENGTH_LONG).show()
                } finally { montando = false }
            }
        }
    }
}

@Composable
fun BotaoImprimir(texto: String = stringResource(R.string.imprimir), aoTocar: () -> Unit) = BotaoContorno(texto, icone = R.drawable.ic_imprimir, aoTocar = aoTocar)
