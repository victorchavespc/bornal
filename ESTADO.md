# Estado do Bornal

Situações: `não iniciado`, `em andamento`, `parcial` (diz o que falta), `pronto` (testado).

## Próximo passo
Fase 0: liberar a rede do ambiente, rodar `scripts/ambiente.sh` (nunca executado até agora) e criar o módulo `app` com a pasta única e a atualização automática.

## Decisões
- Módulo `nucleo` em Kotlin puro: regras de arquivo, atualização e cifra são testadas sem emulador.
- Cópia pessoal com PBKDF2-SHA256 (600 mil repetições) e AES-256-GCM: já vêm no Android 10, sem biblioteca extra.
- O segredo ASSINATURA leva um código de conferência: texto cortado ao copiar no celular é detectado antes de publicar.
- `gradle/certificado-sha256.txt` guarda a impressão digital pública da chave: o Actions recusa qualquer outra.
- Publica a partir da `main` e de `claude/**`; o mesmo commit nas duas roda uma vez só.
- Especificação guardada sem o contexto particular da conversa, porque o repositório é público.

## Fase 0: base
| Função | Situação |
|---|---|
| Acesso à rede do ambiente de trabalho | em andamento: faltam dl.google.com, huggingface.co, kiwix, brouter.de, protomaps, openstreetmap.fr, inpe e gov.br |
| scripts/ambiente.sh (SDK 37.2, JDK 21) | em andamento: escrito, falta rodar (a rede bloqueia dl.google.com) |
| Chave de assinatura definitiva | em andamento: gerada e conferida; falta o usuário criar o segredo ASSINATURA |
| Actions: testes de unidade e de tela com capturas | parcial: roda `nucleo` e `roteador`; faltam o app e as capturas |
| Actions: emulador em modo avião, Android 10 e mais recente, com R8 | não iniciado (o trabalho existe no Actions, mas ainda não testa nada) |
| Teste de atualização por cima da versão anterior | não iniciado |
| Release com APK assinado, versao.json, SHA-256 e novidades | não iniciado |
| Cadastro no Android Developer Console | não iniciado |
| Pasta única /Bornal com indice.json, LEIA-ME e Instalar-Bornal.apk | parcial: regras em `PastaBornal`, testadas fora do Android; falta o app |
| Classe única de acesso a arquivo, com testes de caminho malicioso | parcial: `RaizSegura` pronta e testada fora do Android; falta usar no app |
| Área própria do app quando a permissão for negada | não iniciado |
| Cópia cifrada automática em Bornal/pessoal | parcial: cifra pronta e testada; falta o app |
| Reconhecer pasta copiada de outro aparelho | não iniciado |
| Copiar tudo (com aviso de FAT32) | não iniciado |
| Remover tudo | não iniciado |
| Teste de velocidade em Ajustes | não iniciado |
| Atualização automática do app | parcial: regras de aceitar versão testadas; falta baixar e instalar |
| Atualização separada de livros, mapas, rotas e IA | não iniciado |
| Explicação da suspensão de bateria da One UI | não iniciado |
| Primeiro APK e segunda versão entrando sozinha | não iniciado |

## Fase 1: kit sem baixar nada
| Função | Situação |
|---|---|
| Início, abas, busca única, atalhos e espaço por tipo | não iniciado |
| SOCORRO: triagem, passo a passo, voz, botão de volume, ligações | não iniciado |
| Telefones de emergência de outros países | não iniciado |
| RCP: 110 por minuto, adulto, criança, bebê, 30 por 2 | não iniciado |
| Guias: primeiros socorros | não iniciado |
| Guias: Brasil | não iniciado |
| Guias: água | não iniciado |
| Guias: comida | não iniciado |
| Guias: abrigo e fogo | não iniciado |
| Guias: desastres | não iniciado |
| Guias: orientação | não iniciado |
| Guias: energia e comunicação | não iniciado |
| Guias: pessoas | não iniciado |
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
| Notas | não iniciado |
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
