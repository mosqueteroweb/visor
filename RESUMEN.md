# Resumen de funciones de Visor

**Visor** es un visor de archivos para Android, software libre (GNU GPLv3). No modifica los archivos que abre y permite guardar textos nuevos.

🌐 **Idiomas:** español e inglés. Sigue el idioma del móvil y se cambia con la bandera de la barra superior.

## 🔒 Privacidad y acceso
- **Sin permisos:** No modifica los archivos que abre, no solicita permisos de almacenamiento y solo lee el archivo que se le entrega desde el selector, **«Abrir con»** o **«Compartir»**.
- **Detección por contenido:** Identifica el formato analizando el contenido real del archivo (no solo su extensión), con opción en el menú para forzar la vista de texto o hexadecimal.

## 📂 Formatos compatibles
- 📝 **Texto y código:** Números de línea, resaltado de sintaxis, búsqueda de texto, ir a una línea concreta y ajuste de línea opcional (soporta UTF-8, UTF-16 y Windows-1252; carga hasta los primeros 4 MB).
- 🧩 **JSON:** Sangrado automático si viene en una sola línea, pudiendo alternar entre la vista formateada y la original.
- 📊 **CSV y TSV:** Vista en tabla con cabecera fija, detección automática de separador, búsqueda por filas e ir a una fila.
- ✍️ **Markdown:** Alterna entre vista renderizada con formato y código fuente.
- 📑 **Ofimática ligera (DOCX, XLSX, PPTX, ODT, ODS, ODP):** Lector nativo sin dependencias pesadas. Muestra documentos y presentaciones en formato limpio (títulos, listas, tablas y diapositivas) con opción de texto plano y búsqueda; y hojas de cálculo en tabla interactiva con pestañas por hoja y fechas legibles (sin maquetación exacta ni formatos binarios antiguos).
- ♟️ **Partidas PGN:** Texto resaltado con botones directos para analizar la partida en **chess.com** o **Lichess** (con selector si el archivo contiene varias partidas).
- 🖼️ **Imágenes:** Compatible con JPG, PNG, WebP, GIF, HEIC, AVIF, BMP y SVG, con zoom.
- 📄 **PDF:** Desplazamiento continuo por páginas, zoom con dos dedos o doble toque, **modo oscuro** opcional (conservando el tono de los colores), vista solo texto y búsqueda de texto (búsqueda y extracción de texto disponibles en Android 15 o posterior; sin soporte para PDF con contraseña).
- 🔢 **Volcado hexadecimal:** Para cualquier otro tipo de archivo binario o desconocido (carga hasta los primeros 8 MB).

## 🆕 Texto nuevo
- **Escribir o pegar** un texto y **guardarlo como archivo nuevo** (.txt, .md, .html, .json, .csv, .pgn u otra extensión) en la carpeta que se elija. También desde «Compartir» en otra app.
- Solo texto, sin formato. Borrador automático hasta que se guarda o se descarta. Los textos enormes se guardan sin editar.

## 📚 Estantería y lector de ePub (sin DRM)
- 🗂️ **Estantería («Libros»):** Guarda los ePub abiertos y permite añadir carpetas (incluyendo subcarpetas), mostrando portada y progreso de lectura. **Favoritos** con corazón, siempre delante, y **leídos** con check verde (automático al terminar o a mano). **Seguir leyendo:** el libro a medias, siempre arriba, y se abre solo al entrar en la app. Orden por últimos añadidos, últimos leídos, título o autor. Permite reanalizar carpetas y quitar libros o carpetas sin borrar los archivos originales (salvo las copias internas de archivos recibidos sin permiso duradero).
- 📖 **Lector de ePub:** Lectura por páginas (1 o 2 páginas en pantallas anchas, navegando por toques laterales o deslizando) o en modo vertical continuo.
- ✏️ **Notas:** Al seleccionar texto aparece «Nota» en el menú; se guarda el fragmento con un comentario opcional y queda resaltado en amarillo (más tenue en oscuro) con un pequeño lápiz. Lista de notas por capítulos (ir a la nota, editar, borrar con deshacer) y **exportación a Markdown (.md)** por libro, para analizarlas después. Se conservan aunque el libro se quite de la estantería.
- 🎨 **Personalización y seguridad:** Índice de capítulos, guardado del punto de lectura, tamaño y tipo de letra (incluye **Atkinson Hyperlegible** para baja visión), temas **claro, sepia y oscuro**, y pantalla completa. No ejecuta código incrustado ni realiza conexiones a internet.

## 🛠️ Utilidades generales
- 📤 **Compartir:** Envía cualquier archivo abierto a otra app desde la barra superior.
- 📋 **Copiar texto:** Selección mediante pulsación larga y opción de **«Copiar todo el texto»** en el menú (hasta ~400 000 caracteres).
- 🖨️ **Imprimir / Exportar a PDF:** Opción en el menú para enviar a impresora o guardar como PDF.
- 🕒 **Historial de recientes:** Acceso rápido desde la pantalla principal.
