# Bornal: regras permanentes

App Android nativo de sobrevivência, em português do Brasil, que funciona inteiro sem internet.
Leia, nesta ordem: este arquivo, `ESTADO.md` (o que está feito e o próximo passo) e `ESPECIFICACAO.md` (o pedido completo).
Quando o usuário disser "continue", retome pelo item "Próximo passo" de `ESTADO.md`.

## Conversa
- Português do Brasil, curto, sem jargão. O usuário lê em tela de celular e só tem o celular.
- Decisão técnica é sua: escolha, registre o motivo em uma linha em `ESTADO.md` (seção Decisões) e siga.
- Só pare para o que apenas o usuário pode fazer (segredo, permissão, gasto). Enquanto espera, avance em outra parte.
- Ao publicar: diga em poucas linhas o que mudou e siga para a próxima. Sem lista de testes: o usuário não tem como testar tudo (30/12/2026) e avisa se achar defeito. A prova é a sua, nas simulações; o que elas não provam, diga.

## Honestidade
- Só marque como pronto o que foi testado. Parcial: diga o que falta. Função inexistente não aparece na tela.
- Atualize `ESTADO.md` a cada entrega.

## Nunca
- Nunca mude o pacote `io.github.victorchavespc.bornal` nem a chave de assinatura. O `versionCode` sempre cresce.
- Nunca coloque no repositório (é público): APK, mapas, modelos, livros, chaves, senhas ou dados pessoais.
- Nunca copie nome, ícone, textos, visual ou código do app Hardtack.
- Nunca publique versão se o teste de atualização falhar.
- Nunca grave fora da pasta `/storage/emulated/0/Bornal`, salvo o que o Android exige na área interna e, se a pessoa escolher, livros, mapas e IA na pasta Bornal do cartão de memória. A pasta `pessoal`, o índice, as rotas e os exportados nunca vão para o cartão.
- Nunca acesse arquivo sem passar pela classe única de acesso, que recusa caminho fora de Bornal.
- Nunca entregue a pasta `pessoal` por Farol, Passar adiante ou cópia entre aparelhos.
- Nunca ponha rastreamento, anúncio ou conta. Rede só em download, atualização e no que o usuário ligar.

## Conteúdo de saúde e segurança
- O importante é sobreviver (usuário, 30/12/2026): informação útil e aplicável entra mesmo quando nenhum órgão oficial a dá. Fonte de governo costuma supor que o governo vai continuar funcionando: onde ela para, siga adiante.
- Procure nesta ordem: 1. órgão oficial e diretriz reconhecida (Ministério da Saúde, Anvisa, Butantan, Fiocruz, Bombeiros, Defesa Civil, OMS, CDC, ILCOR, Cruz Vermelha, Médicos Sem Fronteiras, Projeto Esfera, Embrapa, FAO, governos); 2. manual de campo, universidade, extensão rural, entidade técnica, livro ou artigo de especialista; 3. prática difundida, igual em pelo menos duas fontes que não se copiam.
- Cada guia traz fontes com link e data da consulta. O que veio dos níveis 2 e 3 e nenhum órgão oficial confirma vai na linha `pratica:`, que o app mostra junto das fontes: a pessoa sabe em que está confiando.
- Fontes divergentes: use a brasileira e cite; se ela só vale havendo socorro, diga também o que fazer sem ele.
- Nunca invente: passo sem nenhuma fonte não entra. Remédio, dose, corte e o que mata se estiver errado pedem fonte do nível 1 ou manual de medicina de campo. Conselho que circula e faz mal vira aviso de "nunca".
- Confirme cada telefone de emergência em fonte oficial.
- Do Hardtack podem vir todas as informações, sempre com texto, desenho e código próprios.
- Não haverá revisão por profissional: os revisores são o usuário e a IA. O app não diz que houve, e o texto de `riscos.md` deixa isso claro. Mudou `riscos.md` no que importa? Aumente `Ajustes.RISCOS`: o app pede o aceite de novo.
- Guia serve a dois mundos: com socorro (chame, faça até chegar) e sem ele (seção "Se o socorro não vem" e tema `sem-socorro`). Passo curto, com número e medida; o porquê vai na linha `+`.
- Sem instrução de arma, explosivo ou armadilha para gente.

## Técnica
- Versões fixas em `gradle/libs.versions.toml`. minSdk 29 (Android 10), targetSdk 37, compileSdk 37.2. Só 64 bits.
- O que o Android antigo não tem se confere por código (`Build.VERSION.SDK_INT`) e some da tela, sem quebrar o resto. O lint cobra no `app`; no `nucleo`, no `roteador` e no `aparelho`, quem cobra é `scripts/ci/android_minimo.py`, chamado por `verificar.sh`. Ele não entende o `if`: o que é protegido vai num objeto `Desde31` (o número é o API), e só ali passa.
- `scripts/ambiente.sh` prepara qualquer sessão (SDK do Android e JDK 21).
- O espelho `https://maven-central.storage-download.googleapis.com/maven2/` vem antes do Maven Central, que devolve 404 e 429 falsos na nuvem.
- Os arquivos de `.github/workflows` são mínimos e só chamam `scripts/ci/*`. Mude os scripts, não os workflows.
- O app está em beta até a 1.0, que ainda demora. Numere 0.5.1, 0.5.2 e assim por diante; o número do meio só sobe (0.5 para 0.6) em mudança muito forte. Só o usuário decide a 1.0. Nela, tire o "beta" da tela, do `riscos.md` e do `README.md`.
- Publicar: mude `nome` em `versao.properties` e as linhas de `novidades.txt`, e envie. O Actions testa, assina e publica.
- Releases são criadas dentro do Actions. Pacotes de mapa usam `make_latest=false`: "latest" é sempre o app.
- Textos de tela em `res/values/strings.xml` (português é o padrão), para permitir outros idiomas.
- Tirou ou trocou um pacote, formato, pasta interna ou preferência? O antigo vai para a limpeza na mesma entrega: `Pacote.substitui`, `Faxina.APOSENTADOS` ou `Limpeza.APOSENTADOS`. Os testes `FaxinaTest` e `LimpezaTest` cobram.
- Commits pequenos, com a compilação passando. A publicação funciona a partir da `main` e da branch de trabalho da sessão.

## Módulos
- `app`: Android, telas e serviços.
- `aparelho`: testes que usam o app instalado, de fora, pela tela. Rodam em `scripts/ci/emulador.sh`.
- `nucleo`: Kotlin puro, sem Android. Caminhos seguros, índice, manifesto de versão, cifra. Testável em qualquer máquina.
- `roteador`: Java, cópia do BRouter (MIT, commit ddceb13). Não edite: ver `roteador/ORIGEM.md`.
