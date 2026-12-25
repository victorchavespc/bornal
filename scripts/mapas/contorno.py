#!/usr/bin/env python3
"""Contorno do estado, com uma folga além da divisa, para recortar o mapa de ruas.

Uso: contorno.py malha-do-ibge.json saida.geojson
O retângulo do estado traria junto boa parte dos vizinhos: pelo contorno, o mapa da Bahia cai para dois terços.
"""
import json
import sys

from shapely.geometry import mapping, shape
from shapely.ops import unary_union

# 0,1 grau são uns 11 km.
FOLGA = 0.1


def principal(malha, saida):
    estado = unary_union([shape(f["geometry"]).buffer(0) for f in json.load(open(malha, encoding="utf-8"))["features"]])
    recorte = estado.simplify(0.02).buffer(FOLGA, quad_segs=2).simplify(0.02)
    if recorte.is_empty or not recorte.is_valid:
        sys.exit("Contorno do estado inválido")
    json.dump({"type": "FeatureCollection", "features": [{"type": "Feature", "properties": {}, "geometry": mapping(recorte)}]}, open(saida, "w"))
    print("Contorno:", ", ".join(f"{v:.1f}" for v in recorte.bounds))


if __name__ == "__main__":
    principal(*sys.argv[1:])
