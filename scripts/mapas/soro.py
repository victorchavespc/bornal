#!/usr/bin/env python3
"""Lê a lista de hospitais com soro antiveneno do Ministério da Saúde (PDF por estado) e a cruza com o CNES.

Uso: soro.py lista.pdf cnes.zip posicoes.json saida.json endereco-da-lista data-de-hoje
Nenhum hospital some em silêncio: linha que não se entende para a geração, e hospital sem posição segue marcado,
para lugares.py pôr no centro da cidade com aviso.
"""
import csv
import io
import json
import re
import sys
import zipfile

import pdfplumber

# Bordas das colunas, em pontos, iguais em todas as folhas da lista.
COLUNAS = {"municipio": (22, 126), "nome": (126, 240), "endereco": (240, 390), "telefone": (390, 488), "cnes": (488, 557), "atende": (557, 656), "tipos": (656, 826)}
# A lista tem erros de digitação ("Escoepiônico", "Aracnidico"): o começo da palavra basta.
TIPOS = {"jararaca": r"botrop", "cascavel": r"crotal", "surucucu": r"laquet", "coral": r"elapid", "escorpiao": r"esco[a-z]?pion", "aranha": r"arac|aran|loxosc|foneut", "lagarta": r"lonom"}
ACENTOS = str.maketrans("áàâãéêíóôõúüç", "aaaaeeiooouuc")


def limpo(texto):
    texto = re.sub(r"\s+", " ", texto).strip()
    # Palavra ou número cortado pelo hífen no fim da linha.
    return re.sub(r"(?<=\d)\s*-\s*(?=\d)", "-", texto)


def linhas_do_pdf(caminho):
    with pdfplumber.open(caminho) as pdf:
        for folha in pdf.pages:
            palavras = folha.extract_words()
            riscos = [e for e in folha.edges if e["orientation"] == "h"]

            def faixa(coluna, y):
                """Riscos logo acima e logo abaixo de y que atravessam a coluna: a altura da célula."""
                # O fundo de cada linha de texto também vira risco no PDF, mas começa uns pontos depois da borda.
                x0, x1 = COLUNAS[coluna]
                ys = sorted({round(e["top"], 1) for e in riscos if e["x0"] <= x0 + 3.5 and e["x1"] >= x1 - 4})
                return max((v for v in ys if v < y), default=0), min((v for v in ys if v > y), default=folha.height)

            def celula(coluna, y):
                cima, baixo = faixa(coluna, y)
                x0, x1 = COLUNAS[coluna]
                dentro = [p for p in palavras if x0 <= p["x0"] < x1 and cima - 1 <= (p["top"] + p["bottom"]) / 2 <= baixo + 1]
                return limpo(" ".join(p["text"] for p in sorted(dentro, key=lambda p: (round(p["top"]), p["x0"]))))

            for p in palavras:
                x0, x1 = COLUNAS["cnes"]
                if x0 <= p["x0"] < x1 and re.fullmatch(r"\d{5,8}", p["text"]):
                    y = (p["top"] + p["bottom"]) / 2
                    yield {coluna: celula(coluna, y) for coluna in COLUNAS if coluna != "cnes"} | {"cnes": p["text"].zfill(7), "folha": folha.page_number}


def estabelecimentos(caminho, codigos):
    achados = {}
    with zipfile.ZipFile(caminho) as pacote, pacote.open(pacote.namelist()[0]) as bruto:
        for linha in csv.DictReader(io.TextIOWrapper(bruto, "latin-1"), delimiter=";"):
            codigo = linha["CO_CNES"].strip().zfill(7)
            if codigo in codigos:
                achados[codigo] = linha
    return achados


def principal(lista, cnes, posicoes, saida, lista_url="", hoje=""):
    hospitais = list(linhas_do_pdf(lista))
    with pdfplumber.open(lista) as pdf:
        data = re.match(r"D:(\d{4})(\d{2})(\d{2})", pdf.metadata.get("ModDate", "")) or sys.exit("A lista não diz a data")
    conhecidos = json.load(open(posicoes, encoding="utf-8"))
    registro = estabelecimentos(cnes, {h["cnes"] for h in hospitais})
    prontos, so_guardam = {}, []
    for h in hospitais:
        texto = h["tipos"].lower().translate(ACENTOS)
        tipos = sorted(tipo for tipo, padrao in TIPOS.items() if re.search(padrao, texto))
        # Recebe o soro de outro lugar quando chega um caso: a tela mostra a frase original da lista.
        suprido = re.search(r"suprid|rede de frio", texto)
        if h["atende"].upper() not in ("SIM", "NÃO") or not (tipos or suprido) or not (h["municipio"] and h["nome"]):
            sys.exit(f"Linha não entendida: {h}")
        if h["atende"].upper() == "NÃO":
            # Depósito de soro, não atende gente: no mapa, levaria alguém ao lugar errado.
            so_guardam.append(h)
            continue
        oficial = registro.get(h["cnes"], {})
        lat = lon = None
        precisao = "cnes"
        try:
            lat, lon = round(float(oficial["NU_LATITUDE"]), 6), round(float(oficial["NU_LONGITUDE"]), 6)
        except (KeyError, ValueError):
            pass
        if h["cnes"] in conhecidos:
            nosso = conhecidos[h["cnes"]]
            lat, lon, precisao = nosso.get("lat", lat), nosso.get("lon", lon), nosso["precisao"]
        novo = {
            "cnes": h["cnes"], "nome": h["nome"], "municipio": h["municipio"], "ibge": oficial.get("CO_IBGE", ""), "endereco": h["endereco"], "telefone": h["telefone"],
            # Lista e CNES às vezes trazem telefones diferentes: a tela mostra os dois.
            "telefone_cnes": oficial.get("NU_TELEFONE", "").strip(), "lat": lat, "lon": lon, "precisao": precisao, "tipos": tipos, "suprido": h["tipos"] if suprido else "",
        }
        if prontos.setdefault(h["cnes"], novo) != novo:
            sys.exit(f"Mesmo CNES com dados diferentes: {h}")
    sem = [h for h in prontos.values() if h["lat"] is None]
    json.dump({"lista_data": "-".join(data.groups()), "lista_url": lista_url, "cnes_data": hoje, "hospitais": list(prontos.values())}, open(saida, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"{len(hospitais)} linhas: {len(prontos)} hospitais que atendem, {len(so_guardam)} só guardam soro, {len(sem)} sem posição")


if __name__ == "__main__":
    principal(*sys.argv[1:])
