package com.gitsender.app

import android.app.Activity
import android.os.Bundle
import android.net.Uri
import android.content.Intent
import android.provider.DocumentsContract
import android.database.Cursor
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import android.view.Gravity
import android.widget.*
import android.graphics.Typeface
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private var token = ""
    private var owner = ""
    private var repo = ""
    private var branch = "main"
    private var currentPath = ""
    private var localTree: Uri? = null
    private var localLabel = "No local folder selected"
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var ownerBox: EditText
    private lateinit var repoBox: EditText
    private lateinit var branchBox: EditText
    private lateinit var tokenBox: EditText
    private lateinit var pathBox: EditText
    private lateinit var content: LinearLayout
    private lateinit var browser: WebView
    private var activeTab = "github"

    companion object {
        private const val PICK_FILE = 10
        private const val PICK_TREE = 11
        private const val SAVE_FILE = 12
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xff111827.toInt()
        window.navigationBarColor = 0xff111827.toInt()
        buildUi()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(6))
            setBackgroundColor(0xff111827.toInt())
        }
        val title = TextView(this).apply {
            text = "GIT SENDER"
            textSize = 22f
            setTextColor(0xffffc43d.toInt())
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(10))
        }
        root.addView(title)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("GitHub", "Local", "Browser").forEach { label ->
            tabs.addView(btn(label) { showTab(label.lowercase()) }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(2),0,dp(2),dp(5)) })
        }
        root.addView(tabs)
        status = TextView(this).apply {
            text = "Ready"
            setTextColor(0xffffd66b.toInt())
            textSize = 12f
            setPadding(dp(4), dp(5), dp(4), dp(5))
        }
        root.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        browser = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            loadUrl("https://github.com")
        }
        showTab("github")
    }

    private fun showTab(tab: String) {
        activeTab = tab
        content.removeAllViews()
        when(tab) {
            "github" -> githubUi()
            "local" -> localUi()
            else -> browserUi()
        }
    }

    private fun githubUi() {
        ownerBox = edit("Owner / Username")
        repoBox = edit("Repository")
        branchBox = edit("Branch (main)")
        tokenBox = edit("GitHub token (fine-grained PAT)").apply {
            inputType = 0x00000081
            setText(token)
        }
        listOf(ownerBox, repoBox, branchBox, tokenBox).forEach { content.addView(it, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(0,dp(2),0,dp(2)) }) }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Connect / Root") { syncFields(); currentPath = ""; loadRepo() }, LinearLayout.LayoutParams(0,dp(46),1f).apply { setMargins(0,dp(3),dp(3),dp(3)) })
        row.addView(btn("Refresh") { syncFields(); loadRepo() }, LinearLayout.LayoutParams(0,dp(46),1f).apply { setMargins(dp(3),dp(3),0,dp(3)) })
        content.addView(row)
        pathBox = edit("Repository path (blank = root)")
        pathBox.setText(currentPath)
        content.addView(pathBox, LinearLayout.LayoutParams(-1,dp(46)))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(btn("Upload file") { syncFields(); pickFile() }, LinearLayout.LayoutParams(0,dp(44),1f).apply { setMargins(0,dp(3),dp(2),dp(3)) })
        actions.addView(btn("Upload folder") { syncFields(); pickTree() }, LinearLayout.LayoutParams(0,dp(44),1f).apply { setMargins(dp(2),dp(3),0,dp(3)) })
        content.addView(actions)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        content.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        renderList = { entries ->
            list.removeAllViews()
            if (currentPath.isNotBlank()) list.addView(btn("⬆ .. (Parent folder)") {
                currentPath = currentPath.substringBeforeLast('/', "")
                pathBox.setText(currentPath); loadRepo()
            }, LinearLayout.LayoutParams(-1,dp(44)))
            entries.forEach { item ->
                val name = item.optString("name")
                val type = item.optString("type")
                val path = item.optString("path")
                val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val open = btn((if(type=="dir") "📁 " else "📄 ") + name) {
                    if(type=="dir") { currentPath = path; pathBox.setText(path); loadRepo() }
                    else downloadItem(item)
                }
                line.addView(open, LinearLayout.LayoutParams(0,dp(48),1f))
                if(type=="file") line.addView(btn("Save") { downloadItem(item) }, LinearLayout.LayoutParams(dp(72),dp(48)))
                list.addView(line)
            }
            if(entries.isEmpty()) list.addView(label("No items, or repository not loaded"))
        }
        loadRepo()
    }

    private var renderList: ((JSONArray)->Unit)? = null

    private fun localUi() {
        content.addView(label("Local storage • Android SAF"))
        content.addView(label(localLabel))
        content.addView(btn("Choose local folder") { pickTree() }, LinearLayout.LayoutParams(-1,dp(48)))
        content.addView(btn("Go to GitHub transfer") { showTab("github") }, LinearLayout.LayoutParams(-1,dp(48)))
        content.addView(label("Choose a local folder here to inspect its location. To upload a file or a complete folder, open the GitHub tab, enter the repository details, then use Upload file or Upload folder."))
    }

    private fun browserUi() {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val address = edit("https://github.com")
        address.setText("https://github.com")
        bar.addView(address, LinearLayout.LayoutParams(0,dp(48),1f))
        bar.addView(btn("Go") {
            var u = address.text.toString().trim()
            if(!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
            browser.loadUrl(u)
        }, LinearLayout.LayoutParams(dp(70),dp(48)))
        content.addView(bar)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nav.addView(btn("Back") { if(browser.canGoBack()) browser.goBack() }, LinearLayout.LayoutParams(0,dp(42),1f))
        nav.addView(btn("Forward") { if(browser.canGoForward()) browser.goForward() }, LinearLayout.LayoutParams(0,dp(42),1f))
        nav.addView(btn("Home") { browser.loadUrl("https://github.com") }, LinearLayout.LayoutParams(0,dp(42),1f))
        content.addView(nav)
        (browser.parent as? android.view.ViewGroup)?.removeView(browser)
        content.addView(browser, LinearLayout.LayoutParams(-1,0,1f))
    }

    private fun syncFields() {
        owner = ownerBox.text.toString().trim()
        repo = repoBox.text.toString().trim()
        branch = branchBox.text.toString().trim().ifBlank { "main" }
        token = tokenBox.text.toString().trim()
        currentPath = if(::pathBox.isInitialized) pathBox.text.toString().trim().trim('/') else currentPath
    }

    private fun loadRepo() {
        if(owner.isBlank() || repo.isBlank()) { status.text = "Enter GitHub owner and repository"; return }
        status.text = "Loading repository…"
        io.execute {
            try {
                val url = apiUrl("contents/${encodePath(currentPath)}?ref=${enc(branch)}")
                val response = request("GET", url)
                val arr = JSONArray(response)
                runOnUiThread { renderList?.invoke(arr); status.text = "${arr.length()} item(s) • $owner/$repo • $branch" }
            } catch(e: Exception) {
                runOnUiThread { status.text = "GitHub error: ${e.message}" }
            }
        }
    }

    private fun downloadItem(item: JSONObject) {
        val downloadUrl = item.optString("download_url")
        val name = item.optString("name", "download.bin")
        if(downloadUrl.isBlank() || downloadUrl=="null") { status.text = "Cannot download this item"; return }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        pendingDownloadUrl = downloadUrl
        startActivityForResult(intent, SAVE_FILE)
    }
    private var pendingDownloadUrl = ""

    private fun pickFile() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type="*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, PICK_FILE)
    }
    private fun pickFileForInfo() = pickFile()
    private fun pickTree() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }, PICK_TREE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when(requestCode) {
            PICK_FILE -> { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); uploadOne(uri) }
            PICK_TREE -> {
                localTree = uri
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                localLabel = uri.toString()
                if(activeTab=="local") showTab("local")
                else uploadFolder(uri)
            }
            SAVE_FILE -> saveDownload(uri)
        }
    }

    private fun uploadOne(uri: Uri) {
        if(owner.isBlank() || repo.isBlank()) { status.text = "Set repository details first"; return }
        val name = queryName(uri) ?: "upload.bin"
        status.text = "Uploading $name…"
        io.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if(bytes.size > 100*1024*1024) throw Exception("Contents API limit: file is over 100 MB")
                putContent("$currentPath/$name".trim('/'), bytes, "Upload $name")
                runOnUiThread { status.text = "Uploaded: $name"; loadRepo() }
            } catch(e: Exception) { runOnUiThread { status.text = "Upload failed: ${e.message}" } }
        }
    }

    private fun uploadFolder(tree: Uri) {
        if(owner.isBlank() || repo.isBlank()) { status.text = "Set repository details first"; return }
        status.text = "Scanning folder…"
        io.execute {
            try {
                val rootId = DocumentsContract.getTreeDocumentId(tree)
                val rootDoc = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
                val files = mutableListOf<Pair<Uri,String>>()
                scanTree(tree, rootDoc, "", files)
                var done = 0
                files.forEach { (u, rel) ->
                    val bytes = contentResolver.openInputStream(u)!!.use { it.readBytes() }
                    if(bytes.size > 100*1024*1024) throw Exception("$rel exceeds 100 MB")
                    putContent("$currentPath/$rel".trim('/'), bytes, "Upload $rel")
                    done++
                    runOnUiThread { status.text = "Uploading folder: $done/${files.size}" }
                }
                runOnUiThread { status.text = "Folder upload complete: $done file(s)"; loadRepo() }
            } catch(e: Exception) { runOnUiThread { status.text = "Folder upload failed: ${e.message}" } }
        }
    }

    private fun scanTree(tree: Uri, folder: Uri, prefix: String, out: MutableList<Pair<Uri,String>>) {
        val id = DocumentsContract.getDocumentId(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null,null,null)?.use { c ->
            while(c.moveToNext()) {
                val docId = c.getString(0)
                val name = c.getString(1) ?: "item"
                val mime = c.getString(2)
                val child = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                val rel = if(prefix.isBlank()) name else "$prefix/$name"
                if(mime == DocumentsContract.Document.MIME_TYPE_DIR) scanTree(tree, child, rel, out)
                else out.add(child to rel)
            }
        }
    }

    private fun putContent(path: String, bytes: ByteArray, message: String) {
        val existingSha = try {
            val obj = JSONObject(request("GET", apiUrl("contents/${encodePath(path)}?ref=${enc(branch)}")))
            obj.optString("sha")
        } catch(_: Exception) { "" }
        val body = JSONObject().apply {
            put("message", message)
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("branch", branch)
            if(existingSha.isNotBlank()) put("sha", existingSha)
        }
        request("PUT", apiUrl("contents/${encodePath(path)}"), body.toString())
    }

    private fun saveDownload(target: Uri) {
        val u = pendingDownloadUrl
        status.text = "Downloading…"
        io.execute {
            try {
                val conn = URL(u).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000; conn.readTimeout = 30000
                conn.inputStream.use { input ->
                    contentResolver.openOutputStream(target)!!.use { output -> input.copyTo(output) }
                }
                conn.disconnect()
                runOnUiThread { status.text = "Download complete" }
            } catch(e: Exception) { runOnUiThread { status.text = "Download failed: ${e.message}" } }
        }
    }

    private fun request(method: String, url: String, body: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000; c.readTimeout = 30000
        c.setRequestProperty("Accept","application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version","2022-11-28")
        if(token.isNotBlank()) c.setRequestProperty("Authorization","Bearer $token")
        if(body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type","application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = c.responseCode
        val stream = if(code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        if(code !in 200..299) {
            val message = try { JSONObject(text).optString("message", text) } catch(_: Exception) { text }
            throw Exception("HTTP $code: $message")
        }
        return text
    }

    private fun apiUrl(path: String) = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/$path"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun encodePath(s: String) = s.split('/').filter { it.isNotBlank() }.joinToString("/") { enc(it) }
    private fun queryName(uri: Uri): String? {
        var name: String? = null
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) name = it.getString(0)
        }
        return name
    }
    private fun edit(hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 14f; setSingleLine(true)
        setTextColor(0xff111827.toInt()); setHintTextColor(0xff64748b.toInt())
        setPadding(dp(10),0,dp(10),0); setBackgroundColor(0xfff1f5f9.toInt())
    }
    private fun label(s: String) = TextView(this).apply {
        text=s; textSize=13f; setTextColor(0xffe5e7eb.toInt()); setPadding(dp(5),dp(8),dp(5),dp(8))
    }
    private fun btn(s: String, action: ()->Unit) = Button(this).apply {
        text=s; textSize=12f; isAllCaps=false
        setOnClickListener { action() }
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
        browser.destroy()
    }
}
