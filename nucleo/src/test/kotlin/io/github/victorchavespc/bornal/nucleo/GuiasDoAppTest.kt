package io.github.victorchavespc.bornal.nucleo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lê os guias de verdade, os mesmos que vão dentro do APK. */
class GuiasDoAppTest {
    private val pasta = File(System.getProperty("bornal.guias"))
    private val guias = Tema.entries.flatMap { tema ->
        File(pasta, tema.pasta).listFiles().orEmpty().sorted().map { Guia.ler(it.name.removeSuffix(".txt"), tema, it.readText()) }
    }

    /** Todos os temas pedidos na especificação. */
    private val pedidos = mapOf(
        Tema.PRIMEIROS_SOCORROS to "parada-cardiaca engasgo hemorragia choque queimadura infarto avc convulsao alergia-grave asma posicao-de-recuperacao " +
            "cabeca-e-coluna fratura torax hipotermia congelamento insolacao afogamento intoxicacao overdose monoxido-de-carbono choque-eletrico ferida " +
            "mordida-e-raiva diarreia-e-desidratacao parto dente olhos hipoglicemia dor-e-febre kit",
        Tema.BRASIL to "jararaca cascavel surucucu coral escorpiao aranha lonomia abelhas agua-viva leptospirose dengue chagas barragem enchente " +
            "deslizamento seca-e-calor",
        Tema.AGUA to "tornar-potavel quanto-guardar armazenar escondida-em-casa achar-no-mato achar-no-semiarido chuva poco-e-cisterna",
        Tema.COMIDA to "sem-geladeira estoque-de-2-semanas cozinhar-sem-energia racionar coleta pesca conservar horta-rapida",
        Tema.ABRIGO_E_FOGO to "frio calor fogo fogo-na-chuva abrigo dormir-no-frio vedar-comodo higiene-sem-agua lixo-e-pragas",
        Tema.DESASTRES to "primeiras-72-horas falta-de-energia pane-de-internet tempestade-e-raio vendaval terremoto tsunami vulcao incendio-em-casa " +
            "incendio-florestal gas acidente-quimico nuclear pandemia conflito-e-tumulto tempestade-solar",
        Tema.ORIENTACAO to "norte-pelo-sol sul-pelo-cruzeiro ler-mapa-e-terreno perdido-na-mata sinalizar-resgate atravessar-rio distancia-e-luz-do-dia",
        Tema.ENERGIA_E_COMUNICACAO to "bateria-por-dias carregar-sem-rede gerador radio contato-sem-rede sos-por-satelite luz guardar-documentos",
        Tema.PESSOAS to "plano-de-familia mochila-de-emergencia criancas idosos-e-pcd animais panico vizinhos seguranca-em-casa boatos-e-golpes " +
            "evacuacao cuidar-de-doente obito-sem-socorro",
    ).mapValues { (_, nomes) -> nomes.split(" ").toSet() }

    @Test fun temTodosOsTemasDaEspecificacao() {
        Tema.entries.forEach { tema -> assertEquals(tema.pasta, pedidos[tema], guias.filter { it.tema == tema }.map { it.id }.toSet()) }
        assertEquals("nada fora das pastas de tema", Tema.entries.map { it.pasta }.toSet(), pasta.list().orEmpty().toSet())
        assertEquals("nome repetido", guias.size, guias.map { it.id }.toSet().size)
    }

    @Test fun cabeNaTelaDoCelular() {
        val falhas = guias.flatMap { guia ->
            val linhas = guia.secoes.flatMap { it.passos + it.itens + it.texto + it.figuras().map(Figura::descricao) }
            listOfNotNull(
                "resumo longo (${guia.resumo.length})".takeIf { guia.resumo.length > 125 },
                "título longo".takeIf { guia.titulo.length > 45 },
                "sem palavras de busca".takeIf { guia.palavras.size < 3 },
                "sem passo a passo".takeIf { guia.passos.isEmpty() && guia.emergencia },
                "passos demais (${guia.passos.size})".takeIf { guia.passos.size > 11 },
            ).map { "${guia.id}: $it" } + linhas.filter { it.length > 190 }.map { "${guia.id}: linha longa: $it" }
        }
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    private fun Secao.figuras() = dosPassos.values + dosItens.values

    /** Toda figura citada existe, e todo desenho de passo é usado. */
    @Test fun figurasExistem() {
        val desenhos = File(pasta, "../../res/drawable").list().orEmpty().filter { it.startsWith("figura_") }.map { it.removePrefix("figura_").removeSuffix(".xml") }.toSet()
        assertEquals(desenhos, guias.flatMap { guia -> guia.secoes.flatMap { it.figuras() } }.map { it.nome }.toSet())
    }

    /** Só telefones já conferidos em fonte oficial podem virar botão de ligar ou aparecer no texto. */
    @Test fun telefonesConferidos() {
        val botoes = guias.mapNotNull { it.ligar }.toSet()
        assertTrue("$botoes", setOf("188", "190", "192", "193", "199").containsAll(botoes))
        val falhas = guias.flatMap { guia -> Regex("""0800[\d ]+""").findAll(guia.textoCorrido()).map { guia.id to it.value.trim() }.toList() }
            .filter { it.second != "0800 722 6001" }
        assertTrue("$falhas", falhas.isEmpty())
    }

    /** O guia só pode citar ferramenta do Bornal que existe na tela. */
    @Test fun naoPrometeFerramentaQueNaoExiste() {
        val existem = listOf("ficha médica", "Mantimentos", "bússola", "SOS em luz", "mapa do céu", "respiração guiada", "Luz vermelha", "guias do Bornal", "relógio")
        val falhas = guias.flatMap { guia -> guia.textoCorrido().lines().filter { l -> "Bornal" in l && existem.none { it in l } }.map { "${guia.id}: $it" } }
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    /** SOCORRO, situação e opção: três toques até o passo a passo. */
    @Test fun triagemLevaAGuiaComPassos() {
        val situacoes = Triagem.ler(File(pasta.parentFile, "triagem.txt").readText())
        val porId = guias.associateBy { it.id }
        val falhas = situacoes.flatMap { it.opcoes }.filter { porId[it.guia]?.let { guia -> guia.emergencia && guia.passos.isNotEmpty() } != true }
        assertTrue("$falhas", falhas.isEmpty())
        val fora = guias.filter { it.tema == Tema.PRIMEIROS_SOCORROS && it.emergencia }.map { it.id } - situacoes.flatMap { it.opcoes }.map { it.guia }.toSet()
        assertTrue("primeiros socorros fora da triagem: $fora", fora.isEmpty())
        assertEquals("RCP é a primeira opção da primeira situação", Triagem.RCP, situacoes.first().opcoes.first().guia)
    }

    @Test fun buscaAchaOQueSePrecisa() {
        val busca = BuscaDeGuias(guias)
        mapOf(
            "convulsão" to "convulsao", "picada de cobra" to "jararaca", "botijão" to "gas", "raio" to "tempestade-e-raio", "rcp" to "parada-cardiaca",
            "sangramento" to "hemorragia", "estou perdido" to "perdido-na-mata", "sem luz" to "falta-de-energia", "água sanitária" to "tornar-potavel",
            "derrame" to "avc", "engasgado" to "engasgo", "veneno" to "intoxicacao", "bebê nascendo" to "parto",
        ).forEach { (consulta, esperado) ->
            val achados = busca.procurar(consulta).map { it.id }
            assertTrue("$consulta: $achados", esperado in achados.take(6))
        }
    }
}
