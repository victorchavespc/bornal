#!/usr/bin/env python3
"""Imagem de satélite de uma cidade, do CBERS-4A/WPM (INPE, CC BY 4.0), em PMTiles.

Uso: satelite.py cidade.json saida.pmtiles
cidade.json: {"nome", "caixa": [oeste, sul, leste, norte], "cenas": [{"id", "caixa"?}]}; a cena de baixo é a primeira.
"""
import io
import json
import math
import os
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor

os.environ.update(GDAL_DISABLE_READDIR_ON_OPEN="EMPTY_DIR", CPL_VSIL_CURL_ALLOWED_EXTENSIONS=".tif", GDAL_HTTP_MAX_RETRY="6", GDAL_HTTP_RETRY_DELAY="3", GDAL_HTTP_TIMEOUT="60")
import numpy as np
import rasterio
import rasterio.errors
from PIL import Image
from pmtiles.tile import Compression, TileType, zxy_to_tileid
from pmtiles.writer import Writer
from rasterio.enums import Resampling
from rasterio.transform import from_bounds
from rasterio.vrt import WarpedVRT
from rasterio.warp import transform_bounds

CATALOGO = "https://data.inpe.br/bdc/stac/v1/collections/CB4A-WPM-PCA-FUSED-1/items/"
LADO, MENOR, MAIOR = 512, 9, 15  # No zoom 15, um ponto de um quadro de 512 mede 2,3 m: a resolução da imagem.
MUNDO = 20037508.342789244
PEDACO = 1024


def endereco(cena):
    for vez in range(5):
        try:
            with urllib.request.urlopen(CATALOGO + cena, timeout=60) as resposta:
                return json.load(resposta)["assets"]["tci"]["href"]
        except OSError:
            if vez == 4:
                raise
            time.sleep(5 * (vez + 1))


def ler(cena, caixa_m, pontos, escala):
    """A cena já na projeção do mapa, com o contraste aberto: a original usa só a parte escura da escala."""
    altura, largura = pontos
    link = endereco(cena)
    dados = np.zeros((3, altura, largura), np.uint8)

    def pedaco(canto):
        """O INPE entrega aos poucos: muitos pedaços ao mesmo tempo levam um décimo do tempo."""
        lin, col = canto
        a, l = min(PEDACO, altura - lin), min(PEDACO, largura - col)
        janela = (caixa_m[0] + col * escala, caixa_m[3] - (lin + a) * escala, caixa_m[0] + (col + l) * escala, caixa_m[3] - lin * escala)
        grade = {"crs": "EPSG:3857", "transform": from_bounds(*janela, l, a), "width": l, "height": a}
        for vez in range(5):
            try:
                with rasterio.open("/vsicurl/" + link) as origem, WarpedVRT(origem, resampling=Resampling.bilinear, **grade) as mapa:
                    dados[:, lin:lin + a, col:col + l] = mapa.read([1, 2, 3])
                return
            except rasterio.errors.RasterioError:
                if vez == 4:
                    raise
                time.sleep(5 * (vez + 1))

    with ThreadPoolExecutor(12) as varios:
        list(varios.map(pedaco, [(lin, col) for lin in range(0, altura, PEDACO) for col in range(0, largura, PEDACO)]))
    vale = dados.min(axis=0) > 0
    amostra, boa = dados[:, ::8, ::8], vale[::8, ::8]
    # Nuvem não pode decidir a claridade da cidade, nem o mar.
    terra = boa & (amostra.max(axis=0) < 200) & (amostra[0] >= amostra[2] * 0.95)
    limites = [(np.percentile(a[boa], 0.5), np.percentile(a[terra], 99.7)) for a in amostra]
    for faixa, (baixo, alto) in zip(dados, limites):
        # Uma tabela de 256 valores faz a conta sem abrir a imagem inteira em números grandes.
        tabela = (np.clip((np.arange(256) - baixo) / max(alto - baixo, 1), 0, 1) ** 0.7 * 250 + 5).astype(np.uint8)
        tabela[0] = 0
        np.take(tabela, faixa, out=faixa)
        faixa[~vale] = 0
    return dados, vale


def principal(cidade, saida):
    c = json.load(open(cidade, encoding="utf-8"))
    escala = 2 * MUNDO / (LADO << MAIOR)
    oeste, sul, leste, norte = transform_bounds("EPSG:4326", "EPSG:3857", *c["caixa"])
    # Alinha aos quadros do maior zoom, para cada um sair inteiro.
    quadro = escala * LADO
    x0, x1 = math.floor((oeste + MUNDO) / quadro), math.ceil((leste + MUNDO) / quadro)
    y0, y1 = math.floor((MUNDO - norte) / quadro), math.ceil((MUNDO - sul) / quadro)
    caixa_m = (x0 * quadro - MUNDO, MUNDO - y1 * quadro, x1 * quadro - MUNDO, MUNDO - y0 * quadro)
    altura, largura = (y1 - y0) * LADO, (x1 - x0) * LADO
    final = np.zeros((altura, largura, 3), np.uint8)
    for cena in c["cenas"]:
        dados, vale = ler(cena["id"], caixa_m, (altura, largura), escala)
        em_x, em_y = np.ones(largura, np.float32), np.ones(altura, np.float32)
        if "caixa" in cena:
            o, s, l, n = transform_bounds("EPSG:4326", "EPSG:3857", *cena["caixa"])
            colunas = caixa_m[0] + (np.arange(largura) + 0.5) * escala
            linhas = caixa_m[3] - (np.arange(altura) + 0.5) * escala
            # Emenda suave de 300 m, para não aparecer um corte.
            em_x = np.clip(np.minimum(colunas - o, l - colunas) / 300, 0, 1).astype(np.float32)
            em_y = np.clip(np.minimum(linhas - s, n - linhas) / 300, 0, 1).astype(np.float32)
        for de in range(0, altura, LADO):
            faixa = slice(de, de + LADO)
            peso = (em_y[faixa, None] * em_x[None, :] * vale[faixa])[:, :, None]
            final[faixa] = final[faixa] * (1 - peso) + dados[:, faixa].transpose(1, 2, 0) * peso
        print(f"{c['nome']}: {cena['id']} em {vale.mean():.0%} da área", flush=True)
        del dados, vale
    imagem = Image.fromarray(final)
    del final
    with open(saida, "wb") as arquivo:
        escritor = Writer(arquivo)
        quadros = {}
        for zoom in range(MAIOR, MENOR - 1, -1):
            for x in range(imagem.width // LADO):
                for y in range(imagem.height // LADO):
                    parte = imagem.crop((x * LADO, y * LADO, (x + 1) * LADO, (y + 1) * LADO))
                    if parte.getbbox() is not None:
                        memoria = io.BytesIO()
                        parte.save(memoria, "WEBP", quality=72, method=5)
                        quadros[zxy_to_tileid(zoom, x0 + x, y0 + y)] = memoria.getvalue()
            # O zoom de cima tem metade do tamanho e começa sempre num quadro par.
            nova = Image.new("RGB", (LADO * 2 * ((x0 + imagem.width // LADO - 1) // 2 - x0 // 2 + 1), LADO * 2 * ((y0 + imagem.height // LADO - 1) // 2 - y0 // 2 + 1)))
            nova.paste(imagem, (x0 % 2 * LADO, y0 % 2 * LADO))
            imagem = nova.resize((nova.width // 2, nova.height // 2), Image.Resampling.BOX)
            x0, y0 = x0 // 2, y0 // 2
        for numero in sorted(quadros):
            escritor.write_tile(numero, quadros[numero])
        o, s, l, n = (int(v * 1e7) for v in c["caixa"])
        escritor.finalize({
            "tile_type": TileType.WEBP, "tile_compression": Compression.NONE, "min_zoom": MENOR, "max_zoom": MAIOR, "min_lon_e7": o, "min_lat_e7": s, "max_lon_e7": l, "max_lat_e7": n,
            "center_zoom": 13, "center_lon_e7": (o + l) // 2, "center_lat_e7": (s + n) // 2,
        }, {"name": c["nome"], "attribution": "CBERS-4A/WPM, INPE, CC BY 4.0", "cenas": ", ".join(x["id"] for x in c["cenas"])})
    print(f"{c['nome']}: {len(quadros)} quadros, {os.path.getsize(saida) / 1e6:.1f} MB")


if __name__ == "__main__":
    principal(*sys.argv[1:])
