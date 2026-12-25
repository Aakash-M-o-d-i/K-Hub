package app.knhub.android

import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

const val SITE = "https://knhub.app"
val exams = listOf("End Semester", "Mid 1", "Mid 2")
val fileTypes = mapOf("pdf" to "application/pdf", "jpg" to "image/jpeg", "jpeg" to "image/jpeg",
    "png" to "image/png", "txt" to "text/plain", "zip" to "application/zip",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document")

fun JSONObject.rows(key: String): List<JSONObject> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it) }
}

fun JSONObject.value(key: String) = if (isNull(key)) "" else optString(key)

data class Filters(val search: String = "", val department: Int = 0, val semester: Int = 0,
                   val year: String = "", val exam: String = "", val sort: String = "newest") {
    fun url(page: Int): String {
        val args = linkedMapOf("page" to page.toString(), "sort" to sort,
            "search" to search.trim(), "exam_type" to exam, "year" to year)
        if (department > 0) args["department_id"] = department.toString()
        if (semester > 0) args["semester"] = semester.toString()
        return "/papers?" + args.filterValues { it.isNotBlank() }.entries.joinToString("&") {
            it.key + "=" + URLEncoder.encode(it.value, "UTF-8")
        }
    }
}

class ApiError(val status: Int, message: String) : IOException(message)

// The web client and Android both use Flask paper IDs. Never construct storage paths from file_url.
class Api(private val root: String = "$SITE/api") {
    @Volatile var token = ""

    private fun <T> request(path: String, method: String, type: String? = null,
                            write: ((OutputStream) -> Unit)? = null, read: (InputStream) -> T): T {
        val c = URL(root + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.instanceFollowRedirects = false
            c.connectTimeout = 12000
            c.readTimeout = 45000
            c.useCaches = false
            val jwt = token
            if (jwt.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $jwt")
            if (write != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type)
                c.setChunkedStreamingMode(65536)
                c.outputStream.buffered().use(write)
            }
            val status = c.responseCode
            if (status !in 200..299) {
                val info = runCatching { JSONObject(c.errorStream.bufferedReader().use { it.readText() }) }.getOrNull()
                throw ApiError(status, info?.value("error")?.takeIf { it.isNotBlank() }
                    ?: if (status == 429) "Please wait before trying again." else "Request failed ($status).")
            }
            if (c.contentType.orEmpty().startsWith("text/html")) throw ApiError(502, "The server returned a web page. Check the API deployment.")
            return c.inputStream.buffered().use(read)
        } finally { c.disconnect() }
    }

    private fun json(stream: InputStream) = JSONObject(stream.bufferedReader().readText())
    fun get(path: String) = request(path, "GET", read = ::json)
    fun post(path: String, data: JSONObject = JSONObject()) =
        request(path, "POST", "application/json", { it.write(data.toString().toByteArray()) }, ::json)

    fun paperFile(id: Int, preview: Boolean, output: OutputStream) {
        val action = if (preview) "preview" else "download"
        request("/papers/$id/$action", "GET") { it.copyTo(output, 65536) }
    }

    fun upload(fields: Map<String, String>, ext: String, source: InputStream): JSONObject {
        val boundary = "kh-" + UUID.randomUUID()
        return request("/papers/upload", "POST", "multipart/form-data; boundary=$boundary", { out ->
            fun line(value: String) = out.write((value + "\r\n").toByteArray())
            for ((name, value) in fields) {
                line("--$boundary")
                line("Content-Disposition: form-data; name=\"$name\"")
                line("")
                line(value)
            }
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"file\"; filename=\"paper.$ext\"")
            line("Content-Type: " + fileTypes.getValue(ext))
            line("")
            source.copyTo(out, 65536)
            line("")
            line("--$boundary--")
        }, ::json)
    }
}
