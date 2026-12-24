package io.github.victorchavespc.bornal.nucleo

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class SenhaOuArquivoInvalido : GeneralSecurityException("Senha errada ou arquivo danificado")

/** Chave derivada da senha, com o necessário para derivá-la de novo em outro aparelho. */
class ChaveDaCopia(val chave: SecretKey, val sal: ByteArray, val repeticoes: Int)

/**
 * Cópia dos dados pessoais que vai na pasta Bornal.
 *
 * Usa só recursos do próprio sistema: PBKDF2-HMAC-SHA256 para a senha e AES-256-GCM para o conteúdo.
 * Formato: "BRNL" | versão (1) | repetições (4) | sal (16) | nonce (12) | conteúdo cifrado com autenticação.
 */
object CopiaCifrada {
    const val REPETICOES = 600_000
    private const val REPETICOES_MAXIMAS = 10_000_000
    private const val TAMANHO_SAL = 16
    private const val TAMANHO_NONCE = 12
    private const val TAMANHO_CABECALHO = 4 + 1 + 4 + TAMANHO_SAL + TAMANHO_NONCE
    private val MARCA = "BRNL".toByteArray(Charsets.US_ASCII)
    private val sorteio = SecureRandom()

    fun derivar(senha: CharArray, sal: ByteArray = ByteArray(TAMANHO_SAL).also(sorteio::nextBytes), repeticoes: Int = REPETICOES): ChaveDaCopia {
        require(senha.isNotEmpty()) { "Senha vazia" }
        val especificacao = PBEKeySpec(senha, sal, repeticoes, 256)
        try {
            val bruta = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(especificacao).encoded
            return ChaveDaCopia(SecretKeySpec(bruta, "AES"), sal, repeticoes)
        } finally {
            especificacao.clearPassword()
        }
    }

    fun cifrar(chave: ChaveDaCopia, dados: ByteArray): ByteArray {
        val nonce = ByteArray(TAMANHO_NONCE).also(sorteio::nextBytes)
        val cabecalho = ByteBuffer.allocate(TAMANHO_CABECALHO)
            .put(MARCA).put(1).putInt(chave.repeticoes).put(chave.sal).put(nonce).array()
        val cifra = Cipher.getInstance("AES/GCM/NoPadding")
        cifra.init(Cipher.ENCRYPT_MODE, chave.chave, GCMParameterSpec(128, nonce))
        cifra.updateAAD(cabecalho)
        return cabecalho + cifra.doFinal(dados)
    }

    fun decifrar(senha: CharArray, arquivo: ByteArray): ByteArray {
        if (arquivo.size < TAMANHO_CABECALHO + 16) throw SenhaOuArquivoInvalido()
        val cabecalho = arquivo.copyOf(TAMANHO_CABECALHO)
        val leitura = ByteBuffer.wrap(cabecalho)
        val marca = ByteArray(4).also { leitura.get(it) }
        val versao = leitura.get().toInt()
        val repeticoes = leitura.getInt()
        if (!marca.contentEquals(MARCA) || versao != 1 || repeticoes !in 1..REPETICOES_MAXIMAS) throw SenhaOuArquivoInvalido()
        val sal = ByteArray(TAMANHO_SAL).also { leitura.get(it) }
        val nonce = ByteArray(TAMANHO_NONCE).also { leitura.get(it) }
        val chave = derivar(senha, sal, repeticoes)
        try {
            val cifra = Cipher.getInstance("AES/GCM/NoPadding")
            cifra.init(Cipher.DECRYPT_MODE, chave.chave, GCMParameterSpec(128, nonce))
            cifra.updateAAD(cabecalho)
            return cifra.doFinal(arquivo, TAMANHO_CABECALHO, arquivo.size - TAMANHO_CABECALHO)
        } catch (_: GeneralSecurityException) {
            throw SenhaOuArquivoInvalido()
        }
    }
}
