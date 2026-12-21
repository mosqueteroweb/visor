package com.visor.archivos.core

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Archivo de datos del lector que no se puede perder (estantería, notas). Guarda siempre la versión
 * anterior al lado y, si el archivo aparece dañado, lee esa. Lo dañado se aparta, nunca se machaca.
 */
class SafeFile(private val file: File) {
    /** [LOST]: había datos, pero ni el archivo ni su copia se pueden leer. */
    enum class State { MISSING, OK, RECOVERED, LOST }

    class Read<T>(val value: T?, val state: State)

    private val temp = File(file.path + ".tmp")
    private val backup = File(file.path + ".bak")
    private val damaged = File(file.path + ".danado")

    /** [parse] debe fallar con una excepción si el contenido no es válido. */
    fun <T : Any> read(parse: (String) -> T): Read<T> {
        val wasThere = file.exists()
        attempt(file, parse)?.let { return Read(it, State.OK) }
        if (wasThere) setAside(file)
        // Sin archivo principal: la escritura se quedó a medias, justo antes del último cambio de nombre
        if (!wasThere) attempt(temp, parse)?.let { return Read(it, State.OK) }
        attempt(backup, parse)?.let { return Read(it, if (wasThere) State.RECOVERED else State.OK) }
        if (!wasThere && !backup.exists()) return Read(null, State.MISSING)
        if (!wasThere) setAside(backup)
        return Read(null, State.LOST)
    }

    /** Como [read], pero sin apartar nada: para mirar el contenido de paso. */
    fun <T : Any> peek(parse: (String) -> T): T? =
        attempt(file, parse) ?: (if (file.exists()) null else attempt(temp, parse)) ?: attempt(backup, parse)

    /** Escribe entero en un archivo aparte y solo entonces lo pone en su sitio. */
    @Throws(IOException::class)
    fun write(text: String) {
        try {
            FileOutputStream(temp).use {
                it.write(text.toByteArray())
                it.fd.sync()
            }
        } catch (e: IOException) {
            if (temp.isFile) temp.delete()
            throw e
        }
        if (file.exists()) Files.move(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun delete() {
        file.delete()
        temp.delete()
        backup.delete()
    }

    private fun setAside(source: File) {
        runCatching { Files.move(source.toPath(), damaged.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }

    private fun <T : Any> attempt(source: File, parse: (String) -> T): T? {
        if (!source.isFile) return null
        return try {
            parse(source.readText())
        } catch (e: Exception) {
            null
        }
    }
}
