package io.github.victorchavespc.bornal.nucleo

/** Resumo da ficha médica que cabe numa etiqueta NFC. As etiquetas comuns guardam de 137 a 868 letras. */
object Etiqueta {
    /** [partes] na ordem de importância. O que não cabe sai do fim; a parte que ficou no limite é cortada com reticências. */
    fun montar(partes: List<String>, cabe: Int): String {
        val linhas = partes.map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        val saida = StringBuilder()
        for (linha in linhas) {
            val inicio = if (saida.isEmpty()) "" else "\n"
            val sobra = cabe - saida.toString().bytes() - inicio.length
            if (linha.bytes() <= sobra) { saida.append(inicio).append(linha); continue }
            val corte = linha.cortar(sobra - RETICENCIAS.bytes())
            if (corte.length >= MENOR_PEDACO) saida.append(inicio).append(corte.trimEnd()).append(RETICENCIAS)
            break
        }
        return saida.toString()
    }

    private fun String.bytes() = toByteArray().size

    private fun String.cortar(limite: Int): String {
        var fim = length
        while (fim > 0 && (substring(0, fim).bytes() > limite || this[fim - 1].isHighSurrogate())) fim--
        return substring(0, fim)
    }

    private const val RETICENCIAS = "…"
    private const val MENOR_PEDACO = 8
}
