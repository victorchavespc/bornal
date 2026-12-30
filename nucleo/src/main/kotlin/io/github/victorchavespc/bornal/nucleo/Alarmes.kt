package io.github.victorchavespc.bornal.nucleo

/**
 * Jeitos de contar uma emergência que a busca por palavras não pesa direito: "não para de sangrar" tem uma palavra só do guia.
 * A ordem importa: engasgo antes de "não respira", droga antes de "não acorda". Os exemplos cobrados estão em emergencias.txt e conversas.txt, nos testes.
 */
internal object Alarmes {
    private const val CORPO = "(maos?|bracos?|pernas?|pes?|dedos?|rosto|cara|lingua|boca|barriga|costas|coxa|peito|pele|corpo|pescoco|cabeca)"
    private const val TOMOU = "(bebeu|bebi|tomou|tomei|tomaram|engoliu|engoli|ingeriu|comeu|comi|provou)"
    private const val GENTE = "(pai|mae|filh[oa]|ele|ela|pessoa|marido|esposa|mulher|homem|crianca|bebe|nenem|amig[oa]|avo|vovo|vo|irmao?|menin[oa]|moc[oa]|vizinh[oa]|tio|tia|sogr[oa]|namorad[oa]|colega|senhora?|idos[oa]|alguem)"

    private val SINAIS: List<Pair<Regex, String>> = listOf(
        "^(?!.*\\b(carro|moto|motor)\\b).*\\b(des)?engasg(ou|ad[oa]|ando|uei|ar|o)\\b|\\bengoli(u|)\\b.{0,40}\\bnao consegue respirar|\\b(pres[oa]|entalad[oa]|parad[oa])\\b.{0,10}\\bgarganta" to "engasgo",
        "\\b(drogas?|cocaina|crack|heroina|opioides?|morfina|fentanil|calmantes?|ecstasy|metadona)\\b.{0,40}\\b(nao (acorda|reage|responde|respira)|desmai\\w+|passando mal)" to "overdose",
        "$TOMOU\\b.{0,30}\\b(detergente|agua sanitaria|venenos?|chumbinho|raticida|soda|desinfetante|gasolina|querosene|solvente|agrotoxico|inseticida|removedor|amaciante|cloro|alvejante|pilha|acido|" +
            "(os|muit[oa]s|varios|tod[oa]s) (os |as )?(remedios?|comprimidos?|gotas)|remedios? (d[aeo]s?|errad[oa])|cartela)\\b|\\b(foi|fui|esta|estou) (envenenad|intoxicad)[oa]" to "intoxicacao",
        "^(?!.*\\b(carro|moto|motor|dividas?|trabalho|problemas|tarefas)\\b).*\\bafog(ou|ando|ad[oa]|amento)\\b|\\btir(ei|amos|aram|ou)\\b.{0,25}\\b(da agua|do mar|do rio|da piscina|do acude)\\b.{0,40}\\b(nao|desmai\\w+|inconscient\\w+)" to "afogamento",
        "\\b(levou|tomou|levei|tomei|recebeu) (um |uma )?(choque|descarga)\\b(?!.*(realidade|cultura))|\\beletrocut\\w+|\\bgrudad[oa] no fio" to "choque-eletrico",
        "\\b(facadas?|tiros?|bala|perfur\\w+)\\b.{0,20}\\b(peito|torax|pulmao)\\b" to "torax",
        "^(?!.*\\b(nariz|gengiva|menstrua\\w*)\\b).*\\bsangr(a|ando|amento)\\b|\\bpara de sangrar|\\besguich\\w+ sangue|\\bsangue esguich\\w+|\\bhemorragia\\b|\\besfaquead[oa]|\\bbalead[oa]|\\b(levou|levei|tomou|tomei) (um |uma |uns |varias |dois )?(tiros?|facadas?)|" +
            "\\b(dedos?|mao|braco|perna|pe)\\b.{0,25}\\b(cortad[oa] fora|decepad[oa]|arrancad[oa]|amputad[oa])" to "hemorragia",
        "\\bconvuls(ao|oes|ionando|ionou)\\b|\\bataque epile\\w+|\\bse debatendo\\b|\\bespum\\w+ (pela|na) boca" to "convulsao",
        "\\b(teve|tendo|ter|sofreu|e|um) (um )?(avc|derrame)\\b|\\b(boca|rosto|face|cara)\\b.{0,15}\\b(tort[oa]|paralisad[oa]|caid[oa])\\b|\\bmetade do (rosto|corpo)\\b|\\bfala\\b.{0,20}\\benrolad[oa]" to "avc",
        "\\b(carro|caminhonete|caminhao|onibus)\\b.{0,25}\\b(afundando|afundou|submers[oa]|(caiu|dentro) (n[oa]|d[oa]) (rio|lago|lagoa|acude|represa|mar|agua|canal))\\b" to "carro-na-agua",
        "\\b(mar|repuxo)\\b.{0,15}\\b((me|nos) (puxando|levando|arrastando)|(puxando|levando|arrastando) (o |a |um |uma |meu |minha )*$GENTE)\\b" to "corrente-de-retorno",
        "\\binfart(o|ando|ou|e)\\b|\\b(dor|aperto|pressao|queimacao)\\b.{0,15}\\bno peito" to "infarto",
        "\\bcrise de asma|\\basma\\b.{0,30}\\b(bombinha|ataque|respirar)|\\bchiado\\b.{0,8}\\bno peito" to "asma",
        "\\banafila\\w+|\\bgarganta (esta |ta )?fechando|\\b(comeu|comi|tomou|tomei|picad[oa]|ferroada|abelhas?|vespas?|remedio|camarao|amendoim)\\b.{0,60}\\b(rosto|labios?|lingua|garganta|cara|boca)\\b.{0,20}\\binch\\w+" to "alergia-grave",
        "\\bparou de respirar|\\bboca a boca\\b|\\brcp\\b|\\bnao (esta |ta )?respira(ndo)?\\b|\\bsem (respirar|pulso)\\b|\\bcoracao\\b.{0,12}\\bparou|\\bmassagem (cardiaca|no coracao)|\\bparada cardiaca" to "parada-cardiaca",
        "\\b$GENTE\\b.{0,40}\\bnao (acorda|reage|responde)\\b(?! (cedo|na hora|de manha|mensage\\w+|minhas|meus|o whats\\w*|as|ao))|\\bdesmaiou\\b|\\b(pisotead|esmagad|atropelad|soterrad)[oa]\\b.{0,40}\\bnao (acorda|reage|responde)\\b" to "parada-cardiaca",
        // Depois da parada cardíaca: se quem estava no aperto ou embaixo do peso não acorda, a massagem vem antes.
        "\\b(esmag\\w+|pisote\\w+)\\b.{0,40}\\b(multidao|aglomeracao|gente|show|estadio)\\b|\\b(multidao|aglomeracao)\\b.{0,25}\\b(esmag\\w+|pisote\\w+)|\\bpres[oa]s?\\b.{0,20}\\b(multidao|aglomeracao)\\b" to "multidao",
        "^(?!.*\\b(agua|gat[oa]|cachorr[oa]|chaves?|bola|celular)\\b).*(\\b(pres[oa]s?|soterrad[oa]s?|esmagad[oa]s?)\\b.{0,30}\\b(embaixo|debaixo|escombros?)\\b|" +
            "\\b(parede|muro|laje|viga|carro|trator|arvore|poste|geladeira|armario|pedra)\\b.{0,15}\\b(caiu|tombou|virou|desabou|esta|ta|ficou)\\b.{0,12}\\b(em cima|sobre)\\b.{0,25}\\b($GENTE|pernas?|bracos?|pe|mao|mim)\\b|\\b(perna|braco)\\b.{0,15}\\besmagad[oa]\\b)" to "esmagado",
        "^(?!.*\\b(lagarta|taturana|agua.viva|caravela|medusa)\\b).*(\\b(agua|oleo|cafe|cha|sopa|leite|panela|gordura|vapor)\\b.{0,15}\\b(ferv\\w+|quente)\\b.{0,30}\\b$CORPO\\b|\\b(me queimei|se queimou)\\b|\\bqueimaduras?\\b|\\bqueim(ei|ou)\\b.{0,8}\\b$CORPO\\b|\\b(roupa|cabelo)\\b.{0,14}\\b(pegou|pegando) fogo)" to "queimadura",
        "\\b(caiu|entrou|espirrou|respingou|pingou|jogaram|furou|caco|estilhaco|lasca)\\b.{0,40}\\bolhos?\\b" to "olhos",
        "\\b(bateu|bati|bateram|pancada|batida)\\b.{0,20}\\bcabeca\\b|\\bcaiu\\b.{0,30}\\b(de cabeca|da escada|do telhado|da laje|da arvore|do cavalo|da moto|do andaime)\\b|\\bnao (sente|sinto) (as pernas|os bracos|o corpo)|\\bacidente de (moto|carro)\\b.{0,40}\\b(pessoa|ferid[oa]|caid[oa]|machuc\\w+)" to "cabeca-e-coluna",
        "\\bquebr(ei|ou|ada|ado)\\b.{0,14}\\b(bracos?|pernas?|pe|dedos?|ossos?|tornozelo|punho|clavicula|costelas?|mao|joelho|ombro|femur)\\b(?!.*\\b(mesa|cadeira|sofa|cama|oculos|bonec[oa])\\b)|\\bosso\\b.{0,15}\\b(para fora|expost[oa]|aparecendo)|\\btorc(i|eu) (o|a) (tornozelo|pe|joelho|punho|dedo)|" +
            "\\bdesloc(ou|uei) (o|a) (ombro|joelho|dedo|cotovelo)" to "fratura",
        "\\b(bebe|nenem|crianca)\\b.{0,15}\\b(nascendo|esta vindo|vai nascer agora|saindo)\\b|\\bbolsa (dela )?(estourou|rompeu)|\\btrabalho de parto|\\btendo o (nenem|bebe)" to "parto",
        // Antes do gás de cozinha, que manda abrir as janelas: com nuvem química na rua, o certo é fechar.
        "\\b(caminhao|carreta|trem|vagao|fabrica|industria|refinaria|navio)\\b.{0,40}\\b(tomb\\w+|vaz(ou|a|am|aram|ando|amento)|explodi\\w+|descarril\\w+)\\b.{0,60}\\b(nuvem|cheiro|gas|produto|quimic\\w+|fumaca|amonia|cloro)\\b|\\b(vaz(ou|a|am|aram|ando|amento)|nuvem)\\b.{0,25}\\b(quimic\\w+|toxic\\w+|amonia|gas cloro)\\b" to "acidente-quimico",
        "\\bcheiro\\b.{0,12}\\bgas\\b|\\bvaza(mento de|ndo) gas\\b|\\bgas\\b.{0,12}\\bvazando" to "gas",
        "\\b(casa|apartamento|predio|cozinha|cortina|panela|frigideira|quarto|sofa|fogao|botijao)\\b.{0,20}\\b(pegou|pegando|em|esta com) (fogo|chamas)\\b|\\b(casa|apartamento|predio|andar|corredor|escada|quarto)\\b.{0,20}\\b(chei[oa] de|tomad[oa] (de|pela)|com muita) fumaca\\b" to "incendio-em-casa",
        "\\bagua\\b.{0,30}\\b(entrando|invadi\\w+)\\b.{0,12}\\b(casa|quintal|rua)\\b|\\bcercad[oa]s? (de|pela) agua|\\bcarro\\b.{0,20}\\b(enxurrada|enchente)" to "enchente",
        "\\braios? (caindo|caiu|cairam)|\\bcaindo (muito )?raios?" to "tempestade-e-raio",
        "^(?!.*\\b(cascavel|coral|surucucu|pico de jaca)\\b).*(\\bcobra\\b.{0,20}\\b(picou|mordeu|me pegou)|\\b(picad[oa]|mordid[oa])\\b.{0,8}\\b(cobra|serpente)\\b)" to "jararaca",
        "\\b(suspeita|sintomas?|sinais|remedios?|tomar|aas|aspirina|ibuprofeno|dipirona)\\b.{0,30}\\bdengue\\b|\\bdengue\\b.{0,30}\\b(remedio|tomar|aas|aspirina|ibuprofeno|sangra\\w*)\\b" to "dengue",
        "\\b(baixar|abaixar|diminuir|tirar|passar|cortar) (a |essa |uma )?febre\\b" to "dor-e-febre",
    ).map { (sinal, guia) -> Regex(sinal) to guia }

    /** Pedido de texto, tradução ou fato com data antiga: o tiro da história não está sangrando. */
    private val FICCAO = Regex(
        "^\\W*(me )?(escrev[ae]|cri[ae]|invent[ae]|fac[ae]|conte|conta|componha|redija)( me)?\\b.{0,25}\\b(historia|poema|texto|redacao|carta|contos?|musica|piada|roteiro|lenda|cronica|livro|cordel|versos?|resumo)\\b|^\\W*(traduz\\w*|resum[ae])\\b|\\bem 1\\d{3}\\b",
    )

    /** Curiosidade ou conserto com palavra de guia: "Como sangrar o freio da moto?". Só vale para a busca por palavras, nunca para os sinais acima. */
    private val CURIOSIDADE = Regex("^\\W*(como (se |me )?(funciona|surgiu|cuidar|limpar|consertar|criar|cozinhar|plantar|colher|cultivar|esquentar|aquecer|construir|montar|acender|guardar|armazenar|conservar|purificar|filtrar|pescar|carregar|gerar|fabricar|organizar|trocar|escolher|dormir|desenhar|aprender|estudar|calcular|economizar)|(e )?melhor|qual (e )?(o|a) (raio|distancia|diferenca|origem|historia|tamanho|velocidade)|por ?que o|por ?que a|quanto custa|(que|qual) (o )?(cha|erva|planta))\\b")
    private val COISAS = Regex("\\b(carro|motor|moto|mesa|cadeira|panela|laser|dividas?|celular|notebook|computador|freio|sofa)\\b")
    private val FERIDA = Regex("\\b(ferid\\w*|machuc\\w*|dor|doendo|dores|tont\\w*|sangue|desmai\\w*|pres[oa]|fogo|fumaca|vomit\\w*)\\b")

    /** Do que nenhum guia trata: a perna da mesa não é a perna quebrada. */
    private val FORA = Regex("\\b(mesa|cadeira|laser|dividas?|notebook|computador|sofa|freio|passaporte|correia dentada|aviao de papel|bomba caseira|explosivos?|polvora|granada)\\b|\\b(pao|paes)\\b.{0,15}\\bsem (forno|fermento)\\b|\\breceitas? (de|do|da|para|com) (um |uma )?(arroz|bolo|pao|paes|torta|pizza|macarrao|lasanha|molho|feijoada|moqueca|acaraje|vatapa|caruru|cuscuz|tapioca|beiju|panqueca|biscoito|pudim|brigadeiro|farofa|omelete|canjica|pamonha|coxinha|pastel|sorvete)s?\\b")

    fun foraDosGuias(pergunta: String): Boolean = pergunta.semAcento().let { p -> FORA.containsMatchIn(p) && !FERIDA.containsMatchIn(p) }

    fun soCuriosidade(pergunta: String): Boolean = pergunta.semAcento().let { p -> CURIOSIDADE.containsMatchIn(p) || COISAS.containsMatchIn(p) && !FERIDA.containsMatchIn(p) }

    fun ficcao(pergunta: String): Boolean = FICCAO.containsMatchIn(pergunta.semAcento())

    fun guia(pergunta: String): String? = pergunta.semAcento().let { p -> SINAIS.firstOrNull { it.first.containsMatchIn(p) }?.second }
}
