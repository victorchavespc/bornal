"""Lê o pacote de voz publicado, para não gravar de novo a frase que não mudou. O formato está em VozGravada.kt.

falta PACOTE frases.tsv saida.tsv   escreve só as frases que o pacote não tem (PACOTE "-": nenhuma)
abrir PACOTE PASTA                  põe cada som do pacote em PASTA/<chave>.ogg, sem trocar os que já estão lá"""
import struct, sys
from pathlib import Path


def fichas(dados):
    if dados[:8] != b"BORNALV1": raise SystemExit("Não é um pacote de voz")
    quantas, = struct.unpack_from(">I", dados, 8)
    for i in range(quantas):
        chave, comeco, tamanho = struct.unpack_from(">QQI", dados, 12 + i * 20)
        yield f"{chave:016x}", comeco, tamanho


acao, pacote, *resto = sys.argv[1:]
if acao == "falta":
    tem = set() if pacote == "-" else {c for c, _, _ in fichas(Path(pacote).read_bytes())}
    linhas = [l for l in Path(resto[0]).read_text().splitlines() if l]
    novas = [l for l in linhas if l.split("\t")[0] not in tem]
    Path(resto[1]).write_text("".join(l + "\n" for l in novas))
    print(len(novas))
elif acao == "abrir":
    dados = Path(pacote).read_bytes(); pasta = Path(resto[0]); pasta.mkdir(parents=True, exist_ok=True)
    for chave, comeco, tamanho in fichas(dados):
        destino = pasta / f"{chave}.ogg"
        if not destino.exists(): destino.write_bytes(dados[comeco:comeco + tamanho])
else: raise SystemExit(f"Ação desconhecida: {acao}")
