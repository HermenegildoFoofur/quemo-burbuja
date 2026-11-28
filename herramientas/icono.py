#!/usr/bin/env python3
"""Genera el icono de la app (PNG) dibujando el mismo SVG que usa Quémo en la web.

Sin librerías gráficas: se rasteriza a mano con supersampling, así que el resultado se puede
reproducir en cualquier máquina. Los colores y las formas son los de `web/icono.svg` de Quémo:
fondo verde muy oscuro, dos ruedas verdes, cuadro claro y el destello amarillo.

Uso:  python3 icono.py <ruta de salida.png> <pixel_size> [--redondo]
"""
import math
import struct
import sys
import zlib

FONDO = (0x0e, 0x1a, 0x12)
VERDE = (0x35, 0xc8, 0x78)
CLARO = (0xe8, 0xf3, 0xec)
AMARILLO = (0xea, 0xb3, 0x08)

# El dibujo, en el sistema de coordenadas del SVG (192 × 192)
RUEDAS = [((58, 130), 26, 9), ((134, 130), 26, 9)]
TRAZOS = [
    ([(58, 130), (88, 78), (118, 130)], 9),
    ([(88, 78), (134, 130)], 9),
    ([(74, 62), (102, 62), (118, 78)], 9),
]
DESTELLOS = [([(126, 38), (132, 52)], 6), ([(118, 44), (132, 50)], 6)]


def dist_a_segmento(px, py, x1, y1, x2, y2):
    dx, dy = x2 - x1, y2 - y1
    largo2 = dx * dx + dy * dy
    if largo2 == 0:
        return math.hypot(px - x1, py - y1)
    t = max(0.0, min(1.0, ((px - x1) * dx + (py - y1) * dy) / largo2))
    return math.hypot(px - (x1 + dx * t), py - (y1 + dy * t))


def color_en(x, y, redondo):
    """Color del punto (x, y) en coordenadas 0..192."""
    if redondo:
        if math.hypot(x - 96, y - 96) > 96:
            return None                      # fuera del círculo: transparente
    c = FONDO
    for (cx, cy), r, grosor in RUEDAS:
        d = abs(math.hypot(x - cx, y - cy) - r)
        if d <= grosor / 2:
            c = VERDE
    for puntos, grosor in TRAZOS:
        for (x1, y1), (x2, y2) in zip(puntos, puntos[1:]):
            if dist_a_segmento(x, y, x1, y1, x2, y2) <= grosor / 2:
                c = CLARO
    for puntos, grosor in DESTELLOS:
        for (x1, y1), (x2, y2) in zip(puntos, puntos[1:]):
            if dist_a_segmento(x, y, x1, y1, x2, y2) <= grosor / 2:
                c = AMARILLO
    return c


def png(ruta, tam, redondo=False, muestras=3):
    filas = []
    for py in range(tam):
        fila = bytearray()
        for px in range(tam):
            r = g = b = a = 0
            for sy in range(muestras):
                for sx in range(muestras):
                    x = (px + (sx + 0.5) / muestras) * 192.0 / tam
                    y = (py + (sy + 0.5) / muestras) * 192.0 / tam
                    c = color_en(x, y, redondo)
                    if c:
                        r += c[0]; g += c[1]; b += c[2]; a += 1
            n = muestras * muestras
            if a:
                fila += bytes((r // a, g // a, b // a, 255 * a // n))
            else:
                fila += b"\x00\x00\x00\x00"
        filas.append(bytes(fila))

    crudo = b"".join(b"\x00" + f for f in filas)

    def trozo(tipo, datos):
        return (struct.pack(">I", len(datos)) + tipo + datos
                + struct.pack(">I", zlib.crc32(tipo + datos) & 0xFFFFFFFF))

    cabecera = struct.pack(">IIBBBBB", tam, tam, 8, 6, 0, 0, 0)
    with open(ruta, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(trozo(b"IHDR", cabecera))
        f.write(trozo(b"IDAT", zlib.compress(crudo, 9)))
        f.write(trozo(b"IEND", b""))


if __name__ == "__main__":
    salida = sys.argv[1]
    tam = int(sys.argv[2])
    png(salida, tam, redondo="--redondo" in sys.argv)
    print(f"{salida}: {tam}x{tam}")
