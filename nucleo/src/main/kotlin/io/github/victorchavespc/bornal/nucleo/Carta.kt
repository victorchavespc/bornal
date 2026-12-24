package io.github.victorchavespc.bornal.nucleo

import java.nio.ByteBuffer
import java.security.SecureRandom
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class Especie {
    @SerialName("texto") TEXTO,
    @SerialName("posicao") POSICAO,
    /** Diz que as cartas em [Carta.chegaram] foram recebidas. */
    @SerialName("recibo") RECIBO,
    /** "Li o seu código": quem recebe pode aceitar a conversa. */
    @SerialName("ola") OLA,
    @SerialName("busca") BUSCA,
}

/** Onde alguém estava. [erro] em metros. */
@Serializable
data class Ponto(@SerialName("a") val latitude: Double, @SerialName("o") val longitude: Double, @SerialName("e") val erro: Int? = null, @SerialName("q") val quando: Long) {
    val valido get() = latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/** Combinação entre dois aparelhos para um achar o outro. */
@Serializable
data class Busca(
    @SerialName("p") val passo: Passo, @SerialName("s") val sessao: Int,
    /** Número com que o aparelho se anuncia por Bluetooth agora. */
    @SerialName("n") val anuncio: Int = 0,
    @SerialName("u") val uwb: RadioUwb? = null,
) {
    @Serializable
    enum class Passo {
        @SerialName("pedir") PEDIR,
        @SerialName("aceitar") ACEITAR,
        @SerialName("parar") PARAR,
    }
}

/** O que os dois rádios UWB precisam combinar antes de medir. */
@Serializable
data class RadioUwb(@SerialName("e") val endereco: String, @SerialName("c") val canal: Int = 9, @SerialName("p") val preambulo: Int = 11, @SerialName("k") val chave: String = "")

/** O que uma pessoa manda a outra ou a todos. O nome é o que ela escolheu: quem ela é de verdade está em [Remetente]. */
@Serializable
data class Carta(
    @SerialName("e") val especie: Especie, @SerialName("q") val quando: Long, @SerialName("n") val nome: String = "", @SerialName("t") val texto: String = "",
    @SerialName("p") val ponto: Ponto? = null, @SerialName("r") val chegaram: List<String> = emptyList(), @SerialName("b") val busca: Busca? = null,
) {
    /** Sem letras invisíveis, com tamanho limitado e sem posição impossível. */
    internal fun limpa() = copy(
        nome = textoLimpo(nome, Mural.MAIOR_NOME, linhas = false), texto = textoLimpo(texto, MAIOR_TEXTO, linhas = true),
        ponto = ponto?.takeIf { it.valido }, chegaram = chegaram.take(MAIS_RECIBOS),
    )

    companion object {
        const val MAIOR_TEXTO = 500
        const val MAIS_RECIBOS = 40
        private val FORMATO = Json { ignoreUnknownKeys = true }

        internal fun ler(bytes: ByteArray): Carta? = runCatching { FORMATO.decodeFromString(serializer(), bytes.toString(Charsets.UTF_8)).limpa() }.getOrNull()
        internal fun escrever(carta: Carta) = FORMATO.encodeToString(serializer(), carta.limpa()).toByteArray()
    }
}

/** Carta aberta e conferida: [de] assinou. */
data class Recebida(val de: Cartao, val carta: Carta)

/**
 * O que passa de celular em celular. Na sala aberta todos leem e conferem a assinatura.
 * Na particular, quem carrega não sabe de quem é, para quem é, nem o que diz.
 *
 * Bytes: versão, tipo, horas de vida, 8 de sorteio, corpo.
 */
class Envelope private constructor(val bytes: ByteArray, val autor: Cartao?) {
    /** Resumo do conteúdo: muda qualquer byte, muda o número. */
    val id: String = sha256(bytes).copyOf(TAMANHO_ID).paraHex()
    val aberto get() = bytes[1] == ABERTO
    val vida: Long get() = bytes[2] * HORA

    /** O conteúdo de um envelope da sala aberta, que [ler] já conferiu. */
    fun naSala(): Recebida? = autor?.let { de -> Carta.ler(bytes.copyOfRange(CABECALHO + Cartao.TAMANHO, bytes.size - ASSINATURA))?.let { Recebida(de, it) } }

    /** Nulo quando não é para [eu], que é o normal: tenta-se com todos os que chegam. */
    fun para(eu: Identidade): Recebida? {
        if (aberto) return null
        val claro = eu.decifrar(bytes.copyOfRange(CABECALHO, bytes.size), PARTICULAR + bytes.copyOf(CABECALHO)) ?: return null
        val tamanho = if (claro.size < 2) return null else ByteBuffer.wrap(claro).short.toInt() and 0xFFFF
        if (claro.size < 2 + Cartao.TAMANHO + tamanho + ASSINATURA) return null
        val de = Cartao.de(claro.copyOfRange(2, 2 + Cartao.TAMANHO)) ?: return null
        val texto = claro.copyOfRange(2 + Cartao.TAMANHO, 2 + Cartao.TAMANHO + tamanho)
        val assinatura = claro.copyOfRange(2 + Cartao.TAMANHO + tamanho, 2 + Cartao.TAMANHO + tamanho + ASSINATURA)
        // O destinatário entra na assinatura: quem recebe não consegue repassar a carta como se fosse para outro.
        if (!de.assinou(assinado(bytes.copyOf(CABECALHO), de, eu.cartao, texto), assinatura)) return null
        return Carta.ler(texto)?.let { Recebida(de, it) }
    }

    companion object {
        const val HORA = 3_600_000L
        const val MAIOR_VIDA = 72
        const val MAIOR = 4_096
        const val TAMANHO_ID = 10
        private const val VERSAO: Byte = 1
        private const val ABERTO: Byte = 0
        private const val FECHADO: Byte = 1
        private const val CABECALHO = 11
        private const val ASSINATURA = 64
        private const val DEGRAU = 128
        private val SALA = "bornal-sala-1".toByteArray()
        private val PARTICULAR = "bornal-particular-1".toByteArray()
        private val SORTEIO = SecureRandom()

        private fun cabecalho(tipo: Byte, horas: Int) = byteArrayOf(VERSAO, tipo, horas.coerceIn(1, MAIOR_VIDA).toByte()) + ByteArray(8).also(SORTEIO::nextBytes)

        private fun assinado(cabecalho: ByteArray, de: Cartao, para: Cartao, texto: ByteArray) = PARTICULAR + cabecalho + de.chaves + para.chaves + texto

        fun paraTodos(eu: Identidade, carta: Carta, horas: Int = MAIOR_VIDA): Envelope {
            val inicio = cabecalho(ABERTO, horas) + eu.cartao.chaves + Carta.escrever(carta)
            return Envelope(inicio + eu.assinar(SALA + inicio), eu.cartao)
        }

        fun particular(eu: Identidade, para: Cartao, carta: Carta, horas: Int = MAIOR_VIDA): Envelope {
            val cabecalho = cabecalho(FECHADO, horas)
            val texto = Carta.escrever(carta)
            val claro = ByteBuffer.allocate(2).putShort(texto.size.toShort()).array() + eu.cartao.chaves + texto + eu.assinar(assinado(cabecalho, eu.cartao, para, texto))
            // Arredondado para cima: pelo tamanho não se distingue um "sim" de uma posição.
            val cheio = claro.copyOf((claro.size + DEGRAU - 1) / DEGRAU * DEGRAU)
            return Envelope(cabecalho + para.cifrar(cheio, PARTICULAR + cabecalho), null)
        }

        /** Nulo se não for um envelope, se for grande demais ou se a assinatura da sala aberta não conferir. */
        fun ler(bytes: ByteArray): Envelope? {
            if (bytes.size !in CABECALHO + 1..MAIOR || bytes[0] != VERSAO || bytes[2] !in 1..MAIOR_VIDA) return null
            if (bytes[1] == FECHADO) return Envelope(bytes, null)
            if (bytes[1] != ABERTO || bytes.size <= CABECALHO + Cartao.TAMANHO + ASSINATURA) return null
            val de = Cartao.de(bytes.copyOfRange(CABECALHO, CABECALHO + Cartao.TAMANHO)) ?: return null
            val corte = bytes.size - ASSINATURA
            return if (de.assinou(SALA + bytes.copyOf(corte), bytes.copyOfRange(corte, bytes.size))) Envelope(bytes, de) else null
        }
    }
}
