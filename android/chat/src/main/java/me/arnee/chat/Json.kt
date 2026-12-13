package me.arnee.chat

sealed class J {
    class Obj(val felt: LinkedHashMap<String, J> = LinkedHashMap()) : J() {
        operator fun get(n: String) = felt[n]
        operator fun set(n: String, v: J) {
            felt[n] = v
        }

        fun tekst(n: String) = (felt[n] as? Str)?.v.orEmpty()
    }

    class Arr(val liste: MutableList<J> = mutableListOf()) : J()
    class Str(val v: String) : J()
    class Num(val raa: String) : J()
    class Bool(val v: Boolean) : J()
    object Null : J()
}

object Json {
    fun les(tekst: String): J {
        val p = Leser(tekst)
        p.tomt()
        val v = p.verdi()
        p.tomt()
        if (p.i != tekst.length) throw IllegalArgumentException("Ugyldig JSON")
        return v
    }

    fun skriv(v: J, innrykk: Boolean = true) = StringBuilder().also { skriv(it, v, if (innrykk) 0 else -1) }.toString()

    private fun skriv(b: StringBuilder, v: J, niva: Int) {
        val ny = { n: Int -> if (niva >= 0) b.append('\n').append("  ".repeat(n)) }
        when (v) {
            is J.Obj -> {
                if (v.felt.isEmpty()) {
                    b.append("{}")
                    return
                }
                b.append('{')
                var forste = true
                for ((n, x) in v.felt) {
                    if (!forste) b.append(',')
                    forste = false
                    ny(niva + 1)
                    streng(b, n)
                    b.append(if (niva >= 0) ": " else ":")
                    skriv(b, x, if (niva >= 0) niva + 1 else -1)
                }
                ny(niva)
                b.append('}')
            }
            is J.Arr -> {
                if (v.liste.isEmpty()) {
                    b.append("[]")
                    return
                }
                b.append('[')
                v.liste.forEachIndexed { i, x ->
                    if (i > 0) b.append(',')
                    ny(niva + 1)
                    skriv(b, x, if (niva >= 0) niva + 1 else -1)
                }
                ny(niva)
                b.append(']')
            }
            is J.Str -> streng(b, v.v)
            is J.Num -> b.append(v.raa)
            is J.Bool -> b.append(v.v)
            J.Null -> b.append("null")
        }
    }

    private fun streng(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) {
            when (c) {
                '"' -> b.append("\\\"")
                '\\' -> b.append("\\\\")
                '\n' -> b.append("\\n")
                '\r' -> b.append("\\r")
                '\t' -> b.append("\\t")
                '\b' -> b.append("\\b")
                '\u000c' -> b.append("\\f")
                else -> if (c < ' ') b.append("\\u%04x".format(c.code)) else b.append(c)
            }
        }
        b.append('"')
    }

    private class Leser(val s: String) {
        var i = 0

        fun tomt() {
            while (i < s.length && s[i] in " \t\r\n") i++
        }

        fun verdi(): J {
            tomt()
            if (i >= s.length) throw IllegalArgumentException("Ugyldig JSON")
            return when (s[i]) {
                '{' -> objekt()
                '[' -> liste()
                '"' -> J.Str(streng())
                't' -> ord("true", J.Bool(true))
                'f' -> ord("false", J.Bool(false))
                'n' -> ord("null", J.Null)
                else -> tall()
            }
        }

        private fun ord(o: String, v: J): J {
            if (!s.startsWith(o, i)) throw IllegalArgumentException("Ugyldig JSON")
            i += o.length
            return v
        }

        private fun tall(): J {
            val start = i
            while (i < s.length && s[i] in "-+.eE0123456789") i++
            if (start == i) throw IllegalArgumentException("Ugyldig JSON")
            return J.Num(s.substring(start, i))
        }

        private fun objekt(): J.Obj {
            val o = J.Obj()
            i++
            tomt()
            if (s[i] == '}') {
                i++
                return o
            }
            while (true) {
                tomt()
                if (s[i] != '"') throw IllegalArgumentException("Ugyldig JSON")
                val n = streng()
                tomt()
                if (s[i++] != ':') throw IllegalArgumentException("Ugyldig JSON")
                o.felt[n] = verdi()
                tomt()
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return o
                    else -> throw IllegalArgumentException("Ugyldig JSON")
                }
            }
        }

        private fun liste(): J.Arr {
            val a = J.Arr()
            i++
            tomt()
            if (s[i] == ']') {
                i++
                return a
            }
            while (true) {
                a.liste.add(verdi())
                tomt()
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return a
                    else -> throw IllegalArgumentException("Ugyldig JSON")
                }
            }
        }

        private fun streng(): String {
            val b = StringBuilder()
            i++
            while (true) {
                val c = s[i++]
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> when (val e = s[i++]) {
                        'n' -> b.append('\n')
                        'r' -> b.append('\r')
                        't' -> b.append('\t')
                        'b' -> b.append('\b')
                        'f' -> b.append('\u000c')
                        'u' -> {
                            b.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> b.append(e)
                    }
                    else -> b.append(c)
                }
            }
        }
    }
}
