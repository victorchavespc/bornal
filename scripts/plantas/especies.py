"""Faz a lista de espécies do app. Uso: especies.py PASTA populares.tsv venenosas.tsv especies.tsv
Espécies: as plantas aceitas na Flora e Funga do Brasil (Jardim Botânico do Rio de Janeiro, CC BY 4.0) que o modelo conhece.
Entram também as que a Flora não traz e já foram fotografadas aqui 3 vezes ou mais, quase todas de jardim, e as venenosas. Ficam de fora as algas, que ninguém fotografa com o celular. Vistas: quantas observações com foto há de cada uma no Brasil, no GBIF. Nomes populares: a Flora, o GBIF e a Wikidata; o mais repetido entre eles vem primeiro, e populares.tsv, escolhido à mão, passa na frente.
PASTA guarda o que foi baixado: nomes.json (ver origem.txt), flora.zip (https://ipt.jbrj.gov.br/jbrj/archive.do?r=lista_especies_flora_brasil) e o que este roteiro busca sozinho. Leva perto de meia hora."""
import collections, csv, difflib, io, json, os, re, sys, time, unicodedata, urllib.parse, urllib.request, zipfile
from concurrent.futures import ThreadPoolExecutor

pasta, a_mao, venenosas, saida = sys.argv[1:5]
DE_TERRA = ("Tracheophyta", "Bryophyta", "Marchantiophyta", "Anthocerotophyta")


def pede(endereco, corpo=None):
    for vez in range(6):
        try: return json.load(urllib.request.urlopen(urllib.request.Request(endereco, corpo, {"User-Agent": "teste-local/1.0", "Accept": "application/json"}), timeout=100))
        except OSError as erro: time.sleep(4 + 8 * vez); ultimo = erro
    raise ultimo


def guardado(nome, busca):
    arquivo = f"{pasta}/{nome}.json"
    if not os.path.exists(arquivo): json.dump(busca(), open(arquivo, "w", encoding="utf-8"), ensure_ascii=False)
    return json.load(open(arquivo, encoding="utf-8"))


def em_fila(tarefa, itens, quantos=6):
    with ThreadPoolExecutor(quantos) as fila: return list(fila.map(tarefa, itens))


def buscar_vistas():
    def folha(pulo):
        q = dict(country="BR", kingdomKey=6, basisOfRecord="HUMAN_OBSERVATION", mediaType="StillImage", facet="speciesKey", facetLimit=1000, facetOffset=pulo, limit=0)
        return [(x["name"], x["count"]) for x in pede("https://api.gbif.org/v1/occurrence/search?" + urllib.parse.urlencode(q))["facets"][0]["counts"]]
    chaves = [x for f in em_fila(folha, range(0, 10_000, 1000), 4) for x in f]
    return em_fila(lambda x: [x[0], pede("https://api.gbif.org/v1/species/" + x[0]).get("canonicalName"), None, x[1]], chaves)


def buscar_gbif(vistas):
    return dict(em_fila(lambda x: (x[1], [r["vernacularName"] for r in pede(f"https://api.gbif.org/v1/species/{x[0]}/vernacularNames?limit=200")["results"] if r.get("language") == "por"]), [x for x in vistas if x[1] and x[3] >= 5]))


def buscar_wikidata(nomes):
    q = 'SELECT ?t ?l ?c WHERE { VALUES ?t { %s } ?i wdt:P225 ?t . OPTIONAL { ?i rdfs:label ?l . FILTER(lang(?l) IN ("pt","pt-br")) } OPTIONAL { ?i wdt:P1843 ?c . FILTER(lang(?c) IN ("pt","pt-br")) } }'
    achados = collections.defaultdict(list)
    for k in range(0, len(nomes), 400):
        corpo = urllib.parse.urlencode({"query": q % " ".join(f'"{n}"' for n in nomes[k:k + 400]), "format": "json"}).encode()
        for linha in pede("https://query.wikidata.org/sparql", corpo)["results"]["bindings"]:
            for campo in "cl":
                if campo in linha: achados[linha["t"]["value"]].append(linha[campo]["value"])
        time.sleep(1)
    return {n: list(dict.fromkeys(l)) for n, l in achados.items()}


with zipfile.ZipFile(f"{pasta}/flora.zip") as z:
    ler = lambda n: csv.DictReader(io.TextIOWrapper(z.open(n), "utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE)
    flora = {l["id"]: (f'{l["genus"]} {l["specificEpithet"]}', l["family"], l["id"] if l["taxonomicStatus"] == "NOME_ACEITO" else l["acceptedNameUsageID"])
             for l in ler("taxon.txt") if l["taxonRank"] == "ESPECIE" and l["specificEpithet"] and l["phylum"] in DE_TERRA}
    da_flora = collections.defaultdict(list)
    for l in ler("vernacularname.txt"):
        if l["language"].upper().startswith("PORT") and l["id"] in flora: da_flora[flora[l["id"]][2]].append(l["vernacularName"])
aceita = {}  # nome, novo ou antigo -> código da espécie aceita; o nome aceito manda no antigo
for passo in (True, False):
    for codigo, (nome, _, dona) in flora.items():
        if (codigo == dona) == passo and dona in flora and flora[dona][2] == dona: aceita.setdefault(nome, dona)
do_modelo, conhecidas = collections.defaultdict(list), {}
for (reino, filo, _, _, familia, genero, especie), _ in json.load(open(f"{pasta}/nomes.json", encoding="utf-8")):
    nome = f"{genero} {especie}"
    if reino != "Plantae" or not especie: continue
    if nome in aceita: nome in do_modelo[aceita[nome]] or do_modelo[aceita[nome]].append(nome)
    elif filo in DE_TERRA: conhecidas[nome] = familia

vistas = guardado("vistas", buscar_vistas)
do_genero = collections.defaultdict(list)
for n in aceita: do_genero[n.split()[0]].append(n)
def dona_de(nome):
    if nome in aceita: return aceita[nome]
    # O GBIF e a Flora às vezes discordam só da grafia: cattleianum e cattleyanum.
    perto = difflib.get_close_matches(nome, do_genero[nome.split()[0]], 1, 0.94)
    return aceita[perto[0]] if perto else None
perigosas = {n for l in open(venenosas, encoding="utf-8") if not l.startswith("#") for n in l.split("|")[0].split(",") if " " in n}
for nome in {n for _, n, _, quanto in vistas if n and quanto >= 3} | perigosas:
    if nome in conhecidas and not dona_de(nome): flora[nome] = (nome, conhecidas[nome], nome); do_modelo[nome].append(nome)
for nome in [n for n in do_modelo if n in conhecidas]: aceita[nome] = nome; do_genero[nome.split()[0]].append(nome)
quantas, de_fora = collections.Counter(), collections.defaultdict(list)
for _, nome, _, quanto in vistas:
    if nome and (dona := dona_de(nome)): quantas[dona] += quanto; de_fora[dona].append(nome)
gbif = guardado("gbif", lambda: buscar_gbif(vistas))
wikidata = guardado("wikidata", lambda: buscar_wikidata(sorted({x[1] for x in vistas if x[1]} | {flora[d][0] for d in do_modelo})))
escolhidos = {}
for l in open(a_mao, encoding="utf-8"):
    if not l.startswith("#"): nome, populares = l.rstrip("\n").split("\t"); escolhidos[nome] = populares.split(";")

LETRAS = re.compile(r"[a-zà-ÿ][a-zà-ÿ' -]{2,38}[a-zà-ÿ]")
def limpo(n): return re.sub(r"\s+", " ", unicodedata.normalize("NFC", n).replace("\xad", "").replace("’", "'").replace("´", "'")).strip().lower()
def chave(n): return re.sub(r"[^a-z]", "", unicodedata.normalize("NFD", n))


def populares(dona):
    nome = flora[dona][0]
    fontes = [da_flora[dona], *[l for n in {nome, *de_fora[dona]} for l in (gbif.get(n) or [], wikidata.get(n) or [])]]
    cientificos = {chave(limpo(p)) for n in {nome, *do_modelo[dona], *de_fora[dona]} for p in (n, n.split()[0])}
    votos, formas, ordem = collections.Counter(), collections.defaultdict(collections.Counter), {}
    for fonte in fontes:
        nesta = {}
        for n in map(limpo, fonte):
            if LETRAS.fullmatch(n) and "merda" not in n and chave(n) not in cientificos and n.split()[0] not in {c.split()[0].lower() for c in do_modelo[dona]}: nesta.setdefault(chave(n), n); formas[chave(n)][n] += 1
        for c in nesta: votos[c] += 1; ordem.setdefault(c, len(ordem))
    # Entre as grafias, a mais usada; no empate, a que tem mais acentos e hifens, que costuma ser a certa.
    grafia = lambda c: max(formas[c], key=lambda n: (formas[c][n], sum(not ("a" <= x <= "z") for x in n)))
    achados = [grafia(c) for c in sorted(votos, key=lambda c: (-votos[c], ordem[c]))]
    primeiros = escolhidos.pop(nome, [])
    return [*primeiros, *[n for n in achados if chave(n) not in {chave(limpo(p)) for p in primeiros}]][:6]


linhas = []
for dona in sorted(do_modelo, key=lambda d: flora[d][0]):
    nome, familia, _ = flora[dona]
    linhas.append("\t".join([nome, familia, str(quantas[dona]), ";".join(populares(dona)), ";".join(n for n in do_modelo[dona] if n != nome)]))
assert not escolhidos, f"Em populares.tsv, fora da lista: {list(escolhidos)}"
with open(saida, "w", encoding="utf-8") as f:
    f.write("# Feito por scripts/plantas/especies.py: nome científico, família, vistas no Brasil, nomes populares, outros nomes científicos. Fontes no próprio roteiro.\n" + "\n".join(linhas) + "\n")
print(len(linhas), "espécies;", sum(bool(l.split("\t")[3]) for l in linhas), "com nome popular;", sum(int(l.split("\t")[2]) > 0 for l in linhas), "vistas no GBIF")
