"""As gravuras dos temas e das telas vazias, no mesmo traço da cena: 96 x 96, com a tinta e um realce mais claro."""
import math

from cena import corte, faca, sorte
from shapely import affinity
from shapely.geometry import LineString, MultiPoint, Point, Polygon, box
from shapely.ops import unary_union as une


def curva(pontos, n=60):
    """Catmull-Rom pelos pontos."""
    ps = [pontos[0], *pontos, pontos[-1]]
    s = []
    for i in range(1, len(ps) - 2):
        p0, p1, p2, p3 = ps[i - 1:i + 3]
        for k in range(n // (len(ps) - 3)):
            t = k / (n // (len(ps) - 3))
            s.append(tuple(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3) for a, b, c, d in zip(p0, p1, p2, p3)))
    s.append(pontos[-1])
    return s


def fita(pontos, larguras):
    """Corpo de largura variável ao longo de uma curva."""
    n = len(pontos)
    def g(t):
        i = t * (len(larguras) - 1); a = int(i); b = min(a + 1, len(larguras) - 1)
        return larguras[a] + (larguras[b] - larguras[a]) * (i - a)
    return une([MultiPoint([pontos[i], pontos[i + 1]]).convex_hull.buffer((g(i / (n - 1)) + g((i + 1) / (n - 1))) / 4) for i in range(n - 1)])


def coracao():
    ps = []
    for i in range(80):
        t = 2 * math.pi * i / 80
        ps.append((48 + 1.62 * 16 * math.sin(t) ** 3, 45 - 1.62 * (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))))
    c = faca(Polygon(ps), 5, 0.35)
    cruz = une([box(44.0, 36.0, 52.0, 60.5), box(35.8, 44.2, 60.2, 52.2)])
    cruz = faca(cruz, 4.2, 0.25)
    cavas = [corte(65.5 - i * 5.0, 55.5 + i * 4.6, 70.0 - i * 5.4, 46.5 + i * 4.5, 1.9) for i in range(5)]
    cavas += [corte(27.2 + i * 1.4, 31 + i * 5.6, 31.4 + i * 1.6, 37.5 + i * 5.6, 1.5) for i in range(3)]
    raios = []
    for i in range(20):
        a = 2 * math.pi * i / 20 - math.pi / 2
        p = LineString([(48, 45), (48 + 90 * math.cos(a), 45 + 90 * math.sin(a))]).intersection(c.buffer(4.2).boundary)
        q = p if p.geom_type == 'Point' else list(p.geoms)[-1]
        r = 10 if i % 2 == 0 else 6
        raios.append(corte_ponta(q.x, q.y, a, r, 2.7 if i % 2 == 0 else 2.0))
    return c.difference(une([cruz, *cavas])), une(raios)


def corte_ponta(x, y, a, r, g):
    nx, ny = -math.sin(a) * g / 2, math.cos(a) * g / 2
    return Polygon([(x + nx, y + ny), (x + r * math.cos(a), y + r * math.sin(a)), (x - nx, y - ny)])


def cobra():
    p = curva([(80, 84), (60, 87), (33, 83), (20, 72), (32, 61), (55, 60), (74, 53), (75, 40), (58, 34), (39, 34), (27, 26), (32, 15), (45, 13)], 180)
    corpo = fita(p, [1.6, 6, 9.5, 11.5, 12.5, 13, 13, 12.5, 12, 11, 10, 8.4, 7.6])
    cabeca = Polygon([(41, 7.2), (52, 5.6), (62, 8.8), (67, 13.4), (62.4, 18.0), (52, 20.4), (41, 19)]).buffer(1.2, join_style='round')
    c = faca(une([corpo, cabeca]), 5, 0.3)
    linha = LineString(p); cavas = []
    n = 15
    for i in range(1, n):
        t = 0.07 + 0.83 * i / n
        q = linha.interpolate(t, normalized=True); r = linha.interpolate(t + 0.004, normalized=True)
        a = math.atan2(r.y - q.y, r.x - q.x)
        k = 4.0 if i > 2 else 2.6
        lado = 1 if i % 2 else -1
        tri = Polygon([(-k * 0.95, lado * k * 1.6), (0, -lado * k * 0.15), (k * 0.95, lado * k * 1.6), (0, lado * k * 0.95)])
        cavas.append(affinity.translate(affinity.rotate(tri, a, origin=(0, 0), use_radians=True), q.x, q.y))
    olho = Point(56, 11.2).buffer(1.5)
    boca = corte(56, 15.8, 67.5, 14.0, 1.2)
    lingua = une([LineString([(66, 13.6), (75, 14.6)]).buffer(0.75, cap_style='flat'), LineString([(74.4, 14.6), (80, 11.6)]).buffer(0.65), LineString([(74.4, 14.6), (80, 18.4)]).buffer(0.65)])
    return c.difference(une([*cavas, olho, boca])), lingua


def agua():
    ps = curva([(48, 5), (57, 21), (68, 38), (71, 52), (62, 67), (48, 72), (34, 67), (25, 52), (28, 38), (39, 21), (48, 5)], 110)
    g = faca(Polygon(ps).buffer(0), 5, 0.3)
    cavas = []
    for y0, x0, x1, h, w in ((50, 31, 66, 3.2, 2.5), (57.5, 32, 62, 3.0, 2.3), (64.5, 38, 57, 2.4, 1.9)):
        c = [(x0 + (x1 - x0) * i / 24, y0 + h * math.sin(2 * math.pi * i / 24 * 1.5)) for i in range(25)]
        cavas.append(fita(c, [0.3, w, w * 1.2, w, 0.3]))
    cavas.append(fita(curva([(37, 45), (39, 34), (46, 22)], 20), [0.3, 2.6, 0.3]))
    ondas = []
    for k, (y, x0, x1) in enumerate(((81, 8, 88), (89.5, 18, 80))):
        c = [(x0 + (x1 - x0) * i / 60, y - 2.6 * abs(math.sin(math.pi * i / 60 * (5 if k == 0 else 4))) + 1) for i in range(61)]
        ondas.append(fita(c, [0.4, 3.0, 3.4, 3.4, 3.0, 0.4]))
    return g.difference(une(cavas)), une(ondas).difference(g.buffer(2.2))


def milho():
    espiga = faca(affinity.rotate(affinity.scale(Point(48, 40).buffer(1, 48), 14.5, 35), 0), 5, 0.25)
    grade = []
    for i in range(-3, 5):
        x = 48 + (i - 0.5) * 4.7
        k = (x - 48) / 14.5
        alto = 35 * math.sqrt(max(0.0, 1 - k * k))
        grade.append(fita(curva([(48 + (x - 48) * 0.45, 40 - alto * 1.0), (x + k * 1.2, 40), (48 + (x - 48) * 0.55, 40 + alto)], 30), [0.7, 1.35, 0.7]))
    for j in range(13):
        y = 10 + j * 5.0
        grade.append(fita(curva([(30, y - 1.6), (48, y + 1.8), (66, y - 1.6)], 20), [1.15, 1.15]))
    graos = espiga.difference(une(grade))
    e = Polygon(curva([(47, 92), (30, 82), (19, 62), (17, 40), (21, 30), (29, 47), (38, 64), (50, 78), (47, 92)], 80)).buffer(0)
    d = Polygon(curva([(49, 92), (66, 83), (78, 64), (80, 43), (76, 34), (67, 50), (58, 65), (46, 78), (49, 92)], 80)).buffer(0)
    folhas = []
    for f, cs in ((e, [((24, 44), (31, 62), (42, 80)), ((22.5, 54), (28, 70), (37, 82))]), (d, [((73, 47), (66, 64), (54, 81)), ((75, 57), (69, 72), (60, 83))])):
        folhas.append(faca(f, 5, 0.25).difference(une([fita(curva(list(c), 24), [0.3, 1.8, 0.3]) for c in cs])))
    folhas = une(folhas)
    cabo = faca(box(45, 88, 51, 95), 4, 0.2)
    return une([folhas, cabo]), graos.difference(folhas.buffer(1.7))


def fogo():
    fora = Polygon(curva([(48, 4), (55, 18), (67, 28), (74, 44), (70, 60), (58, 70), (48, 72), (36, 70), (25, 60), (22, 45), (30, 33), (34, 40), (39, 33), (39, 18), (48, 4)], 170)).buffer(0)
    dentro = Polygon(curva([(49, 34), (55, 44), (60, 53), (57, 63), (48, 67.5), (39, 63), (36.5, 54), (42, 47), (45, 50), (49, 34)], 100)).buffer(0)
    chama = faca(fora, 5, 0.3).difference(dentro.buffer(2.4))
    cavas = [fita(curva(list(c), 20), [0.3, 2.0, 0.3]) for c in (((48, 13), (50, 22), (57, 31)), ((63, 33), (67.5, 43), (66, 54)), ((29, 43), (28, 52), (32, 61)))]
    lenha = []
    for a, x, y in ((-17, 48, 84), (17, 48, 84)):
        t = affinity.rotate(box(x - 37, y - 5.2, x + 37, y + 5.2).buffer(0), a, origin=(x, y))
        lenha.append((faca(t, 6, 0.4), a, x, y))
    t0, t1 = lenha[0][0], lenha[1][0]
    cortes = []
    for t, a, x, y in lenha:
        for d in (-2.0, 1.9):
            for x0, x1 in ((-32, -17), (-12, 4), (9, 28)):
                cortes.append(affinity.rotate(corte(x + x0, y + d, x + x1, y + d, 1.5), a, origin=(x, y)))
    lenha = une([t1, t0.difference(t1.buffer(1.8))]).difference(une(cortes))
    return une([chama.difference(une(cavas)).difference(une([t0, t1]).buffer(2)), lenha]), faca(dentro, 4, 0.2).difference(une([t0, t1]).buffer(2))


def tempestade():
    nuvem = une([Point(30, 36).buffer(16), Point(49, 26).buffer(19.5), Point(68, 35).buffer(15), box(22, 32, 76, 51).buffer(1), Point(19, 42).buffer(9.5), Point(78, 42).buffer(9.5)])
    nuvem = faca(nuvem, 5.5, 0.35)
    cavas = [fita(curva(list(c), 26), [0.3, 2.1, 0.3]) for c in (((21, 32), (27, 25), (36, 25)), ((38, 17), (47, 11.5), (58, 14.5)), ((62, 28), (70, 25), (77, 31)), ((14, 42), (30, 45.5), (46, 43)), ((40, 34), (52, 31), (60, 36)), ((52, 45), (66, 47), (82, 43)))]
    raio = faca(Polygon([(53, 47), (38.5, 68), (47.5, 68), (40, 93), (62, 62), (52.5, 62), (62.5, 47)]), 6, 0.2)
    chuva = [corte(x, y, x - 5.2, y + 13.5, 2.5) for x, y in ((25, 57), (16, 70), (32, 73), (72, 57), (82, 62), (72, 76), (24, 83))]
    return une([nuvem.difference(une(cavas)).difference(raio.buffer(2.0)), *chuva]), raio


def rosa():
    x = y = 48
    def ponta(a, r, g, lado):
        a = math.radians(a - 90)
        b = a + lado * math.radians(45)
        return Polygon([(x, y), (x + g * math.cos(b), y + g * math.sin(b)), (x + r * math.cos(a), y + r * math.sin(a))])
    cheias, vazias = [], []
    for i in range(4):
        for l in (1, -1):
            (cheias if l == 1 else vazias).append(ponta(i * 90, 43, 11.2, l))
    menores = [ponta(45 + i * 90, 27, 8.2, l) for i in range(4) for l in (1,)]
    menores2 = [ponta(45 + i * 90, 27, 8.2, l) for i in range(4) for l in (-1,)]
    grandes = une(cheias + vazias)
    meias = une([v.difference(v.buffer(-1.15)) for v in vazias])
    riscos = []
    for i in range(4):
        for k in range(5):
            r = 14 + k * 5
            f = 1 - r / 45
            a = math.radians(i * 90 - 90)
            px, py = x + r * math.cos(a), y + r * math.sin(a)
            b = a - math.pi / 2
            riscos.append(LineString([(px, py), (px + 9.4 * f * math.cos(b) - 2.0 * math.cos(a), py + 9.4 * f * math.sin(b) - 2.0 * math.sin(a))]).buffer(0.62, cap_style='flat'))
    tinta = une([*cheias, meias, une(riscos).intersection(une(vazias))])
    anel = Point(x, y).buffer(33.5, 64).difference(Point(x, y).buffer(30.8, 64)).difference(grandes.buffer(1.9))
    peq = une([une(menores), une([v.difference(v.buffer(-1.05)) for v in menores2])]).difference(grandes.buffer(1.5))
    return une([tinta, anel]), peq


def radio():
    caixa = faca(box(13, 38, 83, 88).buffer(3, join_style='round'), 7, 0.35)
    alto = Point(33, 64).buffer(16.5, 48)
    aneis = [Point(33, 64).buffer(r + 1.0, 48).difference(Point(33, 64).buffer(r - 1.0, 48)) for r in (15.8, 11.2, 6.6)]
    visor = box(55, 47, 78, 59)
    marcas = [box(58 + i * 4.3, 50 + (0 if i % 2 else 2.2), 59.7 + i * 4.3, 56.2) for i in range(5)]
    botoes = [Point(61, 73).buffer(5.2, 24), Point(74, 73).buffer(5.2, 24)]
    dentro = [LineString([(61, 73), (61, 68.6)]).buffer(0.9), LineString([(74, 73), (77.2, 70)]).buffer(0.9)]
    corpo = caixa.difference(une([*aneis, visor.difference(une(marcas)), une(botoes).difference(une([b.buffer(-1.7) for b in botoes])), *dentro]))
    corpo = corpo.difference(une([corte(56, 82.6, 80, 82.6, 1.5)]))
    alca = LineString([(20, 37), (23, 31), (52, 31), (55, 37)]).buffer(1.7, join_style='round')
    antena = une([LineString([(76, 35), (58, 9)]).buffer(1.15), Point(57.4, 8).buffer(2.6)])
    ondas = []
    for r, w in ((10, 2.5), (17, 2.5), (24, 2.5)):
        for a0, a1 in ((-52, 22), (128, 202)):
            arco = [(57.4 + r * math.cos(math.radians(a0 + (a1 - a0) * i / 16)), 8 + r * math.sin(math.radians(a0 + (a1 - a0) * i / 16))) for i in range(17)]
            ondas.append(fita(arco, [0.4, w, w, 0.4]))
    ondas = une(ondas).intersection(box(0, 0.5, 96, 34)).difference(une([antena, alca]).buffer(1.6))
    return une([corpo, alca, antena]), ondas


def gente():
    """Duas pessoas de chapéu de couro, lado a lado."""
    def corpo(x, y, t):
        tronco = Polygon(curva([(x - 21 * t, y + 60 * t), (x - 20 * t, y + 38 * t), (x - 9 * t, y + 27 * t), (x + 9 * t, y + 27 * t), (x + 20 * t, y + 38 * t), (x + 21 * t, y + 60 * t)], 60) + [(x - 21 * t, y + 60 * t)]).buffer(0)
        rosto = Polygon(curva([(x - 9.6 * t, y + 3 * t), (x - 9.2 * t, y + 13 * t), (x - 4.6 * t, y + 21.5 * t), (x + 4.6 * t, y + 21.5 * t), (x + 9.2 * t, y + 13 * t), (x + 9.6 * t, y + 3 * t), (x - 9.6 * t, y + 3 * t)], 60)).buffer(0)
        chapeu = Polygon(curva([(x - 19 * t, y + 5.5 * t), (x - 15.5 * t, y - 6.5 * t), (x - 6 * t, y - 14.5 * t), (x + 6 * t, y - 14.5 * t), (x + 15.5 * t, y - 6.5 * t), (x + 19 * t, y + 5.5 * t), (x + 8 * t, y + 1.2 * t), (x - 8 * t, y + 1.2 * t), (x - 19 * t, y + 5.5 * t)], 110)).buffer(0)
        return tronco, rosto, chapeu
    tinta, realce = [], []
    a = corpo(66, 27, 0.92); b = corpo(33, 31, 1.06)
    tampa = une(b).buffer(2.4)
    for (tronco, rosto, chapeu), (x, y, t), tapa in ((a, (66, 27, 0.92), tampa), (b, (33, 31, 1.06), Polygon())):
        ch = faca(chapeu, 4.5, 0.22)
        estrela = []
        for i in range(12):
            r = (4.6 if i % 2 == 0 else 2.0) * t; an = math.pi * i / 6 - math.pi / 2
            estrela.append((x + r * math.cos(an), y - 7.0 * t + r * math.sin(an)))
        ch = ch.difference(Polygon(estrela)).difference(une([corte(x - 14.5 * t, y - 2.0 * t, x - 7 * t, y - 9.4 * t, 1.4), corte(x + 14.5 * t, y - 2.0 * t, x + 7 * t, y - 9.4 * t, 1.4)]))
        ro = faca(rosto, 4, 0.2).difference(chapeu.buffer(1.5))
        ro = ro.difference(une([Point(x - 3.9 * t, y + 8.2 * t).buffer(1.25), Point(x + 3.9 * t, y + 8.2 * t).buffer(1.25), fita(curva([(x - 4 * t, y + 15.0 * t), (x, y + 17.0 * t), (x + 4 * t, y + 15.0 * t)], 14), [0.4, 1.7, 0.4])]))
        tr = faca(tronco, 5.5, 0.3).difference(une([rosto, chapeu]).buffer(1.7))
        gola = Polygon([(x - 5.6 * t, y + 24 * t), (x, y + 35 * t), (x + 5.6 * t, y + 24 * t)])
        tr = tr.difference(gola.buffer(0.6)).difference(une([corte(x + s * d * t, y + 57 * t, x + s * (d - 1.5) * t, y + (39 + k * 3) * t, 1.7) for s in (-1, 1) for k, d in enumerate((15.5, 10.5))]))
        tinta += [ch.difference(tapa), tr.difference(tapa)]
        realce += [ro.difference(tapa)]
    return une(tinta).intersection(box(0, 0, 96, 91)), une(realce)


def livros():
    """Três livros em pé e um encostado."""
    f, c, r = [], [], []
    for x, l, a, cortes in ((16, 15, 58, (0.14, 0.2, 0.8, 0.86)), (33, 12, 66, (0.12, 0.88)), (47, 17, 52, (0.18, 0.25, 0.75))):
        b = faca(box(x, 84 - a, x + l, 84), 6, 0.3); f.append(b)
        c += [corte(x + 1.5, 84 - a * k, x + l - 1.5, 84 - a * k, 1.7) for k in cortes]
        c += [corte(x + l / 2, 84 - a * 0.36, x + l / 2, 84 - a * 0.62, 2.4)]
    t = affinity.rotate(box(66, 24, 79, 84), 13, origin=(79, 84)); f.append(faca(t, 6, 0.3))
    c += [affinity.rotate(corte(67.5, 84 - 60 * k, 77.5, 84 - 60 * k, 1.7), 13, origin=(79, 84)) for k in (0.14, 0.22, 0.84)] + [affinity.rotate(corte(72.5, 62, 72.5, 45, 2.2), 13, origin=(79, 84))]
    chao = faca(box(8, 86.5, 90, 91.5), 8, 0.3).difference(une([corte(14, 89, 38, 89, 1.2), corte(46, 89.2, 64, 89, 1.2), corte(70, 89, 86, 89, 1.2)]))
    return une(f).difference(une(c)), chao


def bornal():
    """A bolsa que dá nome ao app: alça, tampa pespontada e a flor bordada."""
    alca = LineString(curva([(27, 42), (22, 24), (31, 9), (48, 5), (65, 9), (74, 24), (69, 42)], 90)).buffer(2.7)
    alca = faca(alca, 6, 0.25)
    corpo = Polygon(curva([(20, 38), (15, 62), (17, 82), (28, 90.5), (48, 92), (68, 90.5), (79, 82), (81, 62), (76, 38)], 120)).buffer(0)
    corpo = faca(corpo, 6, 0.35)
    tampa = faca(Polygon(curva([(18, 36), (17, 52), (27, 64), (48, 69), (69, 64), (79, 52), (78, 36), (66, 33.5), (30, 33.5), (18, 36)], 130)).buffer(0), 6, 0.3)
    ponto = LineString(curva([(22.5, 42), (22, 51), (30, 60), (48, 64.5), (66, 60), (74, 51), (73.5, 42)], 100))
    costura = []
    n = 21
    for i in range(n):
        a, b = ponto.interpolate((i + 0.18) / n, normalized=True), ponto.interpolate((i + 0.82) / n, normalized=True)
        costura.append(corte(a.x, a.y, b.x, b.y, 1.9))
    flor = [Point(48 + 7.0 * math.cos(math.pi * i / 4), 48 + 7.0 * math.sin(math.pi * i / 4)).buffer(3.5, 10) for i in range(8)]
    flor = une(flor).difference(Point(48, 48).buffer(3.7, 16)).difference(une([corte(48 + 4.4 * math.cos(math.pi * i / 4 + 0.39), 48 + 4.4 * math.sin(math.pi * i / 4 + 0.39), 48 + 11 * math.cos(math.pi * i / 4 + 0.39), 48 + 11 * math.sin(math.pi * i / 4 + 0.39), 1.3) for i in range(8)]))
    miolo = Point(48, 48).buffer(2.3, 16)
    cavas = [fita(curva(list(c), 24), [0.3, 1.8, 0.3]) for c in (((22, 74), (25, 82), (34, 87)), ((30, 73), (34, 80), (43, 83.5)), ((74, 74), (71, 82), (62, 87)), ((66, 73), (62, 80), (53, 83.5)))]
    baixo = corpo.difference(tampa.buffer(2.0)).difference(une(cavas))
    cima = tampa.difference(une([*costura, Point(48, 48).buffer(12.4, 32)]))
    return une([baixo, cima, alca.difference(tampa.buffer(1.9))]), une([flor, miolo])


def bornal_simples():
    """O mesmo bornal com menos detalhe, para o ícone do app: precisa se ler com meio centímetro."""
    alca = LineString(curva([(28, 42), (24, 25), (33, 11), (48, 7), (63, 11), (72, 25), (68, 42)], 90)).buffer(3.6)
    corpo = Polygon(curva([(19, 38), (14, 62), (17, 82), (28, 90.5), (48, 92), (68, 90.5), (79, 82), (82, 62), (77, 38)], 120)).buffer(0)
    tampa = Polygon(curva([(17, 36), (16, 53), (27, 66), (48, 71), (69, 66), (80, 53), (79, 36), (66, 33), (30, 33), (17, 36)], 130)).buffer(0)
    ponto = LineString(curva([(22.6, 41), (22, 51.5), (30.5, 61), (48, 65.6), (65.5, 61), (74, 51.5), (73.4, 41)], 100))
    costura = []
    for i in range(11):
        a, b = ponto.interpolate((i + 0.2) / 11, normalized=True), ponto.interpolate((i + 0.8) / 11, normalized=True)
        costura.append(LineString([(a.x, a.y), (b.x, b.y)]).buffer(1.35))
    flor = une([Point(48 + 7.2 * math.cos(math.pi * i / 4), 48 + 7.2 * math.sin(math.pi * i / 4)).buffer(3.9, 10) for i in range(8)]).difference(Point(48, 48).buffer(4.6, 16))
    baixo = faca(corpo, 7, 0.3).difference(tampa.buffer(2.6))
    cima = faca(tampa, 7, 0.25).difference(une([*costura, Point(48, 48).buffer(13.4, 32)]))
    return une([baixo, cima, faca(alca, 7, 0.2).difference(tampa.buffer(2.3))]), une([flor, Point(48, 48).buffer(2.7, 16)])


def aba_kit():
    """O bornal da barra de baixo, na mesma espessura dos outros ícones."""
    alca = LineString(curva([(23, 44), (24, 27), (33, 14), (48, 9.5), (63, 14), (72, 27), (73, 44)], 80)).buffer(4.3, cap_style='flat')
    corpo = une([box(10, 37, 86, 66).buffer(-6).buffer(6), box(11.5, 46, 84.5, 89).buffer(-16).buffer(16)])
    aba = LineString(curva([(6, 47), (16, 59), (31, 65.5), (48, 67.5), (65, 65.5), (80, 59), (90, 47)], 80)).buffer(3.0)
    botao = Point(48, 53).buffer(6.4)
    return une([corpo.difference(aba).difference(botao), alca.difference(corpo)])


def lampiao():
    vidro = Polygon(curva([(38, 32), (31, 45), (32, 57), (40, 67), (56, 67), (64, 57), (65, 45), (58, 32), (38, 32)], 110)).buffer(0)
    vidro = faca(vidro, 5, 0.25)
    chama = Polygon(curva([(48, 37), (53, 46), (55, 54), (52, 61), (48, 62.5), (44, 61), (41, 54), (43.5, 47), (48, 37)], 70)).buffer(0)
    aro = vidro.difference(vidro.buffer(-3.0))
    topo = une([faca(Polygon([(36, 30.5), (40, 22), (56, 22), (60, 30.5)]), 5, 0.2), faca(box(43, 15, 53, 20.6), 4, 0.2)])
    pe = une([faca(Polygon([(37, 69), (59, 69), (61, 74), (35, 74)]), 5, 0.2), faca(Polygon([(33, 75.6), (63, 75.6), (67.5, 90), (28.5, 90)]), 6, 0.3)])
    cavas = une([corte(36, 80, 60, 80, 1.5), corte(33, 85, 54, 85, 1.5), corte(58, 85, 63.5, 85, 1.3), corte(41.5, 26.4, 55, 26.4, 1.3)])
    arco = LineString(curva([(29.5, 74), (21.5, 52), (25, 30), (37, 13), (48, 7.5), (59, 13), (71, 30), (74.5, 52), (66.5, 74)], 90)).buffer(1.35)
    raios = []
    for a, r0, r1, g in ((180, 34, 45, 3.0), (164, 33, 40, 2.3), (196, 33, 40, 2.3), (0, 34, 45, 3.0), (16, 33, 40, 2.3), (-16, 33, 40, 2.3), (148, 34, 43, 2.7), (32, 34, 43, 2.7), (212, 35, 44, 2.7), (-32, 35, 44, 2.7)):
        a = math.radians(-a)
        raios.append(corte_ponta(48 + r0 * math.cos(a), 50 + r0 * math.sin(a), a, r1 - r0, g))
    return une([aro, topo, pe, arco]).difference(cavas), une([chama, *raios])


def pombo():
    corpo = Polygon(curva([(12, 40), (17, 31), (26, 29), (33, 35), (44, 47), (58, 53), (72, 53), (91, 47), (86, 57), (90, 66), (74, 64), (62, 70), (46, 71), (31, 63), (23, 50), (12, 40)], 200)).buffer(0)
    asa = Polygon(curva([(37, 47), (41, 28), (54, 12), (74, 4), (72, 13), (82, 12), (75, 22), (82, 24), (70, 34), (70, 42), (58, 52), (46, 54), (37, 47)], 180)).buffer(0)
    asa = faca(asa, 5, 0.25); corpo = faca(corpo, 5, 0.25).difference(asa.buffer(2.0))
    penas = [fita(curva(list(c), 26), [0.3, 2.0, 0.3]) for c in (((46, 44), (54, 27), (68, 13)), ((51, 47), (61, 32), (74, 20)), ((56, 49), (63, 40), (72, 31)))]
    cavas = [fita(curva(list(c), 24), [0.3, 1.8, 0.3]) for c in (((34, 56), (44, 63), (57, 64)), ((70, 57), (78, 58), (86, 62)), ((71, 60.5), (77, 61.6), (83, 64.4)), ((40, 53), (47, 58), (56, 59.5)))]
    olho = Point(20.4, 36.6).buffer(1.5)
    carta = affinity.rotate(box(1.5, 42, 24, 57.5), -9, origin=(12, 50))
    dobra = affinity.rotate(une([fita([(1.5, 42.6), (12.7, 51.6), (24, 42.6)], [1.5, 1.5, 1.5])]), -9, origin=(12, 50))
    carta = faca(carta, 6, 0.2).difference(dobra)
    corpo = corpo.difference(carta.buffer(1.7))
    return une([corpo, asa]).difference(une([*penas, *cavas, olho])), carta


def farol():
    """O farol de barra sobre a pedra, com dois feixes de luz."""
    torre = faca(Polygon([(39, 37), (57, 37), (63, 80), (33, 80)]), 6, 0.25)
    faixas = une([Polygon([(38.0, 45.5), (58.0, 45.5), (59.3, 54.5), (36.7, 54.5)]), Polygon([(35.4, 63.5), (60.6, 63.5), (61.8, 72.0), (34.2, 72.0)])])
    janela = une([box(45.8, 57.0, 50.2, 61.6).buffer(0.5), Polygon([(44.4, 80), (44.4, 75.6), (48, 73.8), (51.6, 75.6), (51.6, 80)])])
    varanda = une([faca(box(33.5, 33.2, 62.5, 36.8), 5, 0.2), *[box(x, 28.6, x + 1.5, 34) for x in (35.0, 59.5)], box(34.6, 27.6, 61.4, 29.2)])
    lanterna = box(40.6, 17.4, 55.4, 32.6)
    vidros = lanterna.difference(une([box(42.8, 19.4, 47.0, 31.2), box(49.0, 19.4, 53.2, 31.2)]))
    teto = une([faca(Polygon([(37.6, 17.4), (48, 7.6), (58.4, 17.4)]), 5, 0.2), Point(48, 6.2).buffer(1.9)])
    pedra = faca(Polygon(curva([(12, 92), (17, 85), (27, 80.5), (36, 79.5), (48, 78.4), (62, 79.6), (72, 82), (80, 86), (85, 92)], 90) + [(12, 92)]).buffer(0), 6, 0.4)
    cavas = une([corte(24, 86, 40, 85, 1.6), corte(20, 89.4, 33, 88.8, 1.4), corte(52, 86.4, 70, 86.8, 1.6), corte(42, 89.6, 60, 89.8, 1.4), corte(67, 90, 77, 90, 1.3)])
    claro = faixas.difference(une([corte(40.2, 50, 52, 50, 1.4), corte(37.8, 68, 51, 68, 1.4)]))
    corpo = une([torre.difference(faixas.buffer(0.7)).difference(janela), varanda.difference(torre.buffer(0.6)), vidros, teto, pedra.difference(torre.buffer(1.4)).difference(cavas)])
    feixes = []
    for lado in (-1, 1):
        for a0, a1, r0, r1 in ((-15.5, -8.5, 13, 45), (-3.6, 3.6, 13, 47), (8.5, 15.5, 13, 43)):
            pts = [(48 + lado * r * math.cos(math.radians(a)), 25 + r * math.sin(math.radians(a))) for r, a in ((r0, (a0 + a1) / 2 - 1.6), (r1, a0), (r1 * 1.015, (a0 + a1) / 2), (r1, a1), (r0, (a0 + a1) / 2 + 1.6))]
            feixes.append(faca(Polygon(pts), 6, 0.2))
    mar = une([fita(curva(list(c), 24), [0.3, 2.0, 0.3]) for c in (((2, 82), (6, 80.4), (11, 82.4)), ((86, 80), (90, 78.4), (94, 80.2)), ((1.5, 89), (5, 87.4), (9, 89)), ((88, 87.4), (91.5, 86), (95, 87.6)))])
    return corpo, une([claro, *feixes, mar])


def chave():
    """Chave antiga, de cabo em flor."""
    anel = [Point(33 + 9.6 * math.cos(math.radians(a)), 33 + 9.6 * math.sin(math.radians(a))).buffer(9.6, 24) for a in (180, 270, 90, 0)]
    cabo = faca(une([*anel, Point(33, 33).buffer(9)]), 5, 0.25)
    furos = une([Point(33 + 10.6 * math.cos(math.radians(a)), 33 + 10.6 * math.sin(math.radians(a))).buffer(4.3, 20) for a in (180, 270, 90, 0)])
    colar = une([box(30.4, 50.6, 35.6, 53), box(26.8, 53.2, 39.2, 57.2).buffer(0.8), box(29.6, 57.4, 36.4, 59.6)])
    haste = faca(box(30.4, 50, 35.6, 91), 6, 0.15)
    dentes = une([faca(box(35, 72.4, 50.6, 89), 5, 0.2)]).difference(une([box(39.6, 72, 42.0, 77.4), box(39.6, 84.2, 42.0, 89.6), box(45.4, 79.2, 51.4, 82.4)]))
    chave = une([cabo.difference(furos), colar, haste, dentes])
    chave = chave.difference(corte(32, 61.5, 32, 86, 1.4))
    def deitar(forma): return affinity.translate(affinity.rotate(forma, -45, origin=(48, 48)), 9, -4.5)
    miolo = Point(33, 33).buffer(3.0, 20)
    raios = [corte_ponta(33 + 23.4 * math.cos(math.radians(a)), 33 + 23.4 * math.sin(math.radians(a)), math.radians(a), r, 2.8) for a, r in ((135, 10), (112, 6.5), (158, 6.5), (180, 10), (203, 6.5), (225, 10), (247, 6.5), (270, 10), (292, 6.5), (315, 10), (338, 6.5), (0, 10), (22, 6.5))]
    return deitar(chave.difference(miolo.buffer(1.5))), deitar(une([miolo, *raios]))


def mandacaru():
    """O que fica de pé sozinho na seca: o mandacaru em flor, o sol baixo e o chão rachado."""
    antes = sorte.getstate()  # Desenho novo não pode mexer no sorteio dos que vêm depois.
    sorte.seed(41)
    def cano(pontos, g): return LineString(pontos).buffer(g / 2, cap_style="round", join_style="round")
    canos = [([(46, 92), (46, 20)], 15.0), ([(46, 60), (29, 60), (25, 55), (25, 34)], 10.5), ([(46, 50), (64, 50), (68, 45), (68, 25)], 10.5)]
    corpo = faca(une([cano(p, g) for p, g in canos]).intersection(box(0, 0, 96, 82)), 5, 0.35)
    veios = []
    for x, topo, pe, g in ((46, 16, 79, 15.0), (25, 32, 53, 10.5), (68, 23, 43, 10.5)):
        for i, d in enumerate((-g / 4, 0, g / 4) if g > 11 else (-g / 6, g / 6)):
            y = pe - i * 1.7
            while y > topo + 6:
                fim = max(topo + abs(d) * 0.5, y - 12.5)
                veios.append(corte(x + d, y, x + d, fim, 1.9 if g > 11 else 1.6))
                y = fim - 2.6
    flores = une([corte_ponta(x + 1.6 * math.cos(a), y + 1.6 * math.sin(a), a, 7.0, 3.6) for x, y in ((46, 10.8), (25, 27), (68, 18)) for a in (math.radians(g) for g in (-150, -120, -90, -60, -30))])
    chao = faca(Polygon([(6, 82), (30, 80.5), (62, 80.8), (91, 82.4), (87, 89), (60, 91.5), (30, 91), (10, 88.6)]), 5, 0.4)
    rachas = une([corte(14 + i * 11, 83.2, 19 + i * 11, 89.6, 1.7) for i in range(7)] + [corte(20 + i * 22, 86.4, 33 + i * 22, 85.6, 1.5) for i in range(3)])
    centro = (82, 62)
    sol = Point(centro).buffer(8.2, 32).difference(une([corte(75.4, 59.4 + i * 3.4, 88.6, 59.4 + i * 3.4, 1.1 + i * 0.3) for i in range(3)]))
    raios = une([corte_ponta(centro[0] + 10.6 * math.cos(a), centro[1] + 10.6 * math.sin(a), a, 5.4 if i % 2 else 3.6, 2.2) for i, a in enumerate(2 * math.pi * k / 14 for k in range(14))]).intersection(box(0, 0, 95, 80))
    sorte.setstate(antes)
    return une([corpo.difference(une(veios)), chao.difference(rachas)]), une([flores, sol, raios]).difference(corpo.buffer(1.2))


def bigorna():
    """O martelo sobre a bigorna, com a faísca saltando."""
    antes = sorte.getstate()
    sorte.seed(56)
    topo = Polygon([(10, 52), (28, 49.5), (80, 49.5), (86, 53), (86, 60), (66, 62.5), (59, 68), (59, 74), (70, 79), (75, 87), (25, 87), (30, 79), (41, 74), (41, 68), (33, 62.5), (22, 59.5)])
    ferro = faca(topo, 6, 0.35)
    veios = une([corte(24 + i * 3.4, 55.4, 45 + i * 9, 55.6 + i * 1.7, 1.7) for i in range(3)] + [corte(45.5 + i * 4.6, 65.5, 45.5 + i * 4.6, 77, 1.7) for i in range(3)]
                + [corte(34 + i * 7, 83.6, 39 + i * 7, 83.4, 1.7) for i in range(4)])
    cabo = affinity.rotate(faca(box(46, 24.4, 91, 30.4), 9, 0.3), -24, origin=(46, 27.4))
    malho = affinity.rotate(faca(une([box(36, 14, 50, 41), box(34, 35, 52, 43)]), 6, 0.3), -24, origin=(46, 27.4))
    fio = affinity.rotate(une([corte(54, 27.4, 72, 27.2, 1.6), corte(75, 27.6, 88, 27.4, 1.6)]), -24, origin=(46, 27.4))
    risco = affinity.rotate(une([corte(40 + i * 3.6, 18, 40 + i * 3.6, 31 - i, 1.6) for i in range(3)]), -24, origin=(46, 27.4))
    faiscas = une([corte_ponta(46 + 11 * math.cos(a), 47 + 9 * math.sin(a), a, r, 2.4) for a, r in ((math.radians(g), 9 if k % 2 else 13) for k, g in enumerate((-176, -160, -143, -126, -22, -6)))])
    martelo = une([cabo.difference(malho.buffer(1.3)).difference(fio), malho.difference(risco)])
    sorte.setstate(antes)
    return une([ferro.difference(veios), martelo.difference(ferro.buffer(1.6))]), faiscas.difference(une([ferro, martelo]).buffer(1.5))


DESENHOS = dict(
    farol=farol, chave=chave, socorros=coracao, brasil=cobra, agua=agua, comida=milho, abrigo=fogo, desastre=tempestade, orientacao=rosa, energia=radio, pessoas=gente, oficios=bigorna,
    livros=livros, bornal=bornal, lampiao=lampiao, pombo=pombo, sozinho=mandacaru,
)
