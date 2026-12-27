#!/usr/bin/env python3
"""Gera as gravuras do app em app/src/main/res/drawable, a partir de cena.py, temas.py, passos.py, campo.py e nos.py.

Uso: pip install shapely fonttools && python3 scripts/desenhos/gerar.py
"""
import pathlib

from shapely.geometry import Polygon

import cena
import campo
import nos
import passos
import temas

DESTINO = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/drawable"
AVISO = "<!-- Feito por scripts/desenhos/gerar.py: mude o desenho lá. -->"


def caminho(forma) -> str:
    """O contorno e os cortes de cada pedaço, só com linhas retas. Lasca pequena demais para se ver fica de fora."""
    partes = [forma] if isinstance(forma, Polygon) else [g for g in forma.geoms if isinstance(g, Polygon)]
    dados = []
    for parte in (p for p in partes if p.area > 0.35):
        for anel in [parte.exterior, *(i for i in parte.interiors if Polygon(i).area > 0.25)]:
            pontos = list(anel.simplify(0.12).coords)[:-1]
            dados.append("M" + "L".join(f"{x:.1f},{y:.1f}".replace(".0", "") for x, y in pontos) + "z")
    return "".join(dados)


def icones() -> None:
    """O ícone do app (em cores e em uma cor só), o da primeira aba e o dos avisos."""
    couro, flor = temas.bornal_simples()
    # Área segura do ícone do Android: círculo de 66 no meio de 108.
    grupo = '    <group android:translateX="25.2" android:translateY="23.6" android:scaleX="0.6" android:scaleY="0.6">\n{}\n    </group>'
    traco = '        <path android:fillColor="{}" android:fillType="evenOdd" android:pathData="{}" />'
    abre = '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools"\n    android:width="{0}dp" android:height="{0}dp" android:viewportWidth="{1}" android:viewportHeight="{1}" tools:ignore="VectorPath">'
    def salvar(nome: str, lado: int, grade: int, corpo: str) -> None:
        (DESTINO / f"{nome}.xml").write_text("\n".join(['<?xml version="1.0" encoding="utf-8"?>', AVISO, abre.format(lado, grade), corpo, "</vector>", ""]), encoding="utf-8")
    salvar("ic_bornal_frente", 108, 108, grupo.format("\n".join([traco.format("#E9B765", caminho(couro)), traco.format("#F3E2B8", caminho(flor))])))
    salvar("ic_bornal_mono", 108, 108, grupo.format(traco.format("#FFFFFF", caminho(couro) + caminho(flor))))
    for nome in ("ic_kit", "ic_aviso"):
        salvar(nome, 24, 96, traco.format("#FFFFFF", caminho(temas.aba_kit()))[4:])


def gravar(nome: str, largura: float, altura: float, camadas: list[tuple[str, float]]) -> None:
    linhas = [f'    <path android:fillColor="#FFFFFFFF"{"" if forca == 1 else f' android:fillAlpha="{forca}"'} android:fillType="evenOdd" android:pathData="{dados}" />' for dados, forca in camadas]
    texto = "\n".join([
        '<?xml version="1.0" encoding="utf-8"?>', AVISO,
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools"',
        f'    android:width="{largura:g}dp" android:height="{altura:g}dp" android:viewportWidth="{largura:g}" android:viewportHeight="{altura:g}" tools:ignore="VectorPath,VectorRaster">',
        *linhas, "</vector>", ""])
    (DESTINO / f"{nome}.xml").write_text(texto, encoding="utf-8")
    print(nome, len(texto))


if __name__ == "__main__":
    for nome, forma in cena.montar().items():
        gravar(f"cena_{nome}", cena.L, cena.A, [(caminho(forma), 1)])
    icones()
    for nome, desenho in temas.DESENHOS.items():
        tinta, realce = desenho()
        gravar(f"gravura_{nome}", 96, 96, [(caminho(tinta), 1), (caminho(realce), 0.7)])
    for nome, desenho in (passos.DESENHOS | campo.DESENHOS | nos.DESENHOS).items():
        tinta, realce = desenho()
        gravar(f"figura_{nome}", passos.LARGURA, passos.ALTURA, [(caminho(realce), 0.61), (caminho(tinta), 1)])
