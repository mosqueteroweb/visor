#!/usr/bin/env python3
"""Fuente de los textos de la app en español e inglés.

Genera app/src/main/res/values/strings.xml (inglés, el idioma por defecto) y
values-es/strings.xml (español). Ejecutar tras añadir o cambiar textos:
    python3 scripts/textos.py
Cada entrada: clave -> (español, inglés). Los argumentos van como %1$s, %2$d…
Las entradas con plural son: clave -> {"one": (es, en), "other": (es, en)}.
"""
import os
import re

T = {}
P = {}


def t(key, es, en):
    assert key not in T and key not in P, key
    T[key] = (es, en)


def p(key, one, other):
    assert key not in T and key not in P, key
    P[key] = {"one": one, "other": other}


def _escape(text):
    text = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    text = text.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if text[:1] in "@?":
        text = "\\" + text
    return text


def _write(path, index):
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             "<!-- Generado por scripts/textos.py: no editar a mano. -->",
             "<resources>",
             '    <string name="app_name" translatable="false">Visor</string>']
    for key, pair in T.items():
        text = pair[index]
        fmt = re.search(r"%\d\$", text)
        attr = "" if fmt or "%" not in text else ' formatted="false"'
        lines.append(f'    <string name="{key}"{attr}>{_escape(text)}</string>')
    for key, forms in P.items():
        lines.append(f'    <plurals name="{key}">')
        for q, pair in forms.items():
            lines.append(f'        <item quantity="{q}">{_escape(pair[index])}</item>')
        lines.append("    </plurals>")
    lines.append("</resources>")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def generate():
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
    _write(os.path.join(root, "values", "strings.xml"), 1)
    _write(os.path.join(root, "values-es", "strings.xml"), 0)
    print(f"{len(T)} textos y {len(P)} plurales")


# --- textos (se añaden por pantallas) ---

# Pantalla principal
t("action_clear", "Vaciar", "Clear")
t("recents_cleared", "Recientes vaciados", "Recent files cleared")
t("undo", "Deshacer", "Undo")
t("about", "Autoría", "About")
t("tab_files", "Archivos", "Files")
t("tab_books", "Libros", "Books")
t("open_file", "Abrir archivo", "Open file")
t("book_removed", "«%1$s» quitado de la estantería", "“%1$s” removed from the shelf")
t("home_empty_title", "Todavía no has abierto nada", "Nothing opened yet")
t("home_empty_detail", "Pulsa «Abrir archivo», o elige Visor en «Abrir con» o «Compartir» desde otra app.\n\nTexto y código, Markdown, tablas, ofimática, imágenes y PDF.",
  "Tap “Open file”, or choose Visor from “Open with” or “Share” in another app.\n\nText and code, Markdown, tables, office documents, images and PDF.")
t("recents", "Recientes", "Recent")
t("recents_hint", "Solo lo abierto con «Abrir archivo»: lo que llega desde otra app no se puede volver a abrir desde aquí.",
  "Only files opened with “Open file”: files received from another app can't be reopened from here.")
t("remove_recent", "Quitar de recientes", "Remove from recent")
t("language", "Idioma", "Language")
t("language_auto", "Automático (idioma del móvil)", "Automatic (phone language)")
t("language_es", "Español", "Español")
t("language_en", "English", "English")

# Visor de archivos
t("nothing_to_show", "No hay nada que mostrar", "Nothing to show")
t("share_no_file", "La app que ha compartido no ha enviado ningún archivo.", "The app that shared didn't send any file.")
t("shared_text_file", "Texto compartido.txt", "Shared text.txt")
t("err_no_permission", "Ya no hay permiso para leer este archivo. Vuelve a abrirlo desde su app de origen.", "Permission to read this file is gone. Open it again from the app it came from.")
t("err_not_found", "El archivo ya no existe o se ha movido.", "The file no longer exists or has been moved.")
t("err_out_of_memory", "El archivo es demasiado grande para la memoria disponible.", "The file is too large for the available memory.")
t("err_read", "No se ha podido leer el archivo.", "The file couldn't be read.")
t("pdf_no_text_to_copy", "Este PDF no tiene texto que copiar", "This PDF has no text to copy")
t("sheet_empty_copy", "La hoja está vacía", "The sheet is empty")
t("search_min_letters", "mín. 2 letras", "min. 2 letters")
t("back", "Volver", "Back")
t("opening", "Abriendo…", "Opening…")
t("formatted", "formateado", "formatted")
t("search", "Buscar", "Search")
t("share", "Compartir", "Share")
t("more_options", "Más opciones", "More options")
t("light_mode", "Modo claro", "Light mode")
t("dark_mode", "Modo oscuro", "Dark mode")
t("view_formatted", "Ver con formato", "View formatted")
t("view_source", "Ver código fuente", "View source")
t("view_plain", "Ver texto plano", "View plain text")
t("no_wrap", "No ajustar líneas", "Don't wrap lines")
t("wrap", "Ajustar líneas", "Wrap lines")
t("json_original", "Ver JSON original", "View original JSON")
t("json_format", "Formatear JSON", "Format JSON")
t("text_size_menu", "Tamaño de letra…", "Text size…")
t("go_to_line_menu", "Ir a la línea…", "Go to line…")
t("copy_lines_menu", "Copiar líneas…", "Copy lines…")
t("go_to_row_menu", "Ir a la fila…", "Go to row…")
t("copy_all", "Copiar todo el texto", "Copy all text")
t("original_view", "Vista original", "Original view")
t("view_pdf_text", "Ver texto del PDF", "View PDF text")
t("view_as_text", "Ver como texto", "View as text")
t("view_hex", "Ver en hexadecimal", "View as hex")
t("info", "Información", "Information")
t("print", "Imprimir", "Print")
t("open_with", "Abrir con otra app", "Open with another app")
t("analyze_on", "Analizar en %1$s", "Analyze on %1$s")
t("cannot_open", "No se puede abrir", "Can't open")
t("err_document", "No se ha podido leer el documento.", "The document couldn't be read.")
t("cannot_open_document", "No se puede abrir el documento", "Can't open the document")
t("empty_document", "Documento vacío", "Empty document")
t("no_visible_text", "No contiene texto visible.", "It has no visible text.")
t("pdf_no_text", "PDF sin texto", "PDF without text")
t("pdf_no_text_detail", "Sus páginas son imágenes, así que no hay texto que extraer.", "Its pages are images, so there's no text to extract.")
t("empty_file", "Archivo vacío", "Empty file")
t("no_text", "No contiene texto.", "It contains no text.")
t("text_size", "Tamaño de letra", "Text size")
t("close", "Cerrar", "Close")
t("row_number", "Número de fila", "Row number")
t("line_number", "Número de línea", "Line number")
t("cancel", "Cancelar", "Cancel")
t("which_game", "¿Qué partida analizar?", "Which game to analyze?")
t("cannot_open_book", "No se puede abrir el libro", "Can't open the book")
t("text_cut_notice", "Archivo grande: solo se muestran los primeros 4 MB.", "Large file: only the first 4 MB are shown.")
t("hex_cut_notice", "Archivo grande: solo se muestran los primeros 8 MB.", "Large file: only the first 8 MB are shown.")
t("office_cut_notice", "Documento grande: solo se muestra una parte del contenido.", "Large document: only part of the content is shown.")
t("copy_lines_title", "Copiar líneas (1–%1$d)", "Copy lines (1–%1$d)")
t("from", "Desde", "From")
t("to", "Hasta", "To")
t("copy", "Copiar", "Copy")
t("range_title", "%1$s (1–%2$d)", "%1$s (1–%2$d)")
t("go", "Ir", "Go")
t("close_search", "Cerrar búsqueda", "Close search")
t("search_in_file", "Buscar en el archivo", "Search in file")
t("previous", "Anterior", "Previous")
t("next", "Siguiente", "Next")
t("info_name", "Nombre", "Name")
t("info_detected", "Tipo detectado", "Detected type")
t("info_declared", "Tipo declarado", "Declared type")
t("info_size", "Tamaño", "Size")
t("info_bytes", "%1$s (%2$s bytes)", "%1$s (%2$s bytes)")
t("info_origin", "Origen", "Source")
t("no_app_to_open", "Ninguna app puede abrir este archivo", "No app can open this file")
t("clipboard_too_much", "Demasiado texto para el portapapeles. Selecciona solo una parte.", "Too much text for the clipboard. Select just a part.")
t("text_copied", "Texto copiado", "Text copied")
t("game_copied", "Partida copiada: pégala en %1$s", "Game copied: paste it on %1$s")
t("no_browser_for", "No hay navegador ni app para abrir %1$s", "No browser or app can open %1$s")
t("game_number", "Partida %1$d", "Game %1$d")

# Formatos y errores del núcleo
t("kind_epub", "Libro ePub", "ePub book")
t("kind_docx", "Documento Word", "Word document")
t("kind_xlsx", "Hoja Excel", "Excel sheet")
t("kind_pptx", "Presentación PowerPoint", "PowerPoint presentation")
t("kind_odt", "Documento ODT", "ODT document")
t("kind_ods", "Hoja ODS", "ODS sheet")
t("kind_odp", "Presentación ODP", "ODP presentation")
t("kind_office", "Ofimática", "Office document")
t("kind_office_ext", "Ofimática %1$s", "%1$s office document")
t("kind_image", "Imagen", "Image")
t("kind_image_ext", "Imagen %1$s", "%1$s image")
t("kind_text", "Texto", "Text")
t("kind_text_ext", "Texto %1$s", "%1$s text")
t("kind_binary", "Binario", "Binary")
t("kind_binary_ext", "Binario %1$s", "%1$s binary")
t("format_docx", "Documento Word", "Word document")
t("format_xlsx", "Hoja de cálculo Excel", "Excel spreadsheet")
t("format_pptx", "Presentación PowerPoint", "PowerPoint presentation")
t("format_odt", "Documento OpenDocument", "OpenDocument text")
t("format_ods", "Hoja de cálculo OpenDocument", "OpenDocument spreadsheet")
t("format_odp", "Presentación OpenDocument", "OpenDocument presentation")
t("office_invalid", "El archivo no es un documento ofimático válido.", "The file isn't a valid office document.")
t("office_password", "Este documento está protegido con contraseña.", "This document is password protected.")
t("office_unsupported", "No se ha encontrado contenido ofimático compatible.", "No supported office content was found.")
t("office_od_unsupported", "Formato OpenDocument no compatible.", "Unsupported OpenDocument format.")
t("epub_invalid", "El archivo no es un ePub válido.", "The file isn't a valid ePub.")
t("epub_no_chapters", "El libro no tiene capítulos.", "The book has no chapters.")
t("epub_drm", "Este libro tiene DRM y no se puede abrir.", "This book has DRM and can't be opened.")
t("file_fallback_name", "Archivo", "File")

# Estantería (biblioteca)
t("book_too_large", "El libro es demasiado grande o no queda espacio para abrirlo.", "The book is too large or there's no space left to open it.")
t("book_no_permission", "No hay permiso para leer el libro. Vuelve a añadirlo.", "There's no permission to read the book. Add it again.")
t("book_out_of_memory", "El libro es demasiado grande para la memoria disponible.", "The book is too large for the available memory.")
t("book_damaged", "El archivo está dañado o no es un ePub válido.", "The file is damaged or isn't a valid ePub.")
t("book_added", "Añadido «%1$s»", "Added “%1$s”")
t("book_already", "«%1$s» ya estaba en la estantería", "“%1$s” was already on the shelf")
t("scan_no_new", "no hay libros nuevos", "no new books")
p("scan_new", ("%1$d libro nuevo", "%1$d new book"), ("%1$d libros nuevos", "%1$d new books"))
t("scan_drm", "%1$d con DRM omitidos", "%1$d with DRM skipped")
t("scan_failed", "%1$d no se pudieron leer", "%1$d couldn't be read")
t("scan_gone", "%1$d ya no estaban", "%1$d were gone")
t("scan_result", "«%1$s»: %2$s", "“%1$s”: %2$s")
t("scan_no_permission", "Sin permiso para leer «%1$s». Quítala y vuelve a añadirla.", "No permission to read “%1$s”. Remove it and add it again.")
t("scan_error", "No se pudo analizar «%1$s».", "“%1$s” couldn't be scanned.")
t("untitled", "Sin título", "Untitled")
t("folder", "Carpeta", "Folder")

# Estantería (pantalla)
t("sort_recent", "Últimos leídos", "Recently read")
t("sort_title", "Título", "Title")
t("sort_author", "Autor", "Author")
t("shelf_search_hint", "Título o autor", "Title or author")
t("scan_progress", "Analizando «%1$s»: %2$d de %3$d", "Scanning “%1$s”: %2$d of %3$d")
t("scan_searching", "Buscando libros en «%1$s»…", "Looking for books in “%1$s”…")
t("shelf_no_match", "Ningún libro coincide", "No matching books")
t("shelf_no_match_detail", "Prueba con otra parte del título o del autor.", "Try another part of the title or author.")
t("shelf_empty", "La estantería está vacía", "The shelf is empty")
t("shelf_empty_detail", "Pulsa «Añadir» para elegir un libro o una carpeta con libros ePub. Los ePub que abras desde otras apps también aparecerán aquí.\n\nLos libros con DRM no se pueden abrir.",
  "Tap “Add” to choose a book or a folder with ePub books. ePubs you open from other apps will also appear here.\n\nBooks with DRM can't be opened.")
t("add", "Añadir", "Add")
t("add_book", "Añadir libro", "Add book")
t("add_folder", "Añadir carpeta", "Add folder")
t("search_books", "Buscar libros", "Search books")
t("sort_by", "Ordenar por: %1$s", "Sort by: %1$s")
t("rescan_folders", "Volver a analizar carpetas", "Rescan folders")
t("folders_menu", "Carpetas…", "Folders…")
t("folders", "Carpetas", "Folders")
t("folders_hint", "Al quitar una carpeta salen sus libros de la estantería. Los archivos no se borran.", "Removing a folder takes its books off the shelf. The files aren't deleted.")
p("books_count", ("%1$d libro", "%1$d book"), ("%1$d libros", "%1$d books"))
t("remove_item", "Quitar %1$s", "Remove %1$s")
t("options", "Opciones", "Options")
t("options_of", "Opciones de %1$s", "Options for %1$s")
t("export_notes_md", "Exportar notas (.md)", "Export notes (.md)")
t("remove_from_shelf", "Quitar de la estantería", "Remove from shelf")
t("finished", "Terminado", "Finished")
p("notes_count", ("%1$d nota", "%1$d note"), ("%1$d notas", "%1$d notes"))

# Lector
t("theme_system", "Sistema", "System")
t("theme_light", "Claro", "Light")
t("theme_sepia", "Sepia", "Sepia")
t("theme_dark", "Oscuro", "Dark")
t("font_book", "La del libro", "The book's")
t("columns_auto", "Automático", "Automatic")
t("columns_one", "Una", "One")
t("columns_two", "Dos", "Two")
t("note", "Nota", "Note")
t("chapter_too_large", "Este capítulo es demasiado grande para mostrarlo.", "This chapter is too large to show.")
t("next_chapter", "Siguiente capítulo", "Next chapter")
t("the_end", "Fin", "The end")
t("book_gone", "El libro ya no está en la estantería.", "The book is no longer on the shelf.")
t("selection_failed", "No se ha podido leer la selección.", "The selection couldn't be read.")
t("book_cannot_show", "Este libro no se puede mostrar.", "This book can't be displayed.")
t("chapter_n", "Capítulo %1$d", "Chapter %1$d")
t("page_status_short", "Pág. %1$d/%2$d · Capítulo %3$d · %4$d %% libro", "Page %1$d/%2$d · Chapter %3$d · %4$d%% of book")
t("read_aloud", "Leer en voz alta", "Read aloud")
t("notes", "Notas", "Notes")
t("toc", "Índice", "Contents")
t("prev_page", "Página anterior", "Previous page")
t("next_page", "Página siguiente", "Next page")
t("go_to_percent", "Ir al %1$d %% · Capítulo %2$d", "Go to %1$d%% · Chapter %2$d")
t("chapter_status", "Capítulo %1$d · %2$d %% libro", "Chapter %1$d · %2$d%% of book")
t("book_position", "Posición en el libro", "Position in the book")
t("pause_reading", "Pausar lectura", "Pause reading")
t("resume_reading", "Seguir leyendo", "Resume reading")
t("got_it", "Entendido", "Got it")
t("hint_prev", "‹\nPágina anterior", "‹\nPrevious page")
t("hint_center", "Toca el centro para ver el menú\n\nTambién puedes deslizar o usar los botones de volumen", "Tap the center to see the menu\n\nYou can also swipe or use the volume buttons")
t("hint_next", "›\nPágina siguiente", "›\nNext page")
t("open_link_q", "¿Abrir este enlace?", "Open this link?")
t("open_link_detail", "El libro enlaza a una dirección de fuera:\n\n%1$s", "The book links to an outside address:\n\n%1$s")
t("open", "Abrir", "Open")
t("missing_voice", "Falta la voz en %1$s", "%1$s voice missing")
t("missing_voice_google", "Ningún motor de voz del móvil tiene %1$s. En Ajustes de voz, elige «Servicios de voz de Google» como motor preferido y descarga la voz en %1$s desde su rueda de ajustes. Después vuelve a pulsar los auriculares.",
  "No text-to-speech engine on the phone has %1$s. In voice settings, choose “Speech Services by Google” as the preferred engine and download the %1$s voice from its settings gear. Then tap the headphones again.")
t("missing_voice_install", "Ningún motor de voz del móvil tiene %1$s. Instala «Servicios de voz de Google» (gratis), elígelo como motor preferido en Ajustes de voz y descarga la voz en %1$s. Después vuelve a pulsar los auriculares.",
  "No text-to-speech engine on the phone has %1$s. Install “Speech Services by Google” (free), choose it as the preferred engine in voice settings and download the %1$s voice. Then tap the headphones again.")
t("install", "Instalar", "Install")
t("voice_settings", "Ajustes de voz", "Voice settings")
t("read_anyway", "Leer igualmente", "Read anyway")
t("voice_speed", "Velocidad de la voz", "Voice speed")
t("done", "Hecho", "Done")
t("note_saved", "Nota guardada", "Note saved")
t("note_deleted", "Nota borrada", "Note deleted")
t("font_type", "Tipo de letra", "Font")
t("theme", "Tema", "Theme")
t("page_turn", "Paso de página", "Page turning")
t("horizontal", "Horizontal", "Horizontal")
t("vertical_scroll", "Vertical continuo", "Continuous vertical")
t("pages_per_screen", "Páginas por pantalla", "Pages per screen")
t("volume_keys", "Pasar página con los botones de volumen", "Turn pages with the volume buttons")
t("yes", "Sí", "Yes")
t("no", "No", "No")
t("voice_preparing", "Preparando la voz…", "Preparing the voice…")
t("voice_reading", "Leyendo en voz alta", "Reading aloud")
t("voice_paused", "Lectura en pausa", "Reading paused")
t("stop_reading", "Dejar de leer", "Stop reading")

# Notas
t("md_title", "Notas de «%1$s»", "Notes on “%1$s”")
t("md_author", "Autoría", "Author")
t("md_notes", "Notas", "Notes")
t("md_exported", "Exportado", "Exported")
t("md_with", "%1$s con Visor", "%1$s with Visor")
t("md_around", "Hacia el %1$d %% del libro", "Around %1$d%% of the book")
t("md_date_pattern", "d 'de' MMMM 'de' yyyy", "MMMM d, yyyy")
t("md_file", "Notas - %1$s.md", "Notes - %1$s.md")
t("md_book", "libro", "book")
t("export_notes", "Exportar notas", "Export notes")
t("save_note", "Guardar nota", "Save note")
t("comment_optional", "Comentario (opcional)", "Comment (optional)")
t("save", "Guardar", "Save")
t("delete", "Borrar", "Delete")
t("export_md", "Exportar .md", "Export .md")
t("no_notes", "Aún no hay notas en este libro. Mantén pulsado el texto, ajusta la selección y elige «Nota».", "There are no notes in this book yet. Long-press the text, adjust the selection and choose “Note”.")
t("go_to_note", "Ir a la nota", "Go to note")
t("percent_of_book", "%1$d %% del libro", "%1$d%% of the book")
t("note_options", "Opciones de la nota", "Note options")
t("add_comment", "Añadir comentario", "Add comment")
t("edit_comment", "Editar comentario", "Edit comment")

# Voz
t("no_voice_installed", "No hay ninguna voz instalada. Instala una en Ajustes › Sistema › Idiomas › Salida de texto a voz.", "No voice is installed. Install one in Settings › System › Languages › Text-to-speech output.")
t("audio_busy", "El audio está ocupado por otra app.", "Audio is in use by another app.")
t("end_of_book", "Fin del libro", "End of the book")
t("channel_reading", "Lectura en voz alta", "Reading aloud")
t("channel_reading_desc", "Controles mientras se lee un libro en voz alta", "Controls while a book is read aloud")
t("pause", "Pausar", "Pause")

# Autoría y visores
t("authorship", "Autoría", "Credits")
t("free_software", "Aplicación de código libre · GNU GPLv3", "Free and open-source app · GNU GPLv3")
t("source_contact", "Código fuente y contacto", "Source code and contact")
t("updates", "Actualizaciones", "Updates")
t("updates_detail", "Descarga ahí el APK de la última versión e instálalo encima: se conservan la estantería, el punto de lectura de cada libro y los ajustes. Solo se pierden si desinstalas la app.",
  "Download the latest APK there and install it over this one: your shelf, the reading position of each book and your settings are kept. They're only lost if you uninstall the app.")
t("libraries", "Bibliotecas y licencias", "Libraries and licenses")
t("libraries_detail", "Los avisos y textos completos siguientes se incluyen en la aplicación y pueden consultarse sin conexión.", "The following notices and full texts are included in the app and can be read offline.")
t("loading_licenses", "Cargando licencias…", "Loading licenses…")
t("show_item", "Ver %1$s", "Show %1$s")
t("hide_item", "Ocultar %1$s", "Hide %1$s")
t("no_browser", "No hay ningún navegador para abrir el enlace.", "There's no browser to open the link.")
t("no_bytes", "No contiene ningún byte.", "It contains no bytes.")
t("file_too_large_start", "Archivo demasiado grande: solo se muestra el principio.", "File too large: only the beginning is shown.")
t("cannot_show_image", "No se puede mostrar la imagen", "Can't show the image")
t("image_damaged", "El archivo está dañado o usa un formato que este dispositivo no decodifica.", "The file is damaged or uses a format this device can't decode.")
t("pdf_page_marker", "— Página %1$d —", "— Page %1$d —")
t("pdf_password", "PDF protegido con contraseña", "Password-protected PDF")
t("cannot_open_pdf", "No se puede abrir el PDF", "Can't open the PDF")
t("pdf_encrypted", "Este visor no abre documentos cifrados.", "This viewer doesn't open encrypted documents.")
t("pdf_damaged", "El archivo está dañado o incompleto.", "The file is damaged or incomplete.")
t("page_n", "Página %1$d", "Page %1$d")
t("empty_sheet", "Hoja vacía", "Empty sheet")
t("no_sheets", "El archivo no contiene hojas.", "The file contains no sheets.")
t("empty_table", "Tabla vacía", "Empty table")
t("no_rows", "La hoja no contiene filas.", "The sheet contains no rows.")
t("column_n", "Columna %1$d", "Column %1$d")
t("view_full_cell", "Ver celda completa", "View full cell")

# Datos a salvo y archivos dañados
t("shelf_recovered", "El archivo de la estantería estaba dañado. Se ha recuperado de la última copia: puede faltar el cambio más reciente.",
  "The shelf file was damaged. It has been restored from the last copy: the most recent change may be missing.")
t("shelf_lost", "El archivo de la estantería estaba dañado y no se ha podido recuperar. Tus notas y tus archivos no se han tocado: vuelve a añadir tus carpetas y libros.",
  "The shelf file was damaged and couldn't be restored. Your notes and files haven't been touched: add your folders and books again.")
t("shelf_save_failed", "No se ha podido guardar la estantería ni el punto de lectura. Comprueba si queda espacio en el dispositivo.",
  "The shelf and reading position couldn't be saved. Check whether there's space left on the device.")
t("notes_recovered", "Las notas de este libro estaban dañadas y se han recuperado de la última copia: puede faltar el cambio más reciente.",
  "This book's notes were damaged and have been restored from the last copy: the most recent change may be missing.")
t("notes_lost", "Las notas de este libro estaban dañadas y no se han podido recuperar.", "This book's notes were damaged and couldn't be restored.")
t("notes_save_failed", "No se han podido guardar las notas. Comprueba si queda espacio en el dispositivo.", "The notes couldn't be saved. Check whether there's space left on the device.")
t("no_space", "No se ha podido guardar el archivo. Comprueba si queda espacio en el dispositivo.", "The file couldn't be saved. Check whether there's space left on the device.")
t("scan_unavailable", "«%1$s» no está disponible ahora. Tus libros siguen en la estantería.", "“%1$s” isn't available right now. Your books are still on the shelf.")
t("scan_incomplete", "alguna subcarpeta no se ha podido leer", "some subfolders couldn't be read")
t("remove_folder_q", "¿Quitar «%1$s»?", "Remove “%1$s”?")
p("remove_folder_detail", ("Sale %1$d libro de la estantería. El archivo no se borra y, si vuelves a añadir la carpeta, seguirás por donde ibas.",
                           "%1$d book leaves the shelf. The file isn't deleted and, if you add the folder again, you'll pick up where you left off."),
  ("Salen %1$d libros de la estantería. Los archivos no se borran y, si vuelves a añadir la carpeta, seguirás por donde ibas.",
   "%1$d books leave the shelf. The files aren't deleted and, if you add the folder again, you'll pick up where you left off."))
t("remove_folder", "Quitar carpeta", "Remove folder")
t("pdf_page_damaged", "La página %1$d está dañada y no se puede mostrar.", "Page %1$d is damaged and can't be shown.")
t("columns_cut_notice", "Tabla muy ancha: se muestran las primeras %1$d columnas de %2$d.", "Very wide table: showing the first %1$d of %2$d columns.")
t("slide_n", "Diapositiva %1$d", "Slide %1$d")
t("sheet_n", "Hoja %1$d", "Sheet %1$d")
t("slide_no_text", "(Sin texto)", "(No text)")
t("cell_true", "VERDADERO", "TRUE")
t("cell_false", "FALSO", "FALSE")

t("quoted", "«%1$s»", "“%1$s”")

t("percent", "%1$d %%", "%1$d%%")

if __name__ == "__main__":
    generate()
