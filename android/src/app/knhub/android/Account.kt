package app.knhub.android

import android.text.InputType.*
import android.widget.Button
import android.widget.LinearLayout
import org.json.JSONObject

private fun LinearLayout.emailField() = field("Email", "Email address", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
private fun LinearLayout.passwordField(title: String = "Password") =
    field(title, "", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD)

private fun MainActivity.submit(form: LinearLayout, title: String, route: String,
                                fields: () -> JSONObject, done: (JSONObject) -> Unit) {
    form.gap(18)
    lateinit var button: Button
    button = form.action(title, R.drawable.ic_arrow_right) {
        val data = fields()
        if (data.keys().asSequence().any { data.value(it).isBlank() }) notifyUser("Complete all the fields.")
        else task(form, button, { api.post("/auth/$route", data) }, done)
    }
}

fun MainActivity.login() {
    screen("Knowledge Hub")
    val form = body.panel()
    form.label("Welcome back", 25, navy, true)
    form.gap(6)
    form.label("Sign in with your website account to read, save and upload papers.", 15, muted)
    form.gap(22)
    val email = form.emailField()
    form.gap(14)
    val pass = form.passwordField()
    submit(form, "Sign in", "login", {
        JSONObject().put("email", email.text.toString().trim()).put("password", pass.text.toString())
    }) { authenticated(it) }
    form.gap(10)
    form.action("Forgot password?", primary = false) { show { recover() } }
    body.gap(12)
    body.action("Create account", R.drawable.ic_user_round, false) { show { register() } }
}

private fun MainActivity.register() {
    screen("Create account")
    withDepartments {
        val form = body.panel()
        val name = form.field("Full name")
        form.gap(14)
        val email = form.emailField()
        form.gap(14)
        val phone = form.field("Phone number", input = TYPE_CLASS_PHONE)
        form.gap(14)
        val dept = form.choice("Department", departments.map { it.value("name") })
        form.gap(14)
        val semester = form.choice("Semester", (1..8).map { "Semester $it" })
        form.gap(14)
        val password = form.passwordField()
        var address = ""
        submit(form, "Send verification code", "register", {
            address = email.text.toString().trim()
            JSONObject().put("name", name.text.toString()).put("email", address)
                .put("phone_number", phone.text.toString()).put("password", password.text.toString())
                .put("department_id", departments[dept.index].getInt("id")).put("semester", semester.index + 1)
        }) {
            if (!it.optBoolean("verification_email_sent")) notifyUser("Email delivery failed. Please request a new code.")
            verify(address, false)
        }
    }
}

private fun MainActivity.recover() {
    screen("Reset password")
    val form = body.panel()
    val email = form.emailField()
    var address = ""
    submit(form, "Send reset code", "forgot-password", {
        address = email.text.toString().trim()
        JSONObject().put("email", address)
    }) { verify(address, true) }
}

private fun MainActivity.verify(address: String, reset: Boolean) {
    screen("Verify email")
    val form = body.panel()
    form.label("Enter the code sent to $address", 16, navy)
    form.gap(12)
    val code = form.field("Verification code", input = TYPE_CLASS_NUMBER)
    submit(form, "Verify code", if (reset) "verify-reset-otp" else "verify-email", {
        JSONObject().put("email", address).put("code", code.text.toString())
    }) { result ->
        if (reset) {
            screen("New password")
            val change = body.panel()
            val password = change.passwordField("New password")
            submit(change, "Update password", "reset-password", {
                JSONObject().put("email", address).put("new_password", password.text.toString())
                    .put("reset_token", result.getString("reset_token"))
            }) { notifyUser("Password updated"); back() }
        } else {
            authenticated(result, newAccount = true)
        }
    }
    form.gap(12)
    lateinit var resend: Button
    resend = form.action("Resend code", primary = false) {
        val path = if (reset) "forgot-password" else "resend-otp"
        task(form, resend, { api.post("/auth/$path", JSONObject().put("email", address)) }) {
            notifyUser(it.value("message"))
        }
    }
}

fun MainActivity.profile() {
    screen("Profile", true)
    val card = body.stack()
    task(card, job = { api.get("/auth/me").getJSONObject("user") }) { user ->
        card.panel(navy).apply {
            label(user.value("name"), 24, WHITE, true)
            gap(6)
            label(user.value("email"), 15, WHITE)
            gap(12)
            label("Rank #${user.value("rank")}    •    ${user.optInt("total_uploads")} uploads", 15, WHITE, true)
        }
        if (user.value("role").contains("admin")) {
            card.gap(12)
            card.action("Admin dashboard on web", R.drawable.ic_arrow_up_right, false) { openWeb("/sector-delta") }
        }
    }
    body.gap(14)
    body.action("Notifications", R.drawable.ic_bell, false) { show { notifications() } }
    body.gap(10)
    body.action("Leaderboard", R.drawable.ic_trophy, false) { show { leaderboard(false) } }
    body.gap(10)
    body.action("Account settings on web", R.drawable.ic_arrow_up_right, false) { openWeb("/profile") }
    body.gap(20)
    body.action("Sign out", R.drawable.ic_log_out, false) { logout() }
}

fun MainActivity.notifications() {
    screen("Notifications")
    task(body, job = { api.get("/notifications") }) { data ->
        val count = data.optInt("unread_count")
        if (count > 0) {
            lateinit var read: Button
            read = body.action("Mark all as read ($count)", R.drawable.ic_check) {
                task(body, read, { api.post("/notifications/read-all") }) { refresh() }
            }
        }
        val messages = data.rows("notifications")
        if (messages.isEmpty()) body.panel().label("You're all caught up.", 18, navy, true)
        for (n in messages) {
            body.gap(12)
            body.panel(if (n.optBoolean("is_read")) WHITE else pale).apply {
                label(n.value("title"), 17, navy, true)
                gap(6)
                label(n.value("message"))
                gap(6)
                label(n.value("created_at").take(10), 13, muted)
            }
        }
    }
}

private fun MainActivity.leaderboard(byDept: Boolean) {
    screen("Leaderboard")
    val key = if (byDept) "departments" else "scholars"
    body.action(if (byDept) "Show students" else "Show departments", R.drawable.ic_trophy, false) {
        leaderboard(!byDept)
    }
    body.caption(if (byDept) "Departments" else "Top contributors")
    task(body, job = { api.get("/leaderboard/$key").rows(key) }) { entries ->
        if (entries.isEmpty()) body.label("No entries yet.")
        for (entry in entries) {
            body.gap(10)
            body.panel().apply {
                label("#${entry.value("rank")}   " + entry.getJSONObject(if (byDept) "department" else "user").value("name"),
                    17, ink, true)
                gap(6)
                label(entry.value(if (byDept) "total_points" else "points") + " points", 15, teal, true)
            }
        }
    }
}
