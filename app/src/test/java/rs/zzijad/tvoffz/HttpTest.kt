package rs.zzijad.tvoffz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class HttpTest {

    private fun parse(s: String) = Http.parse(ByteArrayInputStream(s.toByteArray(Charsets.UTF_8)))

    @Test
    fun parsesPostWithBodyAndHeaders() {
        val body = """{"block":true}"""
        val r = parse(
            "POST /close HTTP/1.1\r\nHost: 192.168.0.5:8765\r\nX-TVOffZ-Token: abc\r\n" +
                "Content-Length: ${body.length}\r\n\r\n$body",
        )!!
        assertEquals("POST", r.method)
        assertEquals("/close", r.path)
        assertEquals("abc", r.headers["x-tvoffz-token"])
        assertEquals(body, r.body)
    }

    @Test
    fun parsesQueryString() {
        val r = parse("GET /icon?pkg=com.google.android.youtube.tv&x=a%20b HTTP/1.1\r\n\r\n")!!
        assertEquals("/icon", r.path)
        assertEquals("com.google.android.youtube.tv", r.query["pkg"])
        assertEquals("a b", r.query["x"])
    }

    @Test
    fun acceptsBareLf() {
        val r = parse("GET /info HTTP/1.1\nHost: x\n\n")!!
        assertEquals("/info", r.path)
        assertEquals("", r.body)
    }

    @Test
    fun utf8Body() {
        val body = """{"name":"Čačak"}"""
        val bytes = body.toByteArray(Charsets.UTF_8).size
        val r = parse("POST /x HTTP/1.1\r\nContent-Length: $bytes\r\n\r\n$body")!!
        assertEquals(body, r.body)
    }

    @Test
    fun rejectsGarbageAndHugeBody() {
        assertNull(parse(""))
        assertNull(parse("NONSENSE\r\n\r\n"))
        assertNull(parse("POST /x HTTP/1.1\r\nContent-Length: 999999999\r\n\r\n"))
        assertNull(parse("POST /x HTTP/1.1\r\nContent-Length: 10\r\n\r\nshort"))
    }

    @Test
    fun writesResponse() {
        val out = ByteArrayOutputStream()
        Http.write(out, HttpResponse.json(401, """{"ok":false}"""))
        val s = out.toString("UTF-8")
        org.junit.Assert.assertTrue(s.startsWith("HTTP/1.1 401 Unauthorized\r\n"))
        org.junit.Assert.assertTrue(s.contains("Content-Length: 12\r\n"))
        org.junit.Assert.assertTrue(s.endsWith("\r\n\r\n{\"ok\":false}"))
    }
}
