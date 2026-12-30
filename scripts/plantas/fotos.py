"""Escolhe as fotos de prova: observações de 2026 no Brasil, sorteadas, publicadas no GBIF pelo iNaturalist. O modelo é de antes delas. Uso: fotos.py venenosas.tsv fotos.tsv
Só os endereços ficam no repositório; as fotos são de quem as tirou e só são baixadas durante a prova."""
import json, random, sys, time, urllib.parse, urllib.request

venenosas, saida = sys.argv[1:3]
random.seed(11)
BRASIL = dict(country="BR", mediaType="StillImage", basisOfRecord="HUMAN_OBSERVATION", year="2026")


def gbif(**k):
    for vez in range(5):
        try: return json.load(urllib.request.urlopen(urllib.request.Request("https://api.gbif.org/v1/occurrence/search?" + urllib.parse.urlencode(k, doseq=True), headers={"User-Agent": "teste-local/1.0"}), timeout=60))
        except OSError: time.sleep(5 + 5 * vez)
    return {}


def fotos(o):
    m = [x["identifier"].replace("/original.", "/medium.") for x in o.get("media", []) if x.get("identifier", "").startswith("https://inaturalist-open-data")]
    return m[0] if m and o.get("species") else None


graves = {n for l in open(venenosas, encoding="utf-8") if not l.startswith("#") and l.split("|")[1] == "3" for n in l.split("|")[0].split(",")}
def grave(n): return n in graves or n.split()[0] in graves
linhas, vistos = [], set()
def junta(o, certo):
    f = fotos(o)
    if f and f not in vistos: vistos.add(f); linhas.append((certo, f)); return True
    return False


total = min(gbif(limit=0, kingdomKey=6, **BRASIL)["count"], 99_000) - 5
while sum(not c.endswith("!") for c, _ in linhas) < 150:
    for o in gbif(limit=2, offset=random.randrange(total), kingdomKey=6, **BRASIL).get("results", []):
        if o.get("species"): junta(o, o["species"] + ("!" if grave(o["species"]) else ""))
for n in sorted(graves):
    achado = gbif(limit=20, scientificName=n, **BRASIL).get("results", [])
    random.shuffle(achado)
    k = 0
    for o in achado:
        if k < 2 and o.get("species") and grave(o["species"]) and junta(o, o["species"] + "!"): k += 1
for chave, nome, quantos in ((5, "-cogumelo", 20), (1, "-bicho", 15)):
    k = 0
    while k < quantos:
        for o in gbif(limit=2, offset=random.randrange(20_000), kingdomKey=chave, **BRASIL).get("results", []): k += junta(o, nome)
for n in (2, 4, 7, 11, 12, 14, 16, 21, 25, 29, 32, 39, 41, 48, 53, 55, 57, 58): linhas.append(("-coisa", f"https://picsum.photos/id/{n * 13 + 1}/500/500"))
with open(saida, "w", encoding="utf-8") as f:
    f.write("# Fotos de prova: número, o que é (\"!\" se pode matar, \"-\" se não é planta) e endereço. Feito por scripts/plantas/fotos.py.\n")
    for i, (certo, endereco) in enumerate(linhas): f.write(f"{i}\t{certo}\t{endereco}\n")
print(len(linhas), "fotos;", sum(c.endswith("!") for c, _ in linhas), "de planta que pode matar")
