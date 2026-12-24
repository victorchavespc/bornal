package io.github.victorchavespc.bornal.nucleo

import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.Key
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.PublicKeySign
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.hybrid.HpkeParameters
import com.google.crypto.tink.hybrid.HpkePrivateKey
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.signature.Ed25519Parameters
import com.google.crypto.tink.signature.Ed25519PrivateKey
import com.google.crypto.tink.signature.Ed25519PublicKey
import com.google.crypto.tink.signature.SignatureConfig
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import com.google.crypto.tink.util.Bytes
import com.google.crypto.tink.util.SecretBytes
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.Base64

/** Tudo de cifra e assinatura das conversas e do cofre vem da Tink, do Google: HPKE (X25519, HKDF-SHA256, AES-256-GCM), Ed25519 e AES-256-GCM em pedaços. */
internal object Tink {
    init {
        SignatureConfig.register()
        HybridConfig.register()
        StreamingAeadConfig.register()
    }

    val HPKE: HpkeParameters = HpkeParameters.builder().setKemId(HpkeParameters.KemId.DHKEM_X25519_HKDF_SHA256).setKdfId(HpkeParameters.KdfId.HKDF_SHA256)
        .setAeadId(HpkeParameters.AeadId.AES_256_GCM).setVariant(HpkeParameters.Variant.NO_PREFIX).build()

    fun <T : Any> pronta(chave: Key, uso: Class<T>): T =
        KeysetHandle.newBuilder().addEntry(KeysetHandle.importKey(chave).withRandomId().makePrimary()).build().getPrimitive(RegistryConfiguration.get(), uso)

    fun nova(parametros: com.google.crypto.tink.Parameters): Key = KeysetHandle.generateNew(parametros, RegistryConfiguration.get()).primary.key
}

/** A parte pública de uma pessoa: com ela se confere o que ela assinou e se cifra o que só ela pode ler. */
class Cartao private constructor(internal val chaves: ByteArray) {
    /** Resumo das chaves. Duas pessoas nunca têm o mesmo. */
    val id: String by lazy { sha256(chaves).copyOf(16).paraHex() }

    /** Para comparar em voz alta: 16 algarismos. */
    val codigo: String by lazy {
        sha256("bornal-codigo-1".toByteArray(), chaves).let { resumo -> (0 until 4).joinToString(" ") { i -> "%04d".format(((resumo[i * 3].toInt() and 255 shl 16) or (resumo[i * 3 + 1].toInt() and 255 shl 8) or (resumo[i * 3 + 2].toInt() and 255)) % 10_000) } }
    }

    private val conferencia: PublicKeyVerify by lazy { Tink.pronta(Ed25519PublicKey.create(Bytes.copyFrom(chaves, 0, 32)), PublicKeyVerify::class.java) }
    private val cadeado: HybridEncrypt by lazy { Tink.pronta(HpkePublicKey.create(Tink.HPKE, Bytes.copyFrom(chaves, 32, 32), null), HybridEncrypt::class.java) }

    internal fun assinou(dados: ByteArray, assinatura: ByteArray): Boolean = try {
        conferencia.verify(assinatura, dados); true
    } catch (_: GeneralSecurityException) {
        false
    }

    internal fun cifrar(aberto: ByteArray, contexto: ByteArray): ByteArray = cadeado.encrypt(aberto, contexto)

    fun paraTexto(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(chaves)

    /** O que vai no QR Code. O nome vem por último, porque pode ter qualquer letra. */
    fun paraQr(nome: String): String = "$MARCA${paraTexto()}:${textoLimpo(nome, Mural.MAIOR_NOME, linhas = false)}"

    override fun equals(other: Any?) = other is Cartao && chaves.contentEquals(other.chaves)
    override fun hashCode() = chaves.contentHashCode()

    companion object {
        private const val MARCA = "BORNAL1:"
        internal const val TAMANHO = 64

        /** Nulo se as chaves não servem. */
        internal fun de(chaves: ByteArray): Cartao? = if (chaves.size != TAMANHO) null else try {
            Cartao(chaves.copyOf()).also { it.conferencia; it.cadeado }
        } catch (_: GeneralSecurityException) {
            null
        }

        fun ler(texto: String): Cartao? = runCatching { Base64.getUrlDecoder().decode(texto) }.getOrNull()?.let(::de)

        /** Devolve a pessoa e o nome com que ela se apresenta. */
        fun lerQr(texto: String): Pair<Cartao, String>? {
            val limpo = texto.trim()
            if (!limpo.startsWith(MARCA)) return null
            val resto = limpo.removePrefix(MARCA)
            return ler(resto.substringBefore(':').trim())?.let { it to textoLimpo(resto.substringAfter(':', ""), Mural.MAIOR_NOME, linhas = false) }
        }
    }
}

/** Quem a pessoa é nas conversas. [segredo] só pode ficar em lugar cifrado. */
class Identidade private constructor(assinatura: Ed25519PrivateKey, chave: HpkePrivateKey) {
    val cartao = requireNotNull(Cartao.de(assinatura.publicKey.publicKeyBytes.toByteArray() + chave.publicKey.publicKeyBytes.toByteArray()))
    val segredo: String = Base64.getEncoder().encodeToString(
        assinatura.privateKeyBytes.toByteArray(ACESSO) + chave.privateKeyBytes.toByteArray(ACESSO) + cartao.chaves,
    )
    private val caneta: PublicKeySign = Tink.pronta(assinatura, PublicKeySign::class.java)
    private val fechadura: HybridDecrypt = Tink.pronta(chave, HybridDecrypt::class.java)

    internal fun assinar(dados: ByteArray): ByteArray = caneta.sign(dados)

    internal fun decifrar(fechado: ByteArray, contexto: ByteArray): ByteArray? = try {
        fechadura.decrypt(fechado, contexto)
    } catch (_: GeneralSecurityException) {
        null
    }

    companion object {
        private val ACESSO = InsecureSecretKeyAccess.get()

        fun nova() = Identidade(Tink.nova(Ed25519Parameters.create()) as Ed25519PrivateKey, Tink.nova(Tink.HPKE) as HpkePrivateKey)

        /** Lança [GeneralSecurityException] ou [IllegalArgumentException] se o segredo estiver estragado. */
        fun ler(segredo: String): Identidade {
            val bytes = Base64.getDecoder().decode(segredo)
            require(bytes.size == 128) { "Tamanho errado" }
            val assinatura = Ed25519PrivateKey.create(Ed25519PublicKey.create(Bytes.copyFrom(bytes, 64, 32)), SecretBytes.copyFrom(bytes.copyOfRange(0, 32), ACESSO))
            val chave = HpkePrivateKey.create(HpkePublicKey.create(Tink.HPKE, Bytes.copyFrom(bytes, 96, 32), null), SecretBytes.copyFrom(bytes.copyOfRange(32, 64), ACESSO))
            return Identidade(assinatura, chave)
        }
    }
}

internal fun sha256(vararg partes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { partes.forEach(::update); digest() }
