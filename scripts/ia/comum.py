"""O que falta.py e responder.py decidem igual."""
import re, unicodedata
from pathlib import Path


def do_modelo(dados, saida):
    """Só o que o app perguntaria a este modelo: o nome dele vem no fim do nome do arquivo de respostas."""
    modelo = Path(saida).stem.rsplit("-", 1)[-1]
    return [c for c in dados["casos"] if modelo in c["so"]]


def recusou(dados, caso, texto):
    """O app pergunta de novo sem os trechos quando a IA só diz que eles não falam do assunto."""
    simples = "".join(c for c in unicodedata.normalize("NFD", texto.lower()) if not unicodedata.combining(c))
    return bool(caso.get("semTrechos")) and len(texto.strip()) <= dados["maiorRecusa"] and re.search(dados["recusa"], simples) is not None


def respondida(dados, caso, feita):
    """Mesmo pedido, mesma resposta: o que não mudou não precisa ser refeito."""
    return bool(feita) and feita["pedido"] == caso["pedido"] and feita["regras"] == caso["regras"] and (feita.get("segunda") is not None or not recusou(dados, caso, feita["resposta"]))
