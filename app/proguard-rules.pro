# O R8 já recebe as regras do Room, do Compose e da serialização pelas próprias bibliotecas.

# O código nativo do Zstandard acha os campos destas classes pelo nome. Sem isto, abrir um livro derruba o app.
-keep class com.github.luben.zstd.** { *; }

# O mesmo vale para a IA: o código nativo chama e monta estas classes pelo nome.
-keep class com.google.ai.edge.litertlm.** { *; }

# E para o motor do ditado.
-keep class ai.onnxruntime.** { *; }

# O roteador pergunta o nome do próprio pacote ao abrir. Sem nome de pacote, calcular um caminho derruba o app.
-keepnames class btools.**

# A regra de carro pede o seu modelo de cálculo pelo nome, escrito em car-vario.brf. Sem isto, só a rota de carro falha.
-keep class * extends btools.router.OsmPathModel { <init>(); }
