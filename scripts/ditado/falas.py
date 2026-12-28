#!/usr/bin/env python3
"""Prepara falas do FLEURS para a prova: WAV de 16 kHz, um canal e 16 bits, com o texto ao lado. Uso: falas.py pasta_dos_wav dito.tsv saida quantas"""
import array, struct, sys, wave
from pathlib import Path


def ler(caminho):
    """O módulo wave não abre WAV de ponto flutuante, que é como o FLEURS vem."""
    b = caminho.read_bytes()
    if b[:4] != b"RIFF" or b[8:12] != b"WAVE":
        raise ValueError("não é WAV")
    formato, onde = None, 12
    while onde + 8 <= len(b):
        nome, tamanho = b[onde:onde + 4], struct.unpack_from("<I", b, onde + 4)[0]
        if nome == b"fmt ":
            formato = struct.unpack_from("<HHIIHH", b, onde + 8)
        elif nome == b"data":
            dados = b[onde + 8:onde + 8 + tamanho]
            if len(dados) < tamanho or not formato or formato[1] != 1 or formato[2] != 16000:
                raise ValueError("cortado ou em outro formato")
            if formato[5] == 16:
                return array.array("h", dados)
            if formato[0] in (3, 0xFFFE) and formato[5] == 32:
                return array.array("h", (max(-32768, min(32767, round(x * 32767))) for x in array.array("f", dados)))
            raise ValueError(f"formato {formato}")
        onde += 8 + tamanho + tamanho % 2
    raise ValueError("sem som")


origem, dito, saida, quantas = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]), int(sys.argv[4])
textos = {c[1]: c[2] for l in dito.read_text(encoding="utf-8").splitlines() if len(c := l.split("\t")) > 3}
saida.mkdir(parents=True, exist_ok=True)
feitas = 0
for wav in sorted(origem.rglob("*.wav")):
    if feitas == quantas or wav.name not in textos:
        continue
    try:
        som = ler(wav)
    except ValueError as erro:
        print(f"{wav.name}: {erro}")
        continue
    with wave.open(str(saida / wav.name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000); w.writeframes(som.tobytes())
    (saida / f"{wav.stem}.txt").write_text(textos[wav.name] + "\n", encoding="utf-8")
    feitas += 1
print(f"{feitas} falas prontas")
sys.exit(0 if feitas == quantas else 1)
