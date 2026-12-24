package io.github.victorchavespc.bornal.mapa

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.metrosAte
import io.github.victorchavespc.bornal.nucleo.semAcento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos

/** [codigo] é o número gravado nos pacotes: nunca mude. Os que têm [filtro] viram botão em cima do mapa. */
enum class TipoDeLugar(val codigo: Int, @param:StringRes val nome: Int, @param:DrawableRes val icone: Int, val filtro: Boolean = true) {
    HOSPITAL(1, R.string.lugar_hospital, R.drawable.ic_hospital),
    UPA(2, R.string.lugar_upa, R.drawable.ic_upa),
    SAUDE(3, R.string.lugar_saude, R.drawable.ic_socorros),
    FARMACIA(4, R.string.lugar_farmacia, R.drawable.ic_farmacia),
    AGUA(5, R.string.lugar_agua, R.drawable.ic_agua),
    ABRIGO(6, R.string.lugar_abrigo, R.drawable.ic_abrigo),
    POLICIA(7, R.string.lugar_policia, R.drawable.ic_policia),
    BOMBEIROS(8, R.string.lugar_bombeiros, R.drawable.ic_bombeiros),
    COMBUSTIVEL(9, R.string.lugar_combustivel, R.drawable.ic_combustivel),
    CIDADE(10, R.string.lugar_cidade, R.drawable.ic_casa, false),
    BAIRRO(11, R.string.lugar_bairro, R.drawable.ic_casa, false),
    RUA(12, R.string.lugar_rua, R.drawable.ic_rota, false),
    OUTRO(13, R.string.lugar_outro, R.drawable.ic_marcador, false),
    POVOADO(14, R.string.lugar_povoado, R.drawable.ic_casa, false),
    ;

    companion object {
        val FILTROS = entries.filter { it.filtro }
        fun de(codigo: Int) = entries.firstOrNull { it.codigo == codigo } ?: OUTRO
    }
}

/** Os acidentes que têm soro, com o nome gravado nos pacotes. */
enum class TipoDeSoro(val nome: String, @param:StringRes val titulo: Int) {
    JARARACA("jararaca", R.string.soro_jararaca), CASCAVEL("cascavel", R.string.soro_cascavel), SURUCUCU("surucucu", R.string.soro_surucucu), CORAL("coral", R.string.soro_coral),
    ESCORPIAO("escorpiao", R.string.soro_escorpiao), ARANHA("aranha", R.string.soro_aranha), LAGARTA("lagarta", R.string.soro_lagarta),
    ;

    companion object { fun de(nome: String?) = entries.firstOrNull { it.nome == nome } }
}

enum class Precisao { CONFIRMADA, ENDERECO, CIDADE }

/** [suprido]: observação da lista oficial para o hospital que não tem soro guardado, mas recebe quando precisa. */
data class Soro(val tipos: Set<TipoDeSoro>, val precisao: Precisao, val suprido: String, val segundoTelefone: String)

data class LugarNoMapa(
    val nome: String, val tipo: TipoDeLugar, val lugar: Lugar, val cidade: String = "", val endereco: String = "", val telefone: String = "", val horario: String = "", val soro: Soro? = null,
)

/** De quando é cada lista, para mostrar na tela. Datas em AAAA-MM-DD. */
data class DadosDosLugares(val versao: String, val listaDoSoro: String, val enderecoDaLista: String)

/** Consulta os bancos de lugares da pasta mapas/, um por estado. */
class Lugares(private val mapas: Mapas) {
    private val abertos = HashMap<String, SQLiteDatabase>()

    private suspend fun <T> emCadaUm(ler: (SQLiteDatabase) -> List<T>): List<T> = withContext(Dispatchers.IO) {
        val atual = mapas.prontos()
        val bancos = synchronized(abertos) {
            val presentes = atual.lugares.associateBy { atual.pasta.arquivos.resolver(it).path }
            abertos.keys.filter { it !in presentes }.forEach { abertos.remove(it)?.close() }
            presentes.keys.mapNotNull { caminho ->
                abertos[caminho] ?: try {
                    SQLiteDatabase.openDatabase(caminho, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).also { abertos[caminho] = it }
                } catch (erro: SQLiteException) {
                    Log.w(MARCA, "Lugares ilegíveis", erro); null
                }
            }
        }
        bancos.flatMap { banco -> try { ler(banco) } catch (erro: SQLiteException) { Log.w(MARCA, "Lugares ilegíveis", erro); emptyList() } catch (erro: IllegalStateException) { Log.i(MARCA, "Mapa trocado durante a consulta", erro); emptyList() } }
    }

    private fun SQLiteDatabase.lugares(onde: String, dados: Array<String>): List<LugarNoMapa> =
        rawQuery("SELECT nome, tipo, lat, lon, cidade, endereco, telefone, horario FROM lugar WHERE $onde", dados).use { c -> buildList { while (c.moveToNext()) add(lugar(c)) } }

    private fun lugar(c: Cursor) = LugarNoMapa(c.texto(0), TipoDeLugar.de(c.getInt(1)), Lugar(c.getDouble(2), c.getDouble(3)), c.texto(4), c.texto(5), c.texto(6), c.texto(7))

    private fun Cursor.texto(i: Int) = getString(i).orEmpty()

    /** O que aparece no pedaço de mapa que está na tela. [caixa]: oeste, sul, leste e norte. */
    suspend fun naCaixa(tipos: Set<TipoDeLugar>, caixa: List<Double>, maximo: Int = 400): List<LugarNoMapa> {
        if (tipos.isEmpty()) return emptyList()
        return emCadaUm { it.lugares("tipo IN (${tipos.joinToString { t -> "${t.codigo}" }}) AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? LIMIT $maximo", arrayOf("${caixa[1]}", "${caixa[3]}", "${caixa[0]}", "${caixa[2]}")) }
    }

    /** Os mais perto primeiro. Abre o círculo aos poucos para não ler o estado inteiro. */
    suspend fun maisPerto(tipos: Set<TipoDeLugar>, de: Lugar, quantos: Int = 30): List<LugarNoMapa> {
        var raio = 0.05
        while (true) {
            val aperto = raio / cos(Math.toRadians(de.latitude))
            val achados = naCaixa(tipos, listOf(de.longitude - aperto, de.latitude - raio, de.longitude + aperto, de.latitude + raio), Int.MAX_VALUE)
            val certos = achados.filter { it.lugar.metrosAte(de) <= raio * METROS_POR_GRAU }
            if (certos.size >= quantos || raio > 12) return (if (raio > 12) achados else certos).sortedBy { it.lugar.metrosAte(de) }.take(quantos)
            raio *= 3
        }
    }

    /** Busca por nome ou rua, com cidade junto se a pessoa quiser: "rua ruy barbosa itaberaba". */
    suspend fun procurar(consulta: String, perto: Lugar?, maximo: Int = 30): List<LugarNoMapa> {
        val termos = consulta.semAcento().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        if (termos.none { it.length > 1 }) return emptyList()
        // Só letras e números chegam aqui: nada do que a pessoa digita vira comando da busca.
        val pedido = termos.mapIndexed { i, termo -> if (i == termos.lastIndex) "$termo*" else termo }.joinToString(" ")
        val achados = emCadaUm { banco -> banco.lugares("id IN (SELECT docid FROM busca WHERE busca MATCH ? LIMIT 3000)", arrayOf(pedido)) }
        val inteiro = termos.joinToString(" ")
        return achados.sortedWith(
            compareBy<LugarNoMapa> { if (it.nome.semAcento().replace(Regex("[^a-z0-9]+"), " ").trim() == inteiro) 0 else 1 }
                .thenBy { ORDEM.indexOf(it.tipo).let { i -> if (i < 0) ORDEM.size else i } }
                .thenBy { if (perto == null) 0.0 else it.lugar.metrosAte(perto) },
        ).distinctBy { Triple(it.nome, it.tipo, it.cidade.ifEmpty { it.lugar.decimal() }) }.take(maximo)
    }

    /** Hospitais da lista oficial de soro. Sem [tipo], todos; com [tipo], só os que atendem aquele acidente. */
    suspend fun comSoro(tipo: TipoDeSoro? = null): List<LugarNoMapa> = emCadaUm { banco ->
        banco.rawQuery("SELECT nome, cidade, endereco, telefone, telefone_cnes, lat, lon, precisao, tipos, suprido FROM soro", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val tipos = c.texto(8).split(',').mapNotNull(TipoDeSoro::de).toSet()
                    val precisao = when (c.texto(7)) { "endereco" -> Precisao.ENDERECO; "cidade" -> Precisao.CIDADE; else -> Precisao.CONFIRMADA }
                    // A lista oficial traz "não disponível" onde falta número.
                    val (daLista, doCnes) = listOf(c.texto(3), c.texto(4)).map { t -> t.takeIf { digitos(it).length > 2 }.orEmpty() }
                    val telefone = daLista.ifEmpty { doCnes }
                    add(LugarNoMapa(c.texto(0), TipoDeLugar.HOSPITAL, Lugar(c.getDouble(5), c.getDouble(6)), c.texto(1), c.texto(2), telefone, "", Soro(tipos, precisao, c.texto(9), doCnes.takeIf { digitos(it) !in digitos(telefone) }.orEmpty())))
                }
            }
        }
    }.filter { tipo == null || tipo in it.soro!!.tipos }

    suspend fun dados(): DadosDosLugares? = emCadaUm { banco ->
        val valores = banco.rawQuery("SELECT chave, valor FROM sobre", null).use { c -> buildMap { while (c.moveToNext()) put(c.texto(0), c.texto(1)) } }
        listOf(DadosDosLugares(valores["versao"].orEmpty(), valores["lista_data"].orEmpty(), valores["lista_url"].orEmpty()))
    }.firstOrNull()

    private fun digitos(texto: String) = texto.filter { it.isDigit() }

    private companion object {
        const val MARCA = "BornalLugares"
        const val METROS_POR_GRAU = 110_500.0
        val ORDEM = listOf(TipoDeLugar.CIDADE, TipoDeLugar.HOSPITAL, TipoDeLugar.UPA, TipoDeLugar.BAIRRO, TipoDeLugar.POVOADO, TipoDeLugar.SAUDE, TipoDeLugar.BOMBEIROS, TipoDeLugar.POLICIA, TipoDeLugar.FARMACIA, TipoDeLugar.RUA)
    }
}
