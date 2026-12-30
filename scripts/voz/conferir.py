"""Compara o que devia ser dito com o que o transcritor ouviu. Número ou negação diferente reprova sempre: numa dose, é o que mata."""
import re, unicodedata
from difflib import SequenceMatcher
from itertools import product
from num2words import num2words

CRITICAS = {"nao", "nunca", "jamais", "sem", "nem", "so", "antes", "depois", "mais", "menos", "ate"}
NUMEROS = set("zero um dois tres quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove vinte trinta quarenta cinquenta sessenta setenta oitenta noventa "
              "cem cento duzentos trezentos quatrocentos quinhentos seiscentos setecentos oitocentos novecentos mil virgula primeiro segundo terceiro quarto quinto sexto setimo oitavo nono decimo meio".split())
IGUAIS = {"bb": "bebe", "honda": "ronda", "uma": "um", "duas": "dois", "catorze": "quatorze", "umi": "ume", "hume": "ume", "shampoo": "xampu", "primeira": "primeiro", "meia": "meio", "pra": "para", "pro": "para", "ta": "esta", "rcp": "erre ce pe", "dea": "de e a", "avc": "a ve ce", "cvv": "ce ve ve", "ucvv": "o ce ve ve", "ocvv": "o ce ve ve",
          "gps": "ge pe esse", "aas": "a a esse", "usb": "u esse be", "oms": "o eme esse", "nph": "ene pe aga", "sms": "esse eme esse", "sos": "esse o esse", "fm": "efe eme", "am": "a eme", "vhf": "ve aga efe", "rg": "erre ge",
          "plb": "pe ele be", "hiv": "aga i ve", "cpf": "ce pe efe", "cd": "ce de", "px": "pe xis", "mah": "miliampere hora", "poe": "ponha", "pff": "pe efe efe", "ha": "a", "as": "a esse",
          "b": "be", "c": "ce", "d": "de", "f": "efe", "g": "ge", "h": "aga", "j": "jota", "k": "ca", "l": "ele", "m": "eme", "n": "ene", "p": "pe", "q": "que", "r": "erre", "s": "esse", "t": "te", "v": "ve", "w": "dablio", "x": "xis", "y": "ipsilon", "z": "ze"}
MEDIDAS = {"km": "quilometros", "cm": "centimetros", "mm": "milimetros", "mg": "miligramas", "ml": "mililitros", "kg": "quilos", "g": "gramas", "l": "litros", "m": "metros", "h": "horas", "min": "minutos", "mcg": "microgramas", "kcal": "calorias", "v": "volts", "w": "watts", "mah": "miliampere hora"}


NUMERO = r"\d+(?:[.,]\d+)*"


def sem_acento(t): return "".join(c for c in unicodedata.normalize("NFD", t.lower()) if unicodedata.category(c) != "Mn")


def soa(t):
    """Mesmo som, mesma escrita: "mecha" e "mexa", "meça" e "messa". O transcritor escolhe qualquer uma."""
    t = t.replace(" ", "")
    for de, para in ((r"ch", "x"), (r"sc(?=[ei])", "ss"), (r"c(?=[ei])", "ss"), (r"g(?=[ei])", "j"), (r"(?<=[aeiou])s(?=[aeiou])", "z"), (r"h", ""), (r"m(?![aeiou])", "n"), (r"ss", "s"), (r"y", "i"), (r"z$", "s"), (r"(.)\1", r"\1")): t = re.sub(de, para, t)
    return t


def em_palavras(numero, um_a_um):
    if um_a_um: return " ".join(num2words(int(d), lang="pt_BR") for d in re.sub(r"\D", "", numero))
    if re.fullmatch(r"\d{1,3}(\.\d{3})+", numero): return num2words(int(numero.replace(".", "")), lang="pt_BR")
    inteira, _, decimal = numero.replace(".", ",").partition(",")
    if not decimal: return num2words(int(inteira), lang="pt_BR")
    zeros = len(decimal) - len(decimal.lstrip("0"))
    return f"{num2words(int(inteira), lang='pt_BR')} vírgula " + "zero " * zeros + (num2words(int(decimal), lang="pt_BR") if decimal.strip("0") else "")


def palavras(texto, um_a_um=()):
    """[um_a_um] diz, para cada número do texto, se ele foi dito algarismo por algarismo, como o 188 do CVV."""
    texto = re.sub(r"(\d+)\s?%(?= (?:a|e|ou) \d+\s?%)", r"\1", texto)  # "60% a 80%" é o jeito escrito de "sessenta a oitenta por cento"
    t = re.sub(r"(\d+)\s?[ºª]", lambda m: num2words(int(m[1]), lang="pt_BR", to="ordinal"), texto).replace("%", " por cento ")
    t = re.sub(r"(\d)\s?(km|cm|mm|mg|ml|kg|g|l|m|h|min|mcg|kcal|v|w|mah)\b", lambda m: f"{m[1]} {MEDIDAS[m[2].lower()]}", t, flags=re.I)
    t = re.sub(r"(?<=\d)(?=[A-Za-z])|(?<=[A-Za-z])(?=\d)", " ", t)
    modos = iter(um_a_um)
    t = re.sub(NUMERO, lambda m: f" {em_palavras(m[0], next(modos, False))} ", t)
    t = re.sub(r"[^a-z ]", " ", sem_acento(t.lower().replace("ç", "ss")).replace("-", " "))
    juntas = " ".join(IGUAIS.get(p, p) for p in t.split())
    return re.sub(r"(\w+)entas\b", r"\1entos", juntas).split()


def confere(devia, ouviu):
    """Devolve (passou, motivo)."""
    passou, motivo = confere_escrito(devia, ouviu)
    # "Dois quilos e meio" o transcritor escreve "2,5 kg".
    e_meio = re.sub(r"(\d+),5\s?(kg|quilos?|litros?|l|metros?|m|horas?|h)\b", r"\1 \2 e meio", ouviu, flags=re.I)
    return (True, "") if not passou and e_meio != ouviu and confere_escrito(devia, e_meio)[0] else (passou, motivo)


def confere_escrito(devia, ouviu):
    certo = palavras(devia)
    melhor = None
    quantos = len(re.findall(NUMERO, ouviu))
    # "188, 24 horas": cada número pode ter sido dito de um jeito. Com muitos, só todos iguais.
    modos = product((False, True), repeat=quantos) if 0 < quantos <= 5 else ((False,) * quantos, (True,) * quantos)
    for um_a_um in modos:
        veio = palavras(ouviu, um_a_um)
        trocas = []
        for tipo, a, b, c, d in SequenceMatcher(None, certo, veio, autojunk=False).get_opcodes():
            if tipo != "equal": trocas.append((" ".join(certo[a:b]), " ".join(veio[c:d])))
        graves = [t for t in trocas if (set(t[0].split()) ^ set(t[1].split())) & (NUMEROS | CRITICAS)]
        # "Ou" e "ao" soam quase como "o", e o transcritor põe ou tira o artigo conforme o que vem depois.
        trocas = [t for t in trocas if t not in {("ou", "o"), ("ao", "o"), ("", "o"), ("", "a"), ("o", ""), ("a", "")}]
        trocas = [t for t in trocas if soa(t[0]) != soa(t[1])]
        # "sua" e "suar", "cobri-la" e "cobrila": escrita diferente do mesmo som.
        longe = [t for t in trocas if SequenceMatcher(None, t[0].replace(" ", ""), t[1].replace(" ", "")).ratio() < 0.7]
        parecido = SequenceMatcher(None, soa("".join(certo)), soa("".join(veio)), autojunk=False).ratio()
        nota = (len(graves), len(longe), -parecido)
        if melhor is None or nota < melhor[0]: melhor = (nota, graves, longe, parecido)
    _, graves, longe, parecido = melhor
    if graves: return False, f"número ou negação: {graves}"
    if longe or parecido < 0.93: return False, f"parecido {parecido:.2f}: {longe}"
    return True, ""


if __name__ == "__main__":
    certos = [("Se não respirar, ligue um nove dois.", "Se não respirar, ligue 192."), ("Beba dois litros de duas em duas horas.", "Beba 2 litros de 2 em 2 horas."),
              ("Hipoclorito a dois vírgula cinco por cento para mil litros", "Hipoclorito a 2,5% para 1.000 litros."), ("Faça a erre cê pê.", "Faça a RCP."), ("Passo três. Dê duzentas gramas.", "Passo 3, dê 200 gramas."),
              ("Nunca á á ésse nem ibuprofeno: pioram o sangramento.", "Nunca há A, S nem ibuprofeno, pioram o sangramento."), ("Dê cinco mililitros", "Dê 5 ml"), ("Ou amoxicilina, de oito em oito horas.", "O amoxicilina, de 8 em 8 horas."),
              ("Ligue um oito oito, o cê vê vê, de graça e vinte e quatro horas.", "Ligue 188-UCVV, de graça e 24 horas."), ("Sacuda e ponha ao sol.", "Sacuda e ponha o sol."), ("O que vale quando dinheiro não vale", "O que vale quando o dinheiro não vale?"),
              ("Mecha no centro.", "Mexa no centro."), ("Meça a temperatura.", "Messa a temperatura."), ("Água sanitária também vence", "Água sanitária também vem se..."), ("Ponha compressa fria.", "Põe a compressa fria."), ("Lâmpada de doze volts.", "Lâmpada de 12V."), ("Um de dez mil miliampère-hora", "Um de 10.000 mAh."), ("De sessenta a oitenta por cento.", "De 60% a 80%."), ("Curtir com pedra-ume", "Curtir com pedra UMI."),
              ("Chega a dois quilos e meio com cerca de seis meses.", "Chega a 2,5 kg com cerca de 6 meses."), ("Cloro a dois vírgula cinco litros", "Cloro a 2,5 litros.")]
    errados = [("Se não respirar, ligue.", "Se respirar, ligue."), ("Dê dez gotas.", "Dê 2 gotas."), ("Ferva por um minuto.", "Ferva por 11 minutos."), ("Lave com água e sabão.", "Lave com água."), ("Nunca faça vomitar.", "Faça vomitar."), ("Lave ou seque.", "Lave e seque."),
               ("Ligue um oito oito, vinte e quatro horas.", "Ligue 188, 22 horas."), ("Ligue um nove dois.", "Ligue 193."), ("Dê vinte e quatro gotas.", "Dê 2, 4 gotas."), ("Dê a água.", "Dê sem água."), ("Lave a casa.", "Lave a calça."), ("Ferva a água.", "Beba a água."), ("Água sanitária também vence", "Água sanitária também vem."), ("Dê dois quilos e meio.", "Dê 3,5 kg."), ("Dê dois quilos.", "Dê 2,5 kg.")]
    for d, o in certos: assert confere(d, o)[0], (d, o, confere(d, o))
    for d, o in errados: assert not confere(d, o)[0], (d, o)
    print("conferência certa")
