package io.github.victorchavespc.bornal.nucleo

/** O pedido para a IA escrever o que a pessoa falou, e a conferência do que ela devolve. */
object FalaEscrita {
    /** Texto recomendado por quem fez o modelo. [idioma]: "pt-BR", "es"... */
    fun pedido(idioma: String): String {
        val nome = NOMES[idioma.substringBefore('-').lowercase()] ?: idioma
        return """Transcribe the following speech segment in $nome into $nome text.

Follow these specific instructions for formatting the output:
* Only output the transcription, with no newlines.
* When transcribing numbers, write the digits, i.e. write 1.7 and not one point seven, and write 3 instead of three."""
    }

    fun atende(idioma: String) = idioma.substringBefore('-').lowercase() in NOMES

    /** Ninguém fala mais que isto: o limite corta a IA que entrou em círculo. */
    fun limite(milesimos: Int) = 24 + milesimos * 9 / 1000

    /** O que a pessoa disse, ou nulo quando a IA inventou: repetiu em círculo, comentou o som ou escreveu mais do que caberia no tempo. */
    fun conferir(resposta: String, milesimos: Int): String? {
        val texto = resposta.replace(Regex("\\s+"), " ").trim().replace(ROTULO, "").trim().removeSurrounding("\"").removeSurrounding("“", "”").trim()
        val palavras = texto.lowercase().split(' ').map { p -> p.filter(Char::isLetterOrDigit) }.filter(String::isNotEmpty)
        return when {
            palavras.isEmpty() || COMENTARIO.containsMatchIn(texto) -> null
            palavras.size > 3 + milesimos * 6 / 1000 -> null
            emCirculo(palavras) -> null
            else -> texto
        }
    }

    /** O mesmo pedaço, de uma a seis palavras, oito vezes seguidas ou mais. Quem grita "socorro" repete, mas não tanto. */
    private fun emCirculo(palavras: List<String>): Boolean = (1..6).any { tamanho ->
        var vezes = 1
        (tamanho..palavras.size - tamanho step tamanho).any { i ->
            vezes = if (palavras.subList(i, i + tamanho) == palavras.subList(i - tamanho, i)) vezes + 1 else 1
            vezes >= 8
        }
    }

    private val ROTULO = Regex("^(aqui est[áa] )?(a )?(transcri(ção|cao)|transcription)[^:]{0,60}:\\s*", RegexOption.IGNORE_CASE)
    private val COMENTARIO = Regex("^((a )?transcri|\\[|\\(|<|desculpe|sinto muito|n[ãa]o (há|foi possível|consigo|é possível) (fala|transcrever|ouvir|áudio)|i'?m sorry|sorry,|the audio|o áudio (está|não))", RegexOption.IGNORE_CASE)
    private val NOMES = mapOf(
        "pt" to "Portuguese (Brazil)", "en" to "English", "es" to "Spanish", "fr" to "French", "it" to "Italian", "de" to "German",
        "zh" to "Mandarin Chinese", "ja" to "Japanese", "ko" to "Korean", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi", "uk" to "Ukrainian", "nl" to "Dutch", "pl" to "Polish", "tr" to "Turkish",
    )
}
