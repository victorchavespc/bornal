"""Deixa as gravações no ponto do app: tratamento do som, mesma altura em todas e Ogg Opus leve. Uso: tratar.py PASTA_BRUTA tratamento.txt PASTA_PRONTA"""
import os, sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import subprocess
import numpy as np

TAXA = 48000
ALVO_DB = -19.0


def nivelar(som, taxa):
    """Todas as frases na mesma altura de som, medida só onde há fala."""
    passo = taxa // 50
    forca = np.array([np.mean(som[i:i + passo] ** 2) for i in range(0, max(1, len(som) - passo), passo)])
    fala = forca[forca > forca.max() * 0.01]
    ganho = 10 ** (ALVO_DB / 20) / np.sqrt(fala.mean())
    return som * ganho


def tratar(origem, tratamento, destino):
    lido = subprocess.run(["ffmpeg", "-v", "error", "-threads", "1", "-i", str(origem), "-filter_complex", f"[0:a]{tratamento}[s]", "-map", "[s]", "-ac", "1", "-ar", str(TAXA), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    pronto = nivelar(np.frombuffer(lido, np.float32), TAXA)
    # As pontas entram e saem em 10 ms, para não estalar.
    rampa = np.linspace(0, 1, TAXA // 100); pronto[:len(rampa)] *= rampa; pronto[-len(rampa):] *= rampa[::-1]
    subprocess.run(["ffmpeg", "-v", "error", "-threads", "1", "-f", "f32le", "-ar", str(TAXA), "-ac", "1", "-i", "-", "-af", "alimiter=limit=0.89:level=false", "-c:a", "libopus", "-b:a", "28k", "-frame_duration", "60", "-y", str(destino)],
                   input=pronto.astype(np.float32).tobytes(), capture_output=True, check=True)


if __name__ == "__main__":
    bruta, filtro, pronta = map(Path, sys.argv[1:4])
    pronta.mkdir(parents=True, exist_ok=True)
    tratamento = filtro.read_text().strip()
    sons = sorted(bruta.glob("*.ogg"))
    with ThreadPoolExecutor(os.cpu_count()) as fila: list(fila.map(lambda s: tratar(s, tratamento, pronta / s.name), sons))
    print(f"{len(sons)} sons tratados")
