package app.knhub.android

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

enum class Tab(val title: String, val icon: Int) {
    Browse("Browse", R.drawable.ic_book_open),
    Library("Library", R.drawable.ic_library),
    Upload("Upload", R.drawable.ic_upload),
    Profile("Profile", R.drawable.ic_user_round)
}

class MainActivity : Activity() {
    val api = Api()
    private val session by lazy { Session(this) }
    private val pool = Executors.newFixedThreadPool(3)
    private val screens = ArrayDeque<() -> Unit>()
    private var tab = Tab.Browse
    private var epoch = 0
    private lateinit var root: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var nav: LinearLayout
    lateinit var body: LinearLayout
    var filters = Filters()
    var page = 1
    var bookmarks: Set<Int>? = null
    var departments = emptyList<JSONObject>()
    var userId = 0
    var selectedFile: ((Uri) -> Unit)? = null
    var download: JSONObject? = null
    var viewerTemp: File? = null
    var resumeScroll = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        root = column().apply { setBackgroundColor(paper) }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener { v, w ->
                val i = w.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(i.left, i.top, i.right, i.bottom)
                WindowInsets.CONSUMED
            }
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::back)
        }
        api.token = session.read()
        userId = getSharedPreferences("account", MODE_PRIVATE).getInt("id", 0)
        choose(Tab.Browse)
    }

    fun choose(target: Tab) {
        resumeScroll = 0
        tab = target
        screens.clear()
        show {
            when (target) {
                Tab.Browse -> browse()
                Tab.Library -> requireLogin { library() }
                Tab.Upload -> requireLogin { upload() }
                Tab.Profile -> requireLogin { profile() }
            }
        }
    }

    fun show(screen: () -> Unit) {
        screens.addLast(screen)
        screen()
    }

    fun refresh() = screens.last().invoke()
    fun back() {
        if (screens.size > 1) {
            screens.removeLast()
            refresh()
        } else if (tab != Tab.Browse) choose(Tab.Browse) else finish()
    }
    @Deprecated("Android 9–12 compatibility")
    override fun onBackPressed() = back()

    fun notifyUser(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    fun authenticated(result: JSONObject, newAccount: Boolean = false) {
        api.token = result.getString("token")
        userId = result.getJSONObject("user").getInt("id")
        runCatching {
            session.save(api.token)
            getSharedPreferences("account", MODE_PRIVATE).edit().putInt("id", userId).apply()
        }.onFailure { notifyUser("Sign in again when you reopen the app.") }
        bookmarks = null
        if (newAccount) choose(Tab.Profile)
        else if (screens.size > 1) back() else refresh()
    }

    fun logout() {
        api.token = ""
        bookmarks = null
        userId = 0
        session.clear()
        resumeScroll = 0
        choose(Tab.Browse)
    }

    fun requireLogin(next: () -> Unit) {
        if (api.token.isBlank()) login() else next()
    }

    fun openWeb(path: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE + path))) }
            .onFailure { notifyUser("No browser available.") }
    }

    fun screen(title: String, rootPage: Boolean = false) {
        epoch++
        viewerTemp?.delete()
        viewerTemp = null
        currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
        root.removeAllViews()
        scroll = ScrollView(this).apply { isFillViewport = true }
        root.attach(scroll, FULL, 0, 1f)
        body = column()
        scroll.addView(body, FrameLayout.LayoutParams(FULL, WRAP))
        scroll.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) {
                val margin = maxOf(dp(16), (r - l - dp(720)) / 2)
                body.setPadding(margin, dp(12), margin, dp(28))
            }
        }
        body.setPadding(dp(16), dp(12), dp(16), dp(28))
        val header = body.row()
        if (!rootPage && (screens.size > 1 || tab != Tab.Browse)) {
            header.tool(R.drawable.ic_arrow_left, "Back", WHITE, navy, ::back)
        } else {
            header.icon(R.drawable.launcher, navy, 40).clearColorFilter()
        }
        header.gap(10)
        header.label(title, 20, navy, true, 1f)
        if (rootPage) {
            header.gap(6)
            header.tool(R.drawable.ic_bell, "Notifications", WHITE, navy) {
                show { requireLogin { notifications() } }
            }
        }
        body.gap(18)
        renderNav()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::nav.isInitialized) {
            root.removeView(nav)
            renderNav()
        }
    }

    private fun renderNav() {
        nav = root.row().apply { setBackgroundColor(WHITE); pad(6, 6); isBaselineAligned = false }
        val narrow = resources.configuration.run { screenWidthDp / fontScale < 302 || screenHeightDp < 390 }
        for (item in Tab.entries) {
            val selected = item == tab
            val color = if (selected) blue else muted
            nav.stack(1f).apply {
                gravity = Gravity.CENTER
                minimumHeight = dp(52)
                pad(2, 6)
                if (selected) background = round(pale, 16)
                icon(item.icon, color, 22)
                if (!narrow) {
                    gap(3)
                    label(item.title, 13, color, true).gravity = Gravity.CENTER
                }
                contentDescription = item.title
                tooltipText = item.title
                isSelected = selected
                tap { choose(item) }
            }
        }
    }

    fun rememberScroll() { resumeScroll = scroll.scrollY }
    fun restoreScroll() {
        val view = scroll
        val y = resumeScroll
        resumeScroll = 0
        view.post { view.scrollTo(0, y) }
    }

    fun <T> task(target: LinearLayout, disable: View? = null, job: () -> T, done: (T) -> Unit) {
        val generation = epoch
        val progress = ProgressBar(this)
        progress.contentDescription = "Loading"
        target.attach(progress, FULL, dp(42))
        disable?.isEnabled = false
        pool.execute {
            val result = runCatching(job)
            runOnUiThread {
                if (generation != epoch || isDestroyed || isFinishing) return@runOnUiThread
                target.removeView(progress)
                disable?.isEnabled = true
                result.onSuccess {
                    try { done(it) } catch (_: org.json.JSONException) {
                        notifyUser("The API response was incomplete. Refresh and try again.")
                    }
                }.onFailure { error ->
                    if (error is ApiError && error.status == 401 && api.token.isNotEmpty()) {
                        logout()
                        notifyUser("Session expired. Please sign in again.")
                        return@runOnUiThread
                    }
                    val reason = when (error) {
                        is ApiError -> error.message.orEmpty()
                        is java.net.UnknownHostException, is java.net.ConnectException,
                        is java.net.SocketTimeoutException -> "Can’t reach Knowledge Hub. Check your connection."
                        else -> "Couldn’t complete this request. Please try again."
                    }
                    if (disable == null) {
                        target.panel(peach).apply {
                            label(reason, 15, coral)
                            gap(10)
                            action("Reload", R.drawable.ic_refresh_cw, false, ::refresh)
                        }
                    } else notifyUser(reason)
                }
            }
        }
    }

    fun withDepartments(next: () -> Unit) {
        if (departments.isNotEmpty()) next()
        else task(body, job = { api.get("/papers/departments").rows("departments") }) {
            if (it.isEmpty()) body.label("No departments are available yet.")
            else { departments = it; next() }
        }
    }

    @Deprecated("Platform document picker")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val uri = data?.data?.takeIf { result == RESULT_OK && it.scheme == "content" }
        if (code == 1) {
            if (uri != null) selectedFile?.invoke(uri)
            selectedFile = null
        } else if (code == 2) {
            val item = download
            download = null
            if (uri != null && item != null) saveDocument(item, uri)
        }
    }

    override fun onDestroy() {
        epoch++
        pool.shutdownNow()
        viewerTemp?.delete()
        super.onDestroy()
    }
}
