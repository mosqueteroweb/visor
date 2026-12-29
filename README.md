# Visor

**Español** · [English](README.en.md)

Visor de archivos para Android. Abre casi cualquier archivo para leerlo y no modifica nunca los tuyos. También guarda como archivo nuevo un texto escrito o pegado.

Aparece en «Abrir con» y en «Compartir» de cualquier app, y no pide ningún permiso: lee únicamente el archivo que se le entrega. No tiene acceso a internet ni al almacenamiento; los únicos permisos que declara (se conceden al instalar, sin preguntar) son los de seguir leyendo un libro en voz alta con la pantalla apagada.

La app está en español y en inglés. Sigue el idioma del móvil (en español si el móvil está en español; si no, en inglés), y el botón de la bandera de la barra superior cambia de uno a otro.

<p align="center"><a href="https://com-visor-archivos.en.uptodown.com/android"><img src="https://img.shields.io/badge/Uptodown-Descargar-2BA6E1?style=for-the-badge" alt="Uptodown"></a> <a href="https://github.com/mosqueteroweb/fdroid"><img src="https://img.shields.io/badge/F--Droid-repo_Mosqueteroweb-1976D2?style=for-the-badge&logo=fdroid&logoColor=white" alt="F-Droid"></a></p>

<p align="center">
  <img src="docs/capturas/1.png" width="200" alt="Libro ePub con una nota">
  <img src="docs/capturas/5.png" width="200" alt="Notas del libro">
  <img src="docs/capturas/6.png" width="200" alt="Estantería de libros">
  <img src="docs/capturas/2.png" width="200" alt="Markdown">
  <img src="docs/capturas/3.png" width="200" alt="Código con resaltado">
  <img src="docs/capturas/7.png" width="200" alt="Texto nuevo">
  <img src="docs/capturas/4.png" width="200" alt="Hoja de cálculo">
</p>

## Qué abre

| Tipo | Detalles |
|---|---|
| Texto y código | Números de línea, resaltado de sintaxis, búsqueda, ir a una línea, ajuste de línea opcional. UTF-8, UTF-16 y Windows-1252 |
| JSON | Se sangra solo si viene en una única línea; se puede alternar con el original |
| CSV y TSV | Como tabla con cabecera fija, búsqueda por filas e ir a una fila. Detecta el separador |
| Markdown | Con formato o en código fuente |
| Partidas PGN | Como texto resaltado, con botones para analizarlas en chess.com o en Lichess (si hay varias, se elige cuál) |
| Libros ePub | Lector por páginas (una o dos por pantalla) o en vertical continuo, con índice, tamaño y tipo de letra, temas claro, sepia y oscuro, pantalla completa y recuerdo del punto de lectura. Sin DRM |
| Ofimática ligera | DOCX, ODT, PPTX y ODP como texto con formato (títulos, listas, tablas y diapositivas) o texto plano con búsqueda; XLSX y ODS como tablas con pestañas por hoja y conversión de fechas. Solo formatos modernos sin contraseña (no respeta maquetación exacta) |
| Imágenes | JPG, PNG, WebP, GIF, HEIC, AVIF, BMP y SVG, con zoom |
| PDF | Páginas continuas, zoom con dos dedos o doble toque, modo oscuro opcional, búsqueda de texto y vista solo texto |
| Cualquier otro | Volcado hexadecimal |

El tipo se decide por el contenido del archivo, no por su extensión. Desde el menú se puede forzar la vista de texto o la hexadecimal.

## Texto nuevo

«Nuevo texto» abre una página en blanco para escribir o pegar algo de otra app y guardarlo como archivo: `.txt`, `.md`, `.html`, `.json`, `.csv`, `.pgn` o la extensión que se escriba. La carpeta se elige en la ventana de Android, así que no hace falta ningún permiso. También se puede compartir un texto con Visor desde otra app y elegir «Guardar como…» o «Editar».

- Solo texto: lo que se pega pierde el formato (negritas, enlaces, colores).
- Lo escrito queda como borrador hasta que se guarda o se descarta, aunque se cierre la app.
- Los textos enormes (más de 300.000 letras, o una sola línea de más de 20.000) se pueden guardar, pero no editar.
- Crea archivos nuevos: no edita los que ya existen. Si en la ventana de Android se elige uno, Android pregunta antes de sustituirlo.

## Estantería

La pestaña «Libros» guarda los ePub abiertos y los de las carpetas que se añadan (se analizan también las subcarpetas). Muestra portada y progreso (con la letra del sistema grande, las tarjetas se ensanchan para que quepan los títulos), y permite quitar libros o carpetas sin borrar los archivos. «Volver a analizar carpetas» recoge los libros nuevos y quita los que ya no están; si la carpeta no está disponible en ese momento (tarjeta, USB, nube), no quita nada. Visor recuerda por dónde ibas en los libros que salen de la estantería, por si vuelven.

- **Favorito**: se marca y se desmarca tocando el corazón de la portada, y sale siempre delante, sea cual sea el orden.
- **Leído**: lleva un check verde sobre la portada. Al llegar a la última página se marca solo, y se puede marcar o desmarcar a mano en las opciones del libro (⋮ o pulsación larga).

**Seguir leyendo**: encima de todos aparece el último libro abierto que no está leído, sea cual sea el orden. Al abrir Visor desde su icono se va directo a ese libro, por donde se dejó, si lo último que se usó fue un libro o la pestaña «Libros»; con «Atrás» se vuelve a la estantería.

El resto va por fecha en que se añadió, con lo último primero. En el menú de la barra superior se puede ordenar también por últimos leídos, título o autor.

Los ePub que llegan desde otra app sin permiso duradero se copian dentro de Visor para que sigan en la estantería; al quitarlos, se borra esa copia.

## Lector de libros

Por defecto se lee por páginas: un toque en el lateral derecho avanza, en el izquierdo retrocede y en el centro muestra las barras; también se puede deslizar. En pantallas anchas se ven dos páginas, y se puede forzar una o dos. En «Aa» se cambia a vertical continuo, el tamaño y el tipo de letra (incluida Atkinson Hyperlegible, pensada para baja visión) y el tema.

También se pasa página con los botones de volumen, el teclado o los botones de la barra inferior, y arrastrando la barra de progreso se salta a cualquier punto del libro.

**Notas**: al seleccionar texto, el menú de Android ofrece «Nota». Se guarda el fragmento con un comentario opcional, y en el texto queda resaltado en amarillo (más tenue en el tema oscuro, para no quitar contraste) con un pequeño lápiz al final; al tocar el lápiz se ve o se edita la nota. El botón del lápiz de la barra superior muestra las notas del libro por capítulos: tocar una lleva a su página, y desde ahí se editan o se borran (con «Deshacer»). «Exportar .md» crea un documento Markdown con todas las notas del libro (capítulo, cita, comentario y posición) para compartirlo o analizarlo después con otra herramienta (sale en el idioma de la app); también se exporta desde las opciones del libro en la estantería, donde cada tarjeta indica cuántas notas tiene. Las notas se guardan solo en el móvil y se conservan aunque el libro se quite de la estantería: si se vuelve a añadir, siguen ahí.

**Leer en voz alta** (botón de auriculares): usa la voz del sistema, sin internet. Resalta en azul la frase que suena, pasa de página y de capítulo sola, y tiene pausa y velocidad (0,75× a 2×). Sigue leyendo con la pantalla apagada o desde otra app, con controles en la notificación, en la pantalla de bloqueo y en los botones de los auriculares; al tocar la notificación se vuelve al libro. Mientras suena, los botones de volumen son para el volumen. Se pausa al recibir una llamada o al quitar los auriculares. El motor de voz solo se pone en marcha al pulsar el botón, así abrir un libro sigue siendo igual de rápido. Si el motor de voz del móvil no tiene el idioma del libro, usa otro motor instalado que sí lo tenga; si no hay ninguno, avisa y lleva a los ajustes de voz (o a instalar las voces de Google) en vez de leerlo con una voz de otro idioma.

El código que traiga un libro no se ejecuta, la app no tiene permiso de internet, y un libro no puede abrir enlaces por su cuenta: los externos piden confirmación al tocarlos.

## Otras funciones

Todos los archivos se pueden compartir con otra app desde la barra superior. El texto se selecciona con una pulsación larga, y «Copiar todo el texto» está en el menú, igual que «Imprimir» (impresora o guardar como PDF).

Límites:

- El visor de texto carga los primeros 4 MB y el hexadecimal los primeros 8 MB.
- La búsqueda y la extracción de texto en PDF necesitan Android 15 o posterior. Los PDF escaneados no tienen texto que buscar.
- Los PDF con contraseña no se abren.
- El portapapeles admite hasta unos 400 000 caracteres.
- La selección con el dedo no pasa de lo que cabe en pantalla; para tramos largos está «Copiar líneas…».

## Instalar

- **Uptodown:** [com-visor-archivos.en.uptodown.com/android](https://com-visor-archivos.en.uptodown.com/android).
- **F-Droid:** añade el repositorio de Mosqueteroweb, `https://mosqueteroweb.github.io/fdroid/repo` ([cómo](https://github.com/mosqueteroweb/fdroid)), y las actualizaciones llegan solas.
- **APK:** descarga el de la [última release](https://github.com/mosqueteroweb/visor/releases/latest).

## Compilar

Hace falta JDK 17 y el SDK de Android (`local.properties` con `sdk.dir`).

```bash
./gradlew testDebugUnitTest assembleRelease
```

El APK queda en `app/build/outputs/apk/release/`. Sin clave de distribución se firma con la de depuración, que solo sirve para pruebas.

La compilación verifica la suma de cada dependencia (`gradle/verification-metadata.xml`). Al cambiar una versión hay que regenerarla con una caché vacía (`GRADLE_USER_HOME` temporal y `--write-verification-metadata sha256`) y añadir a mano la variante `-linux` de `aapt2`, que es la que usa GitHub.

## Traducciones

Los textos están en `scripts/textos.py`, con el español y el inglés juntos. Tras cambiarlos se regeneran `values/strings.xml` (inglés, el predeterminado) y `values-es/strings.xml`:

```bash
python3 scripts/textos.py
```

## Publicar

GitHub compila, firma y publica el APK al recibir una etiqueta `vX.Y.Z`:

```bash
./scripts/bump-version.sh patch
git commit -am "chore(release): nueva versión"
./scripts/publish-release.sh
```

La clave de firma se crea una sola vez con `scripts/setup-signing.sh`, que la guarda en `~/.config/visor/` y como secretos del repositorio.

## Estructura

- `core/`: detección de tipo, decodificación de texto, resaltado y recientes. Sin interfaz, con tests.
- `viewers/`: un visor por tipo (texto, imagen, PDF, hexadecimal).
- `editor/`: texto nuevo, borrador y «Guardar como…».
- `libros/`: estantería, lector de libros, notas y lectura en voz alta.
- `ui/`: tema, autoría e idioma de la app (`Lang`).
- `ViewerActivity`: recibe los archivos y elige el visor. `MainActivity`: inicio y recientes.

## Licencia

Visor es software libre bajo la licencia GNU GPLv3 (ver `LICENSE`). Las bibliotecas que incluye y sus licencias se pueden consultar en la propia app, en «Autoría».
