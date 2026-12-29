#!/usr/bin/env python3
"""Datos inventados para las capturas de docs/capturas: un ePub propio («El faro»), sus notas y una estantería.

    python3 scripts/muestra-capturas.py <carpeta de salida>

Deja en la carpeta lo que va dentro de files/ de una compilación debug (se copia con `run-as`):
biblioteca.json, notas/, libros/ y portadas/.
"""
import hashlib, json, os, struct, sys, time, zipfile, zlib

OUT = sys.argv[1]
APP = "/data/user/0/com.visor.archivos/files"
NOW = int(time.time() * 1000)

CHAPTERS = [
    ("Ciento doce escalones", [
        "Durante cuarenta años, Tomás subió cada tarde los ciento doce escalones del faro de Punta Gris. Los contaba en voz baja, no porque temiera olvidarlos, sino porque le gustaba oír cómo su voz rebotaba contra la piedra.",
        "Arriba, limpiaba la lente con un paño de algodón, comprobaba el aceite y, cuando el sol tocaba el horizonte, encendía la luz. Luego se sentaba en un taburete de madera y miraba el mar hasta que se hacía de noche del todo.",
        "Los barcos ya no necesitaban el faro. Tenían pantallas, satélites y voces metálicas que les decían por dónde ir. Aun así, cada noche, alguno hacía sonar la sirena al pasar, dos veces, como quien saluda a un vecino.",
        "Una tarde de noviembre, al llegar al escalón noventa, oyó algo distinto: pasos que no eran los suyos. Se detuvo, y los pasos se detuvieron también.",
        "—¿Quién anda ahí? —preguntó, y su voz tardó en volver más de lo habitual.",
    ]),
    ("Estrellas de Punta Gris", [
        "La niña se llamaba Vera y había subido a contar estrellas, porque desde el pueblo solo se veían unas pocas.",
        "Tomás apagó la lámpara un minuto, algo que no había hecho nunca, y el cielo entero se les vino encima.",
    ]),
]
NOTES = [
    (0, "porque le gustaba oír cómo su voz rebotaba contra la piedra", "Contar en voz alta: la rutina como compañía", .11),
    (0, "noventa, oyó algo distinto: pasos que no eran los suyos", "Aquí empieza el misterio", .47),
    (1, "estrellas", "", .63),
]
# Los de FAVORITES llevan corazón. Título, autoría, leído, color de la portada (None: sin portada), notas
FAVORITES = {"El faro", "Las estaciones del pan"}
SHELF = [
    ("El faro", "Lucía Marín", .24, None, NOTES),
    ("Cuaderno de bitácora", "Marina Solís", .33, (38, 84, 124), []),
    ("Las estaciones del pan", "Bruno Castaño", 1.0, (176, 98, 52), []),
    ("Historia de los faros de la costa atlántica", "Elena Montenegro y Raúl Ibarra", .62, None, []),
    ("Jardines de interior", "Olga Prats", .08, (64, 118, 84), []),
    ("Un tren hacia el norte", "Iván Robledo", 0.0, (110, 72, 130), []),
]


def png(path, w, h, color):
    row = b"\0" + bytes(color) * w
    light = b"\0" + bytes(min(255, c + 60) for c in color) * w
    raw = b"".join(light if h * .62 < y < h * .66 else row for y in range(h))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


def epub(path):
    n = range(len(CHAPTERS))
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("mimetype", "application/epub+zip")
        z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("c.opf", '<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="i">el-faro</dc:identifier><dc:title>El faro</dc:title><dc:creator>Lucía Marín</dc:creator><dc:language>es</dc:language></metadata><manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>'
                   + "".join(f'<item id="c{i}" href="c{i}.xhtml" media-type="application/xhtml+xml"/>' for i in n) + "</manifest><spine>" + "".join(f'<itemref idref="c{i}"/>' for i in n) + "</spine></package>")
        z.writestr("nav.xhtml", '<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><body><nav epub:type="toc"><ol>' + "".join(f'<li><a href="c{i}.xhtml">{CHAPTERS[i][0]}</a></li>' for i in n) + "</ol></nav></body></html>")
        for i, (title, paragraphs) in enumerate(CHAPTERS):
            z.writestr(f"c{i}.xhtml", f'<html xmlns="http://www.w3.org/1999/xhtml" lang="es"><head><title>{title}</title></head><body><h1>{title}</h1>' + "".join(f"<p>{p}</p>" for p in paragraphs) + "</body></html>")


for d in ("notas", "libros", "portadas"):
    os.makedirs(os.path.join(OUT, d), exist_ok=True)
epub(os.path.join(OUT, "libros", "el-faro.epub"))
books = []
for i, (title, author, read, color, notes) in enumerate(SHELF):
    if color:
        png(os.path.join(OUT, "portadas", f"{i}.png"), 200, 300, color)
    books.append(dict(
        id=f"muestra{i}", uri=f"file://{APP}/libros/el-faro.epub" if i == 0 else f"content://muestra/{i}", title=title, author=author,
        cover=f"{APP}/portadas/{i}.png" if color else "", size=1000, folder="", copy=i == 0, chapter=0, fraction=.33 if i == 0 else 0, progress=read,
        added=NOW - i * 1000, opened=0 if i == 5 else NOW - (0 if i == 1 else i + 1) * 3600000,  # el 1 es el de «Seguir leyendo»
        read=read == 1, favorite=title in FAVORITES))
    if notes:
        key = hashlib.sha1(f"notas|{title.lower()}|{author.lower()}".encode()).hexdigest()[:16]
        with open(os.path.join(OUT, "notas", key + ".json"), "w") as f:
            # start y end no cuadran a propósito: Visor busca entonces por la cita
            json.dump([dict(id=str(j), chapter=c, chapterTitle=CHAPTERS[c][0], start=j, end=j + 1, quote=q, comment=t, progress=p, created=NOW) for j, (c, q, t, p) in enumerate(notes)], f)
with open(os.path.join(OUT, "biblioteca.json"), "w") as f:
    json.dump(dict(books=books, folders=[], positions={}), f)
