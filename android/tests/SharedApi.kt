package app.knhub.android

import org.json.JSONObject
import java.io.File
import java.io.ByteArrayOutputStream

// Run only with the isolated Flask development database and auto-approval enabled.
fun main(args: Array<String>) {
    val android = Api("http://127.0.0.1:5000/api")
    val web = Api("http://127.0.0.1:3000/api")
    val login = JSONObject().put("email", readln()).put("password", readln())
    android.token = android.post("/auth/login", login).getString("token")
    web.token = web.post("/auth/login", login).getString("token")
    val dept = android.get("/papers/departments").rows("departments").first().getInt("id")
    args.forEachIndexed { index, name ->
        val source = File(name)
        val (from, to) = if (index == 0) android to web else web to android
        val fields = mapOf("title" to "Kotlin shared test", "subject_code" to "KH020", "semester" to "4",
            "department_id" to dept.toString(), "year" to "2025", "exam_type" to "End Semester")
        val created = source.inputStream().use { from.upload(fields, source.extension, it) }.getJSONObject("paper")
        val id = created.getInt("id")
        check(created.getString("status") == "approved")
        val query = Filters("Kotlin shared", dept, 4, "2025", "End Semester")
        check(to.get(query.url(1)).rows("papers").any { it.getInt("id") == id })
        check(from.get("/papers/me/uploads").rows("papers").any { it.getInt("id") == id })
        for (preview in listOf(true,false)) {
            val out = ByteArrayOutputStream()
            to.paperFile(id, preview, out)
            check(source.readBytes().contentEquals(out.toByteArray()))
        }
        check(from.get("/papers/me/downloads").rows("papers").any { it.getInt("id") == id })
        check(to.post("/papers/$id/bookmark").getBoolean("isBookmarked"))
        check(from.get("/papers/me/bookmarks").rows("papers").any { it.getInt("id") == id })
        to.post("/papers/$id/rate", JSONObject().put("score",4))
        check(from.get("/papers/$id/rating").getInt("score")==4)
        println("Shared paper $id (${source.extension}) passed upload, filters, preview, download, history, bookmark and rating")
    }
    check(android.get("/auth/me").has("user"))
    check(android.get("/notifications").has("unread_count"))
    check(android.get("/leaderboard/scholars").has("scholars"))
}
