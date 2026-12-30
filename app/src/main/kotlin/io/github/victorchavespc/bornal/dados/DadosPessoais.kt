package io.github.victorchavespc.bornal.dados

import io.github.victorchavespc.bornal.nucleo.Alimento
import io.github.victorchavespc.bornal.nucleo.Estoque
import io.github.victorchavespc.bornal.nucleo.LinhaConferida
import io.github.victorchavespc.bornal.nucleo.LinhaLivre
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.TipoDeMantimento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class Nota(val texto: String)

@Serializable
data class Contato(val nome: String = "", val telefone: String = "")

/** O que um socorrista precisa saber de uma pessoa. */
@Serializable
data class Ficha(
    val nome: String = "", val nascimento: String = "", val sangue: String = "", val alergias: String = "", val remedios: String = "", val doencas: String = "",
    val observacoes: String = "", val contatos: List<Contato> = emptyList(),
    /** A pessoa escolheu deixar esta ficha visível sem desbloquear o celular. */
    val naTelaBloqueada: Boolean = false,
)

/** O que a família combinou. Há um só por aparelho. */
@Serializable
data class Plano(
    val perigos: String = "", val encontroPerto: String = "", val encontroLonge: String = "", val deFora: Contato = Contato(), val quemBusca: String = "",
    val caminhos: String = "", val desligar: String = "", val radio: String = "", val pessoas: List<Contato> = emptyList(), val treino: String = "",
)

/** [quantidade] em litros para água, em quilos para comida, em unidades para o resto. [validade] em dias desde 1970. */
@Serializable
data class Mantimento(
    val nome: String, val tipo: TipoDeMantimento, val quantidade: Double, val alimento: Alimento? = null, val kcal: Int? = null, val validade: Long? = null, val lugar: String = "",
) {
    fun item() = Estoque.Item(tipo, quantidade, kcal ?: alimento?.kcal, validade)
}

/** Quantas pessoas o estoque precisa atender. */
@Serializable
data class Casa(val pessoas: Int = 1)

/** Página de livro que a pessoa marcou para achar depois. */
@Serializable
data class MarcaDePagina(val livro: String, val pagina: String, val titulo: String)

/** Lugar que a pessoa marcou no mapa. */
@Serializable
data class Marcador(val nome: String, val latitude: Double, val longitude: Double, val nota: String = "")

/** [pontos] no texto curto de [io.github.victorchavespc.bornal.nucleo.Trilha.compactar]. */
@Serializable
data class TrilhaGuardada(val nome: String, val comecou: Long, val metros: Double, val milissegundos: Long, val subida: Double, val pontos: String)

/** Traço feito à mão sobre o mapa. [pontos] no mesmo texto curto das trilhas. */
@Serializable
data class Risco(val cor: String, val pontos: String)

/** Fonte citada numa resposta guardada. O texto dela continua no guia, no livro ou no documento. */
@Serializable
data class FonteCitada(val numero: Int, val de: Procedencia, val titulo: String)

/** Pergunta do histórico. [guia] é o guia de emergência que apareceu antes da resposta. [livre] é a resposta da conversa livre. Sem [linhas] nem [livre], nada foi encontrado. */
@Serializable
data class PerguntaFeita(val pergunta: String, val guia: String? = null, val linhas: List<LinhaConferida> = emptyList(), val fontes: List<FonteCitada> = emptyList(), val livre: List<LinhaLivre> = emptyList())

/** Quem a pessoa é nas conversas por perto. [segredo] é a chave que assina e abre as cartas. */
@Serializable
data class EuMesmo(val segredo: String, val nome: String)

/** Alguém com quem se conversa. [cartao] são as chaves públicas dessa pessoa. */
@Serializable
data class Pessoa(
    val cartao: String, val nome: String, val situacao: Situacao = Situacao.ACEITA,
    /** O código foi lido da tela do outro celular, ou comparado em voz alta. */
    val conferida: Boolean = false,
    /** Recebe a minha posição e pode me achar sem perguntar. */
    val daFamilia: Boolean = false,
    val ponto: Ponto? = null, val naoLidas: Int = 0,
) {
    @Serializable
    enum class Situacao { PEDIU, ACEITA, BLOQUEADA }
}

@Serializable
data class Mensagem(val id: String, val minha: Boolean, val quando: Long, val texto: String, val ponto: Ponto? = null, val estado: Estado = Estado.GUARDADA) {
    /** GUARDADA neste celular, LEVADA por alguém que passou perto, ENTREGUE a quem devia. */
    @Serializable
    enum class Estado { GUARDADA, LEVADA, ENTREGUE }
}

@Serializable
data class Particular(val mensagens: List<Mensagem> = emptyList())

/** Cada tipo de dado pessoal. O nome fica gravado no banco e na cópia: nunca mude. */
class Tipo<T> private constructor(val nome: String, val formato: KSerializer<T>) {
    companion object {
        val NOTA = Tipo("nota", Nota.serializer())
        val FICHA = Tipo("ficha", Ficha.serializer())
        val PLANO = Tipo("plano", Plano.serializer())
        val MANTIMENTO = Tipo("mantimento", Mantimento.serializer())
        val CASA = Tipo("casa", Casa.serializer())
        val MARCA = Tipo("marca", MarcaDePagina.serializer())
        val MARCADOR = Tipo("marcador", Marcador.serializer())
        val TRILHA = Tipo("trilha", TrilhaGuardada.serializer())
        val RISCO = Tipo("risco", Risco.serializer())
        val PERGUNTA = Tipo("pergunta", PerguntaFeita.serializer())
        val EU = Tipo("eu", EuMesmo.serializer())
        val PESSOA = Tipo("pessoa", Pessoa.serializer())
        val PARTICULAR = Tipo("particular", Particular.serializer())
    }
}

data class Guardado<T>(val id: String, val valor: T, val alteradoEm: Long)

/** Um registro decifrado, no formato em que viaja dentro da cópia protegida por senha. */
@Serializable
data class RegistroAberto(val id: String, val tipo: String, val conteudo: String, val alteradoEm: Long)

@Serializable
data class Exportacao(val formato: Int = 1, val registros: List<RegistroAberto>)

class DadosPessoais(private val dao: PessoalDao, private val cofre: Cofre) {
    val marca: Flow<String> = dao.marca()

    fun <T> observar(tipo: Tipo<T>): Flow<List<Guardado<T>>> = dao.observar(tipo.nome).map { lista ->
        lista.mapNotNull { registro ->
            abrir(registro)?.let { texto -> runCatching { Guardado(registro.id, FORMATO.decodeFromString(tipo.formato, texto), registro.alteradoEm) }.getOrNull() }
        }
    }.flowOn(Dispatchers.Default)

    /** Sem [id], cria um registro novo. Para o que é único no aparelho, use sempre o nome do tipo como id. */
    suspend fun <T> gravar(tipo: Tipo<T>, valor: T, id: String? = null): String = withContext(Dispatchers.Default) {
        val chave = id ?: UUID.randomUUID().toString()
        dao.gravar(listOf(fechar(RegistroAberto(chave, tipo.nome, FORMATO.encodeToString(tipo.formato, valor), agora()))))
        chave
    }

    suspend fun <T> ler(tipo: Tipo<T>, id: String): T? = withContext(Dispatchers.Default) {
        dao.um(id)?.takeIf { it.tipo == tipo.nome }?.let(::abrir)?.let { texto -> runCatching { FORMATO.decodeFromString(tipo.formato, texto) }.getOrNull() }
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

    suspend fun ilegiveis(): Int = withContext(Dispatchers.Default) { dao.todos().count { abrir(it) == null } }

    /** Registro ilegível é pulado: um dado estragado não pode impedir a leitura dos outros. */
    private fun abrir(registro: RegistroPessoal): String? =
        runCatching { cofre.decifrar(registro.conteudo).toString(Charsets.UTF_8) }.getOrNull()

    private fun fechar(aberto: RegistroAberto) =
        RegistroPessoal(aberto.id, aberto.tipo, cofre.cifrar(aberto.conteudo.toByteArray()), aberto.alteradoEm)

    private fun agora() = System.currentTimeMillis()

    private companion object {
        val FORMATO = Json { ignoreUnknownKeys = true }
    }
}
