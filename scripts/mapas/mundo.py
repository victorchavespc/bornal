#!/usr/bin/env python3
"""Deixa o mapa-múndi pequeno o bastante para ir dentro do APK: nomes só em português e só os dados que a tela usa.

Uso: mundo.py entrada.pmtiles saida.pmtiles
"""
import gzip
import sys

from pmtiles.reader import MmapSource, Reader, all_tiles
from pmtiles.tile import zxy_to_tileid
from pmtiles.writer import Writer

CAMADAS = {"earth", "water", "boundaries", "places", "roads"}  # Sem mata e cultivo, que eram três quartos do tamanho.
CAMPOS = {"kind", "kind_detail", "min_zoom", "population_rank", "capital", "disputed", "sort_rank"}


def varint(dados, i):
    valor = desloca = 0
    while True:
        b = dados[i]
        i += 1
        valor |= (b & 127) << desloca
        if b < 128:
            return valor, i
        desloca += 7


def numero(valor):
    saida = bytearray()
    while valor > 127:
        saida.append(valor & 127 | 128)
        valor >>= 7
    saida.append(valor)
    return bytes(saida)


def campos(dados):
    """Os campos de uma mensagem protobuf: (número, conteúdo, bytes originais)."""
    i = 0
    while i < len(dados):
        inicio = i
        chave, i = varint(dados, i)
        if chave & 7 == 0:
            conteudo, i = varint(dados, i)
        elif chave & 7 == 2:
            quanto, i = varint(dados, i)
            conteudo = dados[i:i + quanto]
            i += quanto
        else:
            i += {1: 8, 5: 4}[chave & 7]
            conteudo = dados[inicio + 1:i]
        yield chave >> 3, conteudo, dados[inicio:i]


def junto(numero_do_campo, conteudo):
    return numero(numero_do_campo << 3 | 2) + numero(len(conteudo)) + conteudo


def camada(dados):
    partes = list(campos(dados))
    nome = next(c for n, c, _ in partes if n == 1).decode()
    if nome not in CAMADAS:
        return None
    chaves = [c.decode() for n, c, _ in partes if n == 3]
    valores = [c for n, c, _ in partes if n == 4]
    novas_chaves, novos_valores = {}, {}
    saida = bytearray(junto(1, nome.encode()))
    feitos = 0
    for n, desenho, _ in partes:
        if n != 2:
            continue
        atributos, resto = {}, bytearray()
        for m, conteudo, original in campos(desenho):
            if m == 2:
                i, pares = 0, []
                while i < len(conteudo):
                    v, i = varint(conteudo, i)
                    pares.append(v)
                atributos = {chaves[a]: valores[b] for a, b in zip(pares[::2], pares[1::2])}
            elif m != 1:
                resto += original
        fica = {k: v for k, v in atributos.items() if k in CAMPOS}
        # O nome local de fora do nosso alfabeto não ajuda ninguém aqui: vale o português, depois o inglês.
        escolha = atributos.get("name:pt") or (atributos.get("name:en") if "script" in atributos else atributos.get("name")) or atributos.get("name:en") or atributos.get("name")
        if escolha is not None and nome != "roads":
            texto = next(c for m, c, _ in campos(escolha) if m == 1)
            # "Mianmar [Birmânia]" fica só "Mianmar".
            fica["name"] = junto(1, texto.split(b" [")[0])
        pares = b"".join(numero(novas_chaves.setdefault(k, len(novas_chaves))) + numero(novos_valores.setdefault(v, len(novos_valores))) for k, v in fica.items())
        saida += junto(2, junto(2, pares) + bytes(resto))
        feitos += 1
    for k in novas_chaves:
        saida += junto(3, k.encode())
    for v in novos_valores:
        saida += junto(4, v)
    for n, _, original in partes:
        if n in (5, 15):
            saida += original
    return bytes(saida) if feitos else None


def principal(entrada, saida):
    with open(entrada, "rb") as origem, open(saida, "wb") as destino:
        fonte = MmapSource(origem)
        leitor, escritor = Reader(fonte), Writer(destino)
        cabeca, dados = leitor.header(), leitor.metadata()
        quadros = {zxy_to_tileid(*zxy): conteudo for zxy, conteudo in all_tiles(fonte)}
        for posicao in sorted(quadros):
            novas = b"".join(junto(3, c) for n, bruta, _ in campos(gzip.decompress(quadros[posicao])) if n == 3 and (c := camada(bruta)))
            escritor.write_tile(posicao, gzip.compress(novas, 9, mtime=0))
        escritor.finalize({k: v for k, v in cabeca.items() if k in ("tile_type", "tile_compression", "min_zoom", "max_zoom", "min_lon_e7", "min_lat_e7", "max_lon_e7", "max_lat_e7", "center_zoom", "center_lon_e7", "center_lat_e7")}, {
            "name": "Mapa-múndi do Bornal", "attribution": "© OpenStreetMap, Natural Earth", "version": dados.get("version", ""),
            "vector_layers": [{"id": c["id"], "fields": {}, "minzoom": c.get("minzoom", 0), "maxzoom": cabeca["max_zoom"]} for c in dados["vector_layers"] if c["id"] in CAMADAS],
        })


if __name__ == "__main__":
    principal(*sys.argv[1:])
