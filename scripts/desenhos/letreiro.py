#!/usr/bin/env python3
"""Desenha, com a letra de cartaz do app, a palavra do botão do widget: o Android não deixa um widget usar letra própria.

Uso: pip install fonttools && python3 scripts/desenhos/letreiro.py
"""
import pathlib

from fontTools.misc.transform import Transform
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

RECURSOS = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res"
AVISO = "<!-- Feito por scripts/desenhos/letreiro.py: mude o desenho lá. -->"
#: Altura das maiúsculas, em dp. Quem usa a figura pode esticá-la.
ALTA = 20.0


def desenhar(palavra: str) -> tuple[float, float, str]:
    fonte = TTFont(RECURSOS / "font/cartaz.ttf"); letras = fonte.getGlyphSet(); mapa = fonte.getBestCmap()
    escala = ALTA / fonte["OS/2"].sCapHeight
    nomes = [mapa[ord(letra)] for letra in palavra]
    # As letras redondas passam um pouco da linha: a figura cresce o bastante para não cortá-las.
    limites = BoundsPen(letras); x = 0.0
    for nome in nomes:
        letras[nome].draw(TransformPen(limites, Transform(1, 0, 0, 1, x, 0))); x += letras[nome].width
    esquerda, baixo, direita, alto = limites.bounds
    traco = SVGPathPen(letras, ntos=lambda n: f"{n:.2f}".rstrip("0").rstrip(".")); x = 0.0
    for nome in nomes:
        letras[nome].draw(TransformPen(traco, Transform(escala, 0, 0, -escala, (x - esquerda) * escala, alto * escala))); x += letras[nome].width
    return (direita - esquerda) * escala, (alto - baixo) * escala, traco.getCommands()


largura, altura, dados = desenhar("SOCORRO")
(RECURSOS / "drawable/letreiro_socorro.xml").write_text("\n".join([
    '<?xml version="1.0" encoding="utf-8"?>', AVISO,
    '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools"',
    f'    android:width="{largura:.1f}dp" android:height="{altura:.1f}dp" android:viewportWidth="{largura:.2f}" android:viewportHeight="{altura:.2f}" tools:ignore="VectorPath">',
    f'    <path android:fillColor="#FFFFFFFF" android:pathData="{dados}" />', "</vector>", ""]), encoding="utf-8")
