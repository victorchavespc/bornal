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

/** As frases de um assunto, pela posição delas. */
data class AssuntoDeFrases(val nome: String, val frases: IntRange)

/** As mesmas frases, na mesma ordem, em um idioma. Só o português diz os [assuntos]: valem para todos. */
data class Idioma(val codigo: String, val nome: String, val frases: List<String>, val assuntos: List<AssuntoDeFrases> = emptyList()) {
    companion object {
        const val PORTUGUES = "pt"

        /** Cada idioma começa por `# código Nome`; depois, uma frase por linha. No português, `## Assunto` abre cada parte. */
        fun ler(texto: String): List<Idioma> {
            val idiomas = mutableListOf<Idioma>()
            fun mudar(como: (Idioma) -> Idioma) { idiomas[idiomas.lastIndex] = como(idiomas.last()) }
            texto.lines().filter(String::isNotBlank).forEach { linha ->
                when {
                    linha.startsWith("# ") -> {
                        val (codigo, nome) = linha.removePrefix("# ").split(" ", limit = 2)
                        idiomas += Idioma(codigo, nome, emptyList())
                    }
                    linha.startsWith("## ") -> mudar { it.copy(assuntos = it.assuntos + AssuntoDeFrases(linha.removePrefix("## "), it.frases.size until it.frases.size)) }
                    else -> mudar { idioma ->
                        val aberto = idioma.assuntos.lastOrNull()
                        val assuntos = if (aberto == null) emptyList() else idioma.assuntos.dropLast(1) + aberto.copy(frases = aberto.frases.first..idioma.frases.size)
                        idioma.copy(frases = idioma.frases + linha, assuntos = assuntos)
                    }
                }
            }
            require(idiomas.map { it.frases.size }.distinct().size == 1) { "Há idioma com frase faltando" }
            return idiomas
        }
    }
}
