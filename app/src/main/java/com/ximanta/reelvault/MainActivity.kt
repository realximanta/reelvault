package com.ximanta.reelvault

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.ximanta.reelvault.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val browserUA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private var videoUrl: String? = null
    private var mediaTitle: String = "reelvault"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.pasteButton.setOnClickListener { pasteFromClipboard() }
        binding.fetchButton.setOnClickListener { fetchFromInput() }
        binding.downloadButton.setOnClickListener { videoUrl?.let { download(it) } }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val shared = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!shared.isNullOrBlank()) {
            val cleaned = extractUrl(shared)
            binding.urlInput.setText(cleaned)
            fetch(cleaned)
        }
    }

    private fun extractUrl(raw: String): String {
        val matcher = Pattern.compile("https?://[^\\s]+").matcher(raw)
        return if (matcher.find()) matcher.group() else raw.trim()
    }

    private fun pasteFromClipboard() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = cm.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val text = clip.getItemAt(0).text?.toString().orEmpty()
            if (text.isNotBlank()) {
                binding.urlInput.setText(extractUrl(text))
                fetchFromInput()
            } else Toast.makeText(this, "clipboard empty", Toast.LENGTH_SHORT).show()
        } else Toast.makeText(this, "clipboard empty", Toast.LENGTH_SHORT).show()
    }

    private fun fetchFromInput() {
        val url = binding.urlInput.text?.toString()?.trim().orEmpty()
        if (url.isBlank()) {
            Toast.makeText(this, "paste a link first", Toast.LENGTH_SHORT).show()
            return
        }
        fetch(url)
    }

    private fun fetch(url: String) {
        videoUrl = null
        binding.downloadButton.isEnabled = false
        binding.progressBar.visibility = android.view.View.VISIBLE
        binding.statusText.text = "resolving media…"

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { resolveVideo(url) }
            binding.progressBar.visibility = android.view.View.GONE
            if (result == null) {
                binding.statusText.text = "could not resolve this link — private or unsupported"
                return@launch
            }
            videoUrl = result.first
            mediaTitle = result.second
            binding.statusText.text = "ready to download"
            binding.downloadButton.isEnabled = true
            Glide.with(this@MainActivity).load(result.third).into(binding.thumbnail)
        }
    }

    private fun resolveVideo(rawUrl: String): Triple<String, String, String>? {
        return try {
            val req = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", browserUA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return null

                val videoPattern = Pattern.compile("\"video_url\":\"([^\"]+)\"")
                val thumbPattern = Pattern.compile("\"display_url\":\"([^\"]+)\"")
                val ogVideo = Pattern.compile("<meta property=\"og:video\" content=\"([^\"]+)\"")
                val ogImage = Pattern.compile("<meta property=\"og:image\" content=\"([^\"]+)\"")

                val video = sequenceOf(videoPattern, ogVideo)
                    .mapNotNull { p -> p.matcher(body).takeIf { it.find() }?.group(1) }
                    .firstOrNull() ?: return null

                val thumb = sequenceOf(thumbPattern, ogImage)
                    .mapNotNull { p -> p.matcher(body).takeIf { it.find() }?.group(1) }
                    .firstOrNull().orEmpty()

                val decoded = video
                    .replace("\\u0026", "&")
                    .replace("\\/", "/")

                val title = "reelvault_" + System.currentTimeMillis()
                Triple(decoded, title, thumb)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun download(url: String) {
        binding.progressBar.visibility = android.view.View.VISIBLE
        binding.statusText.text = "downloading…"
        binding.downloadButton.isEnabled = false

        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { saveToGallery(url) }
            binding.progressBar.visibility = android.view.View.GONE
            binding.downloadButton.isEnabled = true
            binding.statusText.text = if (ok) "saved to gallery" else "download failed"
            Toast.makeText(
                this@MainActivity,
                if (ok) "saved to gallery" else "download failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun saveToGallery(url: String): Boolean {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", browserUA).build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body ?: return false
                val fileName = "$mediaTitle.mp4"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_MOVIES + "/ReelVault")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
                    ) ?: return false
                    contentResolver.openOutputStream(uri)?.use { out ->
                        body.byteStream().copyTo(out)
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_MOVIES), "ReelVault"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out -> body.byteStream().copyTo(out) }
                    @Suppress("DEPRECATION")
                    android.media.MediaScannerConnection.scanFile(
                        this, arrayOf(file.absolutePath), arrayOf("video/mp4"), null
                    )
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
