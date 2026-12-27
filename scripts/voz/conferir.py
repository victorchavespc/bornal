"""Compara o que devia ser dito com o que o transcritor ouviu. Número ou negação diferente reprova sempre: numa dose, é o que mata."""
import re, unicodedata
from difflib import SequenceMatcher
from num2words import num2words

CRITICAS = {"nao", "nunca", "jamais", "sem", "nem", "so", "antes", "depois", "mais", "menos", "ate"}
NUMEROS = set("zero um dois tres quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove vinte trinta quarenta cinquenta sessenta setenta oitenta noventa "
              "cem cento duzentos trezentos quatrocentos quinhentos seiscentos setecentos oitocentos novecentos mil virgula primeiro segundo terceiro quarto quinto sexto setimo oitavo nono decimo meio".split())
IGUAIS = {"uma": "um", "duas": "dois", "catorze": "quatorze", "primeira": "primeiro", "meia": "meio", "pra": "para", "pro": "para", "ta": "esta", "rcp": "erre ce pe", "dea": "de e a", "avc": "a ve ce", "cvv": "ce ve ve",
          "gps": "ge pe esse", "aas": "a a esse", "usb": "u esse be", "oms": "o eme esse", "nph": "ene pe aga", "sms": "esse eme esse", "sos": "esse o esse", "fm": "efe eme", "am": "a eme", "vhf": "ve aga efe", "rg": "erre ge",
          "plb": "pe ele be", "hiv": "aga i ve", "cpf": "ce pe efe", "cd": "ce de", "px": "pe xis", "pff": "pe efe efe", "ha": "a", "as": "a esse",
          "b": "be", "c": "ce", "d": "de", "f": "efe", "g": "ge", "h": "aga", "l": "ele", "m": "eme", "n": "ene", "p": "pe", "q": "que", "r": "erre", "s": "esse", "t": "te", "v": "ve", "x": "xis", "z": "ze"}
MEDIDAS = {"km": "quilometros", "cm": "centimetros", "mm": "milimetros", "mg": "miligramas", "ml": "mililitros", "kg": "quilos", "g": "gramas", "l": "litros", "m": "metros", "h": "horas", "min": "minutos", "mcg": "microgramas", "kcal": "calorias"}


def sem_acento(t): return "".join(c for c in unicodedata.normalize("NFD", t.lower()) if unicodedata.category(c) != "Mn")


def em_palavras(numero, um_a_um):
    if um_a_um: return " ".join(num2words(int(d), lang="pt_BR") for d in re.sub(r"\D", "", numero))
    if re.fullmatch(r"\d{1,3}(\.\d{3})+", numero): return num2words(int(numero.replace(".", "")), lang="pt_BR")
    inteira, _, decimal = numero.replace(".", ",").partition(",")
    if not decimal: return num2words(int(inteira), lang="pt_BR")
    zeros = len(decimal) - len(decimal.lstrip("0"))
    return f"{num2words(int(inteira), lang='pt_BR')} vírgula " + "zero " * zeros + (num2words(int(decimal), lang="pt_BR") if decimal.strip("0") else "")


def palavras(texto, um_a_um=False):
    t = re.sub(r"(\d+)\s?[ºª]", lambda m: num2words(int(m[1]), lang="pt_BR", to="ordinal"), texto).replace("%", " por cento ")
    t = re.sub(r"(\d)\s?(km|cm|mm|mg|ml|kg|g|l|m|h|min|mcg|kcal)\b", lambda m: f"{m[1]} {MEDIDAS[m[2].lower()]}", t, flags=re.I)
    t = re.sub(r"(?<=\d)(?=[A-Za-z])|(?<=[A-Za-z])(?=\d)", " ", t)
    t = re.sub(r"\d+(?:[.,]\d+)*", lambda m: f" {em_palavras(m[0], um_a_um)} ", t)
    t = re.sub(r"[^a-z ]", " ", sem_acento(t).replace("-", " "))
    juntas = " ".join(IGUAIS.get(p, p) for p in t.split())
    return re.sub(r"(\w+)entas\b", r"\1entos", juntas).split()


def confere(devia, ouviu):
    """Devolve (passou, motivo)."""
    certo = palavras(devia)
    melhor = None
    for um_a_um in (False, True):
        veio = palavras(ouviu, um_a_um)
        trocas = []
        for tipo, a, b, c, d in SequenceMatcher(None, certo, veio, autojunk=False).get_opcodes():
            if tipo != "equal": trocas.append((" ".join(certo[a:b]), " ".join(veio[c:d])))
        graves = [t for t in trocas if (set(t[0].split()) ^ set(t[1].split())) & (NUMEROS | CRITICAS)]
        # No começo da frase, "ou" e "o" soam quase iguais, e o transcritor escolhe pelo que vem depois.
        trocas = [t for t in trocas if t != ("ou", "o")]
        # "sua" e "suar", "cobri-la" e "cobrila": escrita diferente do mesmo som.
        longe = [t for t in trocas if SequenceMatcher(None, t[0].replace(" ", ""), t[1].replace(" ", "")).ratio() < 0.7]
        parecido = SequenceMatcher(None, " ".join(certo), " ".join(veio), autojunk=False).ratio()
        nota = (len(graves), len(longe), -parecido)
        if melhor is None or nota < melhor[0]: melhor = (nota, graves, longe, parecido)
    _, graves, longe, parecido = melhor
    if graves: return False, f"número ou negação: {graves}"
    if longe or parecido < 0.93: return False, f"parecido {parecido:.2f}: {longe}"
    return True, ""


if __name__ == "__main__":
    certos = [("Se não respirar, ligue um nove dois.", "Se não respirar, ligue 192."), ("Beba dois litros de duas em duas horas.", "Beba 2 litros de 2 em 2 horas."),
              ("Hipoclorito a dois vírgula cinco por cento para mil litros", "Hipoclorito a 2,5% para 1.000 litros."), ("Faça a erre cê pê.", "Faça a RCP."), ("Passo três. Dê duzentas gramas.", "Passo 3, dê 200 gramas."),
              ("Nunca á á ésse nem ibuprofeno: pioram o sangramento.", "Nunca há A, S nem ibuprofeno, pioram o sangramento."), ("Dê cinco mililitros", "Dê 5 ml"), ("Ou amoxicilina, de oito em oito horas.", "O amoxicilina, de 8 em 8 horas.")]
    errados = [("Se não respirar, ligue.", "Se respirar, ligue."), ("Dê dez gotas.", "Dê 2 gotas."), ("Ferva por um minuto.", "Ferva por 11 minutos."), ("Lave com água e sabão.", "Lave com água."), ("Nunca faça vomitar.", "Faça vomitar."), ("Lave ou seque.", "Lave e seque.")]
    for d, o in certos: assert confere(d, o)[0], (d, o, confere(d, o))
    for d, o in errados: assert not confere(d, o)[0], (d, o)
    print("conferência certa")
