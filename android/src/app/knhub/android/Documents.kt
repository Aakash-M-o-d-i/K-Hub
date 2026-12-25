package app.knhub.android

import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.math.*

private fun MainActivity.pickFile(chosen: (Uri) -> Unit) {
    selectedFile = chosen
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, fileTypes.values.distinct().toTypedArray())
    startActivityForResult(intent, 1)
}

fun MainActivity.upload() {
    screen("Upload paper", true)
    withDepartments {
        val form = body.panel()
        form.label("Question paper", 22, ink, true)
        form.gap(6)
        form.label("PDF, JPG, PNG, DOCX, TXT or ZIP", 14, muted)
        form.gap(12)
        val filename = form.label("No file selected", 15)
        var chosen: Uri? = null
        var ext = ""
        form.gap(8)
        form.action("Choose file", R.drawable.ic_folder_open, false) {
            pickFile { uri ->
                task(form, job = {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                        if (!it.moveToFirst()) return@use ""
                        if (it.getLong(1) >= 128L * 1024 * 1024) throw ApiError(413, "Choose a file smaller than 128 MB.")
                        it.getString(0)
                    }.orEmpty()
                }) { name ->
                    val suffix = name.substringAfterLast('.', "").lowercase()
                    if (suffix !in fileTypes) notifyUser("Unsupported file type.")
                    else {
                        chosen = uri
                        filename.text = name
                        ext = suffix
                    }
                }
            }
        }
        form.gap(16)
        val title = form.field("Title", "e.g. Physics")
        title.filters = arrayOf(InputFilter.LengthFilter(200))
        form.gap(14)
        val code = form.field("Subject code", "e.g. CS201")
        code.filters = arrayOf(InputFilter.LengthFilter(20))
        form.gap(14)
        val dept = form.choice("Department", departments.map { it.value("name") })
        form.gap(14)
        val sem = form.choice("Semester", (1..8).map { "Semester $it" })
        form.gap(14)
        val years = (Calendar.getInstance().get(Calendar.YEAR) downTo 1990).map { it.toString() }
        val year = form.choice("Year", years)
        form.gap(14)
        val exam = form.choice("Exam", exams)
        form.gap(14)
        val professor = form.field("Professor (optional)")
        form.gap(16)
        val consent = form.attach(CheckBox(this).apply {
            text = "I have permission to share this paper"
            textSize = 15f
            minimumHeight = dp(48)
            setTextColor(ink)
        })
        form.gap(14)
        lateinit var submit: Button
        submit = form.action("Submit paper", R.drawable.ic_upload) {
            val uri = chosen
            if (uri == null) notifyUser("Choose a file first.")
            else if (title.text.isBlank() || code.text.isBlank()) notifyUser("Enter a title and subject code.")
            else if (!consent.isChecked) notifyUser("Confirm permission to share the paper.")
            else {
                val data = mapOf("title" to title.text.toString().trim(), "subject_code" to code.text.toString().trim(),
                    "semester" to (sem.index + 1).toString(), "department_id" to departments[dept.index].value("id"),
                    "exam_type" to exams[exam.index], "year" to years[year.index], "professor" to professor.text.toString())
                val suffix = ext
                task(form, submit, {
                    requireNotNull(contentResolver.openInputStream(uri)).use { api.upload(data, suffix, it) }
                }) {
                    notifyUser("Upload complete • " + it.getJSONObject("paper").value("status"))
                    choose(Tab.Library)
                    show { collection("My uploads", "uploads") }
                }
            }
        }
    }
}

fun MainActivity.pickDestination(p: JSONObject) {
    val ext = p.value("file_type").lowercase()
    val code = p.value("subject_code").replace(Regex("[^A-Za-z0-9_-]"), "_")
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType(fileTypes[ext] ?: "application/octet-stream")
        .putExtra(Intent.EXTRA_TITLE, "${code}_${p.value("year")}.$ext")
    download = p
    startActivityForResult(intent, 2)
}

fun MainActivity.saveDocument(p: JSONObject, destination: Uri) {
    task(body, job = {
        requireNotNull(contentResolver.openOutputStream(destination, "wt")).use {
            api.paperFile(p.getInt("id"), false, it)
        }
    }) { notifyUser("File saved") }
}

private fun bitmap(file: File, pdf: Boolean, page: Int): Pair<Bitmap, Int> {
    if (!pdf) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        options.inJustDecodeBounds = false
        while (max(options.outWidth, options.outHeight) / options.inSampleSize > 3000) options.inSampleSize *= 2
        return requireNotNull(BitmapFactory.decodeFile(file.path, options)) to 1
    }
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
            val count = renderer.pageCount
            renderer.openPage(page.coerceIn(0, count - 1)).use { sheet ->
                val scale = 2200f / max(sheet.width, sheet.height)
                val image = Bitmap.createBitmap(max(1, (sheet.width * scale).toInt()),
                    max(1, (sheet.height * scale).toInt()), Bitmap.Config.ARGB_8888)
                image.eraseColor(WHITE)
                sheet.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return image to count
            }
        }
    }
}

fun MainActivity.reader(p: JSONObject) {
    screen("Reader")
    val id = p.getInt("id")
    val ext = p.value("file_type")
    val key = "last-$userId-$id"
    val preferences = getSharedPreferences("reading", android.content.Context.MODE_PRIVATE)
    val file = File.createTempFile("paper", ".tmp", cacheDir)
    viewerTemp = file
    body.label(p.value("title"), 19, navy, true)
    body.gap(12)
    val controls = body.stack()
    val content = body.stack()
    fun render(page: Int) {
        controls.removeAllViews()
        content.removeAllViews()
        task(content, job = { bitmap(file, ext == "pdf", page) }) { (image, count) ->
            val current = page.coerceIn(0, count - 1)
            preferences.edit().putInt(key, current).apply()
            if (count > 1) {
                controls.row().apply {
                    if (current > 0) tool(R.drawable.ic_arrow_left, "Previous page") { render(current - 1) }
                    label("Page ${current + 1} of $count", 15, ink, true, 1f).gravity = Gravity.CENTER
                    if (current + 1 < count) tool(R.drawable.ic_arrow_right, "Next page") { render(current + 1) }
                }
                controls.gap(8)
            }
            val pane = content.attach(HorizontalScrollView(this))
            val picture = ImageView(this).apply {
                setImageBitmap(image)
                adjustViewBounds = true
                contentDescription = "${p.value("title")}, page ${current + 1}"
            }
            pane.addView(picture)
            var zoom = 1
            fun size() {
                val width = pane.width * zoom
                if (width > 0) picture.layoutParams = FrameLayout.LayoutParams(width,
                    max(1, (width.toFloat() * image.height / image.width).toInt()))
            }
            pane.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
                if (r - l != oldR - oldL) size()
            }
            controls.row().apply {
                val percent = label("100%", 15, muted, true, 1f)
                fun change(value: Int) {
                    zoom = value.coerceIn(1, 4)
                    percent.text = "${zoom * 100}%"
                    size()
                }
                tool(R.drawable.ic_minus, "Zoom out", WHITE) { change(zoom - 1) }
                gap(8)
                tool(R.drawable.ic_plus, "Zoom in", WHITE) { change(zoom + 1) }
            }
            controls.gap(10)
            if (current + 1 < count) {
                content.gap(12)
                content.action("Next page", R.drawable.ic_arrow_right) { render(current + 1) }
            }
        }
    }
    task(content, job = {
        // Opening the existing descriptor avoids recreating a file after Back removed it.
        java.nio.file.Files.newOutputStream(file.toPath(), java.nio.file.StandardOpenOption.WRITE)
            .use { api.paperFile(id, true, it) }
        if (ext == "txt") file.bufferedReader().use { reader ->
            val chars = CharArray(50000)
            var n = 0
            while (n < chars.size) {
                val read = reader.read(chars, n, chars.size - n)
                if (read < 0) break
                n += read
            }
            String(chars, 0, n) + if (reader.read() < 0) "" else "\n\nDownload the file to read the rest."
        } else null
    }) { text ->
        if (text != null) content.panel().label(text).setTextIsSelectable(true)
        else render(preferences.getInt(key, 0))
    }
}
