package io.github.victorchavespc.bornal.som

import android.util.Log
import io.github.victorchavespc.bornal.nucleo.CorteDeFala
import io.github.victorchavespc.bornal.nucleo.Fita
import io.github.victorchavespc.bornal.nucleo.Transcricao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ditado pelo reconhecedor do Bornal. O texto aparece enquanto a pessoa fala: a cada pedaço novo de som, tudo o que ainda não é texto firme é
 * ouvido de novo, e a palavra que saiu pela metade se completa. O microfone fica aberto do começo ao fim, inclusive enquanto o reconhecedor carrega.
 */
class DitadoCorrido(
    private val escopo: CoroutineScope, private val ouvinte: Ditado.Ouvinte, private val escrever: suspend (som: ShortArray, idioma: String) -> String,
    private val leitura: CoroutineDispatcher = Dispatchers.IO, private val abrir: () -> FonteDeSom = ::MicrofoneDoCelular,
) : QuemEscreve {
    private var trabalho: Job? = null
    @Volatile private var parando = false

    override fun comecar(idioma: String, antes: String) {
        desligar()
        parando = false
        ouvinte.mudou(Ditado.Estado.PREPARANDO)
        trabalho = escopo.launch {
            val fala = Transcricao(antes)
            try { acompanhar(idioma, fala) } catch (saiu: CancellationException) {
                currentCoroutineContext().ensureActive()
                return@launch falhar(saiu)
            } catch (erro: Exception) {
                return@launch falhar(erro)
            } catch (erro: LinkageError) { // A parte nativa do motor não existe neste aparelho.
                return@launch falhar(erro)
            }
            trabalho = null
            if (fala.firme.isEmpty() || fala.firme == antes.trim()) ouvinte.falhou(Ditado.Motivo.NAO_OUVI) else ouvinte.terminou(fala.firme, parando)
        }
    }

    private fun falhar(erro: Throwable) {
        Log.w(MARCA, "Ditado do Bornal", erro)
        trabalho = null
        ouvinte.falhou(Ditado.Motivo.FALHOU)
    }

    private suspend fun acompanhar(idioma: String, fala: Transcricao) = coroutineScope {
        val fita = Fita()
        // Um aviso basta: quem lê pega de uma vez tudo o que chegou.
        val chegou = Channel<Unit>(Channel.CONFLATED)
        val microfone = launch { try { gravar(fita, chegou) } finally { chegou.close() } }
        var mudouEm = 0; var ultimo = ""; var disseAlgo = false
        while (chegou.receiveCatching().isSuccess && !parando) {
            fita.corte()?.let { onde -> fala.firmar(escrever(fita.ler(onde), idioma)); fita.soltar(onde); ultimo = "" }
            val ate = fita.guardados; val agora = fita.total
            val texto = escrever(fita.ler(ate), idioma)
            // Barulho faz a pontuação dançar; só palavra nova conta como fala.
            val letras = texto.filter(Char::isLetterOrDigit)
            if (letras != ultimo) { ultimo = letras; if (letras.isNotEmpty()) { mudouEm = agora; disseAlgo = true } }
            if (letras.isNotEmpty()) { fala.ouvir(texto); ouvinte.ouviu(fala.texto) }
            else if (ate > SEM_FALA) fita.soltar(ate - VESPERA)
            if ((agora - mudouEm) * CorteDeFala.QUADRO_MS >= if (disseAlgo) CALOU_MS else NAO_FALOU_MS) { microfone.cancel(); break }
        }
        if (parando) {
            // O fim da última palavra chegou depois da última leitura.
            microfone.join()
            fita.corte()?.let { onde -> fala.firmar(escrever(fita.ler(onde), idioma)); fita.soltar(onde) }
            val resto = escrever(fita.ler(), idioma)
            if (resto.any(Char::isLetterOrDigit)) fala.ouvir(resto)
        }
        fala.firmar()
    }

    private suspend fun gravar(fita: Fita, chegou: Channel<Unit>) = withContext(leitura) {
        abrir().use { fonte ->
            val quadro = ShortArray(CorteDeFala.QUADRO)
            var quadros = 0
            // Quem toca em parar ainda está acabando a última sílaba.
            var sobra = DEPOIS_DE_PARAR
            while (!parando || sobra-- > 0) {
                currentCoroutineContext().ensureActive()
                check(fonte.ler(quadro)) { "O microfone parou" }
                fita.gravar(quadro)
                if (quadros++ == 0) escopo.launch { if (!parando) ouvinte.mudou(Ditado.Estado.OUVINDO) }
                if (quadros % 3 == 0) { val forca = fita.forca; escopo.launch { ouvinte.som(forca) } }
                if (quadros % PASSO == 0 && !parando) chegou.trySend(Unit)
            }
        }
        Unit
    }

    override fun parar() { if (trabalho?.isActive == true && !parando) { parando = true; ouvinte.mudou(Ditado.Estado.TERMINANDO) } }

    override fun desligar() { trabalho?.cancel(); trabalho = null }

    private companion object {
        const val MARCA = "Ditado"
        /** De quanto em quanto som o texto se renova, em quadros: 400 milésimos. */
        const val PASSO = 20
        const val DEPOIS_DE_PARAR = 10
        /** Dez segundos sem uma palavra: só o último segundo e meio fica, para o caso de ser o começo dela. */
        const val SEM_FALA = 500
        const val VESPERA = 75
        /** Tanto tempo sem palavra nova, a pessoa já terminou. */
        const val CALOU_MS = 6_000
        const val NAO_FALOU_MS = 12_000
    }
}
