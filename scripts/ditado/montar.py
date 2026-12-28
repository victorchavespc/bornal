"""Junta as peças do reconhecedor de fala em um arquivo só. Uso: montar.py PASTA SAIDA
O mesmo conteúdo dá sempre o mesmo arquivo, para a soma no app valer em qualquer máquina. O formato está em nucleo/Ouvido.kt."""
import shutil, struct, sys
from pathlib import Path

PECAS = [("som", "preprocessor.onnx"), ("silabas", "vocab.txt"), ("escrita", "decoder_joint-model.int8.onnx"), ("ouvido", "encoder-model.q4.onnx")]
ALINHO = 4096  # cada peça começa numa página, para o celular ler direto do arquivo

pasta, saida = Path(sys.argv[1]), Path(sys.argv[2])
onde, lista = ALINHO, []
for nome, arquivo in PECAS:
    tamanho = (pasta / arquivo).stat().st_size
    lista.append((nome.encode(), onde, tamanho, arquivo))
    onde += -(-tamanho // ALINHO) * ALINHO
with saida.open("wb") as f:
    f.write(b"BORNALO1" + struct.pack(">i", len(lista)))
    for nome, comeco, tamanho, _ in lista:
        f.write(struct.pack(">B", len(nome)) + nome + struct.pack(">qq", comeco, tamanho))
    for _, comeco, _, arquivo in lista:
        f.write(b"\0" * (comeco - f.tell()))
        with (pasta / arquivo).open("rb") as peca:
            shutil.copyfileobj(peca, f, 1 << 20)
