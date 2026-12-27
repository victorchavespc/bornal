"""Os nós, em 168 x 100. Cada corda é um caminho com altura: onde duas passagens se cruzam, a mais alta corta a de baixo.

As alturas seguem o passo a passo do guia. Mudou o passo, confira os cruzamentos: [cruzamentos] conta e diz quem passa por cima.
"""
import math

from cena import corte
from passos import ALTURA
from campo import tronco
from shapely.geometry import LineString, Point, box
from shapely.ops import unary_union as une

QUADRO = box(0, 0, 168, ALTURA)
FOLGA = 1.5


def curva(pontos, passo=0.8):
    """Linha macia que passa por todos os pontos (x, y, altura), com y para baixo."""
    ps = [pontos[0], *pontos, pontos[-1]]
    saida = []
    for a, b, c, d in zip(ps, ps[1:], ps[2:], ps[3:]):
        n = max(2, int(math.dist(b[:2], c[:2]) / passo))
        for i in range(n):
            t = i / n
            saida.append(tuple(0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t ** 3) for k in range(3)))
    return saida + [tuple(map(float, pontos[-1]))]


def ao_lado(linha, d):
    """A mesma linha, deslocada [d] para o lado: a segunda perna de uma corda dobrada."""
    saida = []
    for i, (x, y, z) in enumerate(linha):
        a, b = linha[max(0, i - 2)], linha[min(len(linha) - 1, i + 2)]
        c = math.hypot(b[0] - a[0], b[1] - a[1]) or 1
        saida.append((x - (b[1] - a[1]) / c * d, y + (b[0] - a[0]) / c * d, z))
    return saida


def cruzamentos(linhas):
    """Onde se cruzam: (linha de cima, índice, linha de baixo, índice). Para se passagens da mesma altura se cruzam."""
    achados = []
    for i, a in enumerate(linhas):
        for j in range(i, len(linhas)):
            b = linhas[j]
            for p in range(len(a) - 1):
                (x1, y1, z1), (x2, y2, _) = a[p], a[p + 1]
                for q in range(p + 8 if i == j else 0, len(b) - 1):
                    (x3, y3, z3), (x4, y4, _) = b[q], b[q + 1]
                    if max(x1, x2) < min(x3, x4) or max(x3, x4) < min(x1, x2) or max(y1, y2) < min(y3, y4) or max(y3, y4) < min(y1, y2): continue
                    det = (x2 - x1) * (y4 - y3) - (y2 - y1) * (x4 - x3)
                    if abs(det) < 1e-9: continue
                    t = ((x3 - x1) * (y4 - y3) - (y3 - y1) * (x4 - x3)) / det
                    u = ((x3 - x1) * (y2 - y1) - (y3 - y1) * (x2 - x1)) / det
                    if 0 <= t < 1 and 0 <= u < 1:
                        assert abs(z1 - z3) > 0.25, f"cruzamento sem altura em {x1:.0f},{y1:.0f}: {z1:.2f} e {z3:.2f}"
                        achados.append((i, p, j, q) if z1 > z3 else (j, q, i, p))
    return achados


def angulo(a, p, b, q):
    """Seno do ângulo entre as duas passagens: quanto mais deitado o cruzamento, mais comprido o vão."""
    def rumo(l, k): return math.atan2(l[k + 1][1] - l[k][1], l[k + 1][0] - l[k][0])
    return abs(math.sin(rumo(a, p) - rumo(b, q)))


def trancar(linhas, grossuras):
    """As cordas já com os vãos onde passam por baixo e os riscos da torção."""
    formas, torcoes = [], []
    for linha, g in zip(linhas, grossuras):
        corpo = LineString([p[:2] for p in linha]).buffer(g / 2, cap_style="round")
        torcao, anda = [], 0.0
        for k in range(1, len(linha) - 1):
            anda += math.dist(linha[k][:2], linha[k - 1][:2])
            if anda < g * 0.95: continue
            anda = 0.0
            x, y, _ = linha[k]; c = math.dist(linha[k + 1][:2], linha[k - 1][:2]) or 1
            dx, dy = (linha[k + 1][0] - linha[k - 1][0]) / c, (linha[k + 1][1] - linha[k - 1][1]) / c
            h = g * 0.40
            torcao.append((k, corte(x - dx * h * 0.8 - dy * h, y - dy * h * 0.8 + dx * h, x + dx * h * 0.8 + dy * h, y + dy * h * 0.8 - dx * h, g * 0.17)))
        torcoes.append(torcao); formas.append(corpo.difference(une([r for _, r in torcao])))
    for cima, p, baixo, q in cruzamentos(linhas):
        ponte = linhas[cima]; r = grossuras[cima] / 2 + FOLGA; alcance = (grossuras[baixo] / 2 + r) / max(0.35, angulo(ponte, p, linhas[baixo], q)) + 1
        a = b = p
        while a > 0 and math.dist(ponte[a][:2], ponte[p][:2]) < alcance: a -= 1
        while b < len(ponte) - 1 and math.dist(ponte[b][:2], ponte[p][:2]) < alcance: b += 1
        perto = Point(linhas[baixo][q][:2]).buffer(alcance + grossuras[baixo])
        vao = LineString([k[:2] for k in ponte[a:b + 1]]).buffer(r, cap_style="flat").intersection(perto)
        if cima != baixo: formas[baixo] = formas[baixo].difference(vao)
        else:
            # A mesma corda: tira o vão e devolve o pedaço que passa por cima.
            inteiro = LineString([k[:2] for k in ponte[a:b + 1]]).buffer(grossuras[cima] / 2, cap_style="flat").difference(une([c for k, c in torcoes[cima] if a - 6 <= k <= b + 6]))
            formas[cima] = une([formas[cima].difference(vao), inteiro.intersection(perto)])
    return [f.intersection(QUADRO) for f in formas]


def no_direito():
    """Duas alças enfiadas uma na outra: as duas pernas de cada corda passam do mesmo lado da outra alça."""
    c, y = 84, 50
    esquerda = [(-6, y - 8, 1), (24, y - 8, 1), (c - 34, y - 8, 1), (c - 18, y - 9, 1), (c, y - 18, 0), (c + 17, y - 27, 1), (c + 33, y - 17, 1), (c + 36, y, 1), (c + 33, y + 17, 1), (c + 17, y + 27, 1), (c, y + 18, 0), (c - 18, y + 9, 1), (c - 34, y + 8, 1), (24, y + 8, 1), (8, y + 9, 1)]
    # A outra corda é a mesma, virada. As duas pontas curtas ficam do mesmo lado: em lados opostos, o nó escorrega.
    direita = [(2 * c - a, b, 1 - h) for a, b, h in esquerda]
    a, b = trancar([curva(esquerda), curva(direita)], [8.5, 8.5])
    return a, b


def escota():
    """A grossa faz a alça. A fina sobe por dentro, dá a volta por trás das duas pernas e passa por baixo dela mesma."""
    # As duas pontas curtas ficam do mesmo lado: em cima.
    grossa = [(22, 35, 1), (52, 36, 1), (92, 35, 1), (112, 42, 1), (117, 52, 1), (112, 62, 1), (92, 69, 1), (40, 68, 1), (-8, 68, 1)]
    fina = [(176, 58, 0), (140, 57, 0), (117, 54, 0), (100, 48, 2), (84, 35, 3), (72, 22, 1.5), (62, 24, 0), (57, 40, 0), (57, 62, 0), (60, 80, 0), (68, 85, 1), (78, 70, 2), (90, 52, 1.2), (99, 40, 1.8), (106, 24, 2), (112, 8, 2)]
    a, b = trancar([curva(grossa), curva(fina)], [10, 5.5])
    return a, b


def volta_do_fiel():
    """Duas voltas no poste. A do meio cruza por cima, e a ponta entra por baixo dela."""
    e, d = 62, 106
    frente = [
        [(-8, 62, 0), (30, 62, 0), (e, 62, 0), (84, 63, 0), (d, 64, 0), (d + 4, 65, 0)],
        [(e - 4, 74, 2), (e, 72.5, 2), (84, 50, 2), (d, 27.5, 2), (d + 4, 26, 2)],
        [(e - 4, 35, 0), (e, 36, 0), (84, 37, 0), (d, 38, 0), (136, 39, 0), (158, 42, 0)],
    ]
    cordas = trancar([curva(p) for p in frente], [8, 8, 8])
    poste = tronco(84, 40, -4, 104)
    tinta = une(cordas)
    return tinta, poste.difference(tinta.buffer(FOLGA)).intersection(QUADRO)


def lais_de_guia():
    """A ponta sobe por dentro do lacinho, passa por trás da corda comprida e desce pelo mesmo lacinho."""
    # Desenhado em pé, com a corda comprida no alto, e deitado no fim.
    em_pe = [(0, -8, 1), (0, 4, 1), (0, 12, 1.2), (-1, 28, 0), (-13, 41, 0), (-10, 56, 1), (4, 62, 2), (20, 57, 2), (27, 44, 1), (17, 31, 0), (0, 26, 1.2), (-22, 30, 0), (-36, 46, 0), (-38, 68, 0), (-22, 86, 0),
             (6, 92, 0), (34, 87, 0), (38, 76, 0), (20, 66, 0), (12, 54, 1), (12, 31, 2), (12, 16, 1), (1, 8, 0), (-11, 16, 1), (-12, 31, 2), (-5, 46, 2), (0, 60, 0.4), (1, 76, 0)]
    corda, = trancar([curva([(b * 1.62 + 6, 50 - a * 1.12, h) for a, b, h in em_pe])], [7.4])
    return corda, box(0, 0, 0.1, 0.1)


def oito():
    """Corda dobrada, seguindo o desenho de um 8. As duas pernas andam lado a lado, e a dobra sai do outro lado como alça."""
    y = 50
    meio = curva([(2, y, 1), (28, y, 1), (40, y, 1), (60, y + 2, 0.5), (76, y - 1, 0), (92, y - 14, 0.6), (108, y - 20, 1), (122, y - 12, 1), (126, y, 1), (120, y + 14, 0.5), (106, y + 19, 0), (92, y + 14, 0.2), (76, y + 1, 1), (60, y - 14, 0.6),
                  (46, y - 20, 0), (32, y - 12, 0), (28, y, 0), (34, y + 14, 0.6), (50, y + 22, 1), (72, y + 20, 1), (92, y + 12, 1), (108, y + 3, 0.4), (126, y - 1, 0), (138, y - 1, 0)])
    a, b = ao_lado(meio, 3.3), ao_lado(meio, -3.3)
    a, b = a[14:], [(-8, b[0][1], 1), *b]
    fim = [(145, y - 11, 0), (156, y - 12, 0), (163, y - 1, 0), (156, y + 10, 0), (145, y + 9, 0)]
    dobra = curva([b[-1], *fim, a[-1]])
    inteira = b + dobra[1:-1] + a[::-1]
    corda, = trancar([inteira], [5.0])
    return corda, box(0, 0, 0.1, 0.1)


DESENHOS = dict(no_direito=no_direito, escota=escota, volta_do_fiel=volta_do_fiel, lais_de_guia=lais_de_guia, oito=oito)
