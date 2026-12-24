package io.github.victorchavespc.bornal.nucleo

/** Telefones de emergência de um país; cada lista pode ter mais de um número, ou nenhum. */
data class PaisDeViagem(
    /** Código de duas letras (ISO 3166). O nome vem do próprio Android, em português. */
    val codigo: String,
    val geral: List<String>, val ambulancia: List<String>, val bombeiros: List<String>, val policia: List<String>,
    val aviso: String?,
) {
    companion object {
        /** Uma linha por país: `código|geral|ambulância|bombeiros|polícia|aviso`, com `/` entre números. */
        fun ler(texto: String): List<PaisDeViagem> = texto.lines().filter(String::isNotBlank).map { linha ->
            val campos = linha.split("|")
            require(campos.size == 6 && campos[0].length == 2) { "Linha de telefone inválida: $linha" }
            fun numeros(i: Int) = campos[i].split("/").filter(String::isNotBlank)
            PaisDeViagem(campos[0], numeros(1), numeros(2), numeros(3), numeros(4), campos[5].ifBlank { null })
        }
    }
}

/** As mesmas frases, na mesma ordem, em um idioma. */
data class Idioma(val codigo: String, val nome: String, val frases: List<String>) {
    companion object {
        const val PORTUGUES = "pt"

        /** Cada idioma começa por `# código Nome`; depois, uma frase por linha. */
        fun ler(texto: String): List<Idioma> {
            val idiomas = mutableListOf<Idioma>()
            texto.lines().filter(String::isNotBlank).forEach { linha ->
                if (linha.startsWith("# ")) {
                    val (codigo, nome) = linha.removePrefix("# ").split(" ", limit = 2)
                    idiomas += Idioma(codigo, nome, emptyList())
                } else idiomas[idiomas.lastIndex] = idiomas.last().let { it.copy(frases = it.frases + linha) }
            }
            require(idiomas.map { it.frases.size }.distinct().size == 1) { "Há idioma com frase faltando" }
            return idiomas
        }
    }
}
