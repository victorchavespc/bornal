# Reconhecedor de plantas

Diz o nome da planta de uma foto, sem internet, e avisa se ela pode ser venenosa. Nunca diz que é de comer.

## Peças
- `origem.txt`: o modelo (BioCLIP 2, MIT) e os nomes que ele já conhece, com versão e soma.
- `especies.py` → `especies.tsv`: plantas de terra do Brasil com foto no GBIF, com família, nomes populares e quantas vezes foram vistas. Nomes da Flora e Funga do Brasil, do Wikidata e de `populares.tsv` (escolhidos à mão, vêm primeiro).
- `venenosas.tsv`: os fatos vêm das fontes citadas no próprio arquivo; o texto é do Bornal.
- `vetores.py`: a posição de cada nome no espaço do modelo, mais a de "cogumelo", "bicho" e outras coisas que não são planta.
- `olho.py`: só a parte do modelo que olha a imagem, reduzida a 8 bits.
- `montar.py`: junta tudo num arquivo `.plantas` (`PacoteDePlantas`, em `nucleo`).
- `fotos.py` → `fotos.tsv`: endereços das fotos de prova, todas de 2026, depois do treino do modelo.

`scripts/ci/plantas.sh` faz tudo, prova e publica na Release `plantas`. Depois, ponha nome, tamanho e soma em `PacoteDePlantas.ATUAL`.

## Como decide
- Semelhança × 100, mais 0,75 · ln(vistas + 1): planta comum ganha da rara quando as duas se parecem.
- Diz a espécie com chance de 0,7 ou mais ("quase certo" de 0,9 em diante). Senão, soma por gênero e depois por família, com 0,8. Senão, não diz.
- Avisa de veneno quando a soma das chances das venenosas passa de 0,05, ou quando a planta é do gênero de uma que mata ou faz passar mal.
- Recusa o que não parece planta.

## Medido em 30/12/2026
Em fotos sorteadas de plantas do Brasil (estudo em Python): espécie certa de primeira em 72 de cada 100, entre as três primeiras em 83. Com chance de 0,9 ou mais, acertou 99 de cada 100.

Na prova que roda aqui, com o mesmo código do app e 215 fotos de planta: espécie certa de primeira em 157, entre as cinco em 184. Quando diz o nome (139 fotos), acerta 125. Nenhuma foto de cogumelo, bicho ou coisa passou por planta.

Veneno: somando as duas provas, 139 fotos de planta que pode matar. **Uma passou sem aviso** (*Cestrum parqui*, a dama-da-noite, tomada por café). Aviso à toa em 6 de cada 100. Baixar o corte para 0,03 daria 9 à toa em cada 100, e a dama-da-noite passaria do mesmo jeito.

Por isso a tela diz, antes da primeira foto, que o aviso pode faltar. A prova reprova se mais de 1 em 50 das que podem matar passar sem aviso.

## Redução da foto
O modelo foi treinado com fotos reduzidas pela Pillow (bicúbica com suavização). `FotoDePlanta` refaz a mesma conta; `PlantasTest` compara com valores tirados da Pillow.
