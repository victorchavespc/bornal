#!/usr/bin/env python3
"""Acha, em arquivos .dex, o que só existe em Android mais novo que o mínimo do app.

Uso: android_minimo.py MINIMO api-versions.xml [--visto classe.membro]... arquivo.dex...

--visto: o que o código só chama depois de conferir a versão do Android. O .dex não conta isso.

O lint confere o módulo app, mas não olha o robô nem o nucleo e o roteador, que são Java e Kotlin puros: ali, um readNBytes
compila, passa em todos os testes no computador e derruba o app no Android 10.
"""
import struct
import sys
import xml.etree.ElementTree as ET


def tabela(caminho):
    """classe -> (desde, pais, {membro: desde}); do jeito que o SDK publica."""
    classes = {}
    for c in ET.parse(caminho).getroot().iter("class"):
        desde = int(c.get("since", "1").split(".")[0])
        pais, membros = [], {}
        for m in c:
            nivel = int(m.get("since", str(desde)).split(".")[0])
            if m.tag in ("extends", "implements"):
                pais.append((m.get("name"), nivel))
            elif m.tag in ("method", "field"):
                membros[m.get("name")] = nivel
        classes[c.get("name")] = (desde, pais, membros)
    return classes


def niveis(classes, classe, membro):
    """Em que Android o membro apareceu, por cada caminho de herança. Vale o mais antigo."""
    if classe not in classes:
        return []
    desde, pais, membros = classes[classe]
    achados = [max(desde, membros[membro])] if membro in membros else []
    for pai, nivel in pais:
        achados += [max(nivel, n) for n in niveis(classes, pai, membro)]
    return achados


def referencias(caminho):
    """Todas as classes, os métodos e os campos que o arquivo cita."""
    d = open(caminho, "rb").read()
    assert d[:3] == b"dex", f"{caminho} não é um .dex"
    u32 = lambda p: struct.unpack_from("<I", d, p)[0]
    n_textos, em_textos, n_tipos, em_tipos, n_protos, em_protos, n_campos, em_campos, n_metodos, em_metodos = struct.unpack_from("<10I", d, 0x38)

    def texto(i):
        p = u32(em_textos + 4 * i)
        while d[p] & 0x80:
            p += 1
        p += 1
        return d[p:d.index(b"\0", p)].decode("utf-8", "replace")

    tipos = [texto(u32(em_tipos + 4 * i)) for i in range(n_tipos)]

    def proto(i):
        _, volta, em_lista = struct.unpack_from("<III", d, em_protos + 12 * i)
        lista = struct.unpack_from(f"<{u32(em_lista)}H", d, em_lista + 4) if em_lista else ()
        return "(" + "".join(tipos[t] for t in lista) + ")" + tipos[volta]

    nome = lambda t: t[1:-1] if t.startswith("L") else None
    for t in tipos:
        if nome(t):
            yield nome(t), None
    for i in range(n_campos):
        classe, _, qual = struct.unpack_from("<HHI", d, em_campos + 8 * i)
        yield nome(tipos[classe]), texto(qual)
    for i in range(n_metodos):
        classe, p, qual = struct.unpack_from("<HHI", d, em_metodos + 8 * i)
        yield nome(tipos[classe]), texto(qual) + proto(p)


def main():
    minimo, classes = int(sys.argv[1]), tabela(sys.argv[2])
    resto, vistos, arquivos = iter(sys.argv[3:]), set(), []
    for item in resto:
        if item == "--visto":
            vistos.add(next(resto))
        else:
            arquivos.append(item)
    assert arquivos, "faltou dizer os arquivos .dex"
    achados = set()
    for dex in arquivos:
        for classe, membro in referencias(dex):
            if classe not in classes:
                continue
            if membro is None:
                if classes[classe][0] > minimo:
                    achados.add((classes[classe][0], classe, ""))
                continue
            quando = niveis(classes, classe, membro)
            if quando and min(quando) > minimo:
                achados.add((min(quando), classe, membro))
    achados = {a for a in achados if f"{a[1]}.{a[2].split('(')[0]}" not in vistos}
    for nivel, classe, membro in sorted(achados):
        print(f"API {nivel}: {classe}{'.' if membro else ''}{membro}")
    sys.exit(1 if achados else 0)


if __name__ == "__main__":
    main()
