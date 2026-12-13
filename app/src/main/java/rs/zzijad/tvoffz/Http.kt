package rs.zzijad.tvoffz

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

/** Minimalni HTTP/1.1 (samo ono što treba za daljinski na kućnoj mreži). */
data class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
)

class HttpResponse(val status: Int, val contentType: String, val body: ByteArray) {
    companion object {
        fun json(status: Int, text: String) =
            HttpResponse(status, "application/json; charset=utf-8", text.toByteArray(Charsets.UTF_8))
    }
}

object Http {
    const val MAX_BODY = 64 * 1024

    /** Čita jedan zahtev. Vraća null ako zahtev nije ispravan. */
    fun parse(input: InputStream): HttpRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val target = parts[1]

        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
            if (headers.size > 100) return null
        }

        val len = headers["content-length"]?.toIntOrNull() ?: 0
        if (len < 0 || len > MAX_BODY) return null
        val body = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(body, read, len - read)
            if (n < 0) return null
            read += n
        }

        val q = target.indexOf('?')
        val path = if (q >= 0) target.substring(0, q) else target
        val query = if (q >= 0) parseQuery(target.substring(q + 1)) else emptyMap()
        return HttpRequest(method, path, query, headers, String(body, Charsets.UTF_8))
    }

    fun parseQuery(s: String): Map<String, String> =
        s.split('&').filter { it.isNotEmpty() }.associate { kv ->
            val i = kv.indexOf('=')
            val k = if (i >= 0) kv.substring(0, i) else kv
            val v = if (i >= 0) kv.substring(i + 1) else ""
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }

    fun write(out: OutputStream, res: HttpResponse) {
        val reason = when (res.status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            409 -> "Conflict"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = "HTTP/1.1 ${res.status} $reason\r\n" +
            "Content-Type: ${res.contentType}\r\n" +
            "Content-Length: ${res.body.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.write(res.body)
        out.flush()
    }

    /** Linija do CRLF (ili LF), najviše 8 KB. */
    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
            if (buf.size() > 8192) return null
        }
        return buf.toString("UTF-8")
    }
}
