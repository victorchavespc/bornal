#!/usr/bin/env python3
"""Reduz o THIRD_PARTY_NOTICE.txt da LiteRT-LM para os créditos do app: junta componentes com o mesmo texto e troca as
cópias idênticas da Apache 2.0 por uma referência. Uso: avisos.py THIRD_PARTY_NOTICE.txt LICENCA_APACHE.txt saida.txt"""
import re, sys
from pathlib import Path

entrada, apache, saida = sys.argv[1:4]
junto = lambda texto: re.sub(r"\s+", " ", texto).strip()
INICIO, FIM = "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION", "END OF TERMS AND CONDITIONS"
corpo = lambda texto: texto[texto.index(INICIO):texto.index(FIM)]
padrao = junto(corpo(Path(apache).read_text()))
MODELO = re.compile(r"APPENDIX: How to apply the Apache License to your work\..*?file or class name and description of purpose be included on the same \"printed page\" as the copyright notice for easier identification within third-party archives\.", re.S)

grupos = {}
for parte in re.split(r"\n={17,}\n", Path(entrada).read_text(errors="replace")):
    nome, _, texto = parte.strip().partition("\n")
    if not nome:
        continue
    paragrafos = [junto(p) for p in re.split(r"\n\s*\n", texto)]
    texto = "\n\n".join(p for p in paragrafos if p and not re.fullmatch(r"[-=* ]+", p))
    while INICIO in texto and FIM in texto and junto(corpo(texto)) == padrao:
        texto = texto.replace(corpo(texto) + FIM, "[Same text as the Apache License 2.0 shown in the other credits of this app.]", 1)
    texto = "\n\n".join(p for p in MODELO.sub("", texto).split("\n\n") if p.strip() and p.strip() not in ("Apache License Version 2.0, January 2004 http://www.apache.org/licenses/", "Apache License Version 2.0, January 2004 https://www.apache.org/licenses/"))
    grupos.setdefault(texto.strip(), []).append(nome.strip())
Path(saida).write_text("\n\n".join("== " + ", ".join(dict.fromkeys(nomes)) + "\n\n" + texto for texto, nomes in grupos.items()).strip() + "\n")
