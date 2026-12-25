#!/usr/bin/env python3
"""Gera as letras do app (app/src/main/res/font) a partir das famílias originais, com só os sinais usados em português e vizinhos.

Uso: pip install fonttools && python3 scripts/letras/gerar.py
As duas famílias são livres (SIL Open Font License 1.1); as licenças vão no APK, em assets/licencas.
"""
import hashlib
import io
import pathlib
import urllib.request

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import GlyphCoordinates
from fontTools.varLib import instancer

DESTINO = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/font"
ORIGEM = "https://raw.githubusercontent.com/google/fonts/main/ofl/"
BRICOLAGE = ("bricolagegrotesque/BricolageGrotesque%5Bopsz%2Cwdth%2Cwght%5D.ttf", "413e7357809ddd12fd80a96a8a396de0e401638d4acd3cb3e37532f0472ac682")
ATKINSON = ("atkinsonhyperlegiblenext/AtkinsonHyperlegibleNext%5Bwght%5D.ttf", "5a455d1cfa099b601ab70751bb9673e8fe1854dc4500c80e1a220d0d75e31745")

# Latim com todos os acentos da Europa e das Américas, pontuação, setas e contas. O resto (grego, árabe, japonês) vem do próprio Android.
SINAIS = [*range(0x20, 0x7F), *range(0xA0, 0x180), 0x18F, 0x1A0, 0x1A1, 0x1AF, 0x1B0, *range(0x1E00, 0x1F00), *range(0x2010, 0x2040), *range(0x2070, 0x20A0), 0x20AC,
          *range(0x2150, 0x2160), *range(0x2190, 0x2194), 0x2212, 0x2248, 0x2260, 0x2264, 0x2265]


def baixar(caminho: str, sha256: str) -> TTFont:
    dados = urllib.request.urlopen(ORIGEM + caminho, timeout=60).read()
    if hashlib.sha256(dados).hexdigest() != sha256:
        raise SystemExit(f"{caminho}: o arquivo mudou na origem; confira a licença e o desenho antes de trocar o SHA-256")
    return TTFont(io.BytesIO(dados), recalcTimestamp=False)


def zero_sem_corte(letra: TTFont) -> None:
    """O zero cortado da Atkinson se confunde com o 8 em letra pequena, e aqui há telefone de emergência. O miolo é refeito inteiro, a partir do quarto de baixo e da esquerda, que o corte não toca."""
    contorno, tabela = letra["glyf"]["zero"], letra["glyf"]
    pontos, fins, _ = contorno.getCoordinates(tabela)
    pontos = [(int(x), int(y)) for x, y in pontos]
    if fins != [15, 26, 38]:
        raise SystemExit("o desenho do zero mudou na origem; confira antes de refazer o miolo")
    cx, cy = pontos[0][0], pontos[4][1]
    # Do ponto mais à esquerda ao mais baixo: (posição, índice no desenho original).
    quarto = [pontos.index(p) for p in ((151, 335), (151, 248), (188, 126), (265, 62), (324, 62))]

    def girar(de, centro):
        """Os quatro quartos por espelho, no sentido contrário ao de fora."""
        x0, y0 = centro
        esquerda, baixo = de, de[::-1]
        direita_baixo = [(2 * x0 - x, y) for x, y in baixo]
        direita_alto = [(2 * x0 - x, 2 * y0 - y) for x, y in esquerda]
        esquerda_alto = [(x, 2 * y0 - y) for x, y in baixo]
        return direita_baixo[:-1] + direita_alto[:-1] + esquerda_alto[:-1] + esquerda[:-1]

    miolo = girar([pontos[i] for i in quarto], (cx, cy))
    fora = pontos[:16]
    novo = type(contorno)()
    novo.numberOfContours = 2
    novo.endPtsOfContours = [15, 31]
    novo.coordinates = GlyphCoordinates(fora + miolo)
    novo.flags = bytearray([1 if i % 4 == 0 else 0 for i in range(32)])
    novo.program = contorno.program
    novo.recalcBounds(tabela)
    for variacao in letra["gvar"].variations["zero"]:
        d = variacao.coordinates
        if any(x is None for x in d):
            raise SystemExit("a variação do zero mudou na origem; confira antes de refazer o miolo")
        centro = (d[0][0], d[4][1])
        variacao.coordinates = d[:16] + girar([d[i] for i in quarto], centro) + d[-4:]
    tabela["zero"] = novo


def gravar(letra: TTFont, eixos: dict, nome: str, mudar=None) -> None:
    opcoes = Options()
    opcoes.hinting = False
    opcoes.notdef_outline = True
    opcoes.name_IDs = ["*"]
    opcoes.layout_features = ["kern", "mark", "mkmk", "ccmp", "locl", "tnum", "case", "ordn", "sups", "frac", "numr", "dnom"]
    corte = Subsetter(opcoes)
    corte.populate(unicodes=SINAIS)
    corte.subset(letra)
    pronta = instancer.instantiateVariableFont(letra, eixos)
    if mudar:
        mudar(pronta)
    pronta.save(DESTINO / nome)
    print(nome, (DESTINO / nome).stat().st_size, "bytes")


DESTINO.mkdir(parents=True, exist_ok=True)
gravar(baixar(*BRICOLAGE), {"opsz": 72, "wdth": 84, "wght": 800}, "cartaz.ttf")
gravar(baixar(*BRICOLAGE), {"opsz": 24, "wdth": 88, "wght": 700}, "titulo.ttf")
gravar(baixar(*ATKINSON), {"wght": (400, 400, 700)}, "texto.ttf", zero_sem_corte)
