package io.github.victorchavespc.bornal.autonomia

import io.github.victorchavespc.bornal.Servicos
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Plano
import io.github.victorchavespc.bornal.dados.Tipo
import io.github.victorchavespc.bornal.ia.Modelos
import io.github.victorchavespc.bornal.nucleo.CofreDeDocumentos
import io.github.victorchavespc.bornal.nucleo.Estoque
import io.github.victorchavespc.bornal.nucleo.Preparo
import io.github.victorchavespc.bornal.nucleo.Prontidao
import io.github.victorchavespc.bornal.som.Fala
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate

/** O que pesa na nota de prontidão. Em [ia] e [voz], nulo é o que este aparelho não pode ter ou ainda não respondeu. */
data class Preparacao(
    val pastaUnica: Boolean = false, val problemas: Int = 0, val documentos: Int = 0,
    val ruas: Boolean = false, val lugares: Boolean = false, val rotas: Boolean = false,
    /** O começo do identificador de cada livro, como "wikipedia_pt_all". */
    val livros: Set<String> = emptySet(),
    val mantimentos: List<Estoque.Item> = emptyList(), val pessoas: Int = 1, val fichas: List<Ficha> = emptyList(), val plano: Plano? = null,
    val copia: Boolean = false, val ia: Boolean? = null, val voz: Boolean? = null, val ensaio: Ensaio.Resultado? = null,
) {
    fun diasDeAgua(hoje: Long) = Estoque.diasDeAgua(mantimentos, pessoas, hoje)
    fun diasDeComida(hoje: Long) = Estoque.diasDeComida(mantimentos, pessoas, hoje)

    fun nota(hoje: Long = LocalDate.now().toEpochDay(), agora: Long = System.currentTimeMillis()): Prontidao = Prontidao.avaliar(
        buildMap {
            fun por(preparo: Preparo, vararg feito: Boolean) = put(preparo, feito.count { it }.toDouble() / feito.size)
            put(Preparo.AGUA, diasDeAgua(hoje).toDouble() / Prontidao.DIAS)
            put(Preparo.COMIDA, diasDeComida(hoje).toDouble() / Prontidao.DIAS)
            por(Preparo.MAPA, ruas, lugares, rotas)
            // A enciclopédia inteira traz também os artigos de medicina.
            por(Preparo.MEDICINA, livros.any { it.startsWith(MEDICINA) || it.startsWith(ENCICLOPEDIA) })
            por(Preparo.ENCICLOPEDIA, livros.any { it.startsWith(ENCICLOPEDIA) })
            por(Preparo.FICHA, fichas.any { it.nome.isNotBlank() }, fichas.any { ficha -> ficha.contatos.any { it.telefone.isNotBlank() } })
            por(Preparo.PLANO, !plano?.encontroPerto.isNullOrBlank(), !plano?.encontroLonge.isNullOrBlank(), !plano?.deFora?.telefone.isNullOrBlank())
            por(Preparo.PASTA, pastaUnica)
            por(Preparo.INTEGRIDADE, problemas == 0)
            por(Preparo.COPIA, copia)
            por(Preparo.DOCUMENTOS, documentos > 0)
            if (mantimentos.any { it.validade != null }) por(Preparo.VALIDADE, mantimentos.none { Estoque.vencido(it, hoje) })
            ia?.let { por(Preparo.IA, it) }
            voz?.let { por(Preparo.VOZ, it) }
            put(Preparo.ENSAIO, ensaio?.takeIf { agora - it.feitoEm in 0..Ensaio.VALE && it.aplicam.isNotEmpty() }?.let { 1 - it.falhariam.size.toDouble() / it.aplicam.size } ?: 0.0)
        },
    )

    companion object {
        private const val MEDICINA = "wikipedia_pt_medicine"
        private const val ENCICLOPEDIA = "wikipedia_pt_all"

        /** Acompanha tudo o que muda a nota. Só trabalha enquanto uma tela olha. */
        fun acompanhar(servicos: Servicos): Flow<Preparacao> = with(servicos) {
            val pasta = combine(armazenamento.estado.filterNotNull(), guardiao.estado) { pasta, guarda ->
                Preparacao(pasta.pastaUnica, guardiao.problemas(pasta, guarda).size, CofreDeDocumentos.quantos(pasta.pasta.arquivos))
            }
            val baixado = combine(mapas.naPasta.filterNotNull(), biblioteca.acervo.filterNotNull(), if (Modelos.possivel) modelos.naPasta.filterNotNull() else flowOf(null)) { mapas, livros, modelos ->
                Preparacao(ruas = mapas.ruas.isNotEmpty(), lugares = mapas.lugares.isNotEmpty(), rotas = mapas.rotas.isNotEmpty(), livros = livros.map { it.pacote }.toSet(), ia = modelos?.let { it.emUso != null })
            }
            val pessoal = combine(pessoais.observar(Tipo.MANTIMENTO), pessoais.observar(Tipo.CASA), pessoais.observar(Tipo.FICHA), pessoais.observar(Tipo.PLANO)) { mantimentos, casa, fichas, plano ->
                Preparacao(mantimentos = mantimentos.map { it.valor.item() }, pessoas = casa.firstOrNull()?.valor?.pessoas ?: 1, fichas = fichas.map { it.valor }, plano = plano.firstOrNull()?.valor)
            }
            val resto = combine(copiaPessoal.ligada, fala.estado, ensaio.estado) { copia, voz, ensaio ->
                Preparacao(copia = copia, voz = when (voz) { Fala.Estado.PRONTA -> true; Fala.Estado.SEM_VOZ -> false; Fala.Estado.PREPARANDO -> null }, ensaio = ensaio.ultimo)
            }
            combine(pasta, baixado, pessoal, resto) { a, b, c, d ->
                Preparacao(
                    a.pastaUnica, a.problemas, a.documentos, b.ruas, b.lugares, b.rotas, b.livros, c.mantimentos, c.pessoas, c.fichas, c.plano, d.copia, b.ia, d.voz, d.ensaio,
                )
            }.flowOn(Dispatchers.IO)
        }
    }
}
