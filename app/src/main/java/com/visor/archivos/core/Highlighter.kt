package com.visor.archivos.core

import java.util.regex.Matcher

enum class Token { COMMENT, STRING, NUMBER, KEYWORD, KEY }

/** Tramo coloreado: [start, end) sobre el texto completo. */
data class Span(val start: Int, val end: Int, val token: Token)

/**
 * Resaltado sencillo por familias de sintaxis. No analiza el lenguaje: reconoce comentarios,
 * cadenas, números, palabras clave y claves, que es lo que hace legible un archivo al verlo.
 */
object Highlighter {

    private const val STR = "\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'"
    private const val NUM = "\\b0[xX][0-9a-fA-F_]+\\b|\\b\\d[\\d_]*(?:\\.\\d+)?(?:[eE][+-]?\\d+)?[fFlLuU]{0,2}\\b"
    private const val WORD = "\\b[A-Za-z_][A-Za-z0-9_]*\\b"

    // Grupos: 1 comentario, 2 cadena, 3 número, 4 palabra
    private val cLike = Regex("(//[^\\n]*|/\\*[\\s\\S]*?\\*/)|($STR|`(?:\\\\.|[^`\\\\])*`)|($NUM)|($WORD)")
    private val hash = Regex("(#[^\\n]*)|(\"\"\"[\\s\\S]*?\"\"\"|$STR)|($NUM)|($WORD)")
    private val sql = Regex("(--[^\\n]*|/\\*[\\s\\S]*?\\*/)|('(?:''|[^'])*')|($NUM)|($WORD)")

    // Grupos: 1 comentario, 2 cadena, 3 clave, 4 número, 5 literal
    private val keyValue = Regex(
        "(^[ \\t]*[#;][^\\n]*|[ \\t]#[^\\n]*)|($STR)|(^[ \\t-]*[A-Za-z0-9_.\\-/\\[\\]]+(?=[ \\t]*[:=]))|($NUM)|(\\b(?:true|false|null|yes|no|on|off)\\b)",
        RegexOption.MULTILINE,
    )

    // Grupos: 1 cadena, 2 dos puntos (si es clave), 3 número, 4 literal
    private val json = Regex("(\"(?:\\\\.|[^\"\\\\])*\")(\\s*:)?|(-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b)|(\\b(?:true|false|null)\\b)")

    // Grupos: 1 comentario, 2 etiqueta, 3 cadena, 4 atributo
    private val markup = Regex("(<!--[\\s\\S]*?-->)|(</?[A-Za-z_!?][\\w:.\\-]*|[/?]?>)|(\"[^\"]*\"|'[^']*')|([\\w:.\\-]+(?==))")

    // Grupos: 1 comentario, 2 cadena, 3 nombre de etiqueta, 4 resultado, 5 número de jugada
    private val pgn = Regex(
        "(\\{[^}]*\\}|;[^\\n]*)|(\"(?:\\\\.|[^\"\\\\\\n])*\")|((?<=\\[)[A-Za-z0-9_]+)|(1-0|0-1|1/2-1/2)|(\\b\\d+\\.(?:\\.\\.)?)",
    )

    private val cKeywords = (
        "abstract as async await break case catch class companion const continue data def default defer do else enum " +
            "export extends extern final finally fn for func fun function go if impl implements import in interface internal " +
            "is let match mut namespace new null nil object operator override package private protected pub public return " +
            "sealed static struct super suspend switch this throw throws trait true false try type typealias typeof undefined " +
            "use using val var void volatile when where while yield int long float double boolean bool char byte short string"
        ).split(' ').toSet()

    private val hashKeywords = (
        "and as assert async await begin break case class continue def del do done elif else elsif end esac except exit " +
            "export fi finally for from function global if import in is lambda local module nil None not or pass raise " +
            "require rescue return self then True False true false try unless until while with yield echo"
        ).split(' ').toSet()

    private val sqlKeywords = (
        "add all alter and as asc begin between by case check column commit constraint create cross database default delete " +
            "desc distinct drop else end exists foreign from full group having if in index inner insert into is join key left " +
            "like limit not null offset on or order outer primary references right rollback select set table then union unique " +
            "update values view when where with"
        ).split(' ').toSet()

    fun highlight(text: String, syntax: Syntax): List<Span> = when (syntax) {
        Syntax.NONE -> emptyList()
        Syntax.C_LIKE -> scanWords(text, cLike) { it in cKeywords }
        Syntax.HASH -> scanWords(text, hash) { it in hashKeywords }
        Syntax.SQL -> scanWords(text, sql) { it.lowercase() in sqlKeywords }
        Syntax.KEY_VALUE -> scan(text, keyValue, Token.COMMENT, Token.STRING, Token.KEY, Token.NUMBER, Token.KEYWORD)
        Syntax.PGN -> scan(text, pgn, Token.COMMENT, Token.STRING, Token.KEY, Token.KEYWORD, Token.NUMBER)
        Syntax.MARKUP -> scan(text, markup, Token.COMMENT, Token.KEYWORD, Token.STRING, Token.KEY)
        Syntax.JSON -> {
            val out = ArrayList<Span>()
            json.forEachMatch(text) { m ->
                out += when {
                    m.start(1) >= 0 -> Span(m.start(1), m.end(1), if (m.start(2) >= 0) Token.KEY else Token.STRING)
                    m.start(3) >= 0 -> Span(m.start(), m.end(), Token.NUMBER)
                    else -> Span(m.start(), m.end(), Token.KEYWORD)
                }
            }
            out
        }
    }

    /**
     * Un único buscador para todo el texto. [Regex.findAll] crea uno por coincidencia y en Android cada uno
     * copia el texto entero: con 200 KB llenos de etiquetas tardaba medio minuto.
     */
    private inline fun Regex.forEachMatch(text: String, action: (Matcher) -> Unit) {
        val matcher = toPattern().matcher(text)
        while (matcher.find()) action(matcher)
    }

    private fun scanWords(text: String, regex: Regex, isKeyword: (String) -> Boolean): List<Span> {
        val out = ArrayList<Span>()
        regex.forEachMatch(text) { m ->
            val token = when {
                m.start(1) >= 0 -> Token.COMMENT
                m.start(2) >= 0 -> Token.STRING
                m.start(3) >= 0 -> Token.NUMBER
                isKeyword(text.substring(m.start(), m.end())) -> Token.KEYWORD
                else -> null
            }
            if (token != null) out += Span(m.start(), m.end(), token)
        }
        return out
    }

    private fun scan(text: String, regex: Regex, vararg tokens: Token): List<Span> {
        val out = ArrayList<Span>()
        regex.forEachMatch(text) { m ->
            val index = tokens.indices.firstOrNull { m.start(it + 1) >= 0 }
            if (index != null && m.end(index + 1) > m.start(index + 1)) out += Span(m.start(index + 1), m.end(index + 1), tokens[index])
        }
        return out
    }
}
