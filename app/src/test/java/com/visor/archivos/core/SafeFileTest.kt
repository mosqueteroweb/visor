package com.visor.archivos.core

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SafeFileTest {
    @get:Rule val folder = TemporaryFolder()
    private val main get() = File(folder.root, "datos.json")
    private fun near(suffix: String) = File(folder.root, "datos.json$suffix")
    private val parse: (String) -> String = { if (it.startsWith("{") && it.endsWith("}")) it else error("dañado") }

    @Test fun `lo escrito se lee y la primera vez no hay nada`() {
        val safe = SafeFile(main)
        assertEquals(SafeFile.State.MISSING, safe.read(parse).state)
        safe.write("{1}")
        safe.write("{2}")
        assertEquals("{2}", safe.read(parse).value)
        assertEquals("{1}", near(".bak").readText())
        assertFalse(near(".tmp").exists())
    }

    @Test fun `un archivo danado se recupera de la copia y no la machaca`() {
        val safe = SafeFile(main)
        safe.write("{1}")
        safe.write("{2}")
        main.writeText("{2")
        val read = safe.read(parse)
        assertEquals("{1}", read.value)
        assertEquals(SafeFile.State.RECOVERED, read.state)
        assertEquals("{2", near(".danado").readText())
        // Guardar después no debe perder la copia buena poniendo encima la dañada
        safe.write("{3}")
        assertEquals("{3}", safe.read(parse).value)
        assertEquals("{1}", near(".bak").readText())
    }

    @Test fun `sin copia valida se avisa y lo danado se aparta`() {
        main.writeText("")
        val safe = SafeFile(main)
        assertNull(safe.peek(parse))
        assertTrue("mirar no aparta nada", main.exists())
        assertEquals(SafeFile.State.LOST, safe.read(parse).state)
        assertTrue(near(".danado").exists())
    }

    @Test fun `una escritura cortada entre los dos cambios de nombre no pierde nada`() {
        near(".bak").writeText("{1}")
        near(".tmp").writeText("{2}")
        val read = SafeFile(main).read(parse)
        assertEquals("{2}", read.value)
        assertEquals(SafeFile.State.OK, read.state)
    }

    @Test fun `si no se puede escribir lo anterior sigue intacto`() {
        val safe = SafeFile(main)
        safe.write("{1}")
        near(".tmp").mkdir()
        assertThrows(IOException::class.java) { safe.write("{2}") }
        assertEquals("{1}", safe.read(parse).value)
    }

    @Test fun `borrar no deja copias`() {
        val safe = SafeFile(main)
        safe.write("{1}")
        safe.write("{2}")
        safe.delete()
        assertEquals(SafeFile.State.MISSING, safe.read(parse).state)
    }
}
