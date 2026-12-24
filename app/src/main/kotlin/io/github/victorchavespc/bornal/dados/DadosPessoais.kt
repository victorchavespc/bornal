package io.github.victorchavespc.bornal.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class Nota(val texto: String)

data class NotaGuardada(val id: String, val nota: Nota, val alteradoEm: Long)

/** Um registro decifrado, no formato em que viaja dentro da cópia protegida por senha. */
@Serializable
data class RegistroAberto(val id: String, val tipo: String, val conteudo: String, val alteradoEm: Long)

@Serializable
data class Exportacao(val formato: Int = 1, val registros: List<RegistroAberto>)

class DadosPessoais(private val dao: PessoalDao, private val cofre: Cofre) {
    val marca: Flow<String> = dao.marca()

    val notas: Flow<List<NotaGuardada>> = dao.observar(TIPO_NOTA).map { lista ->
        lista.mapNotNull { registro ->
            abrir(registro)?.let { NotaGuardada(registro.id, FORMATO.decodeFromString<Nota>(it), registro.alteradoEm) }
        }
    }.flowOn(Dispatchers.Default)

    suspend fun gravarNota(id: String?, texto: String): String = withContext(Dispatchers.Default) {
        val chave = id ?: UUID.randomUUID().toString()
        dao.gravar(listOf(fechar(RegistroAberto(chave, TIPO_NOTA, FORMATO.encodeToString(Nota.serializer(), Nota(texto)), agora()))))
        chave
    }

    suspend fun apagar(id: String) = dao.apagar(id)

    suspend fun exportar(): ByteArray = withContext(Dispatchers.Default) {
        val abertos = dao.todos().mapNotNull { r -> abrir(r)?.let { RegistroAberto(r.id, r.tipo, it, r.alteradoEm) } }
        FORMATO.encodeToString(Exportacao.serializer(), Exportacao(registros = abertos)).toByteArray()
    }

    /** Junta os dados da cópia aos do aparelho; em caso de repetição, fica o mais recente. */
    suspend fun importar(dados: ByteArray): Int = withContext(Dispatchers.Default) {
        val recebidos = FORMATO.decodeFromString(Exportacao.serializer(), dados.toString(Charsets.UTF_8)).registros
        val existentes = dao.todos().associate { it.id to it.alteradoEm }
        val novos = recebidos.filter { it.alteradoEm > (existentes[it.id] ?: Long.MIN_VALUE) }
        dao.gravar(novos.map(::fechar))
        novos.size
    }

    suspend fun vazio(): Boolean = dao.todos().isEmpty()

    /** Registro ilegível é pulado: um dado estragado não pode impedir a leitura dos outros. */
    private fun abrir(registro: RegistroPessoal): String? =
        runCatching { cofre.decifrar(registro.conteudo).toString(Charsets.UTF_8) }.getOrNull()

    private fun fechar(aberto: RegistroAberto) =
        RegistroPessoal(aberto.id, aberto.tipo, cofre.cifrar(aberto.conteudo.toByteArray()), aberto.alteradoEm)

    private fun agora() = System.currentTimeMillis()

    private companion object {
        const val TIPO_NOTA = "nota"
        val FORMATO = Json { ignoreUnknownKeys = true }
    }
}
