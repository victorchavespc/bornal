package io.github.victorchavespc.bornal.biblioteca

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.util.Log
import io.github.victorchavespc.bornal.nucleo.TipoDeArquivo
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.semAcento
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [pagina] começa em zero e só vale para PDF. */
data class AchadoNoDocumento(val caminho: String, val nome: String, val pagina: Int, val trecho: String)

/**
 * Texto dos documentos da pasta, para a busca única. Fica na área interna e pode ser refeito a qualquer momento:
 * apagar este banco não perde nada.
 */
class Documentos(contexto: Context, private val biblioteca: Biblioteca, private val arquivos: Arquivos) :
    SQLiteOpenHelper(contexto, "busca.db", null, 1) {

    private val _lidos = MutableStateFlow(0)
    /** Aumenta cada vez que o banco fica igual à pasta: quem mostra uma busca sabe que é hora de refazê-la. */
    val lidos: StateFlow<Int> = _lidos

    override fun onCreate(banco: SQLiteDatabase) {
        banco.execSQL("CREATE TABLE arquivo (caminho TEXT PRIMARY KEY, nome TEXT NOT NULL, tamanho INTEGER NOT NULL)")
        banco.execSQL("CREATE VIRTUAL TABLE pagina USING fts4(caminho, numero, texto, notindexed=caminho, notindexed=numero, tokenize=unicode61)")
    }

    override fun onUpgrade(banco: SQLiteDatabase, de: Int, para: Int) = Unit

    /** Mantém o banco igual à pasta, lendo só o que entrou ou mudou. */
    fun acompanhar(escopo: CoroutineScope) = escopo.launch(Dispatchers.IO) {
        biblioteca.acervo.filterNotNull().collect { acervo ->
            try {
                atualizar(acervo.filter { it.tipo == TipoItem.DOCUMENTO })
            } catch (erro: SQLiteException) {
                Log.w(MARCA, "Busca nos documentos parada", erro)
            }
            _lidos.value++
        }
    }

    internal fun atualizar(documentos: List<Livro>) {
        val banco = writableDatabase
        val guardados = HashMap<String, Long>()
        banco.rawQuery("SELECT caminho, tamanho FROM arquivo", null).use { while (it.moveToNext()) guardados[it.getString(0)] = it.getLong(1) }
        val atuais = documentos.associateBy { it.caminho }
        (guardados.keys - atuais.keys).forEach { esquecer(banco, it) }
        for (documento in documentos) {
            if (guardados[documento.caminho] == documento.tamanho) continue
            val paginas = runCatching { textos(documento.caminho) }.onFailure { Log.w(MARCA, "Documento sem texto legível", it) }.getOrDefault(emptyList())
            banco.beginTransaction()
            try {
                esquecer(banco, documento.caminho)
                paginas.forEachIndexed { numero, texto ->
                    if (texto.isNotBlank()) banco.insert("pagina", null, ContentValues().apply { put("caminho", documento.caminho); put("numero", numero); put("texto", texto) })
                }
                banco.insert("arquivo", null, ContentValues().apply { put("caminho", documento.caminho); put("nome", documento.nome); put("tamanho", documento.tamanho) })
                banco.setTransactionSuccessful()
            } finally {
                banco.endTransaction()
            }
        }
    }

    private fun esquecer(banco: SQLiteDatabase, caminho: String) {
        banco.delete("arquivo", "caminho = ?", arrayOf(caminho))
        banco.delete("pagina", "caminho = ?", arrayOf(caminho))
    }

    private fun textos(caminho: String): List<String> = when (arquivos.tipo(Origem(caminho))) {
        // O Android só entrega o texto de PDF a partir da versão 15; antes disso, vale a busca pelo nome.
        TipoDeArquivo.PDF -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) emptyList() else arquivos.descritor(Origem(caminho)).use { descritor ->
            PdfRenderer(descritor).use { pdf -> (0 until pdf.pageCount).map { n -> pdf.openPage(n).use { pagina -> pagina.textContents.joinToString("\n") { it.text } } } }
        }
        TipoDeArquivo.TEXTO, TipoDeArquivo.PAGINA -> listOf(arquivos.conteudo(Origem(caminho), MAIOR_TEXTO).toString(Charsets.UTF_8))
        else -> emptyList()
    }

    suspend fun procurar(consulta: String, maximo: Int = 5): List<AchadoNoDocumento> = withContext(Dispatchers.IO) {
        val termos = consulta.semAcento().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }
        if (termos.isEmpty()) return@withContext emptyList()
        try {
            val porNome = readableDatabase.rawQuery("SELECT caminho, nome FROM arquivo", null).use { cursor ->
                buildList { while (cursor.moveToNext()) { val nome = cursor.getString(1).semAcento(); if (termos.all { it in nome }) add(AchadoNoDocumento(cursor.getString(0), cursor.getString(1), 0, "")) } }
            }
            // Cada termo vai entre aspas e com asterisco: nada do que a pessoa digita vira comando da busca.
            val pedido = termos.joinToString(" ") { "\"$it*\"" }
            val noTexto = readableDatabase.rawQuery(
                "SELECT p.caminho, a.nome, p.numero, snippet(pagina, '', '', '…', 2, 18) FROM pagina p JOIN arquivo a ON a.caminho = p.caminho WHERE pagina MATCH ? LIMIT ?", arrayOf(pedido, maximo.toString()),
            ).use { cursor -> buildList { while (cursor.moveToNext()) add(AchadoNoDocumento(cursor.getString(0), cursor.getString(1), cursor.getInt(2), cursor.getString(3).replace(Regex("\\s+"), " ").trim())) } }
            (porNome.filter { nome -> noTexto.none { it.caminho == nome.caminho } } + noTexto).take(maximo)
        } catch (erro: SQLiteException) {
            Log.w(MARCA, "Busca nos documentos falhou", erro)
            emptyList()
        }
    }

    /** Páginas inteiras que tenham ao menos uma das palavras, primeiro as que têm todas: quem pergunta não usa as palavras do documento. */
    suspend fun paginasSobre(consulta: String, maximo: Int): List<AchadoNoDocumento> = withContext(Dispatchers.IO) {
        val termos = consulta.semAcento().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.distinct()
        if (termos.isEmpty()) return@withContext emptyList()
        try {
            listOf(" ", " OR ").flatMap { juncao ->
                readableDatabase.rawQuery(
                    "SELECT p.caminho, a.nome, p.numero, CASE WHEN length(p.texto) > $PAGINA_GRANDE THEN snippet(pagina, '', '', '\n', 2, 64) ELSE p.texto END " +
                        "FROM pagina p JOIN arquivo a ON a.caminho = p.caminho WHERE pagina MATCH ? LIMIT ?", arrayOf(termos.joinToString(juncao) { "\"$it*\"" }, maximo.toString()),
                ).use { cursor -> buildList { while (cursor.moveToNext()) add(AchadoNoDocumento(cursor.getString(0), cursor.getString(1), cursor.getInt(2), cursor.getString(3))) } }
            }.distinctBy { it.caminho to it.pagina }.take(maximo)
        } catch (erro: SQLiteException) {
            Log.w(MARCA, "Busca nos documentos falhou", erro)
            emptyList()
        }
    }

    private companion object {
        const val PAGINA_GRANDE = 60_000
        const val MARCA = "BornalDocs"
        const val MAIOR_TEXTO = 16 shl 20
    }
}
