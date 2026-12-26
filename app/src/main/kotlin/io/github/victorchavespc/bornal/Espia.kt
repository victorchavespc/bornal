package io.github.victorchavespc.bornal

import android.os.Build
import android.util.Log
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.navigationevent.NavigationEventDispatcher

/** Passageiro, só para achar onde o "voltar" se perde: anota tudo o que o Android entrega ao app e em que situação ele estava. */
class Espia(private val verdadeiro: OnBackInvokedDispatcher, private val dono: () -> NavigationEventDispatcher) : OnBackInvokedDispatcher {
    private val trocados = HashMap<OnBackInvokedCallback, OnBackInvokedCallback>()

    override fun registerOnBackInvokedCallback(prioridade: Int, quem: OnBackInvokedCallback) {
        anotar("registrou $prioridade")
        verdadeiro.registerOnBackInvokedCallback(prioridade, trocados.getOrPut(quem) { if (quem is OnBackAnimationCallback) Escuta(quem) else quem })
    }

    override fun unregisterOnBackInvokedCallback(quem: OnBackInvokedCallback) {
        anotar("tirou")
        verdadeiro.unregisterOnBackInvokedCallback(trocados.remove(quem) ?: quem)
    }

    private fun anotar(o: String) { Log.i("BornalVoltar", "$o; situação ${dono().transitionState.value}; vez de ${dono().history.value.run { mergedHistory.getOrNull(currentIndex) }}") }

    private inner class Escuta(private val quem: OnBackAnimationCallback) : OnBackAnimationCallback {
        override fun onBackStarted(e: BackEvent) { anotar("começo antes"); quem.onBackStarted(e); anotar("começo depois") }
        override fun onBackProgressed(e: BackEvent) = quem.onBackProgressed(e)
        override fun onBackInvoked() { anotar("fim antes"); quem.onBackInvoked(); anotar("fim depois") }
        override fun onBackCancelled() { anotar("desistiu antes"); quem.onBackCancelled(); anotar("desistiu depois") }
    }

    companion object { val vale = Build.VERSION.SDK_INT >= 34 }
}
