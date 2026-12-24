#!/usr/bin/env python3
"""Lugares, ruas e hospitais com soro de um estado, do OpenStreetMap, num banco que o Android abre direto.

Uso: lugares.py estado.osm.pbf saida.db versao [soro.json]
"""
import json
import math
import re
import sqlite3
import sys
import unicodedata
from collections import defaultdict

import osmium
import shapely
from shapely import STRtree

# Os números ficam gravados nos mapas já baixados: nunca mude os que existem, só acrescente.
TIPOS = {"HOSPITAL": 1, "UPA": 2, "SAUDE": 3, "FARMACIA": 4, "AGUA": 5, "ABRIGO": 6, "POLICIA": 7, "BOMBEIROS": 8, "COMBUSTIVEL": 9, "CIDADE": 10, "BAIRRO": 11, "RUA": 12, "OUTRO": 13, "POVOADO": 14}
LONGE_DA_SEDE = 4.0
OUTROS = ("amenity", "shop", "tourism", "leisure", "historic", "office", "natural", "aeroway", "railway", "man_made", "craft")
SEM_INTERESSE = {"bench", "waste_basket", "parking_space", "tree", "surveillance", "mast", "tower", "street_lamp", "post_box", "vending_machine", "parking_entrance", "bicycle_parking", "telephone"}


def sem_acento(texto):
    texto = "".join(c for c in unicodedata.normalize("NFD", texto.lower()) if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z0-9]+", " ", texto).strip()


def km(lat1, lon1, lat2, lon2):
    a, b = math.radians(lat1), math.radians(lat2)
    h = math.sin((b - a) / 2) ** 2 + math.cos(a) * math.cos(b) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    return 12742 * math.asin(math.sqrt(h))


def tipo_de(t):
    """O que o lugar é, ou nulo se não interessa."""
    comodidade, saude = t.get("amenity", ""), t.get("healthcare", "")
    if t.get("disused") == "yes" or t.get("abandoned") == "yes":
        return None
    nome = sem_acento(t.get("name", ""))
    if comodidade in ("hospital", "clinic", "doctors") or saude in ("hospital", "clinic", "centre", "doctor"):
        if re.search(r"\bupa\b|pronto atendimento|pronto socorro", nome) and "veterin" not in nome:
            return "UPA"
        return "HOSPITAL" if comodidade == "hospital" or (not comodidade and saude == "hospital") else "SAUDE"
    if comodidade == "pharmacy" or t.get("shop") == "chemist" and "farm" in nome:
        return "FARMACIA"
    if comodidade in ("drinking_water", "water_point") or t.get("natural") == "spring" and t.get("drinking_water") == "yes":
        return None if t.get("drinking_water") == "no" else "AGUA"
    if comodidade == "shelter" and t.get("shelter_type") != "public_transport" or t.get("social_facility") == "shelter" or t.get("emergency") == "assembly_point":
        return "ABRIGO"
    if comodidade == "police":
        return "POLICIA"
    if comodidade == "fire_station":
        return "BOMBEIROS"
    if comodidade == "fuel":
        return "COMBUSTIVEL"
    if t.get("place") in ("city", "town", "village", "hamlet"):
        return None if not nome else "POVOADO" if t["place"] == "hamlet" else "CIDADE"
    if t.get("place") in ("suburb", "neighbourhood", "quarter"):
        return "BAIRRO" if nome else None
    if nome and any(k in t and t.get(k) not in SEM_INTERESSE for k in OUTROS):
        return "OUTRO"
    return None


class Leitor(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.lugares, self.ruas, self.municipios, self.povoacoes = [], defaultdict(list), [], []
        self.formas = osmium.geom.WKBFactory()

    def lugar(self, t, ponto):
        tipo = tipo_de(t)
        if tipo is None:
            return
        rua = " ".join(p for p in (t.get("addr:street", ""), t.get("addr:housenumber", "")) if p)
        fone = t.get("phone") or t.get("contact:phone") or t.get("contact:mobile") or ""
        lat, lon = ponto()
        self.lugares.append([TIPOS[tipo], t.get("name", ""), lat, lon, rua, fone.split(";")[0].strip(), t.get("opening_hours", ""), t.get("place", "")])

    def node(self, o):
        t = o.tags
        if not len(t):
            return
        lat, lon = o.location.lat, o.location.lon
        if t.get("place") in ("city", "town", "village") and "name" in t:
            self.povoacoes.append((t["name"], lat, lon))
        self.lugar(t, lambda: (lat, lon))

    def way(self, o):
        t = o.tags
        if "highway" in t and "name" in t and t["highway"] not in ("bus_stop", "platform", "proposed", "construction"):
            try:
                meio = o.nodes[len(o.nodes) // 2]
                self.ruas[t["name"]].append((meio.lat, meio.lon))
            except osmium.InvalidLocationError:
                pass

    def area(self, a):
        t = a.tags
        if t.get("boundary") == "administrative" and t.get("admin_level") == "8" and "name" in t:
            forma = shapely.from_wkb(self.formas.create_multipolygon(a))
            shapely.prepare(forma)
            self.municipios.append((t["name"], t.get("IBGE:GEOCODIGO", ""), forma))
        elif "highway" not in t:
            def meio():
                p = shapely.from_wkb(self.formas.create_multipolygon(a)).representative_point()
                return p.y, p.x
            try:
                self.lugar(t, meio)
            except (RuntimeError, shapely.errors.ShapelyError):
                pass


def aglomerar(pontos, perto=2.0):
    """Uma rua são muitos pedaços no mapa. Pedaços a menos de 2 km são a mesma; longe disso, é outra de mesmo nome."""
    grupos = []
    for ponto in pontos:
        juntos = [g for g in grupos if any(km(*ponto, *q) < perto for q in g)]
        novo = [ponto] + [q for g in juntos for q in g]
        grupos = [g for g in grupos if g not in juntos] + [novo]
    for g in grupos:
        lat, lon = sum(p[0] for p in g) / len(g), sum(p[1] for p in g) / len(g)
        yield min(g, key=lambda p: km(*p, lat, lon))


def junto(texto):
    return sem_acento(texto).replace(" ", "")


def sede(municipio, povoacoes):
    """A cidade que dá nome ao município, dentro do limite dele."""
    nome, _, forma = municipio
    return next(((lat, lon) for outro, lat, lon in povoacoes if junto(outro) == junto(nome) and forma.covers(shapely.Point(lon, lat))), None)


def conferir_soro(hospitais, leitor, municipio_em):
    """Posição longe da cidade do hospital mandaria alguém ao lugar errado: fica o centro da cidade, e a tela avisa."""
    for h in hospitais:
        municipio = next((m for m in leitor.municipios if h["ibge"] and m[1].startswith(h["ibge"])), None) or next((m for m in leitor.municipios if junto(m[0]) == junto(h["municipio"])), None)
        centro = municipio and sede(municipio, leitor.povoacoes)
        if not centro:
            sys.exit(f"Soro: cidade não achada no mapa: {h['municipio']} {h['ibge']} ({h['cnes']})")
        # O nome certo do município, sem os erros de digitação da lista.
        h["municipio"] = municipio[0]
        if h["lat"] is None:
            print(f"::warning::Soro: sem posição, uso o centro da cidade: {h['municipio']}, {h['nome']} ({h['cnes']})")
            h["lat"], h["lon"], h["precisao"] = *centro, "cidade"
        elif h["precisao"] == "cnes":
            longe = km(h["lat"], h["lon"], *centro)
            if longe > LONGE_DA_SEDE:
                print(f"::warning::Soro: posição a {longe:.0f} km da cidade, uso o centro: {h['municipio']}, {h['nome']} ({h['cnes']})")
                h["lat"], h["lon"], h["precisao"] = *centro, "cidade"
        dentro = municipio_em(h["lat"], h["lon"])
        if dentro != h["municipio"]:
            print(f"::notice::Soro: {h['nome']}, de {h['municipio']}, fica em {dentro or 'lugar nenhum'} ({h['cnes']})")


def principal(entrada, saida, versao, soro=None):
    leitor = Leitor()
    leitor.apply_file(entrada, locations=True)
    if len(leitor.municipios) < 10 or len(leitor.ruas) < 1000:
        sys.exit("O mapa do estado veio incompleto")
    arvore = STRtree([m[2] for m in leitor.municipios])

    def municipio_em(lat, lon):
        ponto = shapely.Point(lon, lat)
        for i in arvore.query(ponto):
            if leitor.municipios[i][2].covers(ponto):
                return leitor.municipios[i][0]
        return ""

    banco = sqlite3.connect(saida)
    banco.executescript("""
        PRAGMA journal_mode=OFF; PRAGMA page_size=4096;
        CREATE TABLE sobre(chave TEXT PRIMARY KEY, valor TEXT);
        CREATE TABLE lugar(id INTEGER PRIMARY KEY, tipo INTEGER, nome TEXT, lat REAL, lon REAL, cidade TEXT, endereco TEXT, telefone TEXT, horario TEXT, peso INTEGER);
        CREATE VIRTUAL TABLE busca USING fts4(content="", texto);
        CREATE TABLE soro(cnes TEXT PRIMARY KEY, nome TEXT, cidade TEXT, endereco TEXT, telefone TEXT, telefone_cnes TEXT, lat REAL, lon REAL, precisao TEXT, tipos TEXT, suprido TEXT);
    """)
    conta = defaultdict(int)
    vistos = defaultdict(list)

    def gravar(tipo, nome, lat, lon, endereco="", telefone="", horario="", peso=0):
        cidade = municipio_em(lat, lon)
        # Prédio e ponto do mesmo lugar às vezes estão os dois no mapa.
        iguais = vistos[tipo, sem_acento(nome)]
        if not cidade or any(abs(a - lat) < 0.004 and km(a, b, lat, lon) < (0.3 if nome else 0.03) for a, b in iguais):
            return
        iguais.append((lat, lon))
        conta[tipo] += 1
        feito = banco.execute("INSERT INTO lugar(tipo,nome,lat,lon,cidade,endereco,telefone,horario,peso) VALUES(?,?,?,?,?,?,?,?,?)", (tipo, nome, round(lat, 6), round(lon, 6), cidade, endereco, telefone, horario, peso))
        if nome:
            banco.execute("INSERT INTO busca(docid,texto) VALUES(?,?)", (feito.lastrowid, sem_acento(f"{nome} {cidade}")))

    pesos = {"city": 4, "town": 3, "village": 2, "suburb": 1}
    for tipo, nome, lat, lon, rua, fone, horario, lugar in leitor.lugares:
        gravar(tipo, nome, lat, lon, rua, fone, horario, pesos.get(lugar, 0))
    for nome, pontos in leitor.ruas.items():
        por_cidade = defaultdict(list)
        for ponto in pontos:
            por_cidade[municipio_em(*ponto)].append(ponto)
        for grupo in por_cidade.values():
            for lat, lon in aglomerar(grupo):
                gravar(TIPOS["RUA"], nome, lat, lon)

    if soro:
        dados = json.load(open(soro, encoding="utf-8"))
        conferir_soro(dados["hospitais"], leitor, municipio_em)
        for h in dados["hospitais"]:
            banco.execute("INSERT INTO soro VALUES(?,?,?,?,?,?,?,?,?,?,?)", (h["cnes"], h["nome"], h["municipio"], h["endereco"], h["telefone"], h["telefone_cnes"], h["lat"], h["lon"], h["precisao"], ",".join(h["tipos"]), h["suprido"]))
        for chave in ("lista_data", "lista_url", "cnes_data"):
            banco.execute("INSERT INTO sobre VALUES(?,?)", (chave, dados[chave]))
        conta["soro"] = len(dados["hospitais"])
    banco.executemany("INSERT INTO sobre VALUES(?,?)", [("formato", "1"), ("versao", versao), ("municipios", str(len(leitor.municipios)))])
    banco.executescript("CREATE INDEX por_tipo ON lugar(tipo, lat);")
    banco.execute("INSERT INTO busca(busca) VALUES('optimize')")
    banco.commit()
    banco.execute("VACUUM")
    banco.close()
    nomes = {numero: nome for nome, numero in TIPOS.items()}
    print(f"{len(leitor.municipios)} municípios;", ", ".join(f"{nomes.get(k, k)} {v}" for k, v in sorted(conta.items(), key=str)))


if __name__ == "__main__":
    principal(*sys.argv[1:])
