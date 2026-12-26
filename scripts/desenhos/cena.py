"""A cena do Início, em estilo de xilogravura de cordel: silhuetas recortadas a faca, em camadas de uma cor só. Desenho próprio, feito por código."""
import math
import random

from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union

L, A = 412.0, 176.0
MORROS = [(-6, 131), (22, 127), (40, 118), (50, 97), (56, 92), (92, 90), (128, 91), (134, 95), (144, 116), (170, 124), (196, 127), (214, 121), (226, 104), (232, 100), (262, 99), (268, 103),
          (278, 117), (296, 125), (322, 123), (340, 112), (349, 90), (354, 84), (380, 82), (404, 83), (420, 86), (420, 190), (-6, 190)]
sorte = random.Random(7)


def corte(x0, y0, x1, y1, largura):
    """Um golpe de goiva: começa fino, engrossa e acaba em ponta."""
    dx, dy = x1 - x0, y1 - y0
    c = math.hypot(dx, dy) or 1
    nx, ny = -dy / c, dx / c
    pontos, volta = [], []
    for t, l in ((0, 0.0), (0.18, 0.8), (0.55, 1.0), (0.85, 0.6), (1, 0.0)):
        j = sorte.uniform(-0.25, 0.25)
        px, py = x0 + dx * t, y0 + dy * t
        pontos.append((px + nx * (largura / 2 * l + j * l), py + ny * (largura / 2 * l + j * l)))
        volta.append((px - nx * (largura / 2 * l - j * l), py - ny * (largura / 2 * l - j * l)))
    return Polygon(pontos + volta[::-1]).buffer(0)


def faca(forma, passo=7.0, erro=0.55):
    """Refaz o contorno com trechos retos e um pouco tortos, como corte na madeira."""
    def anel(a):
        linha = LineString(a.coords)
        n = max(5, int(linha.length / passo))
        ps = []
        for i in range(n):
            p = linha.interpolate((i + sorte.uniform(-0.2, 0.2)) / n % 1.0, normalized=True)
            ps.append((p.x + sorte.uniform(-erro, erro), p.y + sorte.uniform(-erro, erro)))
        return ps
    partes = [forma] if isinstance(forma, Polygon) else list(forma.geoms)
    return unary_union([Polygon(anel(p.exterior)).buffer(0) for p in partes])


def mandacaru(x, chao, altura, grossura, bracos):
    """Tronco e braços em cano, com as nervuras cavadas e uma flor no alto."""
    linhas = [([(x, chao + 30), (x + sorte.uniform(-1, 1), chao - altura)], grossura)]
    for lado, sai, sobe, longe, g in bracos:
        y = chao - altura * sai
        k = grossura * g
        linhas.append(([(x, y), (x + lado * longe * 0.72, y + 1.5), (x + lado * longe, y - k * 0.9), (x + lado * longe, y - altura * sobe)], k))
    corpo = unary_union([LineString(p).buffer(g / 2, cap_style='round', join_style='round') for p, g in linhas])
    corpo = faca(corpo, 6.0, 0.45).intersection(box(0, 0, L, chao + 4 + grossura * 0.12))
    veios = []
    for pontos, g in linhas:
        fim = pontos[-1]; ini = pontos[-2] if len(pontos) > 2 else pontos[0]
        n = 3 if g > 11 else 2
        for i in range(n):
            d = (i - (n - 1) / 2) * g / n
            y = ini[1] - (3 if len(pontos) > 2 else 30)
            alto = fim[1] - g * 0.12 + abs(d) * 0.55
            while y > alto + 5:
                c = sorte.uniform(13, 24)
                topo = max(alto, y - c)
                if y - topo > 4:
                    veios.append(corte(fim[0] + d + sorte.uniform(-.3, .3), y, fim[0] + d, topo, 1.55 if g > 11 else 1.25))
                y = topo - sorte.uniform(1.6, 3.0)
    flores = [(p[-1][0], p[-1][1] - g / 2, g) for p, g in linhas]
    return corpo.difference(unary_union(veios)), flores


def flor(x, y, t):
    ps = []
    for i in range(10):
        a = math.pi * (0.0 + i / 9) + math.pi
        r = t if i % 2 else t * 0.62
        ps.append((x + r * math.cos(a), y + r * math.sin(a) + 1))
    return Polygon(ps).buffer(0)


def chapada():
    """Morros de topo chato, ao longe, com os cortes da pedra."""
    f = faca(Polygon(MORROS), 9, 0.8)
    c = []
    for x0, x1, y0, y1, n in ((55, 131, 97, 121, 13), (231, 267, 105, 121, 7), (353, 415, 89, 119, 11)):
        for i in range(n):
            x = x0 + (x1 - x0) * (i + sorte.uniform(-0.25, 0.25)) / (n - 1)
            aberto = (x - (x0 + x1) / 2) / (x1 - x0)
            h = sorte.uniform(0.55, 1.0) * (y1 - y0)
            c.append(corte(x, y0 + sorte.uniform(0, 2), x + aberto * 14, y0 + h, sorte.uniform(1.3, 2.1)))
    for x0, x1, y in ((0, 40, 133), (140, 215, 130), (278, 342, 128), (60, 150, 128), (225, 290, 127), (345, 412, 126), (10, 120, 139), (150, 260, 138), (270, 400, 137)):
        x = x0
        while x < x1:
            w = sorte.uniform(12, 26)
            c.append(corte(x, y + sorte.uniform(-1.4, 1.4), x + w, y + sorte.uniform(-1.4, 1.4), sorte.uniform(1.0, 1.7)))
            x += w + sorte.uniform(4, 10)
    return f.difference(unary_union(c))


def chao():
    topo = [(-6, 152), (30, 149), (72, 151), (120, 155), (170, 153), (215, 149), (262, 151), (300, 154), (340, 150), (380, 147), (420, 149)]
    # A beira de baixo também é talhada: a gravura acaba como tinta no papel, e não num corte reto.
    beira = [(420, 169.5), (386, 171.5), (352, 170), (318, 172.5), (280, 171), (246, 173), (208, 170.5), (172, 172.5), (134, 171), (98, 173), (60, 170.5), (26, 172), (-6, 170)]
    f = faca(Polygon(topo + beira), 10, 0.7)
    c = []
    for k, y in enumerate((157, 161.5, 166)):
        x = -4 + k * 7
        while x < L:
            w = sorte.uniform(14, 34) * (1 + k * 0.12)
            c.append(corte(x, y + sorte.uniform(-1, 1), x + w, y + sorte.uniform(-1, 1), 1.3 + k * 0.35))
            x += w + sorte.uniform(8, 22)
    return f.difference(unary_union(c))


def sol(x, y, r):
    disco = faca(Point(x, y).buffer(r, 48), 5.5, 0.35)
    cavas = [corte(x - math.sqrt(max(r * r - d * d, 1)) * 0.84, y + d, x + math.sqrt(max(r * r - d * d, 1)) * 0.84, y + d, 1.2 + i * 0.32) for i, d in enumerate([r * k for k in (0.12, 0.36, 0.6, 0.81)])]
    raios = []
    n = 28
    for i in range(n):
        a = 2 * math.pi * i / n + sorte.uniform(-0.015, 0.015)
        longo = i % 2 == 0
        r0, r1 = r + 5.0, r + (20.5 if longo else 12.5) + sorte.uniform(-1.2, 1.2)
        g = 0.062 if longo else 0.045
        raios.append(Polygon([(x + r0 * math.cos(a - g), y + r0 * math.sin(a - g)), (x + r1 * math.cos(a), y + r1 * math.sin(a)), (x + r0 * math.cos(a + g), y + r0 * math.sin(a + g))]))
    return unary_union([disco.difference(unary_union(cavas))] + raios)


def lua(x, y, r):
    f = Point(x, y).buffer(r, 48).difference(Point(x + r * 0.50, y - r * 0.24).buffer(r * 0.86, 48))
    f = faca(f, 4.0, 0.25)
    c = []
    for i in range(5):
        a = math.radians(118 + i * 21)
        c.append(corte(x + r * 0.96 * math.cos(a), y + r * 0.96 * math.sin(a), x + r * 0.62 * math.cos(a + 0.12), y + r * 0.62 * math.sin(a + 0.12), 1.3))
    f = f.difference(unary_union(c))
    estrelas = []
    for ex, ey, t in ((206, 40, 5.0), (182, 74, 3.0), (232, 82, 2.6), (258, 30, 3.4), (330, 28, 3.0), (352, 58, 4.6), (392, 44, 2.8), (150, 46, 2.6), (120, 74, 3.4), (316, 84, 2.4), (24, 84, 2.8), (84, 72, 2.4), (404, 72, 2.4)):
        ps = []
        for i in range(8):
            a = math.pi * i / 4 + sorte.uniform(-0.08, 0.08)
            k = t * (1.0 if i % 2 == 0 else 0.30)
            ps.append((ex + k * math.cos(a), ey + k * math.sin(a)))
        estrelas.append(Polygon(ps).buffer(0))
    return unary_union([f] + estrelas)


def ave(x, y, t, vira=1):
    ps = [(-10, -4.2), (-5.4, -4.8), (-1.6, -1.2), (0, -0.4), (1.8, -1.6), (6.4, -6.2), (11, -6.4), (6.2, -2.8), (2.6, 1.0), (0.4, 2.2), (-1.8, 1.4), (-5.2, -2.0)]
    return Polygon([(x + vira * px * t, y + py * t) for px, py in ps]).buffer(0)


def caminho(forma):
    partes = [forma] if isinstance(forma, Polygon) else [g for g in forma.geoms if isinstance(g, Polygon)]
    s = []
    for p in partes:
        if p.area < 0.35:
            continue
        for a in [p.exterior, *[i for i in p.interiors if Polygon(i).area > 0.25]]:
            c = list(a.simplify(0.12).coords)[:-1]
            s.append('M' + 'L'.join(f'{x:.1f},{y:.1f}' for x, y in c) + 'z')
    return ''.join(s)


def montar():
    limite = box(0, 0, L, A)
    longe, perto = chapada(), chao()
    corpos, flores = [], []
    for args in ((58, 153, 76, 15.0, [(-1, 0.34, 0.34, 21, 0.78), (1, 0.50, 0.32, 20, 0.74)]), (94, 156, 38, 9.5, [(1, 0.42, 0.40, 12.5, 0.80)]),
                 (366, 152, 62, 12.5, [(-1, 0.40, 0.38, 17.5, 0.78), (1, 0.56, 0.26, 15.5, 0.74)]), (331, 156, 27, 8.0, []), (152, 156, 21, 7.0, [])):
        c, f = mandacaru(*args)
        corpos.append(c); flores += f
    # As camadas andam em passos diferentes, e a serra e o chão esticam em tela larga. Por isso nenhuma é recortada pela da frente:
    # cada uma leva por baixo a própria silhueta, um pouco maior, na cor do papel, que tapa o que ficou atrás e deixa a linha clara em volta.
    chapado = unary_union([Polygon(g.exterior) for g in getattr(perto, 'geoms', [perto])])
    camadas = dict(
        sol=sol(262, 74, 24), lua=lua(262, 60, 20),
        aves=unary_union([ave(176, 58, 0.82), ave(198, 72, 0.6), ave(150, 76, 0.5, -1)]),
        papel_longe=Polygon(MORROS).buffer(2.2), longe=longe,
        # Do chão para baixo, só papel: a serra que desce ao rolar acaba atrás dele.
        papel_chao=unary_union([chapado.buffer(1.8), box(-10, 160, L + 10, A + 20)]), chao=perto,
        papel_mandacarus=unary_union([unary_union([c.buffer(2.4, join_style='mitre') for c in corpos]).difference(chapado), *[c.buffer(1.6) for c in corpos]]),
        mandacarus=unary_union(corpos), flores=unary_union([flor(x, y, max(3.6, g * 0.42)) for x, y, g in flores]),
    )
    return {k: v.intersection(limite) for k, v in camadas.items()}
