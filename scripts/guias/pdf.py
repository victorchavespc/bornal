#!/usr/bin/env python3
"""Junta os guias num PDF para ler, imprimir e corrigir com calma.

Uso: pdf.py saida.pdf [tema...]
Sem tema, vão todos. Ex.: pdf.py saude.pdf primeiros-socorros brasil agua comida

O número de cada linha e de cada desenho (12.3) serve para apontar a correção. Usa o Chromium da máquina para montar as páginas.
"""
import datetime, html, os, pathlib, re, shutil, subprocess, sys, tempfile
import xml.etree.ElementTree as xml

RAIZ = pathlib.Path(__file__).resolve().parents[2]
GUIAS = RAIZ / "app/src/main/assets/guias"
DESENHOS = RAIZ / "app/src/main/res/drawable"
# Na mesma ordem do aplicativo.
TEMAS = [
    ("primeiros-socorros", "Primeiros socorros"), ("sem-socorro", "Quando o socorro não vem"), ("brasil", "Brasil: bichos, doenças e enchentes"),
    ("agua", "Água"), ("comida", "Comida"), ("abrigo-e-fogo", "Abrigo e fogo"), ("desastres", "Desastres"), ("orientacao", "Orientação"),
    ("energia-e-comunicacao", "Energia e comunicação"), ("oficios", "Fazer e consertar"), ("pessoas", "Pessoas"),
]
CROMOS = ["/opt/pw-browsers/chromium", "chromium", "chromium-browser", "google-chrome"]
e = html.escape


def data(iso):
    return "/".join(reversed(iso.split("-")))


def ler(arquivo):
    alto, baixo = arquivo.read_text(encoding="utf-8").split("\n---\n", 1)
    campos = {}
    for linha in filter(str.strip, alto.split("\n")):
        nome, valor = linha.split(":", 1)
        campos.setdefault(nome.strip(), []).append(valor.strip())
    secoes = []
    for linha in filter(None, map(str.strip, baixo.split("\n"))):
        if linha.startswith("# "):
            secoes.append((linha[2:], []))
        else:
            secoes[-1][1].append(linha)
    return {"id": f"{arquivo.parent.name}/{arquivo.stem}", "campos": campos, "secoes": secoes}


def desenho(nome):
    """O mesmo desenho do aplicativo, em preto e cinza, para sair bem em qualquer impressora."""
    android = "{http://schemas.android.com/apk/res/android}"
    vetor = xml.parse(DESENHOS / f"figura_{nome}.xml").getroot()
    tracos = "".join(f'<path d="{e(t.get(android + "pathData"))}" fill-opacity="{t.get(android + "fillAlpha", "1")}" fill-rule="evenodd"/>' for t in vetor.iter("path"))
    return f'<svg viewBox="0 0 {vetor.get(android + "viewportWidth")} {vetor.get(android + "viewportHeight")}">{tracos}</svg>'


def linha_do_guia(numero, texto):
    passo = re.match(r"(\d+)\. (.+)", texto)
    figura = re.match(r"> ([a-z_]+): (.+)", texto)
    if figura:
        return f'<div class="linha"><span class="n">{numero}</span><span class="desenho">{desenho(figura[1])}<i>Desenho: {e(figura[2])}</i></span></div>'
    if passo:
        corpo = f"<b>{passo[1]}.</b> {e(passo[2])}"
    elif texto.startswith("- "):
        corpo = f"• {e(texto[2:])}"
    elif texto.startswith("+ "):
        corpo = f'<i class="porque">{e(texto[2:])}</i>'
    else:
        corpo = e(texto)
    return f'<div class="linha"><span class="n">{numero}</span><span>{corpo}</span></div>'


def guia_em_html(numero, guia):
    c, conta, partes = guia["campos"], 0, []
    ligar = f'<span class="ligar">Ligue {e(c["ligar"][0])}</span>' if c.get("ligar", [""])[0] else ""
    for titulo, linhas in guia["secoes"]:
        partes.append(f"<h4>{e(titulo)}</h4>")
        tabela = [linha.strip("|").split("|") for linha in linhas if linha.startswith("|")]
        for i, texto in enumerate(linhas):
            if texto.startswith("|"):
                continue
            # Passos seguidos com o mesmo desenho: um só basta, como no aplicativo.
            if texto.startswith("> ") and i >= 2 and linhas[i - 2] == texto:
                continue
            conta += 1
            partes.append(linha_do_guia(f"{numero}.{conta}", texto))
        if tabela:
            conta += 1
            quadro = "".join("<tr>" + "".join(f"<{marca}>{e(celula.strip())}</{marca}>" for celula in celulas) + "</tr>" for marca, celulas in zip(["th"] + ["td"] * len(tabela), tabela))
            partes.append(f'<div class="linha"><span class="n">{numero}.{conta}</span><table>{quadro}</table></div>')
    fontes = "".join(f'<li>{e(nome.strip())}<br><a href="{e(url.strip())}">{e(url.strip())}</a></li>' for nome, url in (f.split("|") for f in c["fonte"]))
    pratica = f'<p>Da prática, sem órgão oficial que confirme: {e(c["pratica"][0])}</p>' if c.get("pratica") else ""
    return f'''<article id="g{numero}"><h3>{numero}. {e(c["titulo"][0])} {ligar}</h3><p class="resumo">{e(c["resumo"][0])}</p>{"".join(partes)}
<div class="fontes"><b>Fontes, consultadas em {data(c["consulta"][0])}</b>{pratica}<ol>{fontes}</ol></div></article>'''


ESTILO = '''
@page { size: A4; margin: 17mm 16mm 18mm; @bottom-left { content: "Bornal, guias, DATA"; font: 8pt "Liberation Sans"; color: #666 } @bottom-right { content: counter(page) " de " counter(pages); font: 8pt "Liberation Sans"; color: #666 } }
* { box-sizing: border-box } body { font: 10.5pt/1.42 "Liberation Sans", "DejaVu Sans", sans-serif; color: #1b1b1b; margin: 0 }
h1 { font-size: 24pt; margin: 0 0 4mm; color: #1d5a40 } h2 { font-size: 17pt; margin: 0 0 1mm; color: #1d5a40; break-before: page }
h3 { font-size: 13.5pt; margin: 0 0 1mm; break-after: avoid } h4 { font-size: 10.5pt; margin: 3mm 0 1mm; color: #1d5a40; break-after: avoid }
article { margin: 0 0 9mm; padding-top: 4mm; border-top: 1.2pt solid #1d5a40 } .resumo { margin: 0 0 1mm; color: #444; break-after: avoid }
.linha { display: flex; gap: 3mm; margin: .7mm 0; break-inside: avoid } .n { flex: 0 0 13mm; font-size: 8pt; line-height: 15pt; color: #777 }
.linha:has(+ .linha .desenho) { break-after: avoid }
.desenho { display: flex; gap: 4mm; align-items: center; font-size: 9pt; color: #444 } .desenho svg { flex: 0 0 62mm; height: 36.9mm; border: .6pt solid #999; border-radius: 2mm }
.ligar { font-size: 9pt; background: #b3261e; color: #fff; padding: .6mm 2mm; border-radius: 1mm; white-space: nowrap }
.fontes { font-size: 8pt; color: #444; margin-top: 3mm; break-inside: avoid } .fontes ol { margin: 1mm 0 0; padding-left: 5mm } a { color: #1d5a40; text-decoration: none; overflow-wrap: anywhere }
.porque { color: #555 }
.sumario { columns: 3; column-gap: 6mm; font-size: 8.5pt } .sumario div { break-inside: avoid; margin: .4mm 0 } .sumario b { display: block; margin-top: 2.5mm; break-after: avoid; color: #1d5a40 }
.aviso { border-left: 1.2mm solid #b3261e; padding: 1mm 0 1mm 4mm } table { border-collapse: collapse } td, th { border: .6pt solid #aaa; padding: 1mm 3mm; text-align: left; font-size: 9.5pt }
'''


def montar(temas):
    numero, corpo, sumario, total = 0, [], [], 0
    for pasta, nome in TEMAS:
        if pasta not in temas:
            continue
        corpo.append(f"<h2>{e(nome)}</h2>")
        sumario.append(f"<b>{e(nome)}</b>")
        for arquivo in sorted((GUIAS / pasta).glob("*.txt"), key=lambda a: ler(a)["campos"]["titulo"][0]):
            numero += 1
            guia = ler(arquivo)
            corpo.append(guia_em_html(numero, guia))
            sumario.append(f'<div><a href="#g{numero}">{numero}. {e(guia["campos"]["titulo"][0])}</a></div>')
    if "primeiros-socorros" in temas:
        corpo.append(triagem())
    # O mesmo aviso que abre o aplicativo.
    resumo = (GUIAS.parent / "riscos.md").read_text(encoding="utf-8").split("## Em resumo\n")[1].split("\n\n")[0]
    riscos = "<br>".join(e(linha.removeprefix("- ")) for linha in resumo.split("\n"))
    hoje = datetime.date.today().strftime("%d/%m/%Y")
    capa = f'''<h1>Bornal: guias de emergência e sobrevivência</h1><p>Os {numero} guias do aplicativo Bornal, como aparecem na tela. Papel não precisa de bateria.</p>
<p class="aviso">{riscos}</p>
<p>Cada linha e cada desenho têm um número, como 12.3. Para corrigir, basta o número e o que mudar.</p>
<h2>Lista dos guias</h2><div class="sumario">{"".join(sumario)}</div>'''
    return f'<!doctype html><html lang="pt-BR"><meta charset="utf-8"><title>Bornal: guias</title><style>{ESTILO.replace("DATA", hoje)}</style><body>{capa}{"".join(corpo)}</body></html>', numero


def triagem():
    """O caminho do botão SOCORRO: o que a pessoa toca e qual guia abre."""
    titulos = {a.stem: ler(a)["campos"]["titulo"][0] for a in GUIAS.glob("*/*.txt")}
    linhas = []
    for linha in (GUIAS.parent / "triagem.txt").read_text(encoding="utf-8").split("\n"):
        if linha.startswith("# "):
            linhas.append(f'<tr><th colspan="2">{e(linha[2:])}</th></tr>')
        elif "|" in linha:
            guia, texto = map(str.strip, linha.split("|"))
            linhas.append(f"<tr><td>{e(texto)}</td><td>{e(titulos[guia])}</td></tr>")
    return f'<h2>Anexo: perguntas do botão SOCORRO</h2><p>Quem aperta SOCORRO escolhe o que está vendo, e o aplicativo abre o guia da direita.</p><table>{"".join(linhas)}</table>'


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    saida = pathlib.Path(sys.argv[1]).resolve()
    temas = sys.argv[2:] or [t[0] for t in TEMAS]
    if desconhecidos := set(temas) - {t[0] for t in TEMAS}:
        sys.exit(f"Tema desconhecido: {', '.join(desconhecidos)}")
    pagina, numero = montar(temas)
    cromo = next((c for c in map(shutil.which, CROMOS) if c), None) or sys.exit("Falta o Chromium")
    with tempfile.TemporaryDirectory() as pasta:
        origem = pathlib.Path(pasta, "guias.html")
        origem.write_text(pagina, encoding="utf-8")
        subprocess.run([cromo, "--headless", "--no-sandbox", "--disable-gpu", "--no-pdf-header-footer", "--generate-pdf-document-outline", f"--user-data-dir={pasta}/perfil", f"--print-to-pdf={saida}", origem.as_uri()], check=True, stderr=subprocess.DEVNULL, timeout=100)
    print(f"{numero} guias em {saida} ({saida.stat().st_size // 1024} kB)")


if __name__ == "__main__":
    main()
