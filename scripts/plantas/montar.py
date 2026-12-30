"""Junta tudo em um arquivo só. Uso: montar.py olho.onnx vetores.npz especies.tsv venenosas.tsv SAIDA
O formato geral está em nucleo/Pecas.kt, e o de cada peça em nucleo/Plantas.kt."""
import shutil, struct, sys
from pathlib import Path
import numpy as np

ALINHO = 4096  # cada peça começa numa página, para o celular ler direto do arquivo
olho, vetores, especies, venenosas, saida = map(Path, sys.argv[1:6])
FONTES = {"CIT": "cit", "Manual Educativo": "unifal", "Tese": "ufpe"}


def linhas(arquivo): return [l.rstrip("\n") for l in arquivo.open(encoding="utf-8") if l.strip()]


venenos, de_quem, fonte = [], {}, "cit"
for l in linhas(venenosas):
    if l.startswith("#"): fonte = next((v for k, v in FONTES.items() if k in l), fonte); continue
    nomes, gravidade, partes, efeito = l.split("|")
    assert gravidade in "123" and "\t" not in l, l
    for n in nomes.split(","): assert n not in de_quem, n; de_quem[n] = len(venenos)
    venenos.append(f"{gravidade}\t{partes}\t{efeito}\t{fonte}")
plantas, usados = [], set()
for l in linhas(especies):
    if l.startswith("#"): continue
    nome, familia, vistas, populares, _ = l.split("\t")
    dona = next((n for n in (nome, nome.split()[0]) if n in de_quem), None)
    if dona: usados.add(dona)
    plantas.append(f"{nome}\t{familia}\t{vistas}\t{populares}\t{de_quem[dona] if dona else ''}")
print("venenosas fora da lista do Brasil:", ", ".join(sorted(set(de_quem) - usados)) or "nenhuma")
d = np.load(vetores); v, donos = d["vetores"], d["donos"]
assert donos.max() < len(plantas) and len(v) == len(donos)
# De -127 a 127, com uma escala por linha: 4 vezes menor, e a conta muda na quarta casa.
escala = np.abs(v).max(1) / 127
tabela = struct.pack(">ii", *v.shape) + escala.astype(">f4").tobytes() + donos.astype(">i4").tobytes() + np.rint(v / escala[:, None]).astype(np.int8).tobytes()
pecas = [("especies", "\n".join(plantas).encode()), ("venenos", "\n".join(venenos).encode()), ("vetores", tabela), ("olho", olho)]
onde, lista = ALINHO, []
for nome, dados in pecas:
    tamanho = dados.stat().st_size if isinstance(dados, Path) else len(dados)
    lista.append((nome.encode(), onde, tamanho)); onde += -(-tamanho // ALINHO) * ALINHO
with saida.open("wb") as f:
    f.write(b"BORNALP1" + struct.pack(">i", len(lista)))
    for nome, comeco, tamanho in lista: f.write(struct.pack(">B", len(nome)) + nome + struct.pack(">qq", comeco, tamanho))
    for (_, comeco, _), (_, dados) in zip(lista, pecas):
        f.write(b"\0" * (comeco - f.tell()))
        if isinstance(dados, Path):
            with dados.open("rb") as peca: shutil.copyfileobj(peca, f, 1 << 20)
        else: f.write(dados)
print(f"{len(plantas)} espécies, {sum(not p.endswith(chr(9)) for p in plantas)} com veneno, {len(v)} vetores, {saida.stat().st_size / 1e6:.0f} MB")
