package io.github.victorchavespc.bornal.nucleo

/** Uma resposta possível da triagem e o guia a que ela leva. */
data class Opcao(val guia: String, val rotulo: String)

/** Uma situação de "O que está acontecendo?". Com uma opção só, leva direto ao guia. */
data class Situacao(val titulo: String, val opcoes: List<Opcao>)

object Triagem {
    const val RCP = "parada-cardiaca"

    fun ler(texto: String): List<Situacao> {
        val situacoes = mutableListOf<Pair<String, MutableList<Opcao>>>()
        texto.lines().map(String::trim).filter(String::isNotEmpty).forEach { linha ->
            if (linha.startsWith("# ")) situacoes += linha.drop(2) to mutableListOf()
            else {
                val partes = linha.split("|").map(String::trim)
                require(partes.size == 2 && partes.none(String::isEmpty) && situacoes.isNotEmpty()) { "Linha errada na triagem: $linha" }
                situacoes.last().second += Opcao(partes[0], partes[1])
            }
        }
        return situacoes.map { (titulo, opcoes) ->
            require(opcoes.isNotEmpty()) { "Situação sem opção: $titulo" }
            Situacao(titulo, opcoes)
        }
    }
}

/** O que a pessoa pode dizer durante o passo a passo. */
enum class Comando(private vararg val falas: String) {
    REPETIR("repetir", "repete", "repita", "de novo", "outra vez"),
    ANTERIOR("voltar", "volta", "volte", "anterior"),
    PROXIMO("proximo", "proxima", "avancar", "avanca", "avance", "seguinte", "continuar", "continua", "pronto");

    companion object {
        /** Vale o último comando dito: o reconhecimento devolve a frase inteira, não só a palavra nova. */
        fun de(fala: String): Comando? {
            val texto = " " + fala.semAcento().replace(Regex("[^a-z]+"), " ").trim() + " "
            return entries.map { comando -> comando to comando.falas.maxOf { texto.lastIndexOf(" $it ") } }
                .filter { it.second >= 0 }.maxByOrNull { it.second }?.first
        }
    }
}
