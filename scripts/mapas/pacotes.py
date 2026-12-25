#!/usr/bin/env python3
"""Monta mapas.json, a lista que o app consulta para baixar mapas e rotas.

Uso: pacotes.py nomes sigla versao   (o que é preciso ter)
     pacotes.py lista pasta anterior.json|- saida.json sigla versao endereco-dos-arquivos
     pacotes.py sobras nova.json anterior.json|-   (dos arquivos na entrada, os que nenhuma das duas listas usa)
O estado que não foi gerado agora continua na lista como estava.
"""
import hashlib
import json
import os
import re
import sys

LIMITE = 2_000_000_000
# Aumente quando satelite.py mudar o resultado: a cena é a mesma, mas a foto precisa ser baixada de novo.
RECEITA = 2
ESTADOS = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "estados.json"), encoding="utf-8"))


def esperados(sigla, versao):
    """Cada pacote do estado: identificação, arquivo na Release, lugar na pasta Bornal, nome, tipo e parte do estado."""
    estado, uf = ESTADOS[sigla], sigla.lower()
    yield f"mapa/ruas-{uf}", f"ruas-{uf}-{versao}.pmtiles", f"mapas/ruas-{uf}-{versao}.pmtiles", f"Ruas: {estado['nome']}", "MAPA", "base"
    yield f"mapa/lugares-{uf}", f"lugares-{uf}-{versao}.db", f"mapas/lugares-{uf}-{versao}.db", f"Lugares: {estado['nome']}", "MAPA", "base"
    for quadro in estado["rotas"]:
        # O BRouter procura o arquivo por este nome exato.
        yield f"rota/{quadro}", f"rota-{quadro}-{versao}.rd5", f"rotas/{quadro}.rd5", f"Rotas: {quadro}", "ROTA", "rotas"
    for cidade, dados in estado["satelite"].items():
        # A imagem só muda quando a cena muda: assim ninguém baixa de novo todo mês a mesma foto.
        data = re.search(r"_(\d{4})(\d{2})\d{2}_", dados["cenas"][-1]["id"])
        cena = f"{data[1]}-{data[2]}.{RECEITA}"
        yield f"mapa/satelite-{cidade}", f"satelite-{cidade}-{cena}.pmtiles", f"mapas/satelite-{cidade}-{cena}.pmtiles", f"Satélite: {dados['nome']}", "MAPA", "satelite"


def ler(lista):
    return json.load(open(lista, encoding="utf-8")) if lista != "-" else {"estados": [], "pacotes": []}


def listar(pasta, anterior, saida, sigla, versao, endereco):
    antiga = ler(anterior)
    conhecidos = {p["url"]: p for p in antiga["pacotes"]}
    tamanhos = {p["id"]: p["tamanho"] for p in antiga["pacotes"]}
    pacotes = []
    for identidade, arquivo, caminho, nome, tipo, parte in esperados(sigla, versao):
        url, local = f"{endereco}/{arquivo}", os.path.join(pasta, arquivo)
        if not os.path.exists(local):
            # O que não foi refeito agora segue como estava na lista anterior, com o mesmo nome e a mesma soma.
            if url not in conhecidos:
                sys.exit(f"Faltou gerar {arquivo}")
            pacotes.append(conhecidos[url])
            continue
        tamanho = os.path.getsize(local)
        if not 1000 < tamanho < LIMITE:
            sys.exit(f"{arquivo}: tamanho fora do esperado ({tamanho})")
        # Fonte que veio pela metade não pode trocar um mapa bom.
        if tamanho < 0.6 * tamanhos.get(identidade, 0):
            sys.exit(f"{arquivo}: encolheu de {tamanhos[identidade]} para {tamanho}")
        with open(local, "rb") as aberto:
            soma = hashlib.file_digest(aberto, "sha256").hexdigest()
        data = re.search(r"\d{4}-\d{2}(\.\d+)?(?=\.)", arquivo)[0]
        pacotes.append({"id": identidade, "nome": nome, "tipo": tipo, "versao": data, "url": url, "tamanho": tamanho, "caminho": caminho, "sha256": soma, "parte": parte})
    estado = ESTADOS[sigla]
    novos = {p["id"] for p in pacotes}
    estados = [e for e in antiga["estados"] if e["sigla"] != sigla] + [{"sigla": sigla, "nome": estado["nome"], "caixa": estado["caixa"], "pacotes": [p["id"] for p in pacotes]}]
    usados = {i for e in estados for i in e["pacotes"]}
    todos = [p for p in antiga["pacotes"] if p["id"] in usados - novos] + pacotes
    json.dump({"formato": 1, "estados": sorted(estados, key=lambda e: e["nome"]), "pacotes": sorted(todos, key=lambda p: p["id"])}, open(saida, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"{sigla}: {len(pacotes)} pacotes, {sum(p['tamanho'] for p in pacotes) / 1e6:.0f} MB")


if __name__ == "__main__":
    if sys.argv[1] == "nomes":
        for linha in esperados(*sys.argv[2:4]):
            print(linha[1], linha[5])
    elif sys.argv[1] == "sobras":
        # A lista anterior ainda vale para quem está baixando agora: os arquivos dela só saem no mês seguinte.
        usados = {p["url"].rsplit("/", 1)[1] for lista in sys.argv[2:4] for p in ler(lista)["pacotes"]}
        print("\n".join(a for a in sys.stdin.read().split() if a not in usados and a != "mapas.json" and not a.startswith("mundo-")))
    else:
        listar(*sys.argv[2:])
