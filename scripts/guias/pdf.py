#!/usr/bin/env python3
"""Junta os guias num PDF para a revisão de um profissional.

Uso: pdf.py saida.pdf [tema...]
Sem tema, vão todos. Ex.: pdf.py saude.pdf primeiros-socorros brasil agua comida

O número de cada linha e de cada desenho (12.3) serve para apontar a correção. Usa o Chromium da máquina para montar as páginas.
"""
import datetime, html, os, pathlib, re, shutil, subprocess, sys, tempfile
import xml.etree.ElementTree as xml

RAIZ = pathlib.Path(__file__).resolve().parents[2]
GUIAS = RAIZ / "app/src/main/assets/guias"
DESENHOS = RAIZ / "app/src/main/res/drawable"
# Na mesma ordem do aplicativo, com o tipo de profissional que faz sentido para cada um.
TEMAS = [
    ("primeiros-socorros", "Primeiros socorros", "medicina de emergência, enfermagem ou bombeiro militar"),
    ("brasil", "Brasil: bichos, doenças e enchentes", "medicina, enfermagem ou vigilância em saúde"),
    ("agua", "Água", "vigilância sanitária ou saúde pública"),
    ("comida", "Comida", "nutrição, segurança de alimentos ou vigilância sanitária"),
    ("abrigo-e-fogo", "Abrigo e fogo", "bombeiro militar ou instrução de sobrevivência"),
    ("desastres", "Desastres", "defesa civil ou bombeiro militar"),
    ("orientacao", "Orientação", "instrução de sobrevivência ou busca e salvamento"),
    ("energia-e-comunicacao", "Energia e comunicação", "eletricista, radioamador ou defesa civil"),
    ("pessoas", "Pessoas", "psicologia, serviço social ou defesa civil"),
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
    else:
        corpo = e(texto)
    return f'<div class="linha"><span class="n">{numero}</span><span>{corpo}</span></div>'


def guia_em_html(numero, guia):
    c, conta, partes = guia["campos"], 0, []
    ligar = f'<span class="ligar">Ligue {e(c["ligar"][0])}</span>' if c.get("ligar", [""])[0] else ""
    for titulo, linhas in guia["secoes"]:
        partes.append(f"<h4>{e(titulo)}</h4>")
        for i, texto in enumerate(linhas):
            # Passos seguidos com o mesmo desenho: um só basta, como no aplicativo.
            if texto.startswith("> ") and i >= 2 and linhas[i - 2] == texto:
                continue
            conta += 1
            partes.append(linha_do_guia(f"{numero}.{conta}", texto))
    fontes = "".join(f'<li>{e(nome.strip())}<br><a href="{e(url.strip())}">{e(url.strip())}</a></li>' for nome, url in (f.split("|") for f in c["fonte"]))
    revisor = c.get("revisor", [""])[0]
    situacao = f"Revisado por {e(revisor)}" if revisor else "Ainda não revisado por profissional"
    return f'''<article id="g{numero}"><h3>{numero}. {e(c["titulo"][0])} {ligar}</h3><p class="resumo">{e(c["resumo"][0])}</p>{"".join(partes)}
<div class="fontes"><b>Fontes, consultadas em {data(c["consulta"][0])}</b><ol>{fontes}</ol></div>
<div class="parecer"><div>{situacao}. &nbsp; <b>Parecer:</b> &nbsp; ☐ Correto &nbsp;&nbsp; ☐ Corrigir as linhas abaixo &nbsp;&nbsp; ☐ Não publicar</div><div class="risco"></div><div class="risco"></div></div></article>'''


ESTILO = '''
@page { size: A4; margin: 17mm 16mm 18mm; @bottom-left { content: "Bornal, guias para revisão, DATA"; font: 8pt "Liberation Sans"; color: #666 } @bottom-right { content: counter(page) " de " counter(pages); font: 8pt "Liberation Sans"; color: #666 } }
* { box-sizing: border-box } body { font: 10.5pt/1.42 "Liberation Sans", "DejaVu Sans", sans-serif; color: #1b1b1b; margin: 0 }
h1 { font-size: 24pt; margin: 0 0 4mm; color: #1d5a40 } h2 { font-size: 17pt; margin: 0 0 1mm; color: #1d5a40; break-before: page }
h3 { font-size: 13.5pt; margin: 0 0 1mm; break-after: avoid } h4 { font-size: 10.5pt; margin: 3mm 0 1mm; color: #1d5a40; break-after: avoid }
article { margin: 0 0 9mm; padding-top: 4mm; border-top: 1.2pt solid #1d5a40 } .resumo { margin: 0 0 1mm; color: #444; break-after: avoid }
.linha { display: flex; gap: 3mm; margin: .7mm 0; break-inside: avoid } .n { flex: 0 0 13mm; font-size: 8pt; line-height: 15pt; color: #777 }
.linha:has(+ .linha .desenho) { break-after: avoid }
.desenho { display: flex; gap: 4mm; align-items: center; font-size: 9pt; color: #444 } .desenho svg { flex: 0 0 62mm; height: 36.9mm; border: .6pt solid #999; border-radius: 2mm }
.ligar { font-size: 9pt; background: #b3261e; color: #fff; padding: .6mm 2mm; border-radius: 1mm; white-space: nowrap }
.fontes { font-size: 8pt; color: #444; margin-top: 3mm; break-inside: avoid } .fontes ol { margin: 1mm 0 0; padding-left: 5mm } a { color: #1d5a40; text-decoration: none; overflow-wrap: anywhere }
.parecer { font-size: 9pt; border: .8pt solid #999; border-radius: 1mm; padding: 2mm 3mm 4mm; margin-top: 3mm; break-inside: avoid } .risco { border-bottom: .6pt solid #aaa; height: 7mm }
.quem { color: #555; margin: 0 0 6mm } .campo { display: flex; gap: 3mm; margin: 5mm 0 0; align-items: end } .campo i { flex: 1; border-bottom: .6pt solid #888; height: 5mm }
.sumario { columns: 3; column-gap: 6mm; font-size: 8.5pt } .sumario div { break-inside: avoid; margin: .4mm 0 } .sumario b { display: block; margin-top: 2.5mm; break-after: avoid; color: #1d5a40 }
.aviso { border-left: 1.2mm solid #b3261e; padding: 1mm 0 1mm 4mm } table { border-collapse: collapse } td, th { border: .6pt solid #aaa; padding: 1mm 3mm; text-align: left; font-size: 9.5pt }
'''


def montar(temas):
    numero, corpo, sumario, total = 0, [], [], 0
    for pasta, nome, quem in TEMAS:
        if pasta not in temas:
            continue
        corpo.append(f'<h2>{e(nome)}</h2><p class="quem">Quem pode revisar: {e(quem)}.</p>')
        sumario.append(f"<b>{e(nome)}</b>")
        for arquivo in sorted((GUIAS / pasta).glob("*.txt"), key=lambda a: ler(a)["campos"]["titulo"][0]):
            numero += 1
            guia = ler(arquivo)
            corpo.append(guia_em_html(numero, guia))
            sumario.append(f'<div><a href="#g{numero}">{numero}. {e(guia["campos"]["titulo"][0])}</a></div>')
    if "primeiros-socorros" in temas:
        corpo.append(triagem())
    hoje = datetime.date.today().strftime("%d/%m/%Y")
    capa = f'''<h1>Bornal: guias para revisão</h1><p>Bornal é um aplicativo gratuito de emergência e sobrevivência que funciona sem internet. Este documento traz os {numero} guias dele, como aparecem na tela.</p>
<p class="aviso"><b>Conteúdo ainda não revisado por profissional.</b> Os textos foram escritos a partir das fontes citadas em cada guia, sem revisão técnica. Não use para treinar nem para atender ninguém antes da revisão.</p>
<h4>Como revisar</h4><p>Cada linha e cada desenho têm um número, como 12.3. Para corrigir, basta mandar o número e o que mudar, por mensagem mesmo. Não é preciso revisar tudo: pode ser um guia só ou uma parte.</p>
<p>O que mais ajuda saber: passo errado ou perigoso; ordem errada; algo que falta e pode custar uma vida; frase que um leigo assustado entenderia mal; desenho que ensina errado; fonte vencida ou diretriz mais nova.</p>
<p>O nome e o registro de quem revisou aparecem no guia, dentro do aplicativo, só com autorização.</p>
<div class="campo">Nome <i></i></div><div class="campo">Profissão e registro (CRM, Coren, outro) <i></i></div><div class="campo">Guias revisados <i></i></div><div class="campo">Data <i></i> Assinatura <i></i></div><p style="margin-top:6mm">☐ Autorizo mostrar meu nome e registro no aplicativo.</p>
<h2>Lista dos guias</h2><div class="sumario">{"".join(sumario)}</div>'''
    return f'<!doctype html><html lang="pt-BR"><meta charset="utf-8"><title>Bornal: guias para revisão</title><style>{ESTILO.replace("DATA", hoje)}</style><body>{capa}{"".join(corpo)}</body></html>', numero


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
