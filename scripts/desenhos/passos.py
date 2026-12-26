"""As gravuras dos passos de SOCORRO: 168 x 100. Quem ajuda vai na tinta cheia; quem é socorrido, no tom mais claro.

Cada uma segue o texto e a fonte do passo que ilustra. Mudou o passo, confira a gravura.
"""
import pathlib

from cena import corte, faca
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.ttLib import TTFont
from shapely import affinity
from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union as une
from temas import curva, fita

LARGURA, ALTURA = 168, 100
ROSTO = [(0.2, -1.05), (0.62, -0.84), (0.84, -0.42), (0.80, -0.20), (1.20, 0.20), (0.90, 0.32), (1.00, 0.46), (0.88, 0.54), (0.96, 0.68), (0.80, 0.76), (0.86, 1.00), (0.52, 1.14), (0.02, 0.90), (-0.40, 0.95), (-0.9, 0.3), (-0.9, -0.5)]
FIOS = [(0.70, -0.98), (0.48, -0.52), (0.10, -0.46), (0.02, 0.10), (-0.20, 0.16), (-0.26, 0.52), (-0.66, 0.86), (-1.06, 0.34), (-1.16, -0.38), (-0.80, -1.00), (-0.12, -1.26), (0.42, -1.20)]
FONTE = TTFont(pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/font/cartaz.ttf")


# As peças de que as cenas são feitas.

def parte(pontos, larguras, n=60): return fita(curva(pontos, n), larguras)
def mancha(pontos, n=100): return Polygon(curva([*pontos, pontos[0]], n)).buffer(0)
def bola(x, y, a, b=None): return affinity.scale(Point(x, y).buffer(1), a, b or a)
def talhar(forma, cortes, passo=4.8, erro=0.27): return faca(forma, passo, erro).difference(une(cortes))


def dobrado(pontos, larguras):
    """Braço ou perna com a dobra marcada: trechos retos entre as juntas."""
    ps = []
    for (x0, y0), (x1, y1) in zip(pontos, pontos[1:]):
        ps += [(x0 + (x1 - x0) * k / 12, y0 + (y1 - y0) * k / 12) for k in range(12)]
    return fita(ps + [pontos[-1]], larguras)


def separar(frente, atras, vao=1.7):
    """O que está atrás recua um pouco em volta do que está na frente, como dois cortes na mesma madeira."""
    return atras.difference(frente.buffer(vao))


def cabeca(x, y, r, a=0.0, lado=1, dormindo=False):
    """De perfil, virada para a direita, ou para a esquerda com [lado]=-1. [a], em graus, baixa o queixo. Devolve o rosto e o cabelo."""
    def por(pontos):
        f = affinity.rotate(affinity.scale(Polygon(pontos).buffer(0), r, r, origin=(0, 0)), a, origin=(0, 0))
        return affinity.translate(affinity.scale(f, lado, 1, origin=(0, 0)), x, y)
    fios = por(FIOS)
    olho = por([(0.34, -0.10), (0.70, -0.16), (0.70, -0.04), (0.34, 0.0)] if dormindo else [(0.40, -0.16), (0.70, -0.24), (0.68, -0.08)])
    return por(ROSTO).difference(une([fios.buffer(r * 0.09), olho])), fios


def seta(x, y, a, c=20, g=4.8):
    """Seta de comprimento [c] que acaba em x, y e aponta para o ângulo [a], em graus; 90 é para baixo."""
    f = une([box(-c, -g / 2, -g * 1.5, g / 2), Polygon([(-g * 1.75, -g * 1.4), (-g * 1.75, g * 1.4), (0, 0)])])
    return affinity.translate(affinity.rotate(f, a, origin=(0, 0)), x, y)


def chao(x0, x1, y):
    n = max(2, int((x1 - x0) / 48)); passo = (x1 - x0) / n
    return faca(box(x0, y, x1, y + 3.2), 9, 0.3).difference(une([corte(x0 + passo * (i + 0.2), y + 1.6, x0 + passo * (i + 0.8), y + 1.5, 1.0) for i in range(n)]))


def escrito(texto, x, y, tamanho):
    """Medida escrita com a letra de cartaz do app, centrada em x e com a linha de base em y. Só números e unidades: valem em qualquer idioma."""
    mapa, letras, k = FONTE.getBestCmap(), FONTE.getGlyphSet(), tamanho / FONTE["head"].unitsPerEm
    formas, andou = [], 0.0
    for letra in texto:
        caneta = DecomposingRecordingPen(letras); letras[mapa[ord(letra)]].draw(caneta)
        forma, anel = Polygon(), []
        for ordem, args in caneta.value:
            if ordem == "moveTo": anel = [args[0]]
            elif ordem == "lineTo": anel.append(args[0])
            elif ordem == "qCurveTo":
                for i, c in enumerate(args[:-1]):
                    fim = args[-1] if i == len(args) - 2 else ((c[0] + args[i + 1][0]) / 2, (c[1] + args[i + 1][1]) / 2); de = anel[-1]
                    anel += [tuple((1 - t) ** 2 * de[j] + 2 * t * (1 - t) * c[j] + t * t * fim[j] for j in (0, 1)) for t in (0.25, 0.5, 0.75, 1)]
            elif ordem == "curveTo":
                (c1, c2, fim), de = args, anel[-1]
                anel += [tuple((1 - t) ** 3 * de[j] + 3 * t * (1 - t) ** 2 * c1[j] + 3 * t * t * (1 - t) * c2[j] + t ** 3 * fim[j] for j in (0, 1)) for t in (0.2, 0.4, 0.6, 0.8, 1)]
            elif len(anel) > 2:
                # Traço que gira como o primeiro soma; o que gira ao contrário é furo.
                pedaco, gira = Polygon(anel), Polygon(anel).exterior.is_ccw
                if forma.is_empty: volta = gira
                forma = forma.union(pedaco.buffer(0)) if gira == volta else forma.difference(pedaco.buffer(0))
        formas.append(affinity.translate(affinity.scale(forma, k, -k, origin=(0, 0)), andou, 0)); andou += letras[mapa[ord(letra)]].width * k
    return affinity.translate(une(formas), x - andou / 2, y)


def de_costas(pernas=None):
    """Quem está deitado de costas, cabeça à esquerda. Devolve o corpo com o braço de cá, o rosto e o cabelo."""
    rosto, cabelo = cabeca(19, 80, 9, -90, dormindo=True)
    baixo = pernas or une([parte([(88, 84.5), (112, 85.5), (134, 86), (149, 86.5)], [16, 13, 10.5, 9]), parte([(149, 87), (152.5, 82), (154, 73)], [9, 7.5, 5], 20)])
    cortes = [corte(93, 77.0, 94, 92.6, 1.6)] + ([] if pernas else [corte(146, 79, 143, 92, 1.4), corte(100, 87, 134, 88.5, 1.6)])
    corpo = une([parte([(26, 82.6), (34, 82)], [8.6, 10], 10), parte([(31, 82.5), (40, 81), (56, 80.5), (74, 83.5), (88, 84.5)], [11, 17.5, 20, 17, 16]), baixo])
    corpo = talhar(corpo, cortes).difference(rosto.buffer(0.7))
    braco = faca(parte([(41, 83), (56, 88), (72, 88.5), (82, 90)], [8.5, 7, 5.4, 4.6], 40), 4, 0.2)
    return une([separar(braco, corpo, 1.3), braco]), rosto, cabelo


# As cenas. Cada uma devolve a tinta cheia e o tom mais claro.

def rcp(baixa=0.0, tamanho=1.0):
    """De joelhos ao lado do peito, ombros em cima das mãos, braços esticados. [baixa] inclina mais quem ajuda, para alcançar um corpo menor."""
    d = baixa
    deitado = [affinity.scale(f, tamanho, tamanho, origin=(51, 94.6)) for f in de_costas()]
    corpo, r1, c1 = deitado
    r2, c2 = cabeca(43, 21 + d, 9.2, 38, -1)
    pescoco = parte([(56, 34 + d), (48, 26 + d)], [10, 8.4], 10)
    veste = une([parte([(55, 33 + d), (69, 36 + d), (84, 46 + d * 0.6), (92, 59)], [15, 21, 21, 20]), parte([(92, 60), (88, 74), (81, 86)], [21, 17, 13]), parte([(80, 88.2), (97, 88.6), (111, 89)], [11.5, 10, 7.5]),
                 parte([(110, 89), (117, 85.5), (121, 89)], [7.5, 7, 4], 16), parte([(56, 33 + d), (54.4, 47 + d)], [12.5, 11], 20)])
    veste = talhar(veste, [corte(66, 31.5 + d, 86, 44 + d * 0.6, 1.6), corte(66, 38.5 + d, 83, 51 + d * 0.6, 1.6), corte(94, 66, 86, 82, 1.7), corte(98.5, 60, 93, 76, 1.3), corte(86, 88.6, 104, 89, 1.3), corte(56.5, 35 + d, 55, 45 + d, 1.3),
                           corte(107.5, 82, 106, 95, 1.3), corte(75, 60, 101, 52, 1.7)])
    braco = faca(parte([(54.4, 47 + d), (52.4, 66 + d)], [7.6, 6.2], 30), 4, 0.2).difference(corte(48, 48.2 + d, 61, 48.8 + d, 1.3))
    maos = affinity.translate(Polygon([(43.5, 71.5), (47, 67.4), (55, 65), (59.5, 68), (60, 71.8)]).buffer(0.8).difference(corte(45.5, 71, 59, 69.2, 1.1)), 0, d)
    frente = une([veste, braco, maos])
    return une([frente, c2, seta(66.5, 68.5 + d, 90, 17.5), chao(5, 163, 94.6)]), une([separar(une([frente, r2, c2]), une([corpo, r1, c1])), r2, separar(une([veste, r2, c2]), pescoco, 0.9)])


def rcp_crianca(): return rcp(6.2, 0.74)


def rcp_maos():
    """O lugar e o jeito: o alvo no meio do peito, entre os mamilos, e uma mão por cima da outra, com os dedos cruzados."""
    x = 43
    rosto = faca(une([bola(x, 3, 13, 16), *[bola(x + s * 13.4, 3, 2.4, 4) for s in (-1, 1)]]), 3.8, 0.15).difference(corte(x - 4.6, 11.4, x + 4.6, 11.4, 1.6))
    tronco = mancha([(x - 7, 21), (x - 21, 27), (x - 31, 34), (x - 33, 56), (x - 28, 80), (x - 27, 112), (x + 27, 112), (x + 28, 80), (x + 33, 56), (x + 31, 34), (x + 21, 27), (x + 7, 21)], 160)
    alvo = une([Point(x, 52).buffer(9.4, 24).difference(Point(x, 52).buffer(6.6, 24)), Point(x, 52).buffer(3.2, 16)])
    corpo = talhar(tronco, [bola(x - 17.5, 52, 2.1), bola(x + 17.5, 52, 2.1), corte(x - 23, 31.4, x - 4, 34, 1.5), corte(x + 4, 34, x + 23, 31.4, 1.5), parte([(x - 18, 95), (x - 7, 81), (x, 77), (x + 7, 81), (x + 18, 95)], [0.6, 1.7, 1.9, 1.7, 0.6], 60)], 6, 0.3)
    bracos = [faca(parte([(x + s * 33, 40), (x + s * 40, 64), (x + s * 40, 108)], [15, 12, 11]), 5, 0.25) for s in (-1, 1)]
    corpo = une([*(separar(corpo, b, 1.4) for b in bracos), corpo])
    debaixo = talhar(une([parte([(204, 28), (170, 41), (150, 49)], [23, 19, 17]), mancha([(153, 40), (137, 41), (122, 45), (104, 48), (91, 47.6), (91, 51.4), (103, 53.4), (92, 55), (93, 58.6), (106, 59), (122, 60), (139, 62), (153, 57)], 150)]), [corte(158, 36, 163, 53, 1.7)], 4.4, 0.22)
    decima = talhar(une([parte([(204, 86), (172, 72), (149, 62)], [23, 19, 17]), mancha([(154, 53), (140, 49.6), (126, 49), (111, 43), (100, 41.6), (99.6, 45.4), (110, 49), (99, 50.6), (99.4, 54.6), (111, 56), (101.6, 61), (103.4, 64.8), (117, 63.6), (131, 68), (144, 70), (152, 67)], 160)]),
                     [corte(158, 77, 164, 59, 1.7), corte(113, 47.4, 131, 52.6, 1.2), corte(114, 53, 130, 56, 1.2), corte(116, 59.4, 131, 60.4, 1.2)], 4.4, 0.22)
    maos = une([decima, separar(decima, debaixo, 1.3)])
    vai = une([parte([(118, 32), (100, 21), (78, 24), (60, 38)], [2.8, 3.8, 4.0, 3.6]), affinity.translate(affinity.rotate(Polygon([(0, 0), (-10.4, -6.6), (-8.6, 0), (-10.4, 6.6)]), 128, origin=(0, 0)), 53.6, 45.6)])
    tinta = une([maos, alvo, vai])
    return tinta, une([separar(tinta, corpo, 1.5), rosto.difference(corpo.buffer(1.3))])


def rcp_bebe():
    """De cima: o bebê de costas, as mãos em volta do peito e os dois polegares no meio dele, logo abaixo da linha dos mamilos."""
    x = 84
    olhos = [parte([(x + s * 9.4, 19.8), (x + s * 6.2, 21.8), (x + s * 3, 19.8)], [0.6, 1.8, 0.6], 16) for s in (-1, 1)]
    rosto = faca(une([bola(x, 19, 13.6, 14.6), *[bola(x + s * 14.0, 21, 2.6, 3.8) for s in (-1, 1)]]), 3.6, 0.15)
    rosto = rosto.difference(une([*olhos, corte(x - 3.2, 28.6, x + 3.2, 28.6, 1.7), corte(x - 1.5, 24.8, x + 1.5, 24.8, 1.1), parte([(x - 3.4, 5.6), (x + 2.6, 7.6), (x + 1.2, 11.2), (x - 1.8, 9.8)], [0.8, 1.7, 1.5, 0.7], 30)]))
    tronco = mancha([(x - 9, 33), (x - 17, 38), (x - 16.5, 52), (x - 15, 68), (x - 15.5, 78), (x, 82), (x + 15.5, 78), (x + 15, 68), (x + 16.5, 52), (x + 17, 38), (x + 9, 33)], 110)
    membros = [f for s in (-1, 1) for f in (parte([(x + s * 15, 41), (x + s * 29, 41), (x + s * 37, 31), (x + s * 38, 24)], [11, 9.5, 8, 7.5]), bola(x + s * 38.6, 20, 4.6), parte([(x + s * 9, 76), (x + s * 21, 82), (x + s * 22, 92), (x + s * 16, 99)], [14, 12, 9.5, 8]))]
    corpo = talhar(une([tronco, *membros]), [parte([(x - 15.4, 67), (x, 71.4), (x + 15.4, 67)], [1.5, 1.7, 1.5], 24), corte(x - 9.6, 82, x - 14.6, 74, 1.6), corte(x + 9.6, 82, x + 14.6, 74, 1.6),
                                             *[bola(x + s * 8.4, 47.4, 1.35) for s in (-1, 1)], *[corte(x + s * 33.4, 27.5, x + s * 41, 28.4, 1.2) for s in (-1, 1)]], 4.5, 0.25)
    def mao(s):
        return talhar(une([parte([(x + s * 62, 106), (x + s * 44, 84), (x + s * 30, 68)], [19, 15.5, 15]), parte([(x + s * 33, 73), (x + s * 26, 62), (x + s * 21.5, 49)], [16, 16.5, 12]), parte([(x + s * 26, 65), (x + s * 14, 60.5), (x + s * 3.3, 53.6)], [10.5, 8.0, 6.0])]),
                      [corte(x + s * 52, 82, x + s * 37, 97, 1.8), corte(x + s * 32, 57, x + s * 24.6, 60, 1.3), corte(x + s * 30, 52.4, x + s * 22.6, 54.6, 1.3), corte(x + s * 6.8, 53.0, x + s * 3.4, 56.4, 1.0)], 4, 0.2)
    esquerda = mao(-1); maos = une([esquerda, mao(1).difference(esquerda.buffer(0.9))])
    return maos, une([separar(maos, corpo, 1.6), rosto.difference(corpo.buffer(1.4))])


def cabeca_para_tras():
    """Uma mão na testa, dois dedos debaixo do osso do queixo: a cabeça inclina e o ar passa."""
    r1, c1 = cabeca(62, 60, 25, -112, dormindo=True)
    corpo = une([parte([(74, 72), (92, 74)], [24, 26], 12), parte([(90, 75), (112, 71), (140, 70), (176, 71)], [26, 38, 43, 43])])
    corpo = talhar(corpo, [corte(108, 58, 150, 56, 1.8), corte(100, 86, 140, 90, 1.6), parte([(100, 54), (96, 70), (100, 92)], [1.6, 2.0, 1.6], 20)], 6, 0.3).difference(r1.buffer(1.2))
    testa = talhar(une([parte([(-8, 6), (14, 20), (32, 31)], [17, 14, 13]), parte([(29, 28), (42, 33), (56, 32)], [14, 11, 6])]), [corte(38, 33.6, 53, 33.2, 1.1), corte(4, 12, 24, 26, 1.5)], 4.4, 0.22)
    queixo = talhar(une([parte([(150, -8), (128, 12), (112, 25)], [17, 14, 12.6]), parte([(114, 23), (101, 29), (89, 38.6)], [12, 8, 5.6])]), [corte(107, 26, 93, 36.4, 1.1), corte(142, 0, 122, 19, 1.5)], 4.4, 0.22)
    maos = une([testa, queixo])
    return une([maos, seta(26, 56, 100, 19, 5), seta(80, 7, 266, 19, 5), chao(4, 164, 95.4)]), une([separar(maos, une([r1, c1]), 1.6), separar(une([maos, r1, c1]), corpo, 1.5)])


def engasgo_tapas():
    """De lado: tronco bem inclinado, um braço apoia o peito por baixo, a base da outra mão bate entre as escápulas."""
    r1, c1 = cabeca(133, 43, 8.2, 58)
    corpo = une([parte([(93, 51), (106, 44), (122, 41.5)], [16, 17.5, 14]), parte([(93, 51), (96, 70), (95, 88)], [15.5, 11.5, 8]), parte([(92, 52), (87, 70), (84, 88)], [14, 11, 8]), parte([(94, 90.5), (100, 91), (105, 92)], [7.5, 6.2, 4]),
                 parte([(83, 90.5), (89, 91), (94, 92)], [7.5, 6.2, 4])])
    corpo = talhar(corpo, [corte(86, 57, 102, 58.8, 1.5), corte(91, 62, 89.6, 85, 1.5), corte(100, 41, 114, 36.6, 1.3)])
    pende = faca(dobrado([(121, 44), (124, 58), (131, 70)], [8, 6.6, 5]), 4, 0.2); corpo = une([separar(pende, corpo, 1.2), pende])
    r2, c2 = cabeca(64, 14, 8.6, 14); pescoco = parte([(62, 29), (63.4, 20)], [9, 7.6], 10)
    veste = une([parte([(58, 53), (58, 40), (62, 30)], [16, 17.5, 16.5]), parte([(58, 53), (64, 71), (63, 88)], [15.5, 12, 8.4]), parte([(57, 54), (49, 71), (43, 88)], [15, 12, 8.4]), parte([(62, 90.6), (68, 91), (73.5, 92)], [8, 6.4, 4]),
                 parte([(42, 90.6), (48, 91), (53.5, 92)], [8, 6.4, 4])])
    veste = talhar(veste, [corte(48.5, 56, 67, 55, 1.6), corte(57.4, 63, 55, 84, 1.5), corte(55, 34, 53.4, 50, 1.4)])
    # O braço que apoia passa por trás do quadril e reaparece debaixo do peito.
    apoio = faca(une([dobrado([(66, 36), (84, 58), (112, 55)], [9.4, 7.6, 6.2]), parte([(110, 55), (118, 53), (122, 50.6)], [6.4, 6, 3.6], 14)]), 4, 0.2)
    bate = une([dobrado([(64, 30), (84, 12), (104, 19)], [11, 8.2, 6]), Polygon([(102, 15.4), (109, 18.6), (114.4, 27), (112.6, 32.4), (108.6, 31.2), (106.6, 25), (101, 22.4)]).buffer(0.6)])
    bate = faca(bate, 3.6, 0.18).difference(corte(105, 20, 111.8, 30, 1.0))
    veste = veste.difference(bate.buffer(1.1).difference(Point(62, 31).buffer(8)))
    apoio = separar(une([corpo, r1, c1]), apoio, 1.6).difference(une([veste, bate]).buffer(0.9).difference(Point(66, 38).buffer(7)))
    frente = une([veste, bate, pescoco, r2, c2])
    return une([veste, bate, apoio, c2, seta(120, 26.5, 104, 18.5, 4.6), chao(26, 148, 95)]), une([separar(frente, corpo, 1.6), r1.difference(corpo.buffer(0.9)), c1, r2, separar(une([veste, r2, c2, bate]), pescoco, 0.9)])


def engasgo_barriga():
    """De lado: abraço por trás, punho logo acima do umbigo, puxando para dentro e para cima. Quem engasgou leva a mão à garganta."""
    r1, c1 = cabeca(99, 15, 8.4, 16); pescoco1 = parte([(94, 30), (97, 21)], [9.4, 7.4], 10)
    corpo = une([parte([(88, 57), (90, 42), (94, 30)], [15.5, 16.5, 16]), parte([(88, 57), (92, 73), (91, 88)], [15, 11.5, 8]), parte([(87, 58), (83, 73), (80, 88)], [14.5, 11.5, 8]), parte([(90, 90.6), (96, 91), (101.5, 92)], [7.6, 6.2, 4]),
                 parte([(79, 90.6), (85, 91), (90, 92)], [7.6, 6.2, 4])])
    corpo = talhar(corpo, [corte(79, 60, 97, 60.6, 1.5), corte(87.6, 66, 86.4, 85, 1.5)])
    mao = faca(une([dobrado([(93, 32.5), (109, 38.5), (106.4, 26.4)], [8.4, 6.8, 5]), Polygon([(103.4, 27.4), (102.4, 22.4), (107.6, 20.6), (109.8, 26.4)]).buffer(0.8)]), 3.6, 0.18); corpo = une([separar(mao, corpo, 1.2), mao])
    r2, c2 = cabeca(70, 13, 8.6, 10); pescoco = parte([(67, 29), (69, 20)], [9, 7.6], 10)
    veste = une([parte([(61, 56), (62, 42), (67, 29)], [16, 17.5, 16.5]), parte([(61, 56), (66, 72), (64, 88)], [15.5, 12, 8.4]), parte([(60, 57), (50, 72), (42, 88)], [15, 12, 8.4]), parte([(63, 90.6), (69, 91), (74.5, 92)], [8, 6.4, 4]),
                 parte([(41, 90.6), (47, 91), (52.5, 92)], [8, 6.4, 4])])
    veste = talhar(veste, [corte(51, 59, 70, 58.4, 1.6), corte(60.4, 65, 57, 85, 1.5), corte(58.6, 34, 56.6, 51, 1.4)])
    braco = faca(une([dobrado([(68, 32), (80, 49), (101, 45.4)], [10.6, 8.6, 6.6]), Point(103.6, 44.6).buffer(5.2)]), 4, 0.2).difference(une([corte(101.4, 41.4, 102.8, 48.8, 1.0), corte(105.0, 41.0, 105.8, 47.6, 0.9), corte(74.4, 47.4, 84.6, 43.4, 1.3)]))
    veste = veste.difference(braco.buffer(1.1).difference(Point(68, 32).buffer(7.6)))
    frente = une([veste, braco, pescoco, r2, c2])
    return une([veste, braco, c2, seta(114.5, 47, 218, 22, 5.0), chao(26, 126, 95)]), une([separar(frente, corpo, 1.6), r1, c1, r2, separar(une([veste, r2, c2, braco]), pescoco, 0.9), separar(une([corpo, r1, c1]), pescoco1, 0.9)])


def engasgo_bebe_costas():
    """O bebê de bruços no antebraço, cabeça mais baixa que o corpo, mandíbula apoiada; a palma bate entre as escápulas."""
    segura = talhar(une([parte([(6, 48), (44, 62), (84, 73), (110, 79)], [23, 20, 15, 13]), parte([(108, 79), (122, 80), (131, 71)], [13, 9, 6.4])]), [corte(30, 60, 78, 74.6, 1.6), corte(12, 46, 38, 55, 1.4), corte(113, 83, 127, 79.4, 1.1)], 5, 0.28)
    r1, c1 = cabeca(122, 58, 12.0, 112)
    tronco = parte([(62, 44), (80, 50), (101, 58)], [22, 21, 17])
    bebe = une([tronco, parte([(62, 45), (46, 46), (36, 55), (33, 66)], [15, 13, 10, 8.4]), parte([(33, 66), (31, 72), (36, 75)], [8, 7, 5], 16)])
    bebe = talhar(bebe, [parte([(72, 36), (69, 47), (62, 55)], [1.4, 1.8, 1.4], 20), corte(60, 40, 48, 43, 1.4)], 4.6, 0.25)
    braco = faca(dobrado([(100, 61), (104, 74), (97, 88)], [8.4, 7, 5.6]), 4, 0.2)
    mao = une([parte([(40, -8), (58, 8), (74, 21)], [15, 12.4, 10.4]), mancha([(70, 16), (82, 21), (95, 30), (103, 38), (99.6, 41), (89, 36.6), (78, 33.4), (68, 27)], 90)])
    mao = talhar(mao, [corte(82, 26.4, 98, 38.4, 1.1), corte(78, 28.4, 91, 36, 1.0), corte(50, 4, 64, 17, 1.4)], 4, 0.2)
    return une([separar(une([bebe, r1, c1, braco]), segura, 1.6), mao, seta(57, 33.5, 70, 19, 5.0)]), separar(mao, une([separar(braco, bebe, 1.1), braco, r1.difference(tronco.buffer(0.8)), c1]), 1.6)


def engasgo_bebe_peito():
    """O bebê de frente, cabeça apoiada e mais baixa; a base da mão no meio do peito, logo abaixo dos mamilos, longe da barriga."""
    segura = talhar(une([parte([(4, 58), (44, 70), (86, 80), (108, 86)], [23, 20, 15, 14]), parte([(106, 86), (124, 88), (138, 76)], [14, 11, 6.4])]), [corte(28, 68, 76, 81, 1.6), corte(112, 90, 131, 85, 1.1)], 5, 0.28)
    r1, c1 = cabeca(121, 66, 12.0, -68)
    tronco = parte([(58, 47), (78, 53), (101, 62)], [21, 22, 17])
    bebe = une([tronco, parte([(60, 46), (47, 36), (36, 41), (29, 51)], [15, 13, 10, 8.4]), parte([(29, 51), (24, 55), (22, 50)], [8, 7, 5], 16)])
    bebe = talhar(bebe, [parte([(70, 39), (66, 50), (62, 59)], [1.4, 1.8, 1.4], 20), corte(59, 40, 48, 35, 1.3), bola(93.6, 52, 1.3)], 4.6, 0.25)
    braco = faca(dobrado([(99, 63), (90, 72), (76, 70)], [8.4, 7, 5.6]), 4, 0.2)
    mao = une([parte([(80, -8), (85, 12), (89, 31)], [15, 12.4, 11]), mancha([(82, 27), (94, 28), (98, 36.6), (108, 39.6), (118.6, 38.4), (120, 42), (109, 46), (96, 46.4), (86, 44), (82, 36)], 100)])
    mao = talhar(mao, [corte(100, 42, 116, 40.6, 1.1), corte(82.6, 4, 87, 21, 1.4)], 4, 0.2)
    return une([separar(une([bebe, r1, c1, braco]), segura, 1.6), mao, seta(70, 31, 90, 19, 5.0)]), separar(mao, une([separar(braco, bebe, 1.1), braco, r1.difference(tronco.buffer(0.8)), c1]), 1.6)


def de_lado():
    """De cima: a posição em que quem respira espera o socorro. As tábuas do chão param em volta do corpo."""
    r1, c1 = cabeca(25, 37, 10, 80)
    corpo = une([parte([(33, 34), (42, 36)], [9.4, 11], 10), parte([(40, 37), (52, 37.5), (70, 39), (88, 41)], [14, 20, 18, 18]), parte([(88, 41), (114, 42), (136, 42), (150, 42)], [17, 12.5, 9.5, 8]), parte([(149, 42), (156, 47), (159, 55)], [8, 7, 4.5], 16)])
    corpo = talhar(corpo, [corte(93, 31, 92, 49, 1.6), corte(146, 36.4, 145, 49, 1.3), corte(102, 41, 134, 41.6, 1.5), corte(52, 33, 78, 34.4, 1.4)]).difference(r1.buffer(0.7))
    perna = talhar(une([dobrado([(88, 45), (93, 77), (126, 80)], [18, 13.5, 9]), parte([(125, 80), (132, 84), (134, 92)], [9, 7.6, 4.6], 16)]), [corte(88, 52, 91, 70, 1.4), corte(122, 74, 120, 87, 1.3), corte(98, 78.4, 114, 79.6, 1.2)])
    esticado = faca(une([dobrado([(47, 45), (45, 66), (42, 84)], [9.4, 7.4, 5.6]), bola(41.4, 88, 4)]), 4, 0.2)
    no_rosto = faca(une([dobrado([(52, 43), (62, 60), (40, 56)], [9.6, 7.6, 6]), bola(35.6, 54.6, 3.8)]), 4, 0.2)
    feito, frente = [], Polygon()
    for camada in (perna, no_rosto, esticado, corpo):
        feito.append(separar(frente, camada, 1.4)); frente = une([frente, camada])
    gente = une([*feito, separar(no_rosto, r1, 1.2), c1]); flecha = seta(118, 31, 90, 21, 5.4)
    tabuas = une([corte(x, y, x + c, y + 0.3, 1.5) for i, y in enumerate(range(10, 100, 9)) for x, c in (((4, 62), (72, 40), (118, 44)) if i % 2 else ((4, 34), (44, 58), (108, 54)))])
    return flecha, une([gente, separar(une([gente, flecha]), tabuas, 3.0)])


def apoiado(pernas, x0, x1, alto0, alto1):
    """Mochila, cobertor dobrado ou o que houver debaixo das pernas: o que importa é a altura."""
    monte = faca(Polygon([(x0, 95), (x0 + 1, alto0), (x1 - 4, alto1), (x1, alto1 + 4), (x1, 95)]), 6, 0.3)
    return monte.difference(une([corte(x0 + 2, 88, x1 - 2, 87.4, 1.6), corte(x0 + 6, 80, x1 - 2, 79, 1.6), corte(x0 + 16, 72, x1 - 2, 71, 1.5)])).difference(pernas.buffer(1.6))


def pernas_elevadas():
    pernas = une([parte([(87, 84.5), (104, 76), (126, 63), (146, 55)], [16, 13.8, 11, 9]), parte([(145, 55.6), (147, 48), (144.6, 41)], [9, 7.5, 5], 20)])
    corpo, r1, c1 = de_costas(pernas); corpo = corpo.difference(une([corte(141, 48, 147, 62, 1.3), corte(104, 77, 130, 63, 1.5)]))
    medida = une([box(157.2, 60, 159.0, 94.4), box(153.6, 59.4, 162.6, 61.2), box(153.6, 93.4, 162.6, 95.2)])
    return une([apoiado(pernas, 112, 150, 78, 56), medida, seta(112, 30, 270, 21, 5.2), chao(5, 163, 96), escrito("30 cm", 142, 31, 13)]), une([corpo, r1, c1])


def perna_picada():
    """Em repouso, só a perna picada em cima do apoio."""
    alta = une([parte([(87, 83), (104, 74), (126, 63), (146, 56)], [15, 12.6, 10, 8.4]), parte([(145, 56.4), (147, 49), (144.6, 42)], [8.4, 7, 4.8], 20)])
    baixa = une([parte([(88, 87), (112, 88.4), (134, 89), (149, 89.4)], [12, 10.4, 9, 8]), parte([(149, 89.6), (152.6, 85), (154, 78)], [8, 7, 4.6], 20)])
    corpo, r1, c1 = de_costas(une([alta, baixa]))
    corpo = corpo.difference(une([corte(141.6, 49, 147, 62, 1.3), corte(104, 75, 128, 63.4, 1.4), corte(146, 82, 144, 95, 1.3), corte(96, 84.4, 112, 82.4, 1.2)]))
    picada = une([bola(133.6, 57.4, 1.5), bola(137.6, 55.8, 1.5)]); pernas = une([alta, baixa])
    monte = apoiado(pernas, 116, 148, 76, 57)
    raios = [affinity.rotate(corte(135.6, 47.6, 135.6, 40.4, 1.7), a, origin=(135.6, 56.6)) for a in (-34, -10, 14)]
    return une([monte, picada, *raios, seta(108, 40, 270, 20, 5.0), chao(5, 163, 95.6)]), une([corpo.difference(picada.buffer(1.0)), r1, c1])


def pressao():
    """A mão aperta o pano em cima do ferimento, com força e sem parar."""
    perna = talhar(parte([(-8, 72), (40, 69), (84, 72), (130, 78), (176, 80)], [38, 37, 31, 28, 23]), [corte(4, 80, 60, 78, 1.8), corte(110, 86, 156, 86.6, 1.6), corte(70, 80, 92, 83, 1.5)], 6, 0.3)
    pano = talhar(Polygon([(54, 48.4), (112, 51.6), (110, 63.4), (100, 62.4), (97, 72), (88, 61.6), (55, 60)]).buffer(0.6), [corte(57, 54.4, 109, 57.6, 1.5), corte(66, 50.6, 66.6, 58.6, 1.1), corte(97, 58, 96.6, 67, 1.1)], 4, 0.2)
    mao = une([parte([(158, -6), (130, 16), (113, 33)], [17, 14, 12.6]), mancha([(118, 28), (106, 29), (90, 39), (70, 44), (68, 48.6), (84, 50), (104, 50), (116, 44)], 110)])
    mao = talhar(mao, [corte(78, 45.6, 100, 39.6, 1.1), corte(80, 48, 104, 44, 1.0), corte(148, 2, 126, 22, 1.5)], 4.4, 0.22)
    return une([mao, separar(mao, pano, 1.5), seta(33, 47, 90, 24, 6)]), separar(une([pano, mao]), perna, 1.6)


def torniquete():
    """A faixa entre o ferimento e o corpo, com um pau torcendo até o sangue parar."""
    braco = une([parte([(-8, 50), (30, 49), (66, 52), (100, 56), (124, 57.4)], [40, 37, 31, 25, 19]), mancha([(120, 49), (134, 47.6), (150, 51), (160, 57), (152, 60), (161, 64), (150, 66.6), (136, 68), (120, 67)], 100)])
    braco = talhar(braco, [corte(4, 58, 40, 60, 1.8), corte(84, 62.6, 116, 63.6, 1.4), corte(140, 57.4, 153, 60.4, 1.1), corte(136, 53, 150, 54, 1.0), corte(136, 62.4, 149, 64, 1.0)], 5, 0.25)
    ferida = affinity.rotate(bola(104, 50.5, 6.2, 3.0), 8)
    faixa = faca(Polygon([(66, 32), (76.4, 33.4), (75.4, 71), (65, 70)]), 5, 0.2).difference(une([corte(69.4, 36, 68.4, 66, 1.1), corte(73, 36, 72, 66, 1.0)]))
    vara = affinity.rotate(faca(box(48, 24.6, 95, 30.4), 6, 0.2), -13, origin=(71, 28)); no = faca(Polygon([(65.4, 34), (68, 25), (74.6, 24.4), (77.6, 34.6)]), 3, 0.15)
    giro = une([parte([(94, 34.0), (101, 25), (98, 13), (87, 8)], [2.6, 3.4, 3.6, 3.4]), affinity.translate(affinity.rotate(Polygon([(0, 0), (-9.4, -6), (-8, 0), (-9.4, 6)]), 198, origin=(0, 0)), 79.6, 5.6)])
    regua = une([box(76.6, 78.6, 97.8, 80.4), box(76.2, 75.4, 78, 83.6), box(96.4, 75.4, 98.2, 83.6)])
    return une([faixa, separar(no, vara, 0.9), no, giro, regua, ferida, escrito("5–7 cm", 87.4, 96, 13)]), separar(une([faixa, vara, no, ferida]), braco, 1.6)


def queimadura():
    """Água corrente, sem força, em cima da queimadura."""
    braco = une([parte([(178, 54), (134, 62), (92, 67), (66, 68)], [36, 31, 23, 18]), mancha([(72, 58.6), (58, 59), (42, 60), (28, 66), (36, 68), (24, 72), (35, 73.6), (26, 78.4), (40, 79), (56, 79), (72, 77.6)], 120)])
    braco = talhar(braco, [corte(40, 66.6, 54, 66.4, 1.1), corte(38, 73, 53, 72.6, 1.1), corte(110, 75, 156, 71, 1.6), corte(150, 40, 154, 77, 1.8)], 5, 0.25)
    queimada = faca(mancha([(88, 58), (98, 55.4), (110, 56), (114, 62), (106, 67), (94, 67.4)], 60), 3.4, 0.4)
    cano = une([box(-4, 11, 62, 21), parte([(60, 16), (84, 16.4), (99, 19.6), (100, 28)], [10, 10.6, 11, 10.4]), box(93.4, 27, 106.6, 32), box(38, 5, 44, 13), bola(41, 5, 11, 2.8)])
    cano = talhar(cano, [corte(4, 16, 32, 16, 1.4), corte(50, 15.8, 82, 16, 1.4)], 5, 0.22)
    agua = mancha([(95, 33.4), (94.4, 44), (93, 54), (84, 58), (78, 70), (77, 92), (83, 93), (86, 78), (92, 69), (101, 66), (110, 70), (114, 80), (115, 93), (121, 92), (121, 74), (115, 60), (107.6, 53), (105.4, 44), (105, 33.4)], 240)
    agua = talhar(agua, [corte(98, 36, 97.4, 50, 1.2), corte(102, 37, 102.4, 52, 1.1), corte(81, 76, 80, 89, 1.1), corte(117.4, 78, 118, 89, 1.1), queimada.buffer(1.2)], 5, 0.2)
    pingos = [bola(px, py, 1.5, 2.6) for px, py in ((88, 90), (110, 91), (127, 87))]
    relogio = une([Point(123, 18).buffer(9, 24).difference(Point(123, 18).buffer(6.8, 24)), box(122.2, 12.6, 123.8, 18.8), affinity.rotate(box(122.2, 13.8, 123.8, 18.8), 120, origin=(123, 18))])
    return une([cano, agua, queimada, *pingos, relogio, escrito("20 min", 149.6, 22.4, 11.6)]), separar(une([agua, queimada]), braco, 1.4)


def avc():
    """Os três sinais: boca torta, braço que cai, fala enrolada."""
    x, y = 28, 47
    rosto = faca(mancha([(x - 17, y - 14), (x - 17.6, y + 4), (x - 11, y + 19), (x, y + 24), (x + 11, y + 19), (x + 17.6, y + 4), (x + 17, y - 14), (x, y - 22)], 110), 4, 0.2)
    rosto = une([rosto, *[bola(x + s * 18.4, y + 1, 3.0, 5) for s in (-1, 1)]])
    tracos = [bola(x - 7.4, y - 1.4, 2.1, 2.4), corte(x - 12.6, y - 8.6, x - 3, y - 9.4, 2.0), corte(x + 3.4, y + 1.4, x + 12, y + 3.4, 2.4), corte(x + 3.2, y - 6.0, x + 12.6, y - 3.4, 2.0),
              parte([(x - 0.6, y - 2), (x - 2.6, y + 5.4), (x + 1.4, y + 6.4)], [0.6, 1.5, 0.8], 20), parte([(x - 9.6, y + 10.6), (x - 3, y + 12.4), (x + 4, y + 13.4), (x + 9.6, y + 17.8)], [1.6, 2.8, 2.6, 1.0], 24)]
    fios = faca(mancha([(x - 19, y - 6), (x - 20, y - 18), (x - 10, y - 28), (x + 3, y - 29.4), (x + 15, y - 25), (x + 20.4, y - 15), (x + 19, y - 6), (x + 14.6, y - 13), (x + 4, y - 17.6), (x - 8, y - 14.6), (x - 14.6, y - 12)], 130), 4, 0.2)
    torta = rosto.difference(une(tracos)).difference(fios.buffer(1.1))
    x, y = 82, 31
    r2 = faca(bola(x, y, 9.4, 11), 3.4, 0.15).difference(une([corte(x - 6, y - 0.6, x - 2, y - 0.6, 1.3), corte(x + 2, y - 0.6, x + 6, y - 0.6, 1.3), corte(x - 3, y + 5.4, x + 3, y + 5.4, 1.2)]))
    f2 = faca(mancha([(x - 10.4, y - 1.6), (x - 10.4, y - 9), (x - 3, y - 14.4), (x + 6, y - 13.6), (x + 10.8, y - 7), (x + 10.4, y - 1.6), (x + 6.4, y - 6.6), (x - 4, y - 7)], 90), 3.6, 0.15)
    corpo = faca(une([box(x - 3.6, y + 9, x + 3.6, y + 16), mancha([(x - 4, y + 13), (x - 14.6, y + 18), (x - 15, y + 32), (x - 13, y + 52), (x + 13, y + 52), (x + 15, y + 32), (x + 14.6, y + 18), (x + 4, y + 13)], 110)]), 4.6, 0.22).difference(corte(x - 13, y + 44, x + 13, y + 43.6, 1.5))
    firme = faca(une([dobrado([(x - 12, y + 21), (x - 21, y + 20.6), (x - 26.6, y + 12)], [8.6, 7.2, 5.6]), bola(x - 27.4, y + 9.2, 3.6)]), 3.6, 0.16)
    caido = faca(une([dobrado([(x + 12, y + 21), (x + 21, y + 30), (x + 25, y + 41)], [8.6, 7.2, 5.6]), bola(x + 25.8, y + 44, 3.6)]), 3.6, 0.16)
    bracos = une([firme, caido])
    r3, f3 = cabeca(138, 63, 13, -4)
    ombros = faca(une([parte([(135, 74), (134, 81)], [11, 12], 10), mancha([(123, 83), (116, 89), (114, 97), (156, 97), (154, 89), (145, 83)], 70)]), 4, 0.2)
    balao = faca(une([bola(144, 25, 21, 16), Polygon([(141, 37), (152, 37), (155, 50)])]), 4.4, 0.22)
    nos = [parte([(128, 21), (132, 17.6), (135, 22.6), (139, 18), (142, 23), (146, 17.8), (149, 22.4), (153, 18), (159, 21)], [1.0, 2.2, 2.2, 2.2, 2.2, 2.2, 1.0], 80),
           parte([(132, 31), (136, 27.8), (139, 32), (143, 28), (147, 32), (152, 28.6), (155.6, 31)], [1.0, 2.2, 2.2, 2.2, 1.0], 70)]
    tinta = une([fios, f2, bracos, seta(110, 49, 90, 18, 4.6), f3, balao.difference(une(nos))])
    return tinta, une([torta, separar(une([r2, f2]), separar(bracos, corpo, 1.4), 1.2), r2.difference(f2.buffer(0.9)), r3, separar(une([r3, f3]), ombros, 1.1)])


def convulsao():
    """Algo macio sob a cabeça, e móveis longe."""
    r1, c1 = cabeca(28, 71, 9, -78, dormindo=True)
    almofada = talhar(mancha([(8, 84), (12, 80), (26, 81.6), (40, 79), (46, 83), (45, 91), (36, 94), (18, 94), (8, 91)], 90), [corte(13, 85.6, 40, 85, 1.4), corte(15, 90, 36, 90, 1.2)], 4.4, 0.25)
    corpo = une([parte([(36, 74.6), (43, 77)], [9, 11], 10), parte([(42, 78), (52, 81), (68, 83), (84, 85)], [14, 19, 19, 16.6]), dobrado([(84, 85), (103, 72), (118, 87)], [16, 12.6, 9]), parte([(117, 87.4), (124, 87), (128, 92)], [9, 7.4, 4.6], 14)])
    corpo = talhar(corpo, [corte(87.6, 77.4, 91, 92, 1.6), corte(113.6, 79, 109, 88, 1.3), corte(56, 88, 76, 90, 1.3)])
    braco = faca(une([dobrado([(52, 78), (66, 66), (56, 56)], [8.6, 7, 5.4]), bola(54, 53.4, 3.8)]), 4, 0.2)
    tremor = [parte(ps, [0.6, 2.0, 2.0, 0.6], 40) for ps in ([(44, 55), (41, 51), (45.6, 48), (42, 44)], [(63, 50.6), (66.6, 47), (63, 43.6), (67, 40)], [(110, 62), (107, 58), (111, 55), (108, 51)], [(121, 68), (125, 65), (122, 61), (126, 57)])]
    banco = une([box(139, 58, 163, 63.6), affinity.skew(box(142, 63, 146.4, 95), -4, origin=(144, 63)), affinity.skew(box(156, 63, 160.4, 95), 4, origin=(158, 63)), box(143, 77, 159, 80.6)])
    return une([separar(une([r1, c1]), almofada, 1.4), *tremor, talhar(banco, [corte(142, 60.8, 160, 60.6, 1.2)], 5, 0.2), seta(163, 46, 0, 22, 5.0), chao(4, 164, 96)]), une([separar(braco, corpo, 1.2).difference(r1.buffer(0.7)), braco, r1, c1])


def tala():
    """A tala passa das juntas de cima e de baixo, com pano por dentro e sem apertar."""
    perna = une([parte([(-8, 50), (30, 52), (58, 54), (92, 55), (124, 57)], [40, 37, 29, 28, 18]), parte([(122, 58), (136, 57), (140, 42), (141, 30)], [18, 17, 12, 8])])
    perna = talhar(perna, [corte(50, 45, 56, 62, 1.6), corte(2, 42, 36, 44, 1.6), corte(66, 46, 110, 50, 1.4), corte(124, 50, 130, 66, 1.3)], 5, 0.25)
    pano = faca(parte([(18, 77), (70, 74.6), (128, 72.6)], [7, 7, 7]), 5, 0.3)
    tabua = talhar(Polygon([(12, 80), (138, 76.4), (138.6, 84), (12, 88)]), [corte(18, 84, 70, 82.4, 1.4), corte(78, 82, 132, 80.2, 1.4)], 7, 0.25)
    lacos = []
    for x, alto in ((26, 33.6), (46, 38.4), (92, 40.6), (117, 46.6)):
        lacos += [faca(Polygon([(x - 3.6, alto - 2), (x + 3.8, alto - 1.6), (x + 4.4, 89), (x - 3.4, 89.6)]), 6, 0.2).difference(corte(x + 0.2, alto + 3, x + 0.5, 85, 1.0)),
                  faca(Polygon([(x, alto - 1), (x - 7, alto - 8), (x - 2, alto - 8.4)]).buffer(0.6), 3, 0.1), faca(Polygon([(x, alto - 1), (x + 7, alto - 7.6), (x + 2, alto - 8.6)]).buffer(0.6), 3, 0.1)]
    lacos = une(lacos)
    return une([lacos, separar(lacos, tabua, 1.2)]), separar(une([lacos, tabua]), une([separar(pano, perna, 1.0), pano]), 1.3)


def tipoia():
    """O antebraço apoiado no pano, na altura do cotovelo."""
    x = 84
    rosto = faca(bola(x, 19, 11.4, 13.4), 3.6, 0.15).difference(une([corte(x - 7.4, 18, x - 2.4, 18, 1.4), corte(x + 2.4, 18, x + 7.4, 18, 1.4), corte(x - 3.6, 25.6, x + 3.6, 25.6, 1.4), parte([(x - 0.4, 17.6), (x - 2, 22), (x + 1, 22.6)], [0.6, 1.2, 0.6], 16)]))
    fios = faca(mancha([(x - 12.6, 18), (x - 12.8, 8), (x - 4, 2.4), (x + 7, 3), (x + 13, 10), (x + 12.6, 18), (x + 8, 11), (x - 4, 10.4)], 100), 3.8, 0.15)
    corpo = faca(une([box(x - 5, 29, x + 5, 40), mancha([(x - 5, 35), (x - 24, 42), (x - 27, 60), (x - 24, 100), (x + 24, 100), (x + 27, 60), (x + 24, 42), (x + 5, 35)], 120)]), 5, 0.22)
    solto = faca(dobrado([(x + 23, 47), (x + 33, 70), (x + 33, 94)], [13, 10.4, 7.6]), 4.4, 0.2); dobro = faca(dobrado([(x - 22, 47), (x - 30, 74), (x - 28, 78)], [13, 11, 10]), 4.4, 0.2)
    antebraco = faca(une([parte([(x - 28, 77), (x - 6, 72), (x + 13, 68)], [11, 10, 8]), mancha([(x + 10, 63.6), (x + 20, 61.6), (x + 26, 65), (x + 25, 70), (x + 14, 72.4)], 50)]), 4, 0.2).difference(une([corte(x + 15, 66, x + 24, 65.4, 1.0), corte(x + 15, 69.4, x + 23, 68.8, 0.9)]))
    pano = Polygon([(x - 7, 36.6), (x - 2.6, 38.6), (x - 18, 66), (x - 6, 66.6), (x + 12, 62), (x + 9.4, 38.6), (x + 13, 37), (x + 17.4, 61.6), (x + 14, 75), (x - 10, 83), (x - 33, 86.4), (x - 36, 74), (x - 22, 60)]).buffer(0.4)
    pano = talhar(pano, [corte(x - 28, 79.6, x - 2, 75, 1.4), corte(x - 26, 73.4, x + 8, 67.6, 1.4), corte(x - 11, 45, x - 20, 61, 1.2), corte(x + 12.6, 43, x + 15, 58, 1.0)], 5, 0.2)
    bracos = une([dobro, solto, antebraco])
    return une([pano, fios]), une([separar(pano, une([separar(une([dobro, solto]), corpo.difference(rosto.buffer(1.0)), 1.2), bracos]), 1.3), rosto.difference(fios.buffer(1.0))])


DESENHOS = dict(
    rcp=rcp, rcp_maos=rcp_maos, rcp_crianca=rcp_crianca, rcp_bebe=rcp_bebe, cabeca_para_tras=cabeca_para_tras, engasgo_tapas=engasgo_tapas, engasgo_barriga=engasgo_barriga, engasgo_bebe_costas=engasgo_bebe_costas,
    engasgo_bebe_peito=engasgo_bebe_peito, de_lado=de_lado, pernas_elevadas=pernas_elevadas, perna_picada=perna_picada, pressao=pressao, torniquete=torniquete, queimadura=queimadura, avc=avc, convulsao=convulsao, tala=tala, tipoia=tipoia,
)
