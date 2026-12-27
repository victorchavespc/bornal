package io.github.victorchavespc.bornal.guias

import android.content.res.AssetManager
import io.github.victorchavespc.bornal.nucleo.BuscaDeGuias
import io.github.victorchavespc.bornal.nucleo.BuscaDeTrechos
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Situacao
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.Triagem

/** Guias e triagem que vão dentro do APK, lidos uma vez para a memória: SOCORRO não pode esperar o disco. */
class GuiasDoApp(val todos: List<Guia>, val triagem: List<Situacao>) {
    private val porId = todos.associateBy { it.id }
    private val busca by lazy { BuscaDeGuias(todos) }
    /** Para perguntas com palavras do dia a dia, na aba Perguntar. */
    val trechos by lazy { BuscaDeTrechos(todos) }

    fun guia(id: String?): Guia? = porId[id]
    fun doTema(tema: Tema): List<Guia> = todos.filter { it.tema == tema }
    fun ligados(guia: Guia): List<Guia> = guia.veja.mapNotNull(porId::get)
    fun procurar(consulta: String): List<Guia> = busca.procurar(consulta)

    companion object {
        /** No alto da lista do assunto: dão a ordem das coisas e levam aos outros. */
        private val POR_ONDE_COMECAR = setOf("primeiro-dia-ao-primeiro-ano", "primeiras-72-horas")

        fun ler(arquivos: AssetManager): GuiasDoApp {
            fun texto(caminho: String) = arquivos.open(caminho).use { it.readBytes().toString(Charsets.UTF_8) }
            val guias = Tema.entries.flatMap { tema ->
                val pasta = "guias/${tema.pasta}"
                arquivos.list(pasta).orEmpty().map { nome -> Guia.ler(nome.removeSuffix(".txt"), tema, texto("$pasta/$nome")) }.sortedWith(compareBy({ it.id !in POR_ONDE_COMECAR }, { it.titulo }))
            }
            return GuiasDoApp(guias, Triagem.ler(texto("triagem.txt")))
        }
    }
}
