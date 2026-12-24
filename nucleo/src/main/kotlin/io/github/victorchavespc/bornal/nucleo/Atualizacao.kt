package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Conteúdo do versao.json publicado em cada Release. */
@Serializable
data class ManifestoVersao(
    val pacote: String,
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val url: String,
    val tamanho: Long,
    val sha256: String,
    val novidades: List<String> = emptyList(),
) {
    companion object {
        private val FORMATO = Json { ignoreUnknownKeys = true }
        fun ler(texto: String): ManifestoVersao = FORMATO.decodeFromString(serializer(), texto)
    }
}

sealed interface Avaliacao {
    data class Baixar(val manifesto: ManifestoVersao) : Avaliacao
    data object EmDia : Avaliacao
    data class Recusar(val motivo: String) : Avaliacao
}

/** O que está acontecendo no app e impede uma atualização. */
enum class Ocupacao { SOCORRO, RCP, NAVEGACAO, TRILHA, FAROL, CHAT, BUSCA, SINAL, COPIA, MODO_PANE }

object RegrasAtualizacao {
    const val PACOTE = "io.github.victorchavespc.bornal"
    const val ENDERECO_MANIFESTO = "https://github.com/victorchavespc/bornal/releases/latest/download/versao.json"
    private const val PREFIXO_APK = "https://github.com/victorchavespc/bornal/releases/download/"
    private const val TAMANHO_MAXIMO = 500L * 1024 * 1024

    fun avaliar(manifesto: ManifestoVersao, versaoAtual: Long, sdk: Int): Avaliacao = when {
        manifesto.pacote != PACOTE -> Avaliacao.Recusar("O arquivo é de outro aplicativo")
        manifesto.versionCode <= versaoAtual -> Avaliacao.EmDia
        manifesto.minSdk > sdk -> Avaliacao.Recusar("A versão nova precisa de um Android mais recente")
        !manifesto.url.startsWith(PREFIXO_APK) || ".." in manifesto.url -> Avaliacao.Recusar("O endereço do arquivo não é o oficial")
        !manifesto.sha256.ehSha256() -> Avaliacao.Recusar("A versão nova veio sem código de conferência")
        manifesto.tamanho !in 1..TAMANHO_MAXIMO -> Avaliacao.Recusar("O tamanho informado não faz sentido")
        else -> Avaliacao.Baixar(manifesto)
    }

    /** O app nunca se troca enquanto está na tela ou numa tarefa que não pode parar. */
    fun podeInstalar(naTela: Boolean, ocupacoes: Set<Ocupacao>): Boolean = !naTela && ocupacoes.isEmpty()
}
