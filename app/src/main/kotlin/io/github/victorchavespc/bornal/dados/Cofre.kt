package io.github.victorchavespc.bornal.dados

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cifra do uso diário. A chave não sai do aparelho. */
interface Cofre {
    fun cifrar(aberto: ByteArray): ByteArray
    fun decifrar(cifrado: ByteArray): ByteArray
}

class CofreDoAparelho : Cofre {
    private val chave: SecretKey by lazy {
        val guardadas = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        guardadas.getKey(NOME, null) as SecretKey? ?: criar()
    }

    private fun criar(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
        init(
            KeyGenParameterSpec.Builder(NOME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    override fun cifrar(aberto: ByteArray): ByteArray {
        val cifra = Cipher.getInstance(MODO)
        cifra.init(Cipher.ENCRYPT_MODE, chave)
        return cifra.iv + cifra.doFinal(aberto)
    }

    override fun decifrar(cifrado: ByteArray): ByteArray {
        val cifra = Cipher.getInstance(MODO)
        cifra.init(Cipher.DECRYPT_MODE, chave, GCMParameterSpec(128, cifrado, 0, TAMANHO_NONCE))
        return cifra.doFinal(cifrado, TAMANHO_NONCE, cifrado.size - TAMANHO_NONCE)
    }

    private companion object {
        const val NOME = "bornal-pessoal"
        const val MODO = "AES/GCM/NoPadding"
        const val TAMANHO_NONCE = 12
    }
}
