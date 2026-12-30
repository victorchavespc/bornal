"""As gravuras dos passos de sobrevivência: 168 x 100, no mesmo traço das de SOCORRO. Tinta cheia: o que se faz. Tom mais claro: o que está em volta.

Cada uma segue o texto e a fonte do passo que ilustra. Mudou o passo, confira a gravura.
"""
import math

from cena import corte, faca
from passos import ALTURA, bola, cabeca, chao, de_costas, dobrado, escrito, mancha, parte, separar, seta, talhar
from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union as une

QUADRO = box(0, 0, 168, ALTURA)


# As peças de que as cenas são feitas.

def risco(x0, y0, x1, y1, g=1.8): return LineString([(x0, y0), (x1, y1)]).buffer(g / 2, cap_style="round")


def pontilhado(x0, y0, x1, y1, g=1.6, cheio=4.0, vazio=3.2):
    c = math.hypot(x1 - x0, y1 - y0); n = max(1, round((c + vazio) / (cheio + vazio))); passo = (c + vazio) / n; dx, dy = (x1 - x0) / c, (y1 - y0) / c
    return une([risco(x0 + dx * passo * i, y0 + dy * passo * i, x0 + dx * (passo * (i + 1) - vazio), y0 + dy * (passo * (i + 1) - vazio), g) for i in range(n)])


def vara(x0, y0, x1, y1, g=4.0):
    """Galho reto, um pouco mais fino na ponta de cima, com um nó talhado."""
    f = faca(parte([(x0, y0), ((x0 + x1) / 2 + 0.6, (y0 + y1) / 2 + 0.4), (x1, y1)], [g, g * 0.92, g * 0.74], 24), 6, 0.22)
    c = math.hypot(x1 - x0, y1 - y0)
    return f.difference(corte(x0 + (x1 - x0) * 0.30, y0 + (y1 - y0) * 0.30, x0 + (x1 - x0) * (0.30 + 9 / c), y0 + (y1 - y0) * (0.30 + 9 / c), g * 0.26)) if g > 3 else f


def tronco(x, g, y0, y1):
    f = faca(Polygon([(x - g / 2, y0), (x + g / 2, y0), (x + g * 0.54, y1 - 8), (x + g * 0.84, y1), (x - g * 0.84, y1), (x - g * 0.54, y1 - 8)]), 7, 0.4)
    y, cortes = y0 + 4, []
    for i in range(12):
        if y > y1 - 12: break
        d = (-0.2, 0.18, 0.0)[i % 3] * g; cortes.append(corte(x + d, y, x + d * 0.8, y + 14, g * 0.13)); y += 8.5
    return f.difference(une(cortes))


def chama(x, y, h, vento=0.0):
    """Labareda com a base em x, y e a altura [h]; [vento] entorta a ponta."""
    fora = mancha([(x - h * 0.10, y), (x - h * 0.34, y - h * 0.22), (x - h * 0.24, y - h * 0.50), (x - h * 0.10 + vento * h * 0.3, y - h * 0.66), (x + vento * h, y - h), (x + h * 0.16 + vento * h * 0.4, y - h * 0.62), (x + h * 0.36, y - h * 0.34), (x + h * 0.22, y - h * 0.06)], 80)
    return faca(fora, 4, 0.2).difference(parte([(x + h * 0.02, y - h * 0.06), (x - h * 0.04, y - h * 0.26), (x + h * 0.05 + vento * h * 0.3, y - h * 0.48)], [h * 0.16, h * 0.15, 0.3], 20))


def gota(x, y, t): return mancha([(x, y - t * 1.5), (x + t * 0.66, y - t * 0.2), (x + t * 0.5, y + t * 0.62), (x, y + t * 0.85), (x - t * 0.5, y + t * 0.62), (x - t * 0.66, y - t * 0.2)], 40)


def sol(x, y, r, n=12, longe=0.62):
    raios = [Polygon([(x + (r + 2.6) * math.cos(a - 0.09), y + (r + 2.6) * math.sin(a - 0.09)), (x + r * (1.25 + longe) * math.cos(a), y + r * (1.25 + longe) * math.sin(a)), (x + (r + 2.6) * math.cos(a + 0.09), y + (r + 2.6) * math.sin(a + 0.09))]) for a in (2 * math.pi * i / n for i in range(n))]
    return une([faca(bola(x, y, r), 5, 0.25).difference(une([corte(x - r * 0.72, y + r * k, x + r * 0.72, y + r * k, 1.0 + k) for k in (0.22, 0.58)])), *raios])


def vento(x, y, c=26):
    """Dois fios de ar que correm para a direita."""
    return une([parte([(x, y), (x + c * 0.35, y - 2.4), (x + c * 0.7, y + 1.8), (x + c, y - 0.6)], [0.8, 2.0, 2.0, 0.8], 40), parte([(x + 5, y + 7.4), (x + c * 0.4 + 5, y + 5.2), (x + c * 0.72 + 5, y + 9), (x + c * 0.92 + 5, y + 7)], [0.8, 1.8, 1.8, 0.8], 40)])


def estrela(x, y, t, pontas=4):
    ps = [(x + (t if i % 2 == 0 else t * 0.34) * math.cos(math.pi * i / pontas - math.pi / 2), y + (t if i % 2 == 0 else t * 0.34) * math.sin(math.pi * i / pontas - math.pi / 2)) for i in range(pontas * 2)]
    return Polygon(ps).buffer(0.25)


def medida(x, y0, y1, texto=None, tamanho=11, tx=None):
    """Cota em pé, com o valor ao lado."""
    f = [risco(x, y0, x, y1, 1.6), risco(x - 3.2, y0, x + 3.2, y0, 1.6), risco(x - 3.2, y1, x + 3.2, y1, 1.6)]
    return une(f + ([escrito(texto, tx if tx is not None else x, (y0 + y1) / 2 + tamanho * 0.36, tamanho)] if texto else []))


def feixe(x, y, base, alto, n=8, g=3.4):
    """Gravetos em pé, encostados em cone, com vão entre eles."""
    varas = []
    for i in range(n):
        k = -1 + 2 * i / (n - 1); bx = x + k * base
        varas.append(vara(bx, y, x - k * base * 0.17, y - alto + abs(k) * 5 - (3 if i % 2 else 0), g))
    return varas


def mecha(x, y, a, b):
    """Ninho de capim seco."""
    f = mancha([(x - a, y), (x - a * 0.9, y - b * 0.5), (x - a * 0.4, y - b), (x + a * 0.3, y - b * 0.95), (x + a * 0.9, y - b * 0.55), (x + a, y)], 60)
    fios = une([parte([(x + a * s * 0.8, y - b * 0.3), (x + a * s * 1.16, y - b * 0.7)], [1.4, 0.5], 10) for s in (-1, 1)])
    return une([faca(f, 4, 0.3).difference(une([corte(x - a * 0.7 + i * a * 0.34, y - b * 0.12, x - a * 0.45 + i * a * 0.34, y - b * 0.72, 1.0) for i in range(5)])), fios])


# As cenas. Cada uma devolve a tinta cheia e o tom mais claro.

def fogo_cone():
    """Mecha no centro, gravetos em cone com vão para o ar, e o fósforo por baixo, do lado de onde vem o vento."""
    x, y = 108, 87
    ninho = mecha(x, y, 17, 17)
    varas = une(feixe(x, y, 33, 62))
    fosforo = une([risco(47, 77.6, 71, 81.4, 2.2), chama(73, 82, 17, 0.34)])
    mao = talhar(une([parte([(-6, 66), (14, 69), (28, 73)], [19, 16, 13]), mancha([(24, 66), (36, 67), (47, 72.6), (53, 76), (51, 80.6), (43, 81), (36, 83), (27, 81)], 70)]), [corte(5, 60, 8, 79, 1.6), corte(33, 74, 49, 77.6, 1.2)], 4.6, 0.25)
    tinta = une([varas, separar(varas, fosforo, 1.2), mao, chao(6, 162, y + 1.4)])
    return tinta, une([separar(tinta, ninho, 1.3), vento(8, 24, 34), vento(34, 42, 26)])


def fogo_base():
    """Embaixo de lona alta: galhos lado a lado no chão molhado, e em cima deles a mecha e o cone de gravetos finos."""
    x = 86
    toras = une([faca(bola(x - 36 + i * 12, 82, 5.7), 4, 0.18).difference(une([bola(x - 36 + i * 12, 82, 3.3).difference(bola(x - 36 + i * 12, 82, 2.0))])) for i in range(7)])
    ninho = mecha(x, 75.6, 15, 14)
    varas = une(feixe(x, 75.6, 27, 44, 9, 2.6))
    lona = faca(Polygon([(18, 20), (30, 10), (142, 6), (156, 17), (142, 13.4), (86, 14.6), (30, 17)]), 8, 0.3)
    esteios = une([risco(18, 19, 8, 88, 1.8), risco(156, 17, 162, 88, 1.8)])
    pingos = une([gota(a, b, 2.5) for a, b in ((8, 8), (24, 3), (52, 3.4), (84, 2.6), (116, 2.6), (150, 5), (163, 12), (4, 30), (3, 52), (165, 34), (165, 58))])
    tinta = une([toras, varas, lona, esteios])
    poca = une([parte([(18, 90.6), (50, 92), (86, 90.6), (122, 92), (152, 90.6)], [0.6, 3.4, 3.8, 3.4, 0.6], 60), parte([(36, 96), (86, 97), (134, 96)], [0.6, 2.4, 0.6], 40)])
    return tinta, une([separar(tinta, ninho, 1.2), pingos, poca])


def abrigo_lona():
    """Corda entre duas árvores, na altura da cintura; lona por cima, presa no chão com estacas; o lado baixo contra o vento."""
    y0 = 70; topo = 38; perto, longe = 12, -11
    def p(x, y, z): return x - z * 1.15, y0 - y + z
    frente = Polygon([p(66, topo, 0), p(134, topo, 0), p(134, 0, perto), p(66, 0, perto)])
    dobras = [corte(*p(77, topo - 3, 0.8), *p(75, 3, perto - 1), 1.7), corte(*p(95, topo - 2, 0.6), *p(94, 9, perto - 3), 1.4), corte(*p(111, topo - 4, 1), *p(111, 2, perto - 1), 1.7), corte(*p(124, topo - 2, 0.6), *p(125, 12, perto - 4), 1.3)]
    pano = talhar(frente, dobras, 9, 0.35)
    fundo = Polygon([p(134, topo, 0), p(134, 0, longe), p(134, 0, perto)])
    arvores = une([tronco(40, 10, -4, 78), tronco(158, 10, -4, 78)])
    corda = une([risco(40, y0 - topo, 158, y0 - topo, 1.7), *[risco(x - 5.3, y0 - topo + d, x + 5.3, y0 - topo + d - 0.6, 1.7) for x in (40, 158) for d in (-2.6, 0, 2.6)]])
    estacas = une([une([risco(a, b, a - 5, b + 4.5, 1.3), parte([(a - 6.4, b - 1), (a - 3.6, b + 9)], [2.6, 1.6], 8)]) for a, b in (p(66, 0, perto), p(100, 0, perto), p(134, 0, perto))])
    tinta = une([pano, separar(pano, estacas, 0.0), corda.difference(pano.buffer(0.2)), separar(corda, arvores, 0.9).difference(pano.buffer(1.5))])
    ar = une([vento(2, 52, 24), vento(6, 70, 24)])
    chuva = une([risco(a, b, a - 3.4, b + 8, 1.2) for a, b in ((60, 6), (78, 16), (94, 5), (110, 15), (126, 6), (144, 17), (20, 8), (10, 24))])
    return tinta, une([separar(tinta, fundo, 1.4), separar(tinta, ar, 1.6), chuva, separar(tinta, chao(22, 164, 91.6), 1.2)])


def abrigo_mato():
    """Vara comprida apoiada numa árvore, varas dos dois lados formando costelas e, por cima, folhas secas, bem grosso."""
    arvore = tronco(26, 15, -4, 90)
    def cume(t): return 27 + (160 - 27) * t, 36 + (90 - 36) * t
    viga = vara(162, 91, 20, 33, 5.0)
    perto, atras = [], []
    for i in range(9):
        t = 0.05 + i * 0.085; x, y = cume(t); d = (90 - y) * 0.30
        perto.append(vara(x - d, 92, x + 1.4, y - 4, 3.4)); atras.append(vara(x + d * 0.9 + 3, 84, x + 1, y - 3, 2.4))
    costelas = une(perto)
    a, b = cume(0.50), cume(1.02)
    monte = mancha([(a[0] - 14, 94), (a[0] - 9, 78), (a[0] + 2, a[1] - 9), (a[0] + 16, a[1] - 7), (118, 66), (136, 76), (b[0] - 4, b[1] - 6), (b[0] + 4, 94)], 120)
    folhas = une([affinity.rotate(mancha([(x - 4.2, y), (x, y - 2.2), (x + 4.2, y), (x, y + 2.2)], 24), r, origin=(x, y)) for x, y, r in
                  ((86, 62, 40), (92, 72, -20), (84, 82, 62), (100, 66, 10), (102, 80, -48), (112, 73, 32), (114, 87, 8), (124, 80, -28), (126, 90, 30), (136, 86, -12), (147, 90, 24), (94, 90, 12), (80, 72, 80), (106, 90, 60))])
    monte = faca(monte, 5, 0.7).difference(folhas)
    tinta = une([separar(viga, arvore, 1.2), viga, separar(viga, costelas, 0.0)]).difference(monte.buffer(1.4))
    return une([tinta, chao(4, 164, 93)]), une([monte, separar(une([tinta, monte.buffer(0.2)]), une(atras), 1.3)])


def cama_de_folhas():
    """Forro grosso de folhas secas entre o corpo e o chão."""
    rosto = talhar(mancha([(14, 55), (14, 39), (17.4, 36), (19.4, 35.6), (21, 30.6), (24.4, 35), (29, 36.4), (32, 44), (30, 55)], 70), [corte(17.6, 39.6, 17.8, 44, 1.5), corte(25.6, 38, 25.8, 42.4, 1.3)], 3.4, 0.12)
    gorro = talhar(mancha([(5, 45), (6.4, 37), (12, 33.6), (17, 35), (18.4, 41), (17.6, 50), (15, 56), (8.6, 54)], 60), [corte(15.4, 36, 14.4, 54, 1.3)], 3.2, 0.18)
    manta = talhar(mancha([(31, 40), (40, 31), (58, 33), (88, 40), (120, 43), (144, 37), (154, 39), (158, 60), (120, 60.6), (70, 60.6), (32, 60)], 150), [corte(46, 36, 48, 58, 1.6), corte(66, 37, 71, 58, 1.7), corte(90, 44, 94, 58, 1.6), corte(113, 46, 117, 59, 1.7), corte(136, 43, 139, 58, 1.6)], 7, 0.35)
    forro = mancha([(4, 89), (5, 66), (30, 61.6), (80, 63), (124, 62.6), (136, 65), (139, 89)], 120)
    folhas = une([affinity.rotate(mancha([(x - 4.4, y), (x, y - 2.3), (x + 4.4, y), (x, y + 2.3)], 24), (i * 47) % 90 - 45, origin=(x, y)) for i, (x, y) in enumerate(((14, 71), (25, 79), (36, 70), (47, 81), (57, 71), (68, 80), (79, 71), (90, 81), (100, 71), (111, 80), (121, 70), (130, 79), (12, 84), (36, 85), (80, 85), (120, 86)))])
    tinta = une([manta, separar(manta, gorro, 1.2), medida(148, 65, 89, None), escrito("30 cm", 147, 99.4, 9.6), chao(4, 122, 91.4)])
    frente = une([manta, gorro])
    return tinta, une([separar(frente, rosto, 1.2), separar(une([frente, rosto]), faca(forro, 5, 0.6), 1.4).difference(folhas)])


def luz_do_dia():
    """Mão deitada, de braço esticado: os dedos cabem entre o horizonte e o sol. Cada dedo vale uns 15 minutos."""
    y0, h = 81, 11.6
    dedos = []
    for i in range(4):
        y = y0 - h * (i + 0.5); x = (60, 53, 55, 63)[i]
        dedos.append(faca(parte([(x, y), (x + 26, y - 0.3), (112, y + 0.2)], [h * 0.86, h * 0.93, h * 0.95], 30), 6, 0.2).difference(une([corte(x + 21, y - 4, x + 22, y + 4, 1.0), corte(x + 2.4, y - 2.8, x + 8, y - 2.6, 1.0)])))
    palma = mancha([(100, y0 - h * 4 + 1), (118, y0 - h * 4 + 1), (132, y0 - h * 3.6), (148, y0 - h * 3.0), (176, y0 - h * 3.0), (176, y0 - h * 0.7), (148, y0 - h * 0.6), (126, y0 - 0.6), (102, y0 - 0.6)], 120)
    polegar = parte([(140, y0 - h * 3.3), (124, y0 - h * 4.5), (106, y0 - h * 4.75)], [12, 9.6, 7.4], 40)
    mao = une([talhar(palma, [corte(116, y0 - 34, 120, y0 - 8, 1.6), corte(158, y0 - 35, 160, y0 - 8, 1.6)], 6, 0.25).difference(polegar.buffer(1.2)), faca(polegar, 5, 0.2), *[separar(bola(-50, -50, 1), d, 0) for d in dedos]])
    disco = sol(31, 21.5, 9.4, longe=0.5)
    serra = faca(mancha([(-6, 84), (12, 80.6), (30, 82), (50, 81), (84, 82.4), (120, 81.4), (150, 82.6), (176, 81), (176, 110), (-6, 110)], 90), 9, 0.4).difference(une([corte(12, 88, 40, 88.6, 1.5), corte(60, 90, 96, 89.4, 1.6), corte(112, 88, 146, 88.8, 1.5), corte(24, 95, 70, 95.6, 1.6), corte(90, 96, 140, 95.6, 1.6)]))
    cotas = une([risco(44, y0 - h * 4 + 0.6, 51, y0 - h * 4 + 0.6, 1.5), risco(44, y0 - h * 3, 51, y0 - h * 3, 1.5), risco(47.4, y0 - h * 4 + 0.6, 47.4, y0 - h * 3, 1.5)])
    tinta = une([mao, cotas, escrito("15 min", 23, y0 - h * 3 + 3.4, 11.4)])
    return tinta, une([disco, separar(tinta, serra, 1.2)])


def sombra():
    """De frente para o norte: a primeira marca da sombra à esquerda, a segunda à direita."""
    x, y = 84, 47
    haste = une([vara(x, y + 1, x + 0.6, 3, 4.2)])
    m1, m2 = (47, 71), (119, 69)
    sombras = une([parte([(x, y), ((x + a) / 2, (y + b) / 2), (a, b)], [3.4, 2.6, 1.4], 30) for a, b in (m1, m2)])
    pedras = une([faca(mancha([(a - 7, b + 4), (a - 5, b - 3.6), (a + 1, b - 5.4), (a + 6.6, b - 2), (a + 7, b + 4)], 40), 4, 0.3).difference(corte(a - 3, b - 1.6, a + 3, b - 2.2, 1.0)) for a, b in (m1, m2)])
    numeros = une([escrito("1", m1[0] - 14.5, m1[1] + 5, 15), escrito("2", m2[0] + 15.5, m2[1] + 5, 15)])
    linha = pontilhado(m1[0] + 10, m1[1] + 1.4, m2[0] - 10, m2[1] + 1.2, 1.8)
    pes = une([faca(mancha([(x + s * 6.4 - 3.4, 97), (x + s * 6.4 - 3.6, 90), (x + s * 7.4 - 3.4, 84), (x + s * 7.4 + 2.6, 83.6), (x + s * 6.4 + 3.6, 90), (x + s * 6.4 + 3.2, 97)], 40), 4, 0.2).difference(corte(x + s * 6.4 - 3.4, 91.4, x + s * 6.4 + 3.4, 91.2, 1.1)) for s in (-1, 1)])
    norte = une([seta(141, 8, -90, 30, 4.6), escrito("N", 152.6, 24, 17)])
    tinta = une([haste, pedras, numeros, linha, pes, norte])
    return tinta, une([separar(tinta, sombras, 0.8), sol(24, 18, 10), separar(une([haste, pedras]), chao(66, 102, y + 1.6), 1.2)])


def cruzeiro():
    """As estrelas no lugar certo: Cruzeiro do Sul, as duas guias, o braço maior esticado 4 vezes e meia e a descida até o horizonte."""
    px, py, k, eixo = 37, 68, 3.3, 8.0
    def ceu(ascensao, declinacao):
        r, a = (90 + declinacao) * k, math.radians(eixo + (ascensao - 12.483) * 15)
        return px + r * math.cos(a), py - r * math.sin(a)
    gama, alfa, beta, delta, epsilon = ceu(12.519, -57.1), ceu(12.443, -63.1), ceu(12.795, -59.7), ceu(12.252, -58.75), ceu(12.356, -60.4)
    guias = ceu(14.660, -60.83), ceu(14.064, -60.37)
    estrelas = une([estrela(*alfa, 5.6), estrela(*beta, 5.0), estrela(*gama, 4.8), estrela(*delta, 3.9), estrela(*epsilon, 2.0), *(estrela(*g, 6.0, 5) for g in guias)])
    dx, dy = alfa[0] - gama[0], alfa[1] - gama[1]; c = math.hypot(dx, dy); ux, uy = dx / c, dy / c
    marcas, fim = [], (alfa[0] + ux * c * 4.5, alfa[1] + uy * c * 4.5)
    for i in range(1, 5):
        a, b = alfa[0] + ux * c * i, alfa[1] + uy * c * i; marcas.append(risco(a - uy * 3.4, b + ux * 3.4, a + uy * 3.4, b - ux * 3.4, 1.7))
    linha = pontilhado(alfa[0] + ux * 7, alfa[1] + uy * 7, *fim, 1.7)
    bracos = une([pontilhado(gama[0] + ux * 5, gama[1] + uy * 5, alfa[0] - ux * 6, alfa[1] - uy * 6, 1.0, 2.4, 2.0), pontilhado(*beta, *delta, 1.0, 2.4, 2.0)])
    alvo = une([Point(*fim).buffer(4.2, 20).difference(Point(*fim).buffer(2.6, 20)), bola(*fim, 1.2)])
    desce = seta(fim[0], 89, 90, 89 - fim[1] - 6.4, 2.0)
    serra = faca(mancha([(-6, 91), (20, 88), (40, 89), (56, 90.4), (74, 89), (100, 86), (122, 85), (150, 88), (176, 86), (176, 112), (-6, 112)], 90), 8, 0.5).difference(une([corte(10, 94, 40, 94.6, 1.5), corte(76, 93, 110, 92, 1.5), corte(120, 92, 156, 93.4, 1.5)]))
    outras = une([estrela(a, b, t) for a, b, t in ((14, 14, 2.6), (34, 32, 2.0), (56, 10, 2.6), (72, 34, 1.8), (16, 50, 1.8), (90, 20, 2.0), (158, 12, 2.4), (150, 30, 1.8), (124, 74, 1.8), (92, 78, 2.0), (160, 72, 1.6), (62, 50, 1.6))])
    tinta = une([estrelas, linha, *marcas, alvo, desce, serra, escrito("S", fim[0] - 13, 84, 17)])
    return tinta, une([separar(tinta, bracos, 1.0), separar(tinta, outras, 2.0)])


def frasco(x, y0, y1, a, boca, agua=None):
    """Garrafa em pé, de contorno grosso; [agua] é a altura do líquido. Devolve o vidro e a água."""
    g = 2.0; ombro = y0 + (y1 - y0) * 0.30
    fora = mancha([(x - boca, y0), (x - boca, y0 + (y1 - y0) * 0.12), (x - a, ombro), (x - a, y1 - 2), (x - a + 2, y1), (x + a - 2, y1), (x + a, y1 - 2), (x + a, ombro), (x + boca, y0 + (y1 - y0) * 0.12), (x + boca, y0)], 160)
    dentro = fora.buffer(-g)
    return faca(fora, 5, 0.12).difference(dentro), (dentro.buffer(-1.0).intersection(box(0, agua, 168, 200)) if agua else Polygon())


def relogio(x, y, r=9):
    return une([Point(x, y).buffer(r, 24).difference(Point(x, y).buffer(r * 0.76, 24)), box(x - 0.8, y - r * 0.58, x + 0.8, y + 0.8), affinity.rotate(box(x - 0.8, y - r * 0.46, x + 0.8, y + 0.8), 120, origin=(x, y))])


def espelho():
    """O sol bate no espelho, e a mão aponta o reflexo para o avião."""
    vidro = affinity.rotate(faca(bola(70, 66, 9, 12.4), 4, 0.15), 28); luz = affinity.rotate(corte(67, 74, 67, 58, 2.0), 28, origin=(70, 66))
    mao = talhar(une([parte([(-6, 98), (24, 92), (44, 86)], [21, 17, 14]), mancha([(40, 79), (52, 77), (62, 72.6), (67, 74), (64, 79), (70, 80.6), (68, 85), (60, 88), (48, 93.6), (40, 93)], 90)]), [corte(14, 84, 18, 103, 1.7), corte(52, 82, 64, 79, 1.1), corte(53, 87, 64, 84, 1.0)], 4.6, 0.22)
    aviao = affinity.rotate(faca(une([mancha([(122, 24), (128, 20.6), (150, 20.4), (159, 23.4), (150, 26.8), (128, 27)], 80), Polygon([(143, 23), (133, 6), (128.6, 6), (134, 23)]), Polygon([(143, 25), (131, 41), (126.6, 41), (134, 25)]), Polygon([(127, 22.6), (120, 14.6), (117, 14.6), (121, 25)])]), 5, 0.15), -8, origin=(140, 24))
    vai = pontilhado(80, 59, 114, 34.4, 2.2, 5, 3.4); ponta = affinity.translate(affinity.rotate(Polygon([(0, 0), (-9.6, -5.6), (-9.6, 5.6)]), -36, origin=(0, 0)), 121, 29.4)
    tinta = une([vidro.difference(luz), separar(vidro, mao, 1.3), aviao, vai, ponta])
    return tinta, une([sol(24, 20, 10.6), pontilhado(38, 31.4, 60, 53, 1.8, 5, 3.4), separar(tinta, faca(mancha([(-6, 96), (60, 93), (110, 90), (140, 86.6), (176, 90), (176, 110), (-6, 110)], 80), 8, 0.4), 1.4)])


def letras_no_chao():
    """De cima: V, X e seta, com o traço seis vezes mais comprido que largo."""
    def traco(x0, y0, x1, y1, g=8.0): return faca(LineString([(x0, y0), (x1, y1)]).buffer(g / 2, cap_style="flat"), 6, 0.4)
    v = une([traco(14, 22, 31, 67), traco(48, 22, 31, 67)]); xis = une([traco(68, 22, 98, 66), traco(98, 22, 68, 66)])
    flecha = une([traco(114, 44, 152, 44), Polygon([(146, 30), (164, 44), (146, 58)])])
    cota = une([risco(5.6, 25.4, 21, 68, 1.6), risco(2.8, 26.4, 8.4, 24.4, 1.6), risco(18.2, 69, 23.8, 67, 1.6)])
    larga = une([risco(127, 65, 127, 73, 1.6), risco(135, 65, 135, 73, 1.6), risco(127, 69, 135, 69, 1.6)])
    haste = faca(box(127, 62, 135, 26), 6, 0.1)
    mato = une([corte(x, y, x + 1.6, y - 6, 1.5) for x, y in ((6, 14), (24, 12), (58, 13), (60, 52), (84, 15), (108, 20), (106, 72), (126, 14), (146, 16), (160, 24), (58, 84), (84, 86), (112, 90), (140, 88), (160, 78), (46, 92))])
    return une([v, xis, flecha, cota, escrito("6 m", 12, 82, 12)]), mato


def de_frente(x, y, maos):
    """Quem está em pé, de frente, com a cabeça em y e as mãos nos dois pontos dados. Devolve o corpo e o rosto."""
    rosto = faca(bola(x, y, 6.4, 7.6), 3, 0.12)
    corpo = une([box(x - 2.6, y + 6, x + 2.6, y + 12), mancha([(x - 3, y + 9.6), (x - 10.6, y + 13), (x - 10, y + 26), (x - 9.4, y + 42), (x + 9.4, y + 42), (x + 10, y + 26), (x + 10.6, y + 13), (x + 3, y + 9.6)], 100),
                 *[parte([(x + s * 5, y + 40), (x + s * 6.4, y + 58), (x + s * 7, y + 74)], [10, 8, 6.6]) for s in (-1, 1)], *[parte([(x + s * 5.6, y + 74), (x + s * 9, y + 75.4), (x + s * 13, y + 76)], [6, 5.6, 3.6], 14) for s in (-1, 1)]])
    bracos = [parte([(x + s * 8.6, y + 14.6), ((x + s * 8.6 + mx) / 2 + s * 1.2, (y + 14.6 + my) / 2), (mx, my)], [7.4, 6.4, 5]) for s, (mx, my) in zip((-1, 1), maos)]
    corpo = talhar(une([corpo, *bracos, *[bola(mx, my, 3.3) for mx, my in maos]]), [corte(x - 10, y + 40.4, x + 10, y + 40, 1.5), corte(x, y + 45, x, y + 72, 2.2)], 5, 0.22)
    return corpo, separar(corpo, rosto, 1.0)


def sinal_do_corpo():
    """Os dois braços para cima, em Y: sim. Um para cima e outro para baixo, em N: não."""
    sim, r1 = de_frente(44, 22, ((22, 4.6), (66, 4.6))); nao, r2 = de_frente(118, 22, ((97, 6), (140, 63)))
    return une([sim, r1, escrito("Y", 78, 40, 24), chao(6, 82, 98)]), une([nao, r2, escrito("N", 152, 40, 24), chao(92, 164, 98)])


def atravessar_rio():
    """De frente para a correnteza, com o cajado fincado adiante: dois apoios sempre no fundo."""
    rosto, cabelo = cabeca(70, 17, 8.4, 14)
    corpo = une([parte([(64, 30), (66, 25)], [9, 7.4], 10), parte([(64, 30), (60, 41), (60, 56)], [15, 17.6, 16]), parte([(59, 56), (64, 71), (58, 92)], [14, 11, 8]), parte([(60, 56), (76, 70), (80, 92)], [14, 11, 8])])
    corpo = talhar(corpo, [corte(52, 55, 69, 54.4, 1.6), corte(60, 62, 62, 78, 1.4), corte(70, 64, 77, 78, 1.3)], 5, 0.25)
    mochila = talhar(mancha([(55, 25), (46, 27), (41, 37), (43, 50), (52, 53), (54, 44), (53, 33)], 80), [corte(47, 31, 46, 47, 1.4)], 4.4, 0.2)
    cajado = vara(112, 93, 96, 12, 3.8)
    braco = une([faca(dobrado([(65, 33), (76, 44), (98, 33.6)], [8.4, 7, 5.6]), 4, 0.2), faca(dobrado([(63, 34), (78, 51), (100, 45.6)], [8.4, 7, 5.6]), 4, 0.2), bola(100, 32.6, 3.8), bola(102, 44.6, 3.8)])
    frente = une([braco, separar(braco, corpo, 1.2), separar(braco, cajado, 0.4)])
    gente = une([frente, separar(frente, cabelo, 1.0), separar(une([corpo, braco]), mochila, 1.3)])
    linha = mancha([(-6, 77), (20, 75), (44, 77.6), (70, 75.4), (96, 77.4), (124, 75), (150, 77), (176, 75), (176, 97), (-6, 97)], 200)
    agua = linha.difference(une([parte([(a, b), (a + c * 0.4, b - 1.8), (a + c * 0.7, b + 1.4), (a + c, b)], [0.6, 1.8, 1.8, 0.6], 30) for a, b, c in ((6, 84, 34), (120, 83, 36), (26, 91, 28), (88, 90, 22), (128, 91.4, 34))]))
    correnteza = une([seta(122, 64, 180, 26, 4.6), seta(134, 52, 180, 22, 4.0)])
    acima = gente.intersection(box(0, 0, 168, 76.6)); embaixo = gente.intersection(box(0, 76.6, 168, 100))
    return une([acima, embaixo, correnteza]), une([separar(gente, rosto, 1.0), separar(embaixo, agua, 1.5)])


def coar():
    """A sujeira assentada fica no fundo da vasilha; a água de cima passa por um pano limpo."""
    def virar(f): return affinity.rotate(f, 64, origin=(42, 34))
    casca = faca(virar(LineString([(25, 12), (28, 53), (56, 53), (59, 12)]).buffer(2.0, join_style="mitre", cap_style="flat")), 7, 0.12)
    dentro = virar(Polygon([(27, 12), (29.8, 51), (54.2, 51), (57, 12)])); beira = virar(Point(57, 12)).y
    agua = dentro.intersection(box(-20, beira, 90, 100)); lodo = dentro.intersection(virar(Polygon([(20, 55), (60, 55), (60, 34), (46, 46), (20, 49)])))
    fio = parte([(virar(Point(57, 13)).x - 3, beira + 1.6), (86, beira + 1.2), (98, 50), (102, 62)], [3.4, 4.4, 4.2, 3.8], 40)
    balde = faca(Polygon([(74, 62), (132, 62), (126, 97), (80, 97)]), 7, 0.2).difference(Polygon([(76.6, 58), (129.4, 58), (123.6, 94.6), (82.4, 94.6)]))
    pano = talhar(mancha([(66, 60), (74, 57.4), (88, 63), (103, 70), (118, 63), (132, 57.4), (140, 60), (138, 72), (132.6, 68), (131, 63.4), (118, 69), (103, 76.4), (88, 69), (75, 63.4), (73.4, 68), (68, 72)], 160), [corte(96, 69.4, 100, 74, 1.1), corte(110, 69, 106, 74, 1.1)], 4.4, 0.15)
    mao = talhar(une([parte([(-8, 74), (6, 64), (16, 56)], [16, 13.4, 11]), mancha([(10, 60), (12, 50), (15, 41), (20, 36), (23.4, 38), (21, 45), (26, 50), (36, 55), (35.6, 59), (26, 60), (18, 62)], 90)]), [corte(1, 60, 9, 73, 1.4)], 4, 0.2)
    tinta = une([separar(mao, casca, 1.2), mao, separar(pano, balde, 1.0), pano, separar(une([mao, casca]), lodo, 1.0), chao(62, 146, 97.0)])
    return tinta, une([separar(tinta, agua.difference(lodo), 1.0), separar(tinta, fio, 0.9), gota(103, 82.4, 2.0), Polygon([(83, 88), (123, 88), (122.4, 93.6), (83.6, 93.6)])])


def ferver():
    """Fervura forte por 5 minutos."""
    x = 62
    panela = talhar(mancha([(x - 32, 40), (x + 32, 40), (x + 31, 66), (x + 27, 71), (x - 27, 71), (x - 31, 66)], 120), [corte(x - 24, 48, x - 23, 64, 1.7), corte(x + 25, 47, x + 24, 63, 1.5)], 7, 0.25)
    borda = faca(box(x - 36, 36.4, x + 36, 41.4), 7, 0.2); alcas = [faca(parte([(x + s * 32, 47), (x + s * 42, 47), (x + s * 42, 54), (x + s * 31.6, 54)], [3.4, 3.4, 3.4, 3.4]), 4, 0.15) for s in (-1, 1)]
    bolhas = une([bola(x + a, b, r) for a, b, r in ((-22, 31, 3.2), (-11, 28.6, 4.2), (1, 31, 3.4), (12, 27.6, 4.0), (23, 31, 3.0), (-16, 21.6, 2.2), (7, 21, 2.4))]).difference(une([bola(x + a, b, r) for a, b, r in ((-11, 28.6, 2.2), (12, 27.6, 2.1))]))
    vapor = une([parte([(x + a, 16), (x + a + 4, 10), (x + a - 3, 4), (x + a + 2, -3)], [0.8, 2.6, 2.4, 0.8], 40) for a in (-18, 2, 21)])
    fogo = une([chama(x + a, 93, h, v) for a, h, v in ((-20, 17, 0.1), (-7, 19, -0.08), (7, 19, 0.08), (20, 17, -0.1))])
    return une([panela, borda, *alcas, bolhas, relogio(132, 30, 13), escrito("5 min", 133, 68, 18), chao(12, 112, 93.6)]), une([vapor, fogo])


def gotas():
    """Um litro de água, duas gotas, 30 minutos de espera."""
    vidro, agua = frasco(62, 42, 96, 16, 6.4, 58)
    conta = une([faca(mancha([(57, -8), (67, -8), (68, 7), (65, 12), (59, 12), (56, 7)], 60), 4, 0.12), faca(Polygon([(59.4, 12.6), (64.6, 12.6), (63.2, 23), (60.8, 23)]), 5, 0.1)])
    mao = talhar(une([parte([(-12, 38), (14, 24), (30, 15), (42, 8)], [19, 16, 13, 10]), mancha([(37, 6), (47, 0), (57.4, 0), (58, 4), (50, 6), (59.6, 7), (59, 11), (50, 12), (44, 14)], 70)]), [corte(26, 11, 32, 23, 1.4)], 4, 0.2)
    pingos = une([gota(62, 30, 2.7), gota(62, 51, 2.7)])
    tinta = une([vidro, separar(mao, conta, 1.0), mao, pingos, relogio(126, 26, 12), escrito("30 min", 127, 61, 16), escrito("1 L", 30, 80, 16), chao(24, 104, 96.6)])
    return tinta, separar(pingos, agua, 1.2)


def garrafa_ao_sol():
    """Garrafa transparente deitada no sol forte, por pelo menos 5 horas."""
    vidro, agua = frasco(0, 0, 92, 15.4, 5.2, 14)
    def deitar(f): return affinity.translate(affinity.rotate(f, 90, origin=(0, 0)), 118, 74)
    tampa = faca(box(119, 68.4, 126, 79.6), 4, 0.12)
    frisos = une([box(a, 58, a + 1.3, 90) for a in (44, 58, 72)])
    brilho = corte(36, 65, 84, 64, 2.4)
    raios = une([seta(a, b, 62, 17, 3.2) for a, b in ((58, 52), (80, 52), (102, 52))])
    return une([deitar(vidro), tampa, frisos.intersection(deitar(vidro).convex_hull), sol(34, 24, 12.4), raios, escrito("5 h", 139, 36, 22)]), une([deitar(agua).difference(une([brilho, frisos.buffer(0.8)])), chao(14, 154, 91)])


def lona_de_chuva():
    """Lona com um lado mais baixo: a chuva escorre para a vasilha."""
    lona = talhar(Polygon([(22, 22), (92, 16), (126, 52), (112, 56), (46, 50)]), [corte(38, 27, 60, 46, 1.6), corte(58, 24, 84, 47, 1.7), corte(78, 22, 106, 48, 1.6)], 8, 0.35)
    esteios = [vara(a, b, c, d, 3.2) for a, b, c, d in ((20, 88, 22, 18), (94, 84, 92, 12), (47, 92, 46, 46))]
    fio = parte([(118, 54), (124, 58), (126, 66), (126, 76)], [3.2, 3.8, 3.8, 3.4], 30)
    balde = faca(Polygon([(108, 74), (144, 74), (140, 96), (112, 96)]), 6, 0.2).difference(Polygon([(111, 76.6), (141, 76.6), (140.4, 81), (111.6, 81)]))
    chuva = une([risco(a, b, a - 3.2, b + 8, 1.3) for a, b in ((14, 4), (34, 8), (52, 3), (72, 6), (92, 0), (110, 10), (128, 4), (148, 12), (160, 2), (138, 28), (158, 34), (8, 32), (116, 30))])
    corre = une([seta(100, 47, 47, 26, 3.6)])
    tinta = une([lona.difference(corre.buffer(1.4)), *[separar(lona, e, 1.0) for e in esteios], balde, chao(8, 164, 96.4)])
    return tinta, une([chuva, separar(tinta, fio, 0.8), corre, Polygon([(112, 77.4), (140, 77.4), (139.6, 80.4), (112.4, 80.4)])])


def rio_seco():
    """De cima: no leito seco, o buraco vai na parte de fora da curva."""
    leito = parte([(-14, 22), (34, 20), (84, 40), (104, 72), (100, 120)], [30, 31, 33, 32, 31], 120)
    areia = talhar(leito, [corte(8, 17, 34, 17.6, 1.5), corte(44, 30, 66, 38, 1.5), corte(20, 27, 40, 28, 1.3), corte(76, 52, 88, 66, 1.4), corte(92, 78, 93, 96, 1.5), corte(104, 88, 103, 99, 1.3)], 8, 0.5)
    pedras = une([faca(bola(a, b, r, r * 0.8), 3, 0.2) for a, b, r in ((52, 42, 3.0), (68, 47, 2.4), (84, 76, 2.8), (22, 12, 2.4), (90, 92, 2.0))])
    cova = une([faca(bola(103, 49, 9.6, 7.6), 4, 0.25).difference(bola(103, 49, 6.6, 4.8)), bola(103, 50, 4.4, 2.6)])
    terra = une([faca(bola(a, b, r, r * 0.7), 3, 0.15) for a, b, r in ((116, 42, 3.4), (119.6, 47.4, 2.4), (112.6, 38, 2.2))])
    pa = affinity.rotate(une([box(-1.5, -40, 1.5, 0), box(-6, -42.4, 6, -39), mancha([(-5.6, -1), (5.6, -1), (5.4, 9), (0, 15), (-5.4, 9)], 50)]), 48, origin=(0, 14)); pa = affinity.translate(pa, 105, 33)
    moitas = une([mancha([(a - r, b), (a - r * 0.7, b - r * 0.9), (a, b - r * 1.2), (a + r * 0.8, b - r * 0.8), (a + r, b), (a, b + r * 0.3)], 40) for a, b, r in ((20, 60, 7), (48, 74, 9), (30, 88, 6), (142, 78, 9), (152, 58, 6), (66, 92, 5), (134, 94, 5), (74, 10, 6), (108, 10, 5))])
    tinta = une([cova, terra, separar(cova, faca(pa, 6, 0.12), 1.0)])
    return tinta, une([separar(tinta, areia.difference(pedras.buffer(0.9)), 1.6), pedras, moitas])


def curvas_de_nivel():
    """O mesmo morro no mapa e de lado: linhas juntas, subida forte; linhas afastadas, terreno quase plano."""
    alturas = [(22, 156, 21), (30, 128, 16), (37, 102, 11.4), (43, 78, 7)]
    linhas = []
    for a, b, h in alturas:
        m = mancha([(a, 24), (a + (b - a) * 0.10, 24 - h * 0.86), (a + (b - a) * 0.42, 24 - h), (a + (b - a) * 0.86, 24 - h * 0.62), (b, 24), (a + (b - a) * 0.86, 24 + h * 0.66), (a + (b - a) * 0.42, 24 + h), (a + (b - a) * 0.10, 24 + h * 0.8)], 120)
        linhas.append(m.difference(m.buffer(-1.9)))
    y0 = 94; degraus = [94, 83, 74, 65.4]
    morro = mancha([(8, y0), (22, y0 - 1), (30, 83), (37, 74), (43, 65.4), (54, 58), (66, 60), (78, 65.4), (102, 74), (128, 83), (156, y0 - 1), (164, y0), (164, 110), (8, 110)], 200).intersection(box(0, 0, 168, 96.6))
    morro = talhar(morro, [corte(60, 66, 52, 90, 1.5), corte(76, 72, 90, 90, 1.5), corte(100, 80, 122, 92, 1.4), corte(40, 80, 34, 91, 1.4)], 9, 0.25)
    fios = une([pontilhado(x, 25, x, y - 2.0, 1.0, 2.6, 2.6) for (a, b, _), y in zip(alturas, degraus) for x in (a + 0.9, b - 0.9)])
    tinta = une([*linhas])
    return tinta, une([morro, separar(tinta, fios, 1.0)])


def terremoto():
    """De joelhos embaixo de mesa firme, uma mão na perna da mesa e o outro braço em cima da cabeça e da nuca."""
    mesa = une([faca(box(20, 14, 148, 23), 9, 0.25), *[faca(Polygon([(a, 22), (a + 8, 22), (a + 7, 92), (a + 1, 92)]), 8, 0.25) for a in (27, 133)]]).difference(une([corte(30, 18.4, 74, 18.8, 1.4), corte(84, 18, 138, 18.6, 1.4)]))
    rosto, cabelo = cabeca(103, 55, 9.6, 48)
    corpo = une([parte([(94, 56), (84, 50), (66, 54), (52, 68)], [13, 18, 21, 20]), parte([(52, 70), (64, 82), (84, 84)], [19, 15, 12]), parte([(82, 87), (64, 88), (46, 88.6)], [9, 9, 7.6]), parte([(47, 88), (41, 85), (38, 90)], [7, 6.4, 4], 16)])
    corpo = talhar(corpo, [corte(58, 60, 82, 48, 1.6), corte(60, 68, 82, 58, 1.5), corte(56, 80, 78, 83.4, 1.3)], 5, 0.25)
    em_cima = faca(une([dobrado([(84, 48), (96, 37), (113, 44)], [9.4, 8, 6.4]), bola(115.6, 47, 4.0)]), 4, 0.2)
    segura = faca(une([dobrado([(88, 62), (104, 76), (130, 68)], [9, 7.4, 5.8])]), 4, 0.2); mao = une([segura, faca(mancha([(127, 62), (136, 61), (144, 63), (145, 67), (143, 72), (134, 73), (127, 71)], 50), 4, 0.15).difference(une([corte(135, 64.6, 144, 65, 0.9), corte(135, 68.4, 143, 68.8, 0.9)]))])
    bracos = une([em_cima, mao]); gente = une([bracos, separar(bracos, cabelo, 1.0), separar(une([bracos, cabelo]), corpo, 1.2)])
    treme = une([parte([(x, 34), (x + d * 3.4, 42), (x - d * 2, 50), (x + d * 3.4, 58), (x, 66)], [0.8, 2.4, 2.4, 2.4, 0.8], 50) for x, d in ((14, -1), (6, -1), (154, 1), (162, 1))])
    cacos = une([faca(Polygon([(a, b), (a + r * 1.6, b - r * 0.3), (a + r * 1.2, b + r), (a - r * 0.2, b + r * 0.8)]), 3, 0.15) for a, b, r in ((40, 3, 4), (74, 5.6, 3), (104, 2, 4.4), (132, 6, 2.8))])
    return une([gente, separar(gente, mesa, 1.4), chao(6, 162, 93.4)]), une([separar(gente, rosto, 1.0), treme, cacos])


def fumaca():
    """Abaixado, com a boca coberta, embaixo da fumaça."""
    rosto, cabelo = cabeca(116, 58, 9.2, 4)
    corpo = une([parte([(107, 66), (98, 64), (78, 60), (60, 62)], [11, 17, 18, 19]), parte([(60, 64), (64, 78), (66, 88)], [17, 13, 10]), parte([(66, 90), (52, 91), (38, 91.4)], [9.4, 8.4, 7]), parte([(39, 91), (33, 87.6), (30, 92)], [7, 6.4, 4], 16)])
    corpo = talhar(corpo, [corte(66, 57, 92, 59.6, 1.6), corte(58, 68, 61, 84, 1.5), corte(68, 66, 90, 68.4, 1.4)], 5, 0.25)
    apoio = faca(une([dobrado([(100, 68), (104, 80), (106, 90)], [9, 7.6, 5.8]), mancha([(102, 88), (110, 88), (117, 91), (117, 94), (102, 94)], 40)]), 4, 0.2)
    pano = talhar(mancha([(119, 59.6), (127, 58), (131, 62), (130, 69), (124, 72), (118, 68)], 60), [corte(122, 61, 124, 69, 1.0)], 3.4, 0.15)
    tapa = faca(une([dobrado([(101, 66), (113, 79), (124, 70)], [8.4, 7, 5.4]), bola(125.6, 67, 3.9)]), 4, 0.2)
    frente = une([tapa, separar(tapa, pano, 1.0)]); gente = une([frente, separar(frente, cabelo, 0.8), separar(tapa, apoio, 1.2), separar(une([frente, apoio, cabelo]), corpo, 1.2)])
    nuvem = mancha([(-8, -8), (176, -8), (176, 26), (162, 35), (148, 29), (134, 36), (118, 29), (102, 37), (84, 30), (66, 38), (48, 30), (32, 37), (16, 29), (4, 34), (-8, 27)], 260)
    nuvem = talhar(nuvem, [parte([(a, b), (a + 7, b - 2.6), (a + 14, b + 1.6), (a + 21, b - 0.6)], [0.6, 2.2, 2.2, 0.6], 30) for a, b in ((4, 12), (36, 18), (66, 10), (96, 19), (128, 12), (20, 25), (82, 27), (138, 23), (112, 3), (46, 3))], 7, 0.35)
    return une([gente, seta(158, 72, 0, 20, 5.0), chao(8, 162, 95)]), une([nuvem, separar(gente, rosto, 0.9)])


def tampa():
    """A tampa, posta de lado por cima, abafa o fogo da panela. Água, nunca."""
    x = 66
    panela = talhar(mancha([(x - 34, 60), (x + 34, 60), (x + 32, 82), (x + 27, 88), (x - 27, 88), (x - 32, 82)], 120), [corte(x - 25, 67, x - 23, 82, 1.7), corte(x + 26, 66, x + 24, 81, 1.5)], 7, 0.25)
    cabo = faca(Polygon([(x - 33, 64), (x - 33, 71), (x - 62, 68), (x - 62, 62)]), 6, 0.2)
    disco = affinity.rotate(une([faca(mancha([(x - 37, 47), (x - 28, 40.6), (x, 37.6), (x + 28, 40.6), (x + 37, 47)], 80), 6, 0.2), box(x - 37, 46, x + 37, 49.4)]), 15, origin=(x + 36, 48)).difference(affinity.rotate(corte(x - 22, 43.4, x + 14, 41, 1.4), 15, origin=(x + 36, 48)))
    disco = affinity.translate(disco, 0, 7.6)
    fogo = une([chama(x + a, 59.6, h, v) for a, h, v in ((-29, 34, -0.42), (-15, 19, -0.3), (-2, 12, -0.3))])
    mao = talhar(une([parte([(150, -8), (120, 10), (92, 26)], [19, 16, 13]), mancha([(97, 19), (86, 20), (74, 26), (63, 34), (60, 41), (64, 43.6), (70, 38), (76, 40), (86, 36), (97, 33)], 100)]), [corte(134, -4, 142, 8, 1.7), corte(70, 33, 82, 28, 1.1)], 4.4, 0.22)
    tinta = une([panela, cabo, separar(mao, separar(panela, disco, 1.0), 1.2), mao, seta(124, 60, 90, 19, 4.8), chao(4, 160, 92.6)])
    return tinta, separar(tinta, fogo, 1.6)


def garrafa_de_luz():
    """A garrafa de água em cima da lanterna espalha a luz pela sala."""
    x = 84
    vidro, agua = frasco(x, 8, 62, 13.6, 5.0, 24); tampa_ = faca(box(x - 5.6, 3.6, x + 5.6, 8.6), 4, 0.12)
    lanterna = une([talhar(Polygon([(x - 13, 63.6), (x + 13, 63.6), (x + 12, 72), (x + 7.4, 76), (x - 7.4, 76), (x - 12, 72)]), [corte(x - 10, 68, x + 10, 68, 1.2)], 6, 0.15), talhar(box(x - 7, 77, x + 7, 95), [corte(x - 3, 80, x - 3, 93, 1.2), corte(x + 2.6, 80, x + 2.6, 93, 1.2)], 6, 0.15)])
    raios = []
    for lado in (-1, 1):
        for a in (-52, -26, 0, 26):
            r = math.radians(a); raios.append(Polygon([(x + lado * (22 * math.cos(r) - 2.4 * math.sin(r)), 38 + 22 * math.sin(r) + 2.4 * math.cos(r)), (x + lado * (22 * math.cos(r) + 2.4 * math.sin(r)), 38 + 22 * math.sin(r) - 2.4 * math.cos(r)), (x + lado * 62 * math.cos(r), 38 + (50 if a < 0 else 62) * math.sin(r))]))
    return une([vidro, tampa_, lanterna, chao(20, 148, 95.6)]), une([agua.difference(corte(x - 8, 30, x - 8, 54, 2.0)), *raios])


def torneira():
    """Garrafa pendurada, com um furinho: um fio de água basta para lavar as mãos."""
    x = 66
    vidro, agua = frasco(x, 16, 62, 13, 5.0, 28); tampa_ = faca(box(x - 6, 11, x + 6, 16.8), 4, 0.12)
    galho = vara(-6, 5.6, 150, 1.4, 5.4); corda = une([risco(x - 4.6, 19, x - 1, 4, 1.5), risco(x + 4.6, 19, x + 1, 4, 1.5), risco(x - 5.6, 19.4, x + 5.6, 19.4, 1.7)])
    furo = bola(x + 13.2, 56, 1.3)
    fio = parte([(x + 13.6, 56), (x + 20, 57.4), (x + 24.6, 63), (x + 26, 71)], [1.6, 2.4, 2.4, 2.2], 30)
    def mao(lado):
        f = une([parte([(168, 98 if lado > 0 else 84), (140, 88 if lado > 0 else 79), (122, 83 if lado > 0 else 76)], [15, 12.6, 10.6]), mancha([(126, 71 if lado < 0 else 78), (112, 70 if lado < 0 else 79), (98, 72.6 if lado < 0 else 80), (84, 77 if lado < 0 else 82), (84.6, 80.6 if lado < 0 else 86), (98, 81 if lado < 0 else 89), (112, 82 if lado < 0 else 90), (126, 81.6 if lado < 0 else 89)], 90)])
        return talhar(f, [corte(92, 77.4 if lado < 0 else 84, 110, 75.6 if lado < 0 else 83.6, 1.1)], 4.4, 0.2)
    atras, frente = mao(-1), mao(1)
    pingos = une([gota(a, b, 2.0) for a, b in ((92, 95), (102, 97), (113, 95))])
    tinta = une([separar(corda, vidro, 0.6).difference(furo), tampa_.difference(corda.buffer(0.5)), corda, separar(corda, galho, 0.8), frente, separar(frente, atras, 1.4), pingos])
    return tinta, une([agua, separar(tinta, fio, 0.8)])


def corrente():
    """De cima: a faixa que puxa entre as ondas. O caminho sai de lado e só depois volta para a areia."""
    onda = lambda x, y, c: une([parte([(x, y + 3), (x + c * 0.22, y - 1.6), (x + c * 0.5, y + 1.6), (x + c * 0.78, y - 1.6), (x + c, y + 3)], [0.8, 3.6, 4.6, 3.6, 0.8], 50), parte([(x + 4, y + 8.4), (x + c * 0.5, y + 6.2), (x + c - 4, y + 8.4)], [0.6, 1.7, 0.6], 30)])
    ondas = une([onda(x, y, c) for x, y, c in ((-8, 14, 52), (-4, 36, 50), (-10, 58, 58), (120, 14, 54), (124, 62, 52))])
    areia = talhar(mancha([(-8, 86), (22, 82), (56, 85), (84, 80), (112, 85), (146, 82), (176, 86), (176, 108), (-8, 108)], 160), [corte(a, b, a + 12, b + 0.3, 1.4) for a, b in ((10, 90), (40, 94), (72, 91), (104, 95), (136, 91), (26, 97))])
    puxa = une([seta(x, y, 270, c, 4.0) for x, y, c in ((60, 54, 25), (86, 52, 25), (60, 5, 21), (100, 3, 16))])
    gente = une([bola(86, 36, 4.6), faca(parte([(79, 37), (69, 38.6), (61, 38)], [6.4, 6.2, 4.6], 24), 4, 0.15), faca(dobrado([(79, 34), (84, 26), (93, 25)], [3.8, 3.4, 2.6]), 3, 0.12), faca(dobrado([(78, 40), (74, 46), (66, 47)], [3.8, 3.4, 2.6]), 3, 0.12)])
    ida = une([pontilhado(95, 36, 134, 37, 2.6, 5, 4), pontilhado(136, 41, 144, 68, 2.6, 5, 4), seta(146.6, 80, 73, 13, 4.2)])
    tinta = une([gente, ida])
    return tinta, separar(tinta, une([ondas, areia, puxa]), 2.0)


def carrapato():
    """A pinça pega rente à pele, e não na barriga dele. Depois, puxar reto para cima."""
    pele = talhar(mancha([(-8, 78), (30, 74), (64, 73), (100, 75), (140, 73), (176, 77), (176, 110), (-8, 110)], 160), [corte(a, b, a + 16, b + 0.4, 1.5) for a, b in ((6, 85), (40, 90), (84, 84), (118, 91), (146, 84))])
    corpo = affinity.rotate(faca(bola(52, 50, 19, 13.4), 4, 0.25), 38, origin=(52, 50)).difference(une([parte([(41, 42), (50, 48), (58, 57)], [0.6, 1.8, 0.6], 24), parte([(48, 37), (57, 44), (65, 53)], [0.6, 1.6, 0.6], 24)]))
    boca = parte([(63, 61), (67, 68), (69, 77)], [7.4, 5.4, 2.4], 20)
    pernas = une([dobrado(ps, [2.6, 2.3, 1.5]) for ps in ([(56, 62), (48, 69), (44, 73)], [(50, 62), (39, 66), (34, 73)], [(66, 58), (75, 55), (80, 61)], [(65, 53), (76, 46), (84, 50)])])
    cima = faca(parte([(176, 26), (138, 36), (104, 53), (72, 68.4)], [7.4, 8.4, 6.6, 2.8], 60), 7, 0.2); baixo = faca(parte([(176, 48), (142, 57), (108, 66), (72, 71.6)], [7.4, 8.0, 6.0, 2.6], 60), 7, 0.2)
    pinca = une([cima, baixo]).difference(une([corte(146, 34, 124, 43, 1.4), corte(150, 55, 126, 61.6, 1.4)])).difference(boca.buffer(0.5))
    bicho = une([corpo, separar(corpo, une([boca, pernas]), 0.2)])
    tinta = une([pinca, seta(110, 9, 270, 25, 5.4)])
    return tinta, une([separar(pinca, bicho, 1.3), separar(une([pinca, bicho]), pele, 1.4)])


def carro_na_agua():
    """O carro boia de bico para baixo. A pessoa sai pelo vidro aberto, e não pela porta."""
    lataria = Polygon([(18, 62), (21, 50), (44, 46), (58, 28), (100, 27), (118, 45), (146, 50), (151, 63), (149, 69), (18, 69)])
    vidros = une([Polygon([(50, 45), (61, 32.4), (76, 32), (76, 45)]), Polygon([(81, 45), (81, 32), (98, 31.6), (111, 45)])])
    rodas = une([bola(45, 69, 11), bola(123, 69, 11)])
    carro = une([talhar(lataria, [corte(78.5, 46, 78.5, 66, 1.3), corte(84, 51, 92, 51, 1.8), corte(24, 57, 40, 56.4, 1.4)], 8, 0.25).difference(une([vidros, rodas.buffer(1.8)])), rodas.difference(une([bola(45, 69, 4.4), bola(123, 69, 4.4)]))])
    carro = affinity.translate(affinity.rotate(carro, 11, origin=(84, 55)), -4, 8)
    rosto, cabelo = cabeca(98, 20, 8.6, -8)
    corpo = faca(parte([(97, 30), (92, 38), (87, 52)], [12, 15, 14], 30), 5, 0.2)
    braco = une([faca(dobrado([(98, 33), (112, 31), (121, 19)], [7.4, 6.4, 5]), 4, 0.2), bola(122.4, 16.4, 3.4)]); outro = une([faca(dobrado([(93, 34), (80, 38), (74, 47)], [7.4, 6.2, 5]), 4, 0.2), bola(73, 49.6, 3.4)])
    gente = une([braco, outro, separar(une([braco, outro]), corpo, 1.0), cabelo, separar(une([braco, corpo]), rosto, 0.8)])
    linha = mancha([(-8, 63), (18, 60.6), (42, 63.4), (68, 61), (94, 63.6), (120, 61), (146, 63.6), (176, 61), (176, 110), (-8, 110)], 200)
    agua = linha.difference(une([parte([(a, b), (a + c * 0.4, b - 1.8), (a + c * 0.7, b + 1.4), (a + c, b)], [0.6, 1.8, 1.8, 0.6], 30) for a, b, c in ((4, 74, 26), (132, 74, 30), (16, 92, 34), (70, 93, 30), (118, 90, 36))]))
    fora, dentro = carro.intersection(box(0, 0, 168, 62)), carro.intersection(box(0, 62, 168, 110))
    gente = gente.intersection(box(0, 0, 168, 55))
    return une([gente, seta(146, 12, -34, 24, 5.4)]), une([separar(gente, fora, 1.6), agua.difference(dentro.buffer(1.0)), dentro.difference(dentro.buffer(-1.8))])


def pontos_de_escara():
    """Deitado de costas: onde o osso aperta a pele contra a cama. Nuca, ombro, cotovelo, fim das costas e calcanhar."""
    corpo, rosto, cabelo = de_costas(); gente = affinity.translate(une([corpo, rosto, cabelo]), 0, -29)
    pontos = une([bola(x, y, 3.9) for x, y in ((14, 59), (33, 61.6), (57, 63.6), (88, 64), (149, 62.6))])
    setas = une([seta(x, 73.5, 270, 17, 4.4) for x in (14, 33, 57, 88, 149)])
    colchao = talhar(box(2, 66.6, 166, 70.6), [corte(a, 68.6, a + 18, 68.6, 1.2) for a in (8, 40, 72, 104, 136)], 9, 0.2)
    return une([pontos, setas]), une([separar(pontos, gente, 1.5), colchao])


DESENHOS = dict(fogo_cone=fogo_cone, fogo_base=fogo_base, abrigo_lona=abrigo_lona, abrigo_mato=abrigo_mato, cama_de_folhas=cama_de_folhas, luz_do_dia=luz_do_dia, sombra=sombra, cruzeiro=cruzeiro,
                espelho=espelho, letras_no_chao=letras_no_chao, sinal_do_corpo=sinal_do_corpo, atravessar_rio=atravessar_rio, coar=coar, ferver=ferver, gotas=gotas, garrafa_ao_sol=garrafa_ao_sol, lona_de_chuva=lona_de_chuva,
                rio_seco=rio_seco, curvas_de_nivel=curvas_de_nivel, terremoto=terremoto, fumaca=fumaca, tampa=tampa, garrafa_de_luz=garrafa_de_luz, torneira=torneira,
                corrente=corrente, carrapato=carrapato, carro_na_agua=carro_na_agua, pontos_de_escara=pontos_de_escara)
