package io.github.victorchavespc.bornal.nucleo

/**
 * O texto que se forma enquanto a pessoa fala. O reconhecimento entrega em pedaços e recomeça a cada pausa;
 * aqui os pedaços viram um texto só, e uma pausa para pensar não apaga nem encerra nada.
 */
class Transcricao(antes: String = "") {
    /** O que já não muda mais. */
    var firme = antes.trim(); private set
    private var parcial = ""

    val texto: String get() = juntar(firme, parcial)

    /** O trecho que ainda está sendo ouvido: cada chamada troca a anterior. */
    fun ouvir(trecho: String) { if (trecho.isNotBlank()) parcial = trecho.trim() }

    /** O trecho acabou. Sem texto final, vale o último parcial: melhor quase certo que perdido. */
    fun firmar(trecho: String = "") {
        firme = juntar(firme, trecho.trim().ifEmpty { parcial })
        parcial = ""
    }

    private fun juntar(antes: String, novo: String): String = when {
        novo.isEmpty() -> antes
        antes.isEmpty() -> novo.replaceFirstChar(Char::uppercaseChar)
        // Alguns aparelhos devolvem tudo desde o começo, e não só o pedaço novo.
        novo.length >= antes.length && novo.startsWith(antes, ignoreCase = true) -> antes + novo.drop(antes.length)
        antes.last() in FIM_DE_FRASE -> "$antes ${novo.replaceFirstChar(Char::uppercaseChar)}"
        else -> "$antes $novo"
    }

    private companion object { const val FIM_DE_FRASE = ".?!…" }
}
