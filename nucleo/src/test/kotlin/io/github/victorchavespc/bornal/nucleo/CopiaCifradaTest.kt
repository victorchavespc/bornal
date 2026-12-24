package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class CopiaCifradaTest {
    private val dados = "ficha médica: tipo O+".toByteArray()
    private fun cifrado(repeticoes: Int = 1000) = CopiaCifrada.cifrar(CopiaCifrada.derivar("senha boa".toCharArray(), repeticoes = repeticoes), dados)

    @Test fun abreEmOutroAparelhoSoComASenha() {
        assertArrayEquals(dados, CopiaCifrada.decifrar("senha boa".toCharArray(), cifrado(CopiaCifrada.REPETICOES)))
    }

    @Test fun recusaSenhaErradaEArquivoAlterado() {
        val arquivo = cifrado()
        assertThrows(SenhaOuArquivoInvalido::class.java) { CopiaCifrada.decifrar("outra".toCharArray(), arquivo) }
        assertThrows(SenhaOuArquivoInvalido::class.java) { CopiaCifrada.decifrar("senha boa".toCharArray(), ByteArray(10)) }
        for (posicao in arquivo.indices) {
            // Posições 5 a 8 guardam as repetições: um valor enorme só deixaria o teste lento.
            if (posicao in 5..8) continue
            val alterado = arquivo.copyOf().also { it[posicao] = (it[posicao].toInt() xor 1).toByte() }
            assertThrows("posição $posicao", SenhaOuArquivoInvalido::class.java) { CopiaCifrada.decifrar("senha boa".toCharArray(), alterado) }
        }
    }

    @Test fun naoRepeteONonceNemMostraOTexto() {
        val chave = CopiaCifrada.derivar("s".toCharArray(), repeticoes = 1000)
        val a = CopiaCifrada.cifrar(chave, dados)
        val b = CopiaCifrada.cifrar(chave, dados)
        assertFalse(a.contentEquals(b))
        assertFalse(String(a, Charsets.ISO_8859_1).contains("ficha"))
    }
}
