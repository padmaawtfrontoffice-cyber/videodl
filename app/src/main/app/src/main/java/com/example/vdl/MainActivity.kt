package com.example.vdl

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var apiInput: EditText
    private lateinit var linkInput: EditText
    private lateinit var status: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        apiInput = EditText(this).apply {
            hint = "Server URL (https://...)"
            setText(getPreferences(MODE_PRIVATE).getString("api", ""))
        }
        linkInput = EditText(this).apply { hint = "Video link paste koro" }
        val btn = Button(this).apply {
            text = "Download"
            setOnClickListener { start(linkInput.text.toString().trim()) }
        }
        status = TextView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(apiInput)
        root.addView(linkInput)
        root.addView(btn)
        root.addView(status)
        root.addView(list)
        setContentView(ScrollView(this).apply { addView(root) })
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val link = Regex("https?://\\S+").find(text)?.value ?: return
        linkInput.setText(link)
        start(link)
    }

    private fun start(link: String) {
        val api = apiInput.text.toString().trim()
        if (link.isEmpty() || api.isEmpty()) {
            status.text = "Server URL ar link dui-ta-i dao"
            return
        }
        getPreferences(MODE_PRIVATE).edit().putString("api", api).apply()
        status.text = "Link check hocche..."
        list.removeAllViews()
        thread {
            try {
                val c = URL(api).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.setRequestProperty("Accept", "application/json")
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.outputStream.use {
                    it.write(JSONObject().put("url", link).toString().toByteArray())
                }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val json = JSONObject(stream.bufferedReader().readText())
                runOnUiThread { showResult(json) }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error: ${e.message}" }
            }
        }
    }

    private fun showResult(j: JSONObject) {
        when (j.optString("status")) {
            "tunnel", "redirect" ->
                download(j.getString("url"), j.optString("filename", "video_${System.currentTimeMillis()}.mp4"))
            "picker" -> {
                status.text = "Ekta select koro:"
                val arr = j.getJSONArray("picker")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val type = o.optString("type", "video")
                    val ext = if (type == "photo") "jpg" else "mp4"
                    list.addView(Button(this).apply {
                        text = "$type ${i + 1}"
                        setOnClickListener {
                            download(o.getString("url"), "file_${System.currentTimeMillis()}.$ext")
                        }
                    })
                }
            }
            else -> status.text = "Hoyni: " + (j.optJSONObject("error")?.optString("code") ?: j.toString())
        }
    }

    private fun download(url: String, name: String) {
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        status.text = "Download shuru hoyeche: $name (Downloads folder-e jabe)"
    }
}
