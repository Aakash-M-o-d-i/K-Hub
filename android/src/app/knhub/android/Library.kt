package app.knhub.android

import android.content.Intent
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONObject
import java.util.Calendar

fun MainActivity.browse() {
    screen("Knowledge Hub", true)
    val hero = body.panel(navy)
    hero.label("PAPER LIBRARY", 12, 0xFF9FD5FF.toInt(), true).letterSpacing = .13f
    hero.gap(6)
    hero.label("Find a question paper", 25, WHITE, true)
    hero.gap(15)
    val search = hero.row()
    val box = search.attach(EditText(this).apply {
        setText(this@browse.filters.search)
        fitHint("Subject or code", "Search")
        contentDescription = "Search by subject, code, professor or department"
        isSingleLine = true
        imeOptions = EditorInfo.IME_ACTION_SEARCH
        textSize = 16f
        background = round(WHITE, 14)
        setTextColor(ink)
        setHintTextColor(muted)
        minimumHeight = dp(52)
        pad(12, 10)
    }, 0, WRAP, 1f)
    fun submit() {
        filters = filters.copy(search = box.text.toString().trim().take(100))
        page = 1
        refresh()
    }
    box.setOnEditorActionListener { _, id, event ->
        if (id == EditorInfo.IME_ACTION_SEARCH || event?.keyCode == 66) { submit(); true } else false
    }
    search.gap(8)
    search.tool(R.drawable.ic_search, "Search papers", blue, WHITE, ::submit)
    body.gap(14)
    val options = body.row()
    val names = mapOf("newest" to "Newest", "oldest" to "Oldest", "downloads" to "Most downloaded", "rating" to "Top rated")
    options.stack(1f).action("Filters", R.drawable.ic_sliders_horizontal, false) {
        filters = filters.copy(search = box.text.toString().trim().take(100))
        show { filterSheet() }
    }
    options.gap(10)
    options.tool(R.drawable.ic_refresh_cw, "Refresh papers", WHITE, navy) { bookmarks = null; submit() }
    if (filters != Filters()) {
        options.gap(8)
        options.tool(R.drawable.ic_x, "Clear all filters", WHITE, navy) { filters = Filters(); page = 1; refresh() }
    }
    val applied = listOfNotNull(departments.find { it.optInt("id") == filters.department }?.value("code"),
        if (filters.semester > 0) "Sem ${filters.semester}" else null, filters.exam, filters.year)
        .filter { it.isNotBlank() }
    if (applied.isNotEmpty()) {
        body.gap(10)
        body.label(applied.joinToString("  ·  "), 14, blue, true)
    }
    body.gap(16)
    val results = body.stack()
    val url = filters.url(page)
    task(results, job = { api.get(url) }) { data ->
        results.label("${data.optInt("total")} papers   ·   ${names[filters.sort]}", 16, navy, true)
        val pages = data.optInt("pages")
        papers(results, data.rows("papers"))
        if (page > 1 || page < pages) {
            results.gap(14)
            results.row().apply {
                if (page > 1) tool(R.drawable.ic_arrow_left, "Previous results") { page--; refresh() }
                label("Page $page of ${maxOf(1, pages)}", 14, muted, true, 1f).gravity = Gravity.CENTER
                if (page < pages) tool(R.drawable.ic_arrow_right, "Next results") { page++; refresh() }
            }
        }
        restoreScroll()
    }
}

private fun MainActivity.filterSheet() {
    screen("Filter papers")
    withDepartments {
        val panel = body.panel()
        val depts = panel.choice("Department", listOf("All departments") + departments.map { it.value("name") },
            departments.indexOfFirst { it.optInt("id") == filters.department } + 1)
        val years = (Calendar.getInstance().get(Calendar.YEAR) downTo 1990).map { it.toString() }
        panel.gap(16)
        val year = panel.choice("Year", listOf("Any year") + years, years.indexOf(filters.year) + 1)
        panel.gap(16)
        val semester = panel.choice("Semester", listOf("All semesters") + (1..8).map { "Semester $it" }, filters.semester)
        panel.gap(16)
        val exam = panel.choice("Exam", listOf("All exams") + exams, exams.indexOf(filters.exam) + 1)
        panel.gap(16)
        val orders = listOf("newest", "oldest", "rating", "downloads")
        val order = panel.choice("Sort by", listOf("Newest", "Oldest", "Top rated", "Most downloaded"), orders.indexOf(filters.sort))
        panel.gap(20)
        panel.action("Show papers", R.drawable.ic_check) {
            filters = Filters(filters.search, departments.getOrNull(depts.index - 1)?.optInt("id") ?: 0,
                semester.index, years.getOrNull(year.index - 1).orEmpty(), exams.getOrNull(exam.index - 1).orEmpty(), orders[order.index])
            page = 1
            back()
        }
    }
}

fun MainActivity.library() {
    screen("My library", true)
    body.panel(navy).apply {
        label("Saved papers", 24, WHITE, true)
        gap(6)
        label("Your bookmarks sync with the website.", 15, WHITE)
    }
    body.gap(14)
    body.pair({ it.action("Downloads", R.drawable.ic_download, false) { show { collection("Downloads", "downloads") } } },
        { it.action("My uploads", R.drawable.ic_upload, false) { show { collection("My uploads", "uploads") } } })
    collection("Saved", "bookmarks")
}

fun MainActivity.collection(title: String, kind: String) {
    if (kind != "bookmarks") screen(title)
    task(body, job = { api.get("/papers/me/$kind").rows("papers").distinctBy { it.getInt("id") } }) { list ->
        if (kind == "bookmarks") bookmarks = list.map { it.getInt("id") }.toSet()
        body.caption("$title  ·  ${list.size}")
        papers(body, list)
        restoreScroll()
    }
}

fun MainActivity.papers(parent: LinearLayout, items: List<JSONObject>) {
    if (items.isEmpty()) {
        parent.gap(10)
        parent.panel().apply {
            icon(R.drawable.ic_folder_open, blue, 30)
            gap(10)
            label("No papers here yet", 18, ink, true)
            gap(14)
            action("Browse all papers", R.drawable.ic_book_open, false) {
                filters = Filters(); page = 1; choose(Tab.Browse)
            }
        }
    }
    fun append(start: Int) {
        val end = minOf(items.size, start + 16)
        for (index in start until end) {
            val p = items[index]
            val ext = p.value("file_type").uppercase()
            val department = p.optJSONObject("department")?.value("code").orEmpty()
            parent.gap(12)
            parent.panel().apply {
                val head = row()
                val image = ext in listOf("PNG", "JPEG", "JPG")
                head.icon(if (image) R.drawable.ic_image else R.drawable.ic_file_text,
                    if (image) teal else coral, 42).apply {
                    background = round(if (image) mint else peach, 13)
                    pad(10)
                }
                head.gap(10)
                val info = head.stack(1f)
                info.label(p.value("subject_code"), 15, blue, true)
                info.label(listOf(ext, department).filter { it.isNotBlank() }.joinToString(" • "), 12, muted)
                head.icon(R.drawable.ic_chevron_right, muted)
                gap(10)
                label(p.value("title"), 19, navy, true)
                gap(6)
                label("${p.value("year")}  ·  Sem ${p.optInt("semester")}  ·  ${p.value("exam_type")}", 14, muted)
                gap(12)
                if (p.value("status") == "approved") {
                    row().apply {
                        icon(R.drawable.ic_star, 0xFF986400.toInt(), 17)
                        gap(5)
                        label(if (p.optInt("rating_count") > 0) p.value("rating_avg") else "Unrated", 13, muted, false, 1f)
                        icon(R.drawable.ic_download, muted, 17)
                        gap(5)
                        label("${p.optInt("download_count")} downloads", 13, muted, false, 1.4f)
                    }
                } else label(p.value("status").uppercase(), 14, coral, true)
                tap {
                    rememberScroll()
                    show { details(p) }
                }
            }
        }
        if (items.size > end) {
            parent.gap(12)
            lateinit var more: Button
            more = parent.action("Show more", R.drawable.ic_plus, false) {
                parent.removeView(more)
                append(end)
            }
        }
    }
    append(0)
}

fun MainActivity.details(p: JSONObject) {
    screen("Paper details")
    val id = p.getInt("id")
    val ext = p.value("file_type").lowercase()
    body.panel(navy).apply {
        label("${p.value("subject_code")}   /   ${ext.uppercase()}", 14, 0xFFB7DDFF.toInt(), true)
        gap(8)
        label(p.value("title"), 23, WHITE, true)
        gap(12)
        p.optJSONObject("department")?.value("name")?.let { label(it, 15, WHITE) }
        label("${p.value("year")}  ·  Semester ${p.optInt("semester")}  ·  ${p.value("exam_type")}", 14, WHITE)
        if (p.value("professor").isNotBlank()) label(p.value("professor"), 14, WHITE)
    }
    body.gap(16)
    if (p.value("status") != "approved") {
        body.label(p.value("status").uppercase() + " " + p.value("rejection_reason"), 16, coral)
        return
    }
    if (api.token.isBlank()) {
        body.action("Sign in to read and save", R.drawable.ic_user_round) { show { login() } }
        return
    }
    if (ext in listOf("pdf", "jpg", "jpeg", "png", "txt")) {
        val last = getSharedPreferences("reading", android.content.Context.MODE_PRIVATE).getInt("last-$userId-$id", 0)
        val read = if (last > 0 && ext == "pdf") "Continue on page ${last + 1}" else "Open paper"
        body.action(read, R.drawable.ic_book_open) { show { reader(p) } }
        body.gap(10)
    }
    val saves = body.stack()
    body.gap(10)
    body.action("Download file", R.drawable.ic_download, false) { pickDestination(p) }
    body.gap(10)
    body.action("Share preview link", R.drawable.ic_share_2, false) {
        val share = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${p.value("title")}\n$SITE/api/papers/$id/preview")
        startActivity(Intent.createChooser(share, "Share paper"))
    }
    fun bookmarkButton() {
        saves.removeAllViews()
        val saved = bookmarks.orEmpty().contains(id)
        lateinit var button: Button
        button = saves.action(if (saved) "Remove bookmark" else "Save to library", R.drawable.ic_bookmark, false) {
            task(saves, button, { api.post("/papers/$id/bookmark").getBoolean("isBookmarked") }) {
                bookmarks = if (it) bookmarks.orEmpty() + id else bookmarks.orEmpty() - id
                bookmarkButton()
                notifyUser(if (it) "Saved to your library" else "Bookmark removed")
            }
        }
    }
    if (bookmarks != null) bookmarkButton() else task(saves, job = {
        api.get("/papers/me/bookmarks").rows("papers").map { it.getInt("id") }.toSet()
    }) { bookmarks = it; bookmarkButton() }
    body.caption("Rate this paper")
    val ratings = body.panel()
    task(ratings, job = { api.get("/papers/$id/rating").optInt("score") }) { score ->
        val rating = ratings.choice("Your rating", (1..5).map { "$it / 5" }, if (score > 0) score - 1 else 4)
        ratings.gap(10)
        lateinit var send: Button
        send = ratings.action("Submit rating", R.drawable.ic_star) {
            val data = JSONObject().put("score", rating.index + 1)
            task(ratings, send, { api.post("/papers/$id/rate", data) }) {
                notifyUser("Rating saved. Average ${it.value("rating_avg")} / 5")
            }
        }
    }
}
