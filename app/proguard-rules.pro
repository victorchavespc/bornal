# O R8 já recebe as regras do Room, do Compose e da serialização pelas próprias bibliotecas.

# O código nativo do Zstandard acha os campos destas classes pelo nome. Sem isto, abrir um livro derruba o app.
-keep class com.github.luben.zstd.** { *; }
