#!/usr/bin/env python3
# Gera as faixas com o nome do continente no mapa-múndi em português (gfx/wmap/continent_N.pt_BR.png).
#
# Arte própria do port: texto em Noto Serif Bold Italic (licença SIL OFL 1.1), preenchimento em degradê branco-azulado,
# contorno azul-escuro, sombra e linha com losango dourado, no espírito da faixa original. 1024x192 (a faixa do jogo é
# 128x24). Só os continentes cujo nome muda em português; os outros seguem com a imagem do disco ou do pacote HD.
#
# Uso: python scripts/gerar-nomes-continente.py [caminho/NotoSerif-BoldItalic.ttf]
# Requer Pillow.

import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

NOMES = {
    0: "Sul de Serdio",
    1: "Norte de Serdio",
    3: "Baía Illisa",
    4: "Mir Sezô",
    6: "Fronteira da Morte",
    7: "Finiterra",
}

LARGURA, ALTURA = 1024, 192
MARGEM = 24
LINHA_Y = 132
BASE_TEXTO = 110  # linha de base das letras, acima da linha
ALTURA_MAIUSCULA = 94

FONTE_PADRAO = "C:/Windows/Fonts/NotoSerif-BoldItalic.ttf"
SAIDA = Path(__file__).resolve().parent.parent / "upstream" / "gfx" / "wmap"


def fonte_que_cabe(caminho: str, texto: str) -> ImageFont.FreeTypeFont:
    # Altura das maiúsculas fixa (como na faixa original); diminui só se o nome não couber na largura
    tamanho = 160
    while tamanho > 20:
        fonte = ImageFont.truetype(caminho, tamanho)
        topo, base = fonte.getbbox("H", anchor="ls")[1::2]
        esquerda, _, direita, _ = fonte.getbbox(texto, anchor="ls")
        if base - topo <= ALTURA_MAIUSCULA and direita - esquerda <= LARGURA - 2 * MARGEM - 60:
            return fonte
        tamanho -= 1
    return ImageFont.truetype(caminho, tamanho)


def degrade(largura: int, altura: int, topo: int, base: int) -> Image.Image:
    # Branco em cima, azul-claro embaixo
    img = Image.new("RGBA", (largura, altura))
    px = img.load()
    for y in range(altura):
        t = min(1.0, max(0.0, (y - topo) / max(1, base - topo)))
        cor = (int(255 - 70 * t), int(255 - 50 * t), int(255 - 10 * t), 255)
        for x in range(largura):
            px[x, y] = cor
    return img


def gerar(texto: str, fonte_caminho: str) -> Image.Image:
    fonte = fonte_que_cabe(fonte_caminho, texto)
    esquerda, _, direita, _ = fonte.getbbox(texto, anchor="ls")
    x = MARGEM + 10 - esquerda
    y = BASE_TEXTO
    fim_texto = x + direita

    mascara = Image.new("L", (LARGURA, ALTURA), 0)
    ImageDraw.Draw(mascara).text((x, y), texto, font=fonte, fill=255, anchor="ls")

    contorno = mascara.filter(ImageFilter.MaxFilter(9))
    sombra = Image.new("L", (LARGURA, ALTURA), 0)
    sombra.paste(contorno, (5, 6))
    sombra = sombra.filter(ImageFilter.GaussianBlur(3))

    img = Image.new("RGBA", (LARGURA, ALTURA), (0, 0, 0, 0))

    # Sombra e contorno
    img.paste((0, 0, 20, 170), (0, 0), sombra)
    img.paste((16, 28, 74, 255), (0, 0), contorno)

    # Linha com losango dourado no fim
    d = ImageDraw.Draw(img)
    fim_linha = min(LARGURA - MARGEM - 30, max(fim_texto + 20, LARGURA * 3 // 4))
    d.rectangle((MARGEM, LINHA_Y - 3, fim_linha, LINHA_Y + 4), fill=(16, 28, 74, 255))
    d.rectangle((MARGEM, LINHA_Y - 1, fim_linha, LINHA_Y + 2), fill=(225, 232, 250, 255))
    cx = fim_linha + 18
    d.polygon([(cx - 24, LINHA_Y), (cx, LINHA_Y - 9), (cx + 24, LINHA_Y), (cx, LINHA_Y + 9)], fill=(70, 50, 20, 255))
    d.polygon([(cx - 19, LINHA_Y), (cx, LINHA_Y - 6), (cx + 19, LINHA_Y), (cx, LINHA_Y + 6)], fill=(232, 196, 120, 255))

    # Letras em degradê por cima da linha
    letras_topo = y + fonte.getbbox("H", anchor="ls")[1]
    letras_base = y
    preenchimento = degrade(LARGURA, ALTURA, letras_topo, letras_base)
    img.paste(preenchimento, (0, 0), mascara)

    # Contorno da linha não cobre as letras: reforça o contorno onde letra e linha se cruzam
    alfa = img.getchannel("A")
    img.putalpha(ImageChops.lighter(alfa, contorno))
    return img


def main() -> None:
    fonte = sys.argv[1] if len(sys.argv) > 1 else FONTE_PADRAO
    SAIDA.mkdir(parents=True, exist_ok=True)
    for indice, texto in NOMES.items():
        destino = SAIDA / f"continent_{indice}.pt_BR.png"
        gerar(texto, fonte).save(destino, optimize=True)
        print(destino)


if __name__ == "__main__":
    main()
