package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Recado(val id: Long, val quem: String, val texto: String, val quando: Long)

/** Recados que todos na rede do Farol leem e escrevem. Com limites, para ninguém encher o celular de quem hospeda. */
class Mural(iniciais: List<Recado> = emptyList(), private val aoMudar: (List<Recado>) -> Unit = {}) {
    private val escritos = HashMap<String, ArrayDeque<Long>>()
    private var recados = iniciais.takeLast(MAIS_RECADOS)

    /** Do mais novo para o mais antigo. */
    @Synchronized fun todos(): List<Recado> = recados.asReversed()

    enum class Resultado { ESCRITO, VAZIO, DEPRESSA_DEMAIS }

    /** [de] identifica o aparelho só para conter excesso; não é guardado com o recado. */
    @Synchronized fun escrever(quem: String, texto: String, de: String, agora: Long): Resultado {
        val limpo = textoLimpo(texto, MAIOR_TEXTO, linhas = true)
        if (limpo.isEmpty()) return Resultado.VAZIO
        // Reenvio da mesma página não repete o recado.
        val nome = textoLimpo(quem, MAIOR_NOME, linhas = false)
        if (recados.lastOrNull()?.let { it.texto == limpo && it.quem == nome } == true) return Resultado.ESCRITO
        val vezes = escritos.getOrPut(de) { ArrayDeque() }
        while (vezes.isNotEmpty() && agora - vezes.first() > JANELA) vezes.removeFirst()
        if (vezes.size >= POR_JANELA) return Resultado.DEPRESSA_DEMAIS
        vezes.addLast(agora)
        if (escritos.size > 500) escritos.clear()
        recados = (recados + Recado((recados.maxOfOrNull { it.id } ?: 0) + 1, nome, limpo, agora)).takeLast(MAIS_RECADOS)
        aoMudar(recados)
        return Resultado.ESCRITO
    }

    @Synchronized fun apagar(id: Long) {
        recados = recados.filterNot { it.id == id }
        aoMudar(recados)
    }

    companion object {
        const val MAIOR_TEXTO = 500
        const val MAIOR_NOME = 40
        const val MAIS_RECADOS = 200
        const val POR_JANELA = 6
        const val JANELA = 60_000L

        private val FORMATO = Json { ignoreUnknownKeys = true }
        private val LISTA = ListSerializer(Recado.serializer())

        fun paraTexto(recados: List<Recado>): String = FORMATO.encodeToString(LISTA, recados)
        fun ler(texto: String): List<Recado> = FORMATO.decodeFromString(LISTA, texto)
    }
}

/** Caracteres que viram o texto ao contrário ou se passam por vazio. */
private val INVISIVEIS = setOf(CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR)

/** Texto escrito por outra pessoa, pronto para a tela: sem letras de controle e com no máximo [limite] letras. */
internal fun textoLimpo(texto: String, limite: Int, linhas: Boolean): String {
    val sem = texto.replace("\r", "").filter { it == '\n' && linhas || !it.isISOControl() && it.category !in INVISIVEIS }.trim()
    val curto = sem.take(limite)
    return if (curto.isNotEmpty() && curto.last().isHighSurrogate()) curto.dropLast(1) else curto
}
