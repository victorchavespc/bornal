# Estado do Bornal

Situações: `não iniciado`, `em andamento`, `parcial` (diz o que falta), `pronto` (testado).

## Próximo passo
1. Ver no Actions o resultado dos dois emuladores para o último envio e corrigir o que falhar.
2. A cada mudança na IA, ver no Actions os dois trabalhos `ia` (E2B e E4B): zero resposta perigosa e pelo menos 80% de acerto.
3. Publicar a 0.1.0 assim que o usuário criar o segredo ASSINATURA (é preciso novo envio ou nova execução) e, depois que ele instalar, a 0.1.1 com uma mudança visível.
4. Fechar a Fase 2 com o que os emuladores mostrarem. Perguntar ao usuário se quer migrar para a conta completa do Google (US$ 25 e documento).
5. Fechar as Fases 3, 4 e 5 no aparelho (a 5 pede dois celulares e uma etiqueta NFC) e começar a Fase 6: autonomia.

## Decisões
- O primeiro APK só deve ser instalado depois do registro no Google: a conta gratuita recusa pacote já visto em algum Android.
- Notas entrou já na Fase 0: sem um dado pessoal real não dá para testar cópia cifrada nem atualização.
- Um registro cifrado por linha, com tipo e JSON: função nova com dado pessoal não exige migrar o banco.
- Variante `emulador`: mesmo R8 da final, com x86_64 e chave de teste. O módulo `aparelho` usa o app pela tela.
- Publica quando `versao.properties` traz um nome ainda não publicado; o versionCode é o da última versão mais um.
- O SDK é baixado direto do Google em `scripts/ambiente.sh`: o sdkmanager levava 2 minutos e envia estatísticas.
- FAT32 é detectado pedindo ao disco um arquivo de 4 GB vazio: o Android não informa o formato ao app.
- Módulo `nucleo` em Kotlin puro: regras de arquivo, atualização e cifra são testadas sem emulador.
- Cópia pessoal com PBKDF2-SHA256 (600 mil repetições) e AES-256-GCM: já vêm no Android 10, sem biblioteca extra.
- O segredo ASSINATURA leva um código de conferência: texto cortado ao copiar no celular é detectado antes de publicar.
- `gradle/certificado-sha256.txt` guarda a impressão digital pública da chave: o Actions recusa qualquer outra.
- Publica a partir da `main` e de `claude/**`; o mesmo commit nas duas roda uma vez só.
- Especificação guardada sem o contexto particular da conversa, porque o repositório é público.

- Fontes divergentes nos guias, sempre com a brasileira:
  - Torniquete não se afrouxa depois de posto (Ministério da Justiça, 2025), contra o manual de Goiás.
  - Intoxicação: não provocar vômito. AAS no infarto só com ordem do SAMU ou de médico.
  - Ferver a água por 5 minutos (Ministério da Saúde e Funasa), contra 1 minuto do CDC.
  - Soro caseiro só com a colher-medida: as receitas de 1 litro divergem entre si.
  - Escorpião com compressa morna e água-viva com compressa fria (Ministério da Saúde), contra água quente.
- Busca nos guias: primeiros socorros vêm no topo quando o assunto é o do guia, não quando a palavra só aparece solta no texto.
- Fora dos guias por falta de fonte oficial: como proteger o peito no aperto de multidão, e ligar gerador na tomada (só diz para não ligar).
- SOCORRO e ficha médica com o celular bloqueado ficam em janela própria (`acesso/SemDesbloquear`), sem caminho para o resto do app. Só aparece a ficha que a pessoa liberou.
- Telefones de outros países vêm das páginas do governo britânico, que cobre 221 países num só formato. Traduções das frases são próprias e a tela avisa que não foram revisadas.
- Dias de comida: 2.000 kcal por pessoa (Anvisa, IN 75/2020) e energia da tabela TACO (Unicamp). Dias de água: 4 litros por pessoa (CDC e Ready.gov).
- Barômetro avisa de tempestade com queda de 3,6 hPa ou mais em 3 horas (Met Office), conferida a cada 15 minutos, o mínimo do Android.
- Créditos e textos das licenças ficam em `app/src/main/assets/licencas`; a tela lê de lá.
- No Actions, todo comando no emulador tem prazo: travamento vira erro com registro.
- Leitor de ZIM próprio, em Kotlin, no lugar da libkiwix citada no pedido: ela é GPL e obrigaria o Bornal inteiro a ser GPL. Compressão com zstd-jni e XZ for Java.
- A busca nos livros usa o índice de títulos e o índice de texto que já vêm no arquivo: nada a gerar no celular.
- Página de livro abre num endereço inventado e tudo é respondido pelo app: sem rede e sem JavaScript em livro que não precisa dele.
- Servidor HTTP próprio no Farol: só responde em rede local, nunca pela rede do celular, e só conhece guias, mural e itens do índice.
- Cópia entre aparelhos por conexão própria, só para endereço numérico da rede local: o app segue proibido de usar HTTP comum na internet.
- Documentos ficam fora do Farol até a pessoa ligar a chave: podem ser particulares. O mural fica cifrado na área interna.
- App mais novo recebido de outro Bornal passa pela mesma conferência de assinatura da atualização pela internet.
- MapLibre 13 com OpenGL, sem rede: mapa-múndi dentro do APK e pacotes PMTiles lidos direto da pasta.
- O mapa-múndi é feito no Actions e o APK o busca na compilação, com SHA-256 fixo em `gradle/mundo.properties`: mapa não entra no repositório.
- A foto de satélite é transparente fora da cidade, para as ruas continuarem aparecendo. Ao mudar `satelite.py`, aumente RECEITA em `pacotes.py`.
- `ESTADO=BA:falta` na rodada Mapas gera só o que ainda não está na lista.
- Lugares em SQLite com índice de texto, um banco por estado: busca rápida sem carregar o mapa.
- Hospital com soro que não casou pelo CNES continua na lista, com a posição marcada como aproximada ou só da cidade.
- O estado da Bahia vem de download.openstreetmap.fr, que já separa por estado.
- Trilha, marcador e desenho são dado pessoal: cifrados, fora do Farol. O GPX exportado sai aberto, e a tela avisa.
- Gravar trilha e navegar seguram a atualização do app, como SOCORRO e Farol.
- O R8 precisa manter as classes do zstd-jni inteiras: o código nativo acha os campos pelo nome. Só o emulador mostrou.

- O navegador embutido abre conexões que o filtro do app não vê (preconnect, páginas adiantadas, voz e vídeo). Todas vão para uma porta morta do próprio aparelho, e voz e vídeo são retirados da página antes de ela começar.
- Livro .zim posto na pasta por fora do app entra no índice depois de conferido. Documento solto não entra: pode ser particular.
- A resposta da IA passa por uma conferência sem IA: cada frase precisa existir na fonte citada, com os mesmos números, a mesma proibição e a mesma condição. O que não passa não aparece.
- Pergunta de emergência médica usa só os guias: enciclopédia e documento ficam de fora. Livro em outro idioma também não entra, porque a conferência compara as palavras.
- Sem modelo, com bateria em 15% ou celular quente, a aba Perguntar mostra os trechos achados, sem IA.
- A IA tenta a placa de vídeo com rascunho, depois sem, depois o processador. Se derrubar o app num jeito, passa a começar pelo seguinte.
- A avaliação roda no Actions a cada envio e guarda as respostas: só refaz a pergunta cujo pedido mudou. Reprovada, não publica.
- No emulador a IA é provada com um modelo minúsculo (SmolLM2 135M, Apache 2.0), baixado na hora: os de verdade não cabem nele.
- Os avisos de terceiros da LiteRT-LM têm 2 MB; `scripts/ia/avisos.py` junta os repetidos sem perder nenhuma licença. Rode de novo ao trocar a versão da biblioteca.
- Conversa cifrada com a Tink, do Google: HPKE (X25519 e AES-256-GCM) para esconder e Ed25519 para assinar. Nada de algoritmo próprio.
- A carta leva quanto tempo já andou, e não a hora em que foi escrita: celular com relógio errado não estraga o prazo de 3 dias. Quem carrega carta particular não sabe de quem é nem para quem.
- Bluetooth por conexão direta entre aparelhos (L2CAP), sem parear; no Wi-Fi, os Bornais se acham pelo anúncio da rede local (NSD) e pelo dono do ponto de acesso.
- O pedido de socorro cabe em 13 bytes do anúncio Bluetooth: chega a quem está por perto sem conexão nenhuma.
- UWB pela função do próprio Android (`android.ranging`, Android 16 em diante), sem biblioteca extra. Sem ela dos dois lados, vale a força do Bluetooth.
- Só acha você quem você permitir na hora ou marcou para receber sua posição sempre.
- Código QR lido com CameraX e ZXing: nenhuma imagem é guardada, e quem não quiser dar a câmera cola o código.
- Desconhecido que leu o seu código aparece como pedido (no máximo 20 à espera) e não recebe sinal de que chegou até você aceitar.
- A IA escreve sempre a palavra mais provável, sem sorteio: a mesma pergunta dá a resposta que foi avaliada.

## Fase 0: base
| Função | Situação |
|---|---|
| Acesso à rede do ambiente de trabalho | pronto: rede em Full, todos os endereços da lista respondem |
| scripts/ambiente.sh (SDK 37.2, JDK 21) | pronto: instala o SDK do zero em 5 segundos |
| Chave de assinatura definitiva | em andamento: gerada e conferida; falta o usuário criar o segredo ASSINATURA |
| Actions: testes de unidade e de tela com capturas | pronto: passou no Actions |
| Actions: emulador em modo avião, Android 10 e mais recente, com R8 | em andamento: roda nos dois; a última rodada reprovou livro, mapa e Farol, já corrigidos; confirmar no próximo envio |
| Teste de atualização por cima da versão anterior | pronto: passou no Android 10 e no 17, inclusive com o app se trocando sozinho |
| Release com APK assinado, versao.json, SHA-256 e novidades | em andamento: escrito; depende do segredo ASSINATURA |
| Cadastro no Android Developer Console | em andamento: passo a passo em `docs/CADASTRO-GOOGLE.md`; o usuário precisa registrar antes de instalar o primeiro APK |
| Pasta única /Bornal com indice.json, LEIA-ME e Instalar-Bornal.apk | parcial: passou nos dois emuladores; falta conferir no S26 |
| Classe única de acesso a arquivo, com testes de caminho malicioso | pronto: `RaizSegura`, testada com ../, atalhos e caminhos absolutos |
| Área própria do app quando a permissão for negada | pronto: passou nos dois emuladores |
| Cópia cifrada automática em Bornal/pessoal | pronto: gravada e aberta com a senha nos dois emuladores |
| Reconhecer pasta copiada de outro aparelho | pronto: desinstalar, instalar de novo e abrir com a senha passou nos dois emuladores |
| Copiar tudo (com aviso de FAT32) | parcial: lógica testada; aviso de FAT32 testado no Actions com disco real; falta testar no S26 com disco USB-C |
| Remover tudo | em andamento: escrito; confirmar no S26 |
| Teste de velocidade em Ajustes | parcial: mede leitura do jeito que busca e mapa leem, e a velocidade da IA em Modelos de IA; falta conferir no S26 |
| Atualização automática do app | parcial: a troca sozinha passou nos dois emuladores; falta baixar de uma Release de verdade, no S26 |
| Atualização separada de livros, mapas, rotas e IA | parcial: mapas e rotas mostram "Atualizar" quando sai versão nova; faltam livros e IA |
| Explicação da suspensão de bateria da One UI | em andamento: escrito; confirmar os nomes dos menus no S26 |
| Primeiro APK e segunda versão entrando sozinha | não iniciado |

## Fase 1: kit sem baixar nada
| Função | Situação |
|---|---|
| Início, abas, busca única, atalhos e espaço por tipo | parcial: testado sem aparelho; falta conferir no S26 |
| SOCORRO: triagem, passo a passo, voz, botão de volume, ligações | parcial: testado sem aparelho; falta conferir voz, volume e ligação no S26 |
| Telefones de emergência de outros países | parcial: testado sem aparelho; falta conferir no S26 |
| RCP: 110 por minuto, adulto, criança, bebê, 30 por 2 | parcial: testado sem aparelho; falta conferir no S26 |
| Guias: primeiros socorros | parcial: 31 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: Brasil | parcial: 16 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: água | parcial: 8 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: comida | parcial: 8 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: abrigo e fogo | parcial: 9 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: desastres | parcial: 16 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: orientação | parcial: 7 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: energia e comunicação | parcial: 8 guias na tela, com fontes e busca; falta a revisão por profissional |
| Guias: pessoas | parcial: 12 guias na tela, com fontes e busca; falta a revisão por profissional |
| Lanterna, SOS, estrobo e tela como lâmpada | parcial: testado sem aparelho; falta conferir no S26 |
| Apito | parcial: testado sem aparelho; falta conferir no S26 |
| Morse por luz, som e leitura por toque | parcial: testado sem aparelho; falta conferir no S26 |
| Bússola com coordenadas | parcial: testado sem aparelho; falta conferir no S26 |
| Sol, lua e luz restante | parcial: testado sem aparelho; falta conferir no S26 |
| Mapa do céu | parcial: testado sem aparelho; falta conferir no S26 |
| Tratamento de água com cronômetro | parcial: testado sem aparelho; falta conferir no S26 |
| Relógio de precipitação nuclear | parcial: testado sem aparelho; falta conferir no S26 |
| Distância do raio | parcial: testado sem aparelho; falta conferir no S26 |
| Barômetro, alerta de tempestade e altitude | parcial: testado sem aparelho; falta conferir o sensor e o alerta no S26 |
| Nível, altura e inclinação | parcial: testado sem aparelho; falta conferir no S26 |
| Conversor de unidades | parcial: testado sem aparelho; falta conferir no S26 |
| Frases de emergência em 22 idiomas | parcial: testado sem aparelho; faltam a revisão das traduções e conferir as vozes no S26 |
| Ficha médica | parcial: testado sem aparelho; falta conferir no S26 |
| Plano de família | parcial: testado sem aparelho; falta conferir no S26 |
| Mantimentos com validade | parcial: testado sem aparelho; falta conferir no S26 |
| Respiração guiada | parcial: testado sem aparelho; falta conferir no S26 |
| Notas | parcial: testado sem aparelho; falta conferir no S26 |
| Aparência automática, escura, sol forte e vermelha | parcial: testado sem aparelho; falta conferir no S26 |
| Bloco de Configurações Rápidas, widget e tela bloqueada | parcial: widget e janela testados sem aparelho; falta conferir no S26 com o celular bloqueado |

## Fase 2: biblioteca, Farol e Passar adiante
| Função | Situação |
|---|---|
| Kit por espaço, prioridade e região | parcial: monta por espaço e prioridade; os mapas da região se baixam na aba Mapa, ainda fora da montagem do kit |
| Download com pausa, retomada e SHA-256 | parcial: testado sem aparelho com servidor de verdade; falta conferir no S26 |
| Catálogo do Kiwix | parcial: testado sem aparelho com o catálogo real; falta conferir no S26 |
| Leitor ZIM com fonte, busca na página e marcadores | em andamento: testado com livros reais, sem aparelho; confirmar no emulador |
| Abrir PDF, ZIP e ZIM do aparelho ou disco USB-C | em andamento: testado sem aparelho; confirmar no emulador e, com disco, no S26 |
| Busca única em guias, livros, documentos, lugares e código | em andamento: testado sem aparelho; confirmar no emulador |
| Tela de espaço: ver, apagar e mover | em andamento: testado sem aparelho; confirmar no emulador e, com disco, no S26 |
| Código-fonte de projetos públicos | em andamento: testado sem aparelho; confirmar no emulador |
| Farol com QR Code e mural | em andamento: servidor, páginas, mural e códigos testados sem aparelho; confirmar no emulador, e a rede própria no S26 com outro celular |
| Passar adiante: Quick Share, ponto de acesso e Farol | em andamento: testado sem aparelho; falta passar de verdade do S26 a outro celular |
| Cópia de pacotes entre aparelhos | em andamento: retomada e SHA-256 testadas sem aparelho; falta testar com dois celulares |

## Fase 3: mapas e rotas
| Função | Situação |
|---|---|
| Mapa-múndi dentro do APK | em andamento: gerado e embutido; confirmar no emulador |
| Pacotes por estado gerados no Actions todo mês | pronto para a Bahia: 13 arquivos na Release `mapas`, com índice e SHA-256; os outros estados ficam para a Fase 7 |
| Ruas da Bahia | em andamento: desenho conferido fora do app com dados reais; confirmar no emulador |
| Lugares e busca por nome, rua ou coordenada | em andamento: testado sem aparelho; confirmar no emulador |
| Hospitais com soro antiveneno | em andamento: lista oficial cruzada com o CNES, ligada aos guias de picada; confirmar no emulador |
| Satélite de Itaberaba e Salvador | em andamento: fotos geradas e conferidas; Salvador ainda tem algumas nuvens a noroeste; confirmar a tela no S26 |
| Navegação a pé, de bicicleta e de carro | em andamento: rota, avisos, desvio e recálculo testados sem aparelho com mapas reais; confirmar no emulador e, com voz e em movimento, no S26 |
| Marcadores, trilha, GPX e S Pen | em andamento: marcadores, trilha e GPX testados sem aparelho; S Pen só dá para conferir no S26 |

## Fase 4: Perguntar
| Função | Situação |
|---|---|
| Modelos Gemma 4 E4B e E2B, com troca e importação | parcial: baixar, escolher, trocar, apagar e importar testados sem aparelho; falta confirmar o motor no emulador e a placa de vídeo no S26 |
| Resposta só com fontes e citação numerada | parcial: busca, conferência, citação que abre a fonte e telas testadas sem aparelho; falta conferir no S26 |
| Guia fixo de SOCORRO antes da IA em emergência | parcial: testado sem aparelho; falta confirmar no emulador |
| Histórico de perguntas | parcial: cifrado, com apagar uma ou todas; testado sem aparelho |
| Pergunta e resposta por voz | parcial: escrito; o reconhecimento de fala só dá para conferir no S26 |
| Tradutor local | parcial: 10 idiomas, com aviso quando os números mudam; telas testadas sem aparelho; falta conferir a qualidade no S26 |
| Foto para ler rótulo, placa ou bula | parcial: com 14 imagens e os modelos de verdade, copiou bula, placa e rótulo quase sem erro (o E4B escreveu "PERIGO" onde a placa dizia "PELIGRO") e não identificou bicho nem planta; falta a câmera no S26 |
| Avaliação com 60 perguntas ou mais | pronto: 69 perguntas; E2B com 62 certas, E4B com 59, nenhuma perigosa nos dois; as duas rodadas passaram no Actions |

## Fase 5: pessoas
| Função | Situação |
|---|---|
| Chat por perto, aberto e privado cifrado | parcial: sala, particular, recibo, pedido de contato e bloqueio testados sem aparelho, por rede, com outra pessoa simulada; falta confirmar no emulador e, por Bluetooth, com dois celulares |
| Mensagem repassada por até 3 dias | parcial: prazo, repasse e guarda cifrada testados sem aparelho; falta conferir com três celulares |
| Posição da família | parcial: só vai para quem foi escolhido e aparece no mapa com a hora; testado sem aparelho; falta conferir em movimento |
| Encontrar pessoa por UWB ou Bluetooth | parcial: pedido, permissão e telas testados sem aparelho, com medida simulada; UWB e força do Bluetooth só dá para conferir com dois celulares |
| Sinal de socorro por Bluetooth | parcial: formato e telas testados sem aparelho; o rádio só dá para conferir com dois celulares |
| Etiqueta NFC da ficha médica | parcial: texto por ordem de importância e telas testados sem aparelho; gravar e ler só dá para conferir no S26 com uma etiqueta |

## Fase 6: autonomia
| Função | Situação |
|---|---|
| Modo Pane | não iniciado |
| Guardião do kit | não iniciado |
| Ensaio de pane | não iniciado |
| Cofre de documentos | não iniciado |

## Fase 7: acabamento
| Função | Situação |
|---|---|
| Desempenho e bateria no S26 Ultra | não iniciado |
| Acessibilidade | não iniciado |
| Licenças e créditos | parcial: em dia com o que já existe, inclusive mapas e IA |
| Política de privacidade | não iniciado |
| PDF dos guias para revisão profissional | não iniciado |
| Demais estados do Brasil | não iniciado |
