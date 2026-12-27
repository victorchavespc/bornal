package io.github.victorchavespc.bornal.som

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Uma voz instalada no celular. [pacote] é o motor dono dela, e [motor], o nome que a pessoa conhece. */
data class VozDoAparelho(val pacote: String, val motor: String, val nome: String) {
    val codigo get() = "$pacote|$nome"
}

/** As vozes em português que falam sem internet, de todos os motores instalados: a mais agradável é questão de ouvido. */
class VozesDoAparelho(private val contexto: Context) {
    suspend fun listar(): List<VozDoAparelho> = withContext(Dispatchers.Main) {
        val pacotes = contexto.packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
        pacotes.sortedByDescending { it.serviceInfo.packageName == Fala.GOOGLE }.flatMap { servico ->
            val pacote = servico.serviceInfo.packageName
            doMotor(pacote).map { VozDoAparelho(pacote, servico.loadLabel(contexto.packageManager).toString(), it.name) }
        }
    }

    private suspend fun doMotor(pacote: String): List<Voice> {
        val abriu = CompletableDeferred<Boolean>()
        val motor = TextToSpeech(contexto.applicationContext, { abriu.complete(it == TextToSpeech.SUCCESS) }, pacote)
        try {
            // Motor que não responde não prende a tela.
            if (withTimeoutOrNull(PRAZO) { abriu.await() } != true) return emptyList()
            return motor.noIdioma(Fala.PORTUGUES).filter { it.locale.country == Fala.PORTUGUES.country }
        } finally { motor.shutdown() }
    }

    private companion object { const val PRAZO = 6_000L }
}

/** Só as que já estão no celular. Primeiro as do mesmo país, da melhor para a pior. */
internal fun TextToSpeech.noIdioma(idioma: Locale): List<Voice> = runCatching { voices }.getOrNull().orEmpty().filter { voz ->
    voz.locale.language == idioma.language && !voz.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voz.features
}.sortedWith(compareByDescending<Voice> { idioma.country.isEmpty() || it.locale.country == idioma.country }.thenByDescending { it.quality }.thenBy { it.name })
