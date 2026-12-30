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
            "mordida-e-raiva diarreia-e-desidratacao parto dente olhos hipoglicemia dor-e-febre kit farpa-anzol-e-anel esmagado",
        Tema.SEM_SOCORRO to "primeiro-dia-ao-primeiro-ano ficar-ou-sair viajar-a-pe nao-chamar-atencao vigia-e-defesa encontro-com-estranhos " +
            "grupo-e-regras troca buscar-recursos predio-danificado lei-na-crise cabeca-no-lugar ferida-infectada antibiotico-sem-medico " +
            "remedio-vencido remedio-continuo insulina osso-quebrado tiro-e-facada parto-sem-hospital recem-nascido febre-e-tosse " +
            "dor-de-barriga surto-e-isolamento sarna-piolho-micose carregar-ferido curativo-improvisado bebe-sem-leite parar-de-beber evitar-gravidez " +
            "dor-de-dente plantas-que-tratam xixi-ardendo",
        Tema.BRASIL to "jararaca cascavel surucucu coral escorpiao aranha lonomia abelhas agua-viva arraia corrente-de-retorno carrapato leptospirose dengue chagas barragem enchente " +
            "deslizamento seca-e-calor onca-e-bicho-grande",
        Tema.AGUA to "tornar-potavel quanto-guardar armazenar escondida-em-casa achar-no-mato achar-no-semiarido chuva poco-e-cisterna filtro-de-areia limpar-poco mar-e-destilar puxar-sem-bomba",
        Tema.COMIDA to "sem-geladeira estoque-de-2-semanas cozinhar-sem-energia racionar coleta pesca conservar horta-rapida " +
            "plantar-para-viver guardar-sementes graos-por-meses galinhas caca-e-armadilha abater-e-limpar charque mandioca-brava " +
            "plantas-do-quintal adubo-de-resto fome-longa fogao-de-tijolo forno-solar sal " +
            "milho-com-cinza fermentar insetos criar-coelhos porco-e-cabra",
        Tema.ABRIGO_E_FOGO to "frio calor fogo fogo-na-chuva abrigo dormir-no-frio vedar-comodo higiene-sem-agua lixo-e-pragas latrina sabao-de-cinza nos-e-cordas fogo-sem-fosforo",
        Tema.DESASTRES to "primeiras-72-horas falta-de-energia pane-de-internet tempestade-e-raio vendaval terremoto tsunami vulcao incendio-em-casa " +
            "incendio-florestal gas acidente-quimico nuclear pandemia conflito-e-tumulto tempestade-solar carro-na-agua elevador multidao predio-sem-luz",
        Tema.ORIENTACAO to "norte-pelo-sol sul-pelo-cruzeiro ler-mapa-e-terreno perdido-na-mata sinalizar-resgate atravessar-rio distancia-e-luz-do-dia codigo-morse a-deriva carro-parado",
        Tema.ENERGIA_E_COMUNICACAO to "bateria-por-dias carregar-sem-rede gerador radio contato-sem-rede sos-por-satelite luz guardar-documentos energia-solar combustivel bateria-de-carro",
        Tema.OFICIOS to "afiar costurar sapato bicicleta carvao vela-e-lamparina couro casa-de-barro",
        Tema.PESSOAS to "plano-de-familia mochila-de-emergencia criancas idosos-e-pcd animais panico vizinhos seguranca-em-casa boatos-e-golpes " +
            "evacuacao cuidar-de-doente obito-sem-socorro cachorro-bravo assalto-e-sequestro",
    ).mapValues { (_, nomes) -> nomes.split(" ").toSet() }

    @Test fun temTodosOsTemasDaEspecificacao() {
        Tema.entries.forEach { tema -> assertEquals(tema.pasta, pedidos[tema], guias.filter { it.tema == tema }.map { it.id }.toSet()) }
        assertEquals("nada fora das pastas de tema", Tema.entries.map { it.pasta }.toSet(), pasta.list().orEmpty().toSet())
        assertEquals("nome repetido", guias.size, guias.map { it.id }.toSet().size)
    }

    @Test fun cabeNaTelaDoCelular() {
        val falhas = guias.flatMap { guia ->
            val linhas = guia.secoes.flatMap { it.passos + it.itens + it.texto + it.explicaPassos.values + it.explicaItens.values + it.figuras().map(Figura::descricao) }
            listOfNotNull(
                "resumo longo (${guia.resumo.length})".takeIf { guia.resumo.length > 125 },
                "título longo".takeIf { guia.titulo.length > 45 },
                "sem palavras de busca".takeIf { guia.palavras.size < 3 },
                "sem passo a passo".takeIf { guia.passos.isEmpty() && guia.emergencia },
                "passos demais (${guia.passos.size})".takeIf { guia.passos.size > 11 },
            ).map { "${guia.id}: $it" } + guia.secoes.mapNotNull { it.tabela }.flatMap { t -> (t.linhas + listOf(t.cabecalho)).flatten().filter { it.length > 70 } }.map { "${guia.id}: célula longa: $it" } + linhas.filter { it.length > 190 }.map { "${guia.id}: linha longa: $it" }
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
        val existem = listOf("ficha médica", "Mantimentos", "bússola", "SOS em luz", "mapa do céu", "respiração guiada", "Luz vermelha", "guias do Bornal", "relógio", "Morse", "conversa do Bornal")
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

    /** "Veja também" leva a um guia que existe, nunca a ele mesmo, e o tema do socorro que não vem não deixa ninguém num beco. */
    @Test fun ligacoesLevamAGuiaQueExiste() {
        val ids = guias.map { it.id }.toSet()
        val falhas = guias.flatMap { guia -> guia.veja.filter { it !in ids || it == guia.id || guia.veja.count(it::equals) > 1 }.map { "${guia.id}: $it" } }
        assertTrue("$falhas", falhas.isEmpty())
        assertTrue(guias.filter { it.veja.size > 4 }.joinToString { it.id }, guias.none { it.veja.size > 4 })
        assertEquals(emptyList<String>(), guias.filter { it.tema == Tema.SEM_SOCORRO && it.veja.isEmpty() }.map { it.id })
        assertEquals(emptyList<String>(), guias.flatMap { guia -> guia.contrario.filter { it !in ids || it == guia.id }.map { "${guia.id}: $it" } })
    }

    /** Quem lê o guia de emergência acha, no fim, o que fazer quando não há a quem chamar. */
    @Test fun emergenciasDizemOQueFazerSemSocorro() {
        val comSaida = guias.filter { guia -> guia.secoes.any { it.sozinho } }.map { it.id }.toSet()
        val esperados = ("hemorragia queimadura ferida fratura parto torax diarreia-e-desidratacao dor-e-febre dente asma convulsao infarto avc mordida-e-raiva " +
            "alergia-grave olhos hipoglicemia jararaca cascavel escorpiao leptospirose dengue parada-cardiaca choque hipotermia insolacao overdose " +
            "intoxicacao afogamento choque-eletrico monoxido-de-carbono cabeca-e-coluna coral surucucu aranha abelhas lonomia carrapato arraia").split(" ").toSet()
        assertEquals(esperados, comSaida)
    }

    @Test fun buscaAchaOQueSePrecisa() {
        val busca = BuscaDeGuias(guias)
        mapOf(
            "convulsão" to "convulsao", "picada de cobra" to "jararaca", "botijão" to "gas", "raio" to "tempestade-e-raio", "rcp" to "parada-cardiaca",
            "sangramento" to "hemorragia", "estou perdido" to "perdido-na-mata", "sem luz" to "falta-de-energia", "água sanitária" to "tornar-potavel",
            "derrame" to "avc", "engasgado" to "engasgo", "veneno" to "intoxicacao", "bebê nascendo" to "parto",
            "antibiótico" to "antibiotico-sem-medico", "apendicite" to "dor-de-barriga", "caçar" to "caca-e-armadilha", "galinha" to "galinhas",
            "tiro" to "tiro-e-facada", "saque" to "vigia-e-defesa", "banheiro" to "latrina", "sabão" to "sabao-de-cinza", "insulina" to "insulina",
            "carne seca" to "charque", "sementes" to "guardar-sementes", "febre" to "dor-e-febre", "hipertensão" to "remedio-continuo",
            "fórmula do bebê" to "bebe-sem-leite", "cachaça" to "parar-de-beber", "camisinha" to "evitar-gravidez", "gasolina" to "combustivel",
            "painel solar" to "energia-solar", "preso no elevador" to "elevador", "carro afundando" to "carro-na-agua", "arraia" to "arraia",
            "tirar carrapato" to "carrapato", "mar puxando" to "corrente-de-retorno", "broto" to "horta-rapida", "escara" to "cuidar-de-doente", "nó" to "nos-e-cordas", "como dar um nó" to "nos-e-cordas", "fogão a lenha" to "fogao-de-tijolo",
            "pisoteado" to "multidao", "dor de dente" to "dor-de-dente", "onça" to "onca-e-bicho-grande", "cachorro atacando" to "cachorro-bravo",
            "naufrágio" to "a-deriva", "chá" to "plantas-que-tratam", "infecção urinária" to "xixi-ardendo", "anzol" to "farpa-anzol-e-anel",
            "água salgada" to "mar-e-destilar", "bomba manual" to "puxar-sem-bomba", "apartamento" to "predio-sem-luz", "forno solar" to "forno-solar",
            "fazer sal" to "sal", "amolar faca" to "afiar", "sequestro" to "assalto-e-sequestro", "carro atolado" to "carro-parado",
            "chupeta" to "carro-parado", "acender fogo sem fósforo" to "fogo-sem-fosforo", "bateria de carro" to "bateria-de-carro",
            "perna esmagada" to "esmagado", "roupa rasgada" to "costurar", "zíper" to "costurar", "sola solta" to "sapato", "pneu furado" to "bicicleta", "fazer carvão" to "carvao",
            "fazer vela" to "vela-e-lamparina", "curtir couro" to "couro", "tijolo de barro" to "casa-de-barro", "chucrute" to "fermentar",
            "comer inseto" to "insetos", "criar coelho" to "criar-coelhos", "cabra" to "porco-e-cabra", "milho seco" to "milho-com-cinza",
        ).mapNotNull { (consulta, esperado) ->
            val achados = busca.procurar(consulta).map { it.id }.take(6)
            "$consulta: $achados".takeIf { esperado !in achados }
        }.let { assertTrue(it.joinToString("\n"), it.isEmpty()) }
    }
}
