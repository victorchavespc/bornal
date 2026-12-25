package io.github.victorchavespc.bornal.autonomia

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A chave do aparelho que só trabalha depois da digital ou do rosto. Cadastrar outra digital no celular a inutiliza, e aí vale a senha. */
interface ChaveDaDigital {
    fun disponivel(): Boolean

    /** Cifra nova, à espera da digital, para guardar. */
    fun paraGuardar(): Cipher

    /** Cifra à espera da digital, para abrir, ou nulo se a chave não vale mais. */
    fun paraAbrir(iv: ByteArray): Cipher?
    fun esquecer()
}

class ChaveDaDigitalNoAparelho(private val contexto: Context) : ChaveDaDigital {
    private val guardadas by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    override fun disponivel(): Boolean {
        val gerente = contexto.getSystemService(BiometricManager::class.java) ?: return false
        val resposta = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) gerente.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) else @Suppress("DEPRECATION") gerente.canAuthenticate()
        return resposta == BiometricManager.BIOMETRIC_SUCCESS
    }

    override fun paraGuardar(): Cipher {
        val chave = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            val molde = KeyGenParameterSpec.Builder(NOME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
                .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
            // Uma digital para cada uso, e só digital ou rosto forte: a senha da tela de bloqueio não serve.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) molde.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            init(molde.build())
            generateKey()
        }
        return Cipher.getInstance(MODO).apply { init(Cipher.ENCRYPT_MODE, chave) }
    }

    override fun paraAbrir(iv: ByteArray): Cipher? = try {
        (guardadas.getKey(NOME, null) as SecretKey?)?.let { chave -> Cipher.getInstance(MODO).apply { init(Cipher.DECRYPT_MODE, chave, GCMParameterSpec(128, iv)) } }
    } catch (_: KeyPermanentlyInvalidatedException) {
        null
    } catch (_: UnrecoverableKeyException) {
        null
    }

    override fun esquecer() { runCatching { guardadas.deleteEntry(NOME) } }

    private companion object {
        const val NOME = "bornal-cofre"
        const val MODO = "AES/GCM/NoPadding"
    }
}

/** Mostra o pedido de digital do próprio Android. [aoDesistir] recebe a mensagem do sistema, ou nulo se a pessoa só fechou. */
fun Context.pedirDigital(titulo: String, usarSenha: String, cifra: Cipher, aoPassar: (Cipher) -> Unit, aoDesistir: (String?) -> Unit) {
    val pedido = BiometricPrompt.Builder(this).setTitle(titulo).setNegativeButton(usarSenha, mainExecutor) { _, _ -> aoDesistir(null) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pedido.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
    pedido.build().authenticate(
        BiometricPrompt.CryptoObject(cifra), CancellationSignal(), mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(resultado: BiometricPrompt.AuthenticationResult) { resultado.cryptoObject?.cipher?.let(aoPassar) ?: aoDesistir(null) }
            override fun onAuthenticationError(codigo: Int, mensagem: CharSequence) =
                aoDesistir(mensagem.toString().takeIf { codigo != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && codigo != BiometricPrompt.BIOMETRIC_ERROR_CANCELED })
        },
    )
}
