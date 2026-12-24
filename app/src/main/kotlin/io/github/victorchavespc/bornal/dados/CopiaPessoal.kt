package io.github.victorchavespc.bornal.dados

import android.util.Base64
import android.util.Log
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.nucleo.ChaveDaCopia
import io.github.victorchavespc.bornal.nucleo.CopiaCifrada
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.SenhaOuArquivoInvalido
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

/** Mantém em Bornal/pessoal uma cópia que só abre com a senha escolhida pela pessoa. */
class CopiaPessoal(
    private val dados: DadosPessoais,
    private val cofre: Cofre,
    private val ajustes: Ajustes,
    private val armazenamento: Armazenamento,
) {
    private val trava = Mutex()
    private val _ligada = MutableStateFlow(ajustes.chaveCopia != null)
    val ligada: StateFlow<Boolean> = _ligada
    private var marcaGravada: String? = null
    private val _abertura = MutableStateFlow(Abertura.PARADA)
    /** Como vai a abertura da cópia com a senha. */
    val abertura: StateFlow<Abertura> = _abertura

    enum class Abertura { PARADA, ABRINDO, SENHA_ERRADA, ABERTA }

    suspend fun definirSenha(senha: String) = withContext(Dispatchers.Default) {
        val chave = CopiaCifrada.derivar(senha.toCharArray())
        ajustes.salCopia = chave.sal.texto()
        ajustes.repeticoesCopia = chave.repeticoes.toLong()
        // O Keystore protege a chave no aparelho; assim a cópia se refaz sozinha sem pedir a senha de novo.
        ajustes.chaveCopia = cofre.cifrar(chave.chave.encoded).texto()
        _ligada.value = true
        gravar()
    }

    @OptIn(FlowPreview::class)
    fun acompanhar(escopo: CoroutineScope) {
        escopo.launch { dados.marca.drop(1).debounce(ESPERA).collect { gravarSeMudou() } }
    }

    suspend fun gravarSeMudou() {
        if (ajustes.chaveCopia == null || dados.marca.first() == marcaGravada) return
        runCatching { gravar() }.onFailure { Log.w("BornalCopia", "Cópia pessoal não gravada", it) }
    }

    private suspend fun gravar() = withContext(Dispatchers.IO) {
        trava.withLock {
            val chave = chaveGuardada() ?: return@withLock
            val marca = dados.marca.first()
            val cifrada = CopiaCifrada.cifrar(chave, dados.exportar())
            armazenamento.pasta().arquivos.gravar(ARQUIVO) { it.write(cifrada) }
            marcaGravada = marca
            ajustes.copiaFeitaEm = System.currentTimeMillis()
        }
    }

    /** Há uma cópia vinda de outro aparelho ou de uma instalação anterior, ainda não aberta aqui. */
    suspend fun haCopiaParaAbrir(): Boolean = withContext(Dispatchers.IO) {
        val arquivos = armazenamento.pasta().arquivos
        ajustes.chaveCopia == null && arquivos.existe(ARQUIVO) && ajustes.dispensouRestauracao != arquivos.sha256(ARQUIVO)
    }

    suspend fun dispensar() = withContext(Dispatchers.IO) {
        ajustes.dispensouRestauracao = armazenamento.pasta().arquivos.sha256(ARQUIVO)
    }

    /** Lança SenhaOuArquivoInvalido se a senha não abrir a cópia. */
    suspend fun restaurar(senha: String): Int {
        val quantos = withContext(Dispatchers.IO) {
            val cifrada = armazenamento.pasta().arquivos.abrir(ARQUIVO).use { it.readBytes() }
            dados.importar(CopiaCifrada.decifrar(senha.toCharArray(), cifrada))
        }
        definirSenha(senha)
        return quantos
    }

    /** Abrir leva alguns segundos e não para se a pessoa trocar de tela: por isso roda em [escopo], o do app inteiro. */
    fun abrirCopia(senha: String, escopo: CoroutineScope) {
        if (_abertura.value == Abertura.ABRINDO) return
        _abertura.value = Abertura.ABRINDO
        escopo.launch {
            _abertura.value = try {
                restaurar(senha)
                Abertura.ABERTA
            } catch (_: SenhaOuArquivoInvalido) {
                Abertura.SENHA_ERRADA
            } catch (erro: IOException) {
                Log.w("BornalCopia", "Cópia pessoal ilegível", erro)
                Abertura.PARADA
            }
        }
    }

    private fun chaveGuardada(): ChaveDaCopia? {
        val chave = ajustes.chaveCopia ?: return null
        return ChaveDaCopia(SecretKeySpec(cofre.decifrar(chave.bytes()), "AES"), ajustes.salCopia!!.bytes(), ajustes.repeticoesCopia.toInt())
    }

    private fun ByteArray.texto() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.bytes() = Base64.decode(this, Base64.NO_WRAP)

    companion object {
        const val ARQUIVO = "${PastaBornal.PESSOAL}/copia-pessoal.bornal"
        const val SENHA_MINIMA = 8
        private const val ESPERA = 2_000L
    }
}
