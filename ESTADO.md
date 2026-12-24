# Estado do Bornal

Situações: `não iniciado`, `em andamento`, `parcial` (diz o que falta), `pronto` (testado).

## Próximo passo
1. Fase 0: ver o resultado dos emuladores no Actions, corrigir o que falhar, publicar a 0.1.0 assim que o usuário criar o segredo ASSINATURA e depois a 0.1.1, para ele ver a atualização entrar sozinha.
2. Fase 1: os 115 guias estão escritos em `app/src/main/assets/guias` e a lógica das ferramentas está no `nucleo`. Faltam as telas: SOCORRO, RCP, guias com busca, abas e ferramentas.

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
- No Actions, todo comando no emulador tem prazo: travamento vira erro com registro.

## Fase 0: base
| Função | Situação |
|---|---|
| Acesso à rede do ambiente de trabalho | pronto: rede em Full, todos os endereços da lista respondem |
| scripts/ambiente.sh (SDK 37.2, JDK 21) | pronto: instala o SDK do zero em 5 segundos |
| Chave de assinatura definitiva | em andamento: gerada e conferida; falta o usuário criar o segredo ASSINATURA |
| Actions: testes de unidade e de tela com capturas | pronto: passou no Actions |
| Actions: emulador em modo avião, Android 10 e mais recente, com R8 | em andamento: escrito; confirmar no Actions |
| Teste de atualização por cima da versão anterior | em andamento: escrito, inclusive com o app se trocando sozinho; confirmar no Actions |
| Release com APK assinado, versao.json, SHA-256 e novidades | em andamento: escrito; depende do segredo ASSINATURA |
| Cadastro no Android Developer Console | em andamento: passo a passo em `docs/CADASTRO-GOOGLE.md`; o usuário precisa registrar antes de instalar o primeiro APK |
| Pasta única /Bornal com indice.json, LEIA-ME e Instalar-Bornal.apk | em andamento: escrito; confirmar no emulador e no S26 |
| Classe única de acesso a arquivo, com testes de caminho malicioso | pronto: `RaizSegura`, testada com ../, atalhos e caminhos absolutos |
| Área própria do app quando a permissão for negada | em andamento: testado sem aparelho; confirmar no emulador |
| Cópia cifrada automática em Bornal/pessoal | em andamento: testado sem aparelho; confirmar no emulador |
| Reconhecer pasta copiada de outro aparelho | em andamento: testado sem aparelho; confirmar no emulador |
| Copiar tudo (com aviso de FAT32) | parcial: lógica testada; aviso de FAT32 testado no Actions com disco real; falta testar no S26 com disco USB-C |
| Remover tudo | em andamento: escrito; confirmar no S26 |
| Teste de velocidade em Ajustes | parcial: mede leitura do jeito que IA, busca e mapa leem; trocar pelos motores reais quando existirem |
| Atualização automática do app | em andamento: escrito; confirmar no emulador e no S26 |
| Atualização separada de livros, mapas, rotas e IA | não iniciado |
| Explicação da suspensão de bateria da One UI | em andamento: escrito; confirmar os nomes dos menus no S26 |
| Primeiro APK e segunda versão entrando sozinha | não iniciado |

## Fase 1: kit sem baixar nada
| Função | Situação |
|---|---|
| Início, abas, busca única, atalhos e espaço por tipo | não iniciado |
| SOCORRO: triagem, passo a passo, voz, botão de volume, ligações | não iniciado |
| Telefones de emergência de outros países | não iniciado |
| RCP: 110 por minuto, adulto, criança, bebê, 30 por 2 | não iniciado |
| Guias: primeiros socorros | parcial: 31 guias escritos, com fontes e teste automático; falta a tela |
| Guias: Brasil | parcial: 16 guias escritos, com fontes e teste automático; falta a tela |
| Guias: água | parcial: 8 guias escritos, com fontes e teste automático; falta a tela |
| Guias: comida | parcial: 8 guias escritos, com fontes e teste automático; falta a tela |
| Guias: abrigo e fogo | parcial: 9 guias escritos, com fontes e teste automático; falta a tela |
| Guias: desastres | parcial: 16 guias escritos, com fontes e teste automático; falta a tela |
| Guias: orientação | parcial: 7 guias escritos, com fontes e teste automático; falta a tela |
| Guias: energia e comunicação | parcial: 8 guias escritos, com fontes e teste automático; falta a tela |
| Guias: pessoas | parcial: 12 guias escritos, com fontes e teste automático; falta a tela |
| Lanterna, SOS, estrobo e tela como lâmpada | não iniciado |
| Apito | não iniciado |
| Morse por luz, som e leitura por toque | não iniciado |
| Bússola com coordenadas | não iniciado |
| Sol, lua e luz restante | não iniciado |
| Mapa do céu | não iniciado |
| Tratamento de água com cronômetro | não iniciado |
| Relógio de precipitação nuclear | não iniciado |
| Distância do raio | não iniciado |
| Barômetro, alerta de tempestade e altitude | não iniciado |
| Nível, altura e inclinação | não iniciado |
| Conversor de unidades | não iniciado |
| Frases de emergência em 22 idiomas | não iniciado |
| Ficha médica | não iniciado |
| Plano de família | não iniciado |
| Mantimentos com validade | não iniciado |
| Respiração guiada | não iniciado |
| Notas | em andamento: escrito e cifrado; confirmar no emulador |
| Aparência automática, escura, sol forte e vermelha | não iniciado |
| Bloco de Configurações Rápidas, widget e tela bloqueada | não iniciado |

## Fase 2: biblioteca, Farol e Passar adiante
| Função | Situação |
|---|---|
| Kit por espaço, prioridade e região | não iniciado |
| Download com pausa, retomada e SHA-256 | não iniciado |
| Catálogo do Kiwix | não iniciado |
| Leitor ZIM com fonte, busca na página e marcadores | não iniciado |
| Abrir PDF, ZIP e ZIM do aparelho ou disco USB-C | não iniciado |
| Busca única em guias, livros, documentos, lugares e código | não iniciado |
| Tela de espaço: ver, apagar e mover | não iniciado |
| Código-fonte de projetos públicos | não iniciado |
| Farol com QR Code e mural | não iniciado |
| Passar adiante: Quick Share, ponto de acesso e Farol | não iniciado |
| Cópia de pacotes entre aparelhos | não iniciado |

## Fase 3: mapas e rotas
| Função | Situação |
|---|---|
| Mapa-múndi dentro do APK | não iniciado |
| Pacotes por estado gerados no Actions todo mês | não iniciado |
| Ruas da Bahia | não iniciado |
| Lugares e busca por nome, rua ou coordenada | não iniciado |
| Hospitais com soro antiveneno | não iniciado |
| Satélite de Itaberaba e Salvador | não iniciado |
| Navegação a pé, de bicicleta e de carro | não iniciado (o BRouter já compila no módulo `roteador`, com 43 testes) |
| Marcadores, trilha, GPX e S Pen | não iniciado |

## Fase 4: Perguntar
| Função | Situação |
|---|---|
| Modelos Gemma 4 E4B e E2B, com troca e importação | não iniciado |
| Resposta só com fontes e citação numerada | não iniciado |
| Guia fixo de SOCORRO antes da IA em emergência | não iniciado |
| Histórico de perguntas | não iniciado |
| Pergunta e resposta por voz | não iniciado |
| Tradutor local | não iniciado |
| Foto para ler rótulo, placa ou bula | não iniciado |
| Avaliação com 60 perguntas ou mais | não iniciado |

## Fase 5: pessoas
| Função | Situação |
|---|---|
| Chat por perto, aberto e privado cifrado | não iniciado |
| Mensagem repassada por até 3 dias | não iniciado |
| Posição da família | não iniciado |
| Encontrar pessoa por UWB ou Bluetooth | não iniciado |
| Sinal de socorro por Bluetooth | não iniciado |
| Etiqueta NFC da ficha médica | não iniciado |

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
| Licenças e créditos | não iniciado |
| Política de privacidade | não iniciado |
| PDF dos guias para revisão profissional | não iniciado |
| Demais estados do Brasil | não iniciado |
