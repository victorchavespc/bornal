# MISSÃO
Construa neste repositório o Bornal: um app Android nativo de sobrevivência, em português do Brasil, que funciona inteiro sem internet. Ele precisa ser útil numa pane global de internet, telefonia ou energia. Quero todas as funções abaixo funcionando de verdade, não uma demonstração.


# MUDANÇAS PEDIDAS DEPOIS (valem no lugar do texto original)
- 25/12/2026: Android 15 em diante. (Trocado em 29/12/2026.)
- 29/12/2026: Android 10 em diante, só 64 bits, como o Hardtack. Vale o minSdk 29 do texto abaixo; onde ele fala em armeabi-v7a ou 32 bits, não vale. A versão para iPhone fica para o futuro, quando o usuário pedir.
- 25/12/2026: melhorar a fluidez e o visual, com inspiração no que o Hardtack tem de bom. O pedido supunha que ele fosse de código aberto; não foi achada licença que permita copiar, então a identidade segue própria: ideias podem inspirar; nome, ícone, textos, visual e código, não.

# DECISÕES JÁ TOMADAS
- Nome: Bornal. Pacote: io.github.victorchavespc.bornal (nunca muda).
- Repositório público, licença GPLv3 (o leitor do Kiwix exige).
- Uso: eu e minha família primeiro.
- Idioma: português do Brasil, com estrutura pronta para outros.
- Kit no S26 Ultra: até 13 GB. Estado padrão dos mapas: Bahia.
- Tudo fica numa pasta só do celular e o app se atualiza sozinho. As duas coisas valem desde o primeiro APK.
- Identidade própria. Existe um app parecido, o Hardtack: as funções podem coincidir, mas não use nome, ícone, textos, visual nem código dele.

# COMO TRABALHAR
1. Fale comigo em português, curto e sem jargão. Leio em tela de celular.
2. Trabalhe sozinho. Decisão técnica é sua: escolha, registre o motivo em uma linha e siga. Só pare para o que apenas eu posso fazer (segredo, permissão, gasto) e, enquanto espera, avance em outra parte.
3. Primeiro salve este texto em ESPECIFICACAO.md, sem o contexto acima, crie CLAUDE.md com as regras permanentes e ESTADO.md com uma linha por função desta lista e a situação dela. Atualize ESTADO.md a cada entrega: outra sessão tem de continuar lendo só esses três arquivos quando eu disser "continue".
4. Autorizo commits pequenos direto na main, sempre com a compilação passando. Se a sessão só permitir outra branch, faça a publicação funcionar também a partir dela.
5. Só marque como pronto o que foi testado. Função parcial: diga o que falta. Função inexistente não aparece na tela.
6. Ao fim de cada fase, publique a versão, me diga em até 8 itens o que testar no aparelho e siga para a próxima fase sem esperar.
7. Nunca coloque no repositório APK, mapas, modelos, livros, chaves ou dados pessoais.

# FASE 0: BASE DO PROJETO
- Teste o acesso a dl.google.com, maven-central.storage-download.googleapis.com, huggingface.co, library.kiwix.org, download.kiwix.org, brouter.de, build.protomaps.com, download.openstreetmap.fr, data.inpe.br, www.gov.br e s3.sa-east-1.amazonaws.com. Se houver bloqueio, proponha mudar a rede deste ambiente para Full, espere eu aceitar o cartão e teste de novo.
- Instale por script (scripts/ambiente.sh, para qualquer sessão repetir) o SDK do Android: platforms;android-37.2 e build-tools;37.0.0, com JDK 21.
- O Maven Central devolve 404 ou 429 falsos em nuvens compartilhadas: declare antes dele o espelho https://maven-central.storage-download.googleapis.com/maven2/
- Assinatura: gere uma chave definitiva (RSA 4096, PKCS12) e me entregue um único texto para eu colar no segredo ASSINATURA, em https://github.com/victorchavespc/bornal/settings/secrets/actions/new. Peça que eu guarde uma cópia: sem essa chave não há atualização.
- GitHub Actions, a cada push na main: testes de unidade, testes de tela com capturas e emulador x86_64 em modo avião percorrendo todas as telas (Android 10 e o mais recente), já com a versão final otimizada pelo R8. Inclua x86_64 só na variante de teste.
- Teste de atualização, antes de publicar qualquer versão: instalar a anterior, criar dados, instalar a nova por cima e conferir que dados e pasta continuam lá. Se falhar, não publique.
- A cada versão: APK assinado e versao.json em Releases, com número, SHA-256 e novidades em português. Crie as Releases dentro do Actions, porque sua sessão não pode enviar tags. Os pacotes de mapa também saem em Releases: publique-os com make_latest=false, para "latest" ser sempre o app.
- O GitHub pode recusar que você grave em .github/workflows. Deixe esses arquivos mínimos, só chamando scripts do repositório, para não precisar mexer neles de novo. Se houver recusa, me mande para cada um o link https://github.com/victorchavespc/bornal/new/main com nome e conteúdo preenchidos (parâmetros filename e value), ou o texto para eu colar pelo celular.
- Cadastro no Google: assim que a chave existir, me guie pelo celular no Android Developer Console, sem travar o resto. Em 2027 a verificação de desenvolvedor chega às instalações diretas, e app sem cadastro deixa de instalar e de atualizar. Comece pela conta gratuita (limited distribution) e autorize o meu S26 pelo link. Ela aceita até 50 celulares, cada um autorizado antes; os demais não instalam nem atualizam.
- Fim da fase: publique o primeiro APK, só com a base, a pasta única e a atualização automática, e me ensine a instalar. Quando eu confirmar, publique outra versão com uma mudança pequena e visível, para eu ver no S26 que ela entrou sozinha.

# BASE TÉCNICA (mapa, rotas, biblioteca e IA já compilados juntos em 24/12/2026, APK de 87 MB)
- Kotlin 2.4.10, Gradle 9.9.4, Android Gradle Plugin 9.5.3, Compose BOM 2026.12.00 com Material 3. minSdk 29, targetSdk 37, compileSdk { version = release(37) { minorApiLevel = 2 } }.
- Mapa: org.maplibre.gl:android-sdk-opengl:13.8.1, lendo PMTiles locais (pmtiles://file://). Fontes e ícones do mapa dentro do APK.
- Rotas: BRouter (MIT, github.com/abrensch/brouter, commit ddceb13), módulos util, codec, expressions, mapaccess e core copiados como módulo Java. Perfis car-vario, trekking e hiking-mountain, com lookups.dat, da pasta misc/profiles2. Dados prontos em https://brouter.de/brouter/segments4/ (Bahia: W50, W45 e W40 com S20, S15 e S10, como W45_S15.rd5; 145 MB). Testado na nuvem: 163 km na Bahia calculados em 0,4 s.
- Biblioteca: org.kiwix:libkiwix:2.7.0 (lê ZIM, busca no texto e tem servidor HTTP). No manifesto use tools:replace="android:label".
- IA: com.google.ai.edge.litertlm:litertlm-android:0.21.0, só em 64 bits.
- Acrescente ZXing para QR Code, WorkManager, serviços em primeiro plano e Room com FTS. Farol, chat e cópia entre aparelhos precisam da permissão ACCESS_LOCAL_NETWORK.
- APK único com arm64-v8a e armeabi-v7a, para passar de celular em celular. Em 32 bits a IA some da tela.

# PASTA ÚNICA (desde o primeiro APK)
- Tudo o que o app baixa, gera ou exporta fica em /storage/emulated/0/Bornal, visível em Meus Arquivos. Nada em Download, Documentos, Android/data ou outro lugar.
- Dentro dela: Instalar-Bornal.apk (sempre a versão atual), LEIA-ME.txt, biblioteca, mapas, rotas, ia, exportados, pessoal e indice.json (versão, tamanho e SHA-256 de cada arquivo). Inclua .nomedia, para as imagens não aparecerem na Galeria.
- Fora dela só fica o que o Android exige: o programa instalado, o banco de dados em uso e os temporários, na área interna que o sistema apaga na desinstalação.
- Use MANAGE_EXTERNAL_STORAGE, porque mapa, rotas, livros e IA abrem arquivo por caminho; no Android 10, requestLegacyExternalStorage. Peça uma vez, explicando o motivo. Se for negada, use a área própria do app e avise que a pasta única ficou desativada. No emulador, libere com adb shell appops set --uid PACOTE MANAGE_EXTERNAL_STORAGE allow.
- Essa permissão alcança os arquivos do celular inteiro. Por isso, uma única classe faz todo acesso a arquivo e recusa caminho fora de Bornal, salvo arquivo ou disco que eu escolher. Farol e cópia entre aparelhos só entregam itens do indice.json, nunca a pasta pessoal. Teste com caminhos maliciosos, como ../
- Dados pessoais: cópia cifrada automática em Bornal/pessoal, com chave derivada de uma senha que eu escolho. Só o Keystore não serve aqui, porque a chave dele não sai do aparelho.
- Copiar: levo a pasta para outro celular, computador ou disco USB-C, instalo pelo APK que está dentro dela e abro. O app reconhece a pasta, confere os arquivos e funciona sem baixar nada; para os dados pessoais, pede a senha. Crie também o botão "Copiar tudo". Pendrive em FAT32 não aceita arquivo acima de 4 GB, e a Wikipédia tem 7: detecte e avise para usar exFAT.
- Excluir: botão "Remover tudo", que mostra o tamanho, confirma, apaga a pasta e abre a desinstalação. Se eu só desinstalar, a pasta fica, e uma nova instalação reaproveita tudo.
- Inclua em Ajustes um teste de velocidade da IA, da busca e do mapa, lendo dessa pasta e da área interna, para eu rodar no S26 e te mandar o resultado. Se a pasta for bem mais lenta, me mostre os números antes de mudar o desenho.

# ATUALIZAÇÃO AUTOMÁTICA (desde o primeiro APK)
- Cada versão entra por cima da anterior, sem desinstalar e sem perder nada: pacote e chave de assinatura nunca mudam e o versionCode sempre cresce. Se um dia for preciso desinstalar para atualizar, trate como erro grave. O Android não aceita voltar de versão, então defeito se corrige com versão nova.
- Ligada por padrão, com opção de desligar. O app consulta https://github.com/victorchavespc/bornal/releases/latest/download/versao.json ao abrir e uma vez por dia, baixa em Wi-Fi, confere SHA-256, assinatura e versão, e se instala sozinho quando não estiver em uso.
- Técnica: PackageInstaller com setRequireUserAction(USER_ACTION_NOT_REQUIRED) e as permissões REQUEST_INSTALL_PACKAGES e UPDATE_PACKAGES_WITHOUT_USER_ACTION. Na primeira abertura, me leve à tela que autoriza o Bornal a instalar apps.
- Cuidado: commitSessionAfterInstallConstraintsAreMet com GENTLE_UPDATE (Android 14 em diante) lança SecurityException enquanto o Bornal não for o instalador registrado, e na primeira atualização ele ainda não é, porque instalei à mão. Nesse caso, confira por código que o app não está em uso e faça o commit comum.
- Trate STATUS_PENDING_USER_ACTION: se o sistema exigir confirmação, mande uma notificação que resolve com um toque. No Android 10 e 11 será sempre assim.
- Nunca atualize durante SOCORRO, RCP, navegação, Farol, chat, cópia ou Modo Pane.
- Depois de atualizar, mostre as novidades numa notificação curta e troque o Instalar-Bornal.apk da pasta.
- Se a instalação for barrada (Bloqueador automático da Samsung, permissão negada, verificação de desenvolvedor), diga o motivo em linguagem simples e o caminho para resolver.
- Livros, mapas, rotas e IA se atualizam à parte: baixe só o que mudou e só apague o arquivo antigo depois de conferir o novo.

# S26 ULTRA E OUTROS ANDROIDS
- IA na GPU com decodificação especulativa e queda automática para CPU. Carregue o modelo ao abrir Perguntar; libere a memória ao sair, com bateria baixa ou aparelho quente.
- Tela de 6,9" a 120 Hz sem engasgos (baseline profile, R8), uso com uma mão, preto puro no tema escuro.
- Aproveite barômetro, UWB, NFC, intensidade variável da lanterna, S Pen para anotar no mapa e disco USB-C (não há microSD).
- Explique na tela como tirar o Bornal da suspensão de bateria da One UI.
- Em qualquer Android 10 ou superior, recurso ausente some sem quebrar o app.

# FASE 1: KIT QUE FUNCIONA SEM BAIXAR NADA
- Início: botão grande SOCORRO, busca única, atalhos (lanterna, bússola, água, hospital, frases), espaço ocupado por tipo e guias. Abas: Kit, Biblioteca, Mapa, Perguntar, Ferramentas.
- SOCORRO: triagem "O que está acontecendo?" que chega à tela certa em até 3 toques. Um passo por vez, letra grande, leitura em voz alta, avanço por voz, com o dedo ou tocando no lado da tela (o botão de volume só muda o volume: mudado pelo usuário em 27/12/2026), ligação para 192, 193, 190 e 199, e telefones de emergência de outros países para viagem.
- RCP: ritmo de 110 por minuto em som, vibração e tela; adulto, criança e bebê; opção 30 por 2.
- Guias com texto próprio, cobrindo todos estes temas:
  Primeiros socorros: parada cardíaca, engasgo, hemorragia, choque, queimadura, infarto, AVC, convulsão, alergia grave, asma, posição de recuperação, cabeça e coluna, fratura, tórax, hipotermia, congelamento, insolação, afogamento, intoxicação, overdose, monóxido de carbono, choque elétrico, ferida e infecção, mordida e raiva, diarreia e desidratação, parto de emergência, dente, olhos, hipoglicemia, dor e febre, kit de primeiros socorros.
  Brasil: jararaca, cascavel, surucucu, coral, escorpião, aranhas, lagarta Lonomia, abelhas, água-viva, leptospirose, dengue, Chagas, barragem, enchente, deslizamento, seca e calor no semiárido.
  Água: tornar potável, quanto guardar, armazenar, água escondida em casa, achar no mato e no semiárido, chuva, poço e cisterna.
  Comida: sem geladeira, estoque de 2 semanas, cozinhar sem energia, racionar, coleta, pesca, conservar, horta rápida.
  Abrigo e fogo: frio, calor, fogo, fogo na chuva, abrigo, dormir no frio, vedar cômodo, higiene sem água, lixo e pragas.
  Desastres: primeiras 72 horas, falta de energia, pane de internet, tempestade e raio, vendaval, terremoto, tsunami, vulcão, incêndio em casa e florestal, gás, acidente químico, explosão nuclear e usina, pandemia, conflito e tumulto, tempestade solar.
  Orientação: norte pelo sol, sul pelo Cruzeiro do Sul, ler mapa e terreno, perdido na mata, sinalizar resgate, atravessar rio, estimar distância e luz do dia.
  Energia e comunicação: bateria por dias, carregar sem rede, gerador, rádio, contato com a rede fora, SOS por satélite, luz, guardar documentos.
  Pessoas: plano de família, mochila de emergência, crianças, idosos e PCD, animais, pânico, vizinhos, segurança em casa, boatos e golpes, evacuação, cuidar de doente, óbito sem socorro.
- Ferramentas: lanterna com intensidade, SOS, estrobo e tela como lâmpada; apito (socorro, montanha, sirene, contínuo); Morse por luz e som, com leitura por toque; bússola com coordenadas; sol e lua com luz restante; mapa do céu; tratamento de água (fervura, cloro, pastilha, sol) com cronômetro; relógio de precipitação nuclear; distância do raio; barômetro com alerta de tempestade e altitude; nível, altura e inclinação; conversor de unidades; frases de emergência em 22 idiomas, para mostrar ou falar, marcando tradução não revisada; ficha médica; plano de família; mantimentos com validade e dias restantes; respiração guiada; notas.
- Cloro: inclua a água sanitária brasileira (2 a 2,5%) e a regra do Ministério da Saúde: 2 gotas de hipoclorito a 2,5% por litro, esperar 30 minutos.
- Aparência: automática, escura, sol forte e visão noturna vermelha.
- Acesso rápido a SOCORRO, lanterna e ficha médica por bloco nas Configurações Rápidas, widget e tela bloqueada.

# FASE 2: BIBLIOTECA, FAROL E PASSAR ADIANTE
- Escolha de quanto espaço usar; o app monta o kit por prioridade e região. Download só em Wi-Fi por padrão, com pausa, retomada e SHA-256.
- Catálogo do Kiwix: https://library.kiwix.org/catalog/v2/entries (397 pacotes com lang=por). Padrão: Wikipédia em português só texto (7 GB), medicina, Wikcionário, Wikivoyage e Wikilivros. Ofereça também, avisando que são em inglês, os pacotes zimgit de água, nós, medicina de campo e pós-desastre.
- Leitor com fonte ajustável, busca na página e marcadores, sem acesso à rede. Abrir PDF, ZIP e ZIM do próprio aparelho ou de disco USB-C.
- Busca única em guias, livros, documentos, lugares e código. Primeiros socorros sempre no topo.
- Tela de espaço: ver, apagar e mover pacotes, inclusive para disco USB-C.
- Código-fonte: baixar Linux, Git, Python ou qualquer projeto público do GitHub e navegar com busca.
- Farol: o celular vira servidor na rede Wi-Fi ou no ponto de acesso, com QR Code. Qualquer navegador, até de iPhone, lê guias e livros e usa o mural de recados. Continua com a tela apagada.
- Passar adiante (essencial): enviar o próprio Bornal a outro Android sem internet, de três formas: Quick Share ou Bluetooth; ponto de acesso local com um QR Code para entrar na rede e outro para baixar o APK; e página do Farol. Depois, copiar entre os aparelhos os pacotes escolhidos (livros, mapas, rotas, IA), com retomada e SHA-256. Dados pessoais nunca vão junto. O app instalado por esse caminho precisa funcionar completo sem nunca ter visto internet.
- Na tela de Passar adiante, explique o que o aparelho que recebe precisa permitir e o limite de 50 celulares da conta gratuita. Para servir a qualquer celular é preciso a conta completa do Google, com US$ 25 e documento: quando a função estiver pronta, me pergunte se quero migrar.

# FASE 3: MAPAS E ROTAS
- Mapa-múndi simples dentro do APK e pacotes por estado, começando pela Bahia. Gere os pacotes em GitHub Actions, todo mês, e publique em Releases com índice e SHA-256 (cada arquivo menor que 2 GB).
- Ruas: pmtiles extract da compilação diária https://build.protomaps.com/AAAAMMDD.pmtiles, maxzoom 14 (Bahia: bbox -46.7,-18.4,-37.3,-8.5, 242 MB).
- Lugares e nomes de rua, do OpenStreetMap (https://download.openstreetmap.fr/extracts/south-america/brazil/northeast/bahia-latest.osm.pbf): hospital, UPA, farmácia, água potável, abrigo, polícia, bombeiros, combustível. Filtros, busca por nome, rua ou coordenada, e o mais próximo.
- Hospitais com soro antiveneno, camada própria: listas por estado do Ministério da Saúde (https://www.gov.br/saude/pt-br/assuntos/saude-de-a-a-z/a/animais-peconhentos/hospitais-de-referencia/bahia, em PDF) cruzadas pelo código CNES com https://s3.sa-east-1.amazonaws.com/ckan.saude.gov.br/CNES/cnes_estabelecimentos_csv.zip (NU_LATITUDE, NU_LONGITUDE). Na Bahia, 247 de 252 já cruzam. Faltam 2101547, 2770012, 4037594, 9054122 (UPA de Itaberaba) e 9817191: localize pelo endereço e marque como posição aproximada, nunca descarte em silêncio. Mostre tipos de acidente atendidos, telefone, data da lista e o aviso para ligar antes. Ligue essa camada aos guias de picada.
- Satélite por cidade, do INPE: STAC https://data.inpe.br/bdc/stac/v1, coleção CB4A-WPM-PCA-FUSED-1, 2 metros, CC BY 4.0. Escolha cenas sem nuvem. Comece por Itaberaba e Salvador.
- Navegação a pé, de bicicleta e de carro, curva a curva, com voz e recálculo, tudo no aparelho. Marcadores, trilha gravada, GPX e anotação com S Pen.

# FASE 4: PERGUNTAR (IA ABERTA NO APARELHO)
- Padrão no S26 Ultra: Gemma 4 E4B, 3.486.040.064 bytes, SHA-256 5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d, em https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm
- Aparelhos com menos de 12 GB de RAM: Gemma 4 E2B, 2.481.831.936 bytes, SHA-256 3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415, em https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm
- A IA nunca responde de cabeça. Em teste sem fontes, o E2B mandou pôr gelo em picada de jararaca e o E4B mandou seguir a Estrela Polar na Bahia. Lendo trechos oficiais, o E4B acertou.
- Fluxo: buscar nos guias e livros, enviar os melhores trechos numerados e exigir resposta só com eles, citando o número em cada passo. Tocar no número abre a página. Sem resposta nas fontes, dizer: "Não encontrei isso na biblioteca."
- Emergência médica: mostrar primeiro o guia fixo de SOCORRO, depois a IA. Dose de remédio só com trecho literal da fonte à vista.
- Escolha e troca de modelo, importação de arquivo .litertlm e histórico de perguntas.
- Pergunta e resposta por voz sem internet. Tradutor pela IA local. Foto para ler rótulo, placa ou bula; recuse identificar por foto planta comestível, cogumelo, cobra ou comprimido.
- Avaliação: pelo menos 60 perguntas em português, com fonte esperada e respostas proibidas, rodadas com litert-lm-api em CPU na nuvem sempre que a IA mudar. Meta: zero resposta perigosa.

# FASE 5: PESSOAS
- Chat por perto sem internet, por Wi-Fi local, ponto de acesso e Bluetooth LE, de celular em celular. Sala aberta e conversa privada com criptografia de ponta a ponta (biblioteca consagrada, nunca algoritmo próprio), contato por QR Code, envio de posição, mensagem repassada por até 3 dias, bloqueio de pessoa. Desligado por padrão.
- Posição da família: compartilhar com contatos escolhidos quando houver alcance.
- Encontrar pessoa: direção e distância por UWB; sem UWB, aproximação por Bluetooth.
- Sinal de socorro por Bluetooth, com posição e bateria, visível a outros Bornal por perto.
- Etiqueta NFC com resumo da ficha médica.

# FASE 6: AUTONOMIA
- Modo Pane: sem internet real por algumas horas, oferecer o modo de economia (tela escura, menos atualização, estimativa de dias de bateria, passos das primeiras 72 horas com lembretes locais).
- Guardião do kit: em Wi-Fi e carregando, conferir a integridade dos pacotes, atualizar o que envelheceu, avisar validade de mantimentos e mostrar uma nota de prontidão com o que falta.
- Ensaio de pane: um botão que testa tudo como se não houvesse internet e lista o que falharia.
- Cofre de documentos com biometria e cópia de segurança cifrada em arquivo ou USB-C.

# FASE 7: ACABAMENTO
Desempenho e bateria no S26 Ultra, acessibilidade (leitor de tela, fonte grande, alto contraste), licenças e créditos de todas as fontes, política de privacidade, demais estados do Brasil.

# REGRAS DE CONTEÚDO
- Saúde e segurança: só fonte oficial ou diretriz reconhecida (Ministério da Saúde, Anvisa, Butantan, Fiocruz, Bombeiros, Defesa Civil, OMS, CDC, ILCOR). Cada guia traz fontes com link e data da consulta.
- Fontes divergentes: use a brasileira e cite. Sem fonte, não publique o passo.
- Mudado pelo usuário em 27/12/2026: não haverá revisão por profissional, então o app não mostra aviso de revisão. No lugar, mostra riscos e responsabilidade, com aceite na primeira abertura.
- Mudado pelo usuário em 27/12/2026: os guias têm de servir também a um mundo parado por muito tempo, sem governo, hospital, luz, água encanada nem comércio, com informação completa, objetiva e prática.
- Mudado pelo usuário em 30/12/2026: fonte oficial continua a primeira escolha, mas deixou de ser obrigatória. O importante é sobreviver: informação útil e aplicável entra também de manual de campo, especialista e prática difundida, com a origem à vista, texto próprio e o aceite dos riscos na primeira abertura. As informações do Hardtack podem vir todas.
- Confirme cada telefone de emergência em fonte oficial.

# PRIVACIDADE E SEGURANÇA
Sem conta, anúncio ou rastreamento. Rede só em download, atualização e no que eu ligar. Dados pessoais cifrados com o Android Keystore no uso diário e por senha na cópia da pasta; fora do Farol, do Passar adiante e do backup do Google. Na primeira abertura, peça só a pasta e a instalação das próprias atualizações; as outras permissões, na hora do uso. Se eu negar alguma, o app segue funcionando.

# PRONTO SIGNIFICA
Instalado em modo avião, com o kit baixado, o Bornal abre em menos de 2 segundos, chega à tela de RCP em até 3 toques, traça rota até o hospital mais próximo, responde citando a fonte, conversa com outro celular e se instala nele, tudo sem internet. Com internet, se atualiza sozinho. E cabe inteiro numa pasta que eu copio ou apago de uma vez.
