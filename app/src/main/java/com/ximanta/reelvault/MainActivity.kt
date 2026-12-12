package com.ximanta.reelvault

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ximanta.reelvault.databinding.ActivityGateBinding
import com.ximanta.reelvault.databinding.ActivityMainBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import android.media.MediaMetadataRetriever
import androidx.core.view.isVisible
import kotlinx.coroutines.Job
import java.io.File
import java.net.SocketTimeoutException
import kotlin.coroutines.coroutineContext

class MainActivity : AppCompatActivity() {
    private lateinit var acceptance: Acceptance
    private var home: ActivityMainBinding? = null
    private var incomingLink: String? = null
    private var busy = false

    private val destinationPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { destination ->
        if (destination?.scheme == ContentResolver.SCHEME_CONTENT && destination != null) {
            val source = preview
            if (source != null && acceptance.current() && !busy) saveVideo(source, destination)
            else lifecycleScope.launch(Dispatchers.IO) { removeUnfinished(destination, false) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acceptance = Acceptance(this)
        lifecycleScope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            cacheDir.listFiles()?.filter {
                it.name.startsWith("reel-") && it.extension == "mp4" && it.lastModified() < cutoff
            }?.forEach { it.delete() }
        }
        if (savedInstanceState == null) acceptSharedText(intent)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (acceptance.current() != (home != null)) render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        acceptSharedText(intent)
        if (acceptance.current() && !busy) prefillSharedText()
    }

    private fun acceptSharedText(delivered: Intent?) {
        if (delivered?.action != Intent.ACTION_SEND || delivered.type != "text/plain") return
        val text = try {
            delivered.getCharSequenceExtra(Intent.EXTRA_TEXT)
        } catch (_: RuntimeException) {
            null
        }
        incomingLink = if (text != null && text.length <= ReelLink.MAX_INPUT) {
            ReelSource.input(text.toString())
        } else null
        setIntent(Intent(this, MainActivity::class.java))
    }

    private fun render() {
        if (!acceptance.current()) showGate() else showHome()
    }

    private fun showGate() {
        home = null
        val gate = ActivityGateBinding.inflate(layoutInflater)
        setContentView(gate.root)
        respectInsets(gate.root)
        gate.privacy.setOnClickListener { showPolicy(false) }
        gate.terms.setOnClickListener { showPolicy(true) }

        fun updateAgreement() {
            gate.agreeButton.isEnabled = gate.confirmAge.isChecked && gate.confirmTerms.isChecked
        }
        gate.confirmAge.setOnCheckedChangeListener { _, _ -> updateAgreement() }
        gate.confirmTerms.setOnCheckedChangeListener { _, _ -> updateAgreement() }
        gate.agreeButton.setOnClickListener {
            if (gate.confirmAge.isChecked && gate.confirmTerms.isChecked) {
                acceptance.accept()
                showHome()
            }
        }
        gate.declineButton.setOnClickListener {
            incomingLink = null
            finish()
        }
    }

    private fun showHome() {
        val binding = ActivityMainBinding.inflate(layoutInflater)
        home = binding
        setContentView(binding.root)
        respectInsets(binding.root)
        binding.urlInput.doAfterTextChanged {
            clearPreview()
            binding.openButton.isVisible = ReelLink.canonicalize(it?.toString()) != null
            binding.linkStatus.setText(R.string.status_idle)
        }
        binding.openButton.isVisible = false
        binding.pasteButton.setOnClickListener { paste() }
        binding.fetchButton.setOnClickListener { fetchReel() }
        binding.openButton.setOnClickListener { openOnInstagram() }
        binding.cancelButton.setOnClickListener {
            work?.cancel()
            request?.cancel()
        }
        binding.saveButton.setOnClickListener { savePreview() }
        binding.privacy.setOnClickListener { showPolicy(false) }
        binding.terms.setOnClickListener { showPolicy(true) }
        binding.resetAgreement.setOnClickListener {
            if (!busy) MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reset_agreement)
                .setMessage(R.string.reset_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.reset_confirm) { _, _ ->
                    acceptance.reset()
                    incomingLink = null
                    clearPreview()
                    showGate()
                }.show()
        }
        prefillSharedText()
    }

    private fun prefillSharedText() {
        val binding = home ?: return
        incomingLink?.let {
            binding.urlInput.setText(it)
            binding.linkStatus.setText(R.string.shared_ready)
        }
        incomingLink = null
    }

    private fun showPolicy(terms: Boolean) = startActivity(PolicyActivity.intent(this, terms))

    private fun paste() {
        if (!acceptance.current() || busy) return
        val binding = home ?: return
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text else null
        val link = if (text != null && text.length <= ReelLink.MAX_INPUT) {
            ReelSource.input(text.toString())
        } else null
        if (link == null) {
            binding.linkStatus.setText(R.string.clipboard_no_link)
            return
        }
        binding.urlInput.setText(link)
    }

    private fun openOnInstagram() {
        if (!acceptance.current() || busy) return
        val binding = home ?: return
        val text = binding.urlInput.text?.toString().orEmpty()
        val link = ReelLink.canonicalize(text)
        if (link == null) {
            binding.linkStatus.setText(if (text.isBlank()) R.string.status_empty else R.string.status_invalid)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE))
            binding.linkStatus.setText(R.string.status_ready)
        } catch (_: ActivityNotFoundException) {
            home?.linkStatus?.setText(R.string.no_link_handler)
        }
    }

    private var request: ReelSource? = null
    private var preview: File? = null
    private var work: Job? = null

    private fun clearPreview() {
        preview?.delete()
        preview = null
        home?.apply {
            thumbnail.setImageDrawable(null)
            thumbnail.isVisible = false
            shareButton.isVisible = false
            saveButton.isEnabled = false
            fileStatus.setText(R.string.preview_hint)
        }
    }

    override fun onDestroy() {
        request?.cancel()
        clearPreview()
        super.onDestroy()
    }

    private fun fetchReel() {
        val binding = home ?: return
        if (busy || !acceptance.current()) return
        val text = binding.urlInput.text.toString()
        val link = ReelSource.input(text)
        if (link == null) {
            binding.linkStatus.setText(if (text.isBlank()) R.string.status_empty else R.string.status_invalid)
            return
        }
        binding.urlInput.setText(link)
        val source = ReelSource()
        request = source
        setBusy(binding, true)
        binding.linkStatus.setText(R.string.fetching)
        work = lifecycleScope.launch {
            var temp: File? = null
            try {
                val (file, frame, duration) = withContext(Dispatchers.IO) {
                    val video = File.createTempFile("reel-", ".mp4", cacheDir)
                    temp = video
                    source.fetch(link, video) { bytes, total ->
                        binding.root.post {
                            if (request === source) {
                                binding.progressBar.isIndeterminate = total <= 0
                                if (total > 0) binding.progressBar.progress = (100 * bytes / total).toInt()
                                binding.linkStatus.text = getString(R.string.received, bytes / 1024)
                            }
                        }
                    }
                    ensureActive()
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(video.absolutePath)
                        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: throw Mp4Copy.UnsupportedFile()
                        if (ms <= 0) throw Mp4Copy.UnsupportedFile()
                        val image = if (Build.VERSION.SDK_INT >= 27) {
                            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640)
                        } else retriever.getFrameAtTime(0)
                        Triple(video, image ?: throw Mp4Copy.UnsupportedFile(), ms)
                    } finally {
                        retriever.release()
                    }
                }
                preview = file
                temp = null
                binding.thumbnail.setImageBitmap(frame)
                binding.thumbnail.isVisible = true
                binding.fileStatus.text = getString(R.string.details, duration / 1000.0, file.length() / 1048576.0)
                binding.linkStatus.setText(R.string.ready)
            } catch (e: Exception) {
                binding.linkStatus.text = when {
                    !isActive -> getString(R.string.cancelled)
                    e is ReelSource.Failure -> e.message
                    e is Mp4Copy.TooLarge -> getString(R.string.file_too_large)
                    e is SocketTimeoutException -> getString(R.string.timeout)
                    e is Mp4Copy.UnsupportedFile || e is RuntimeException -> getString(R.string.invalid_file)
                    else -> getString(R.string.network_error)
                }
            } finally {
                temp?.delete()
                request = null
                setBusy(binding, false)
                prefillSharedText()
            }
        }
    }

    private fun savePreview() {
        if (busy || !acceptance.current()) return
        val source = preview ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveVideo(source)
        } else {
            try {
                destinationPicker.launch(newFilename())
            } catch (_: ActivityNotFoundException) {
                home?.fileStatus?.setText(R.string.no_file_picker)
            }
        }
    }

    private fun saveVideo(source: File, document: Uri? = null) {
        if (!acceptance.current() || busy) return
        val binding = home ?: return
        setBusy(binding, true)
        binding.fileStatus.setText(R.string.saving)
        work = lifecycleScope.launch {
            var saved: Uri? = null
            val status = try {
                saved = withContext(Dispatchers.IO) { copyVideo(source, document) }
                if (document == null) R.string.saved_gallery else R.string.saved_document
            } catch (cancelled: CancellationException) {
                R.string.cancelled
            } catch (_: Mp4Copy.UnsupportedFile) {
                R.string.invalid_file
            } catch (_: Mp4Copy.TooLarge) {
                R.string.file_too_large
            } catch (_: SecurityException) {
                R.string.file_access_denied
            } catch (_: IOException) {
                R.string.save_failed
            } catch (_: IllegalArgumentException) {
                R.string.save_failed
            } catch (_: IllegalStateException) {
                R.string.save_failed
            }
            if (home === binding) binding.fileStatus.setText(status)
            setBusy(binding, false)
            saved?.let { uri ->
                binding.shareButton.isVisible = true
                binding.shareButton.setOnClickListener {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        startActivity(Intent.createChooser(send, null))
                    } catch (_: ActivityNotFoundException) {
                        binding.fileStatus.setText(R.string.no_share)
                    }
                }
            }
            prefillSharedText()
        }
    }

    private fun setBusy(binding: ActivityMainBinding, value: Boolean) {
        busy = value
        binding.progressBar.visibility = if (value) android.view.View.VISIBLE else android.view.View.GONE
        binding.urlInput.isEnabled = !value
        binding.pasteButton.isEnabled = !value
        binding.fetchButton.isEnabled = !value
        binding.openButton.isEnabled = !value
        binding.shareButton.isVisible = false
        binding.saveButton.isEnabled = !value && preview != null
        binding.cancelButton.isVisible = value
        binding.progressBar.isIndeterminate = true
        binding.resetAgreement.isEnabled = !value
    }

    private suspend fun copyVideo(source: File, document: Uri?): Uri {
        val worker = coroutineContext
        val resolver = applicationContext.contentResolver
        var target = document
        var completed = false
        try {
            worker.ensureActive()
            val stream = source.inputStream()
            stream.use { input ->
                val header = Mp4Copy.readHeader(input) { worker.isActive }
                val output = target ?: createGalleryEntry().also { target = it }
                val sink = resolver.openOutputStream(output, "wt") ?: throw IOException("No output stream")
                sink.use { Mp4Copy.write(input, it, header, Mp4Copy.LIMIT_BYTES) { worker.isActive } }
            }
            worker.ensureActive()
            if (document == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                if (resolver.update(checkNotNull(target), values, null, null) != 1) {
                    throw IOException("Could not finalize video")
                }
            }
            completed = true
            return checkNotNull(target)
        } finally {
            if (!completed) target?.let { removeUnfinished(it, document == null) }
        }
    }

    private fun createGalleryEntry(): Uri {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("Choose a destination")
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, newFilename())
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ReelVault")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        return contentResolver.insert(
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values
        ) ?: throw IOException("Could not create gallery item")
    }

    private fun removeUnfinished(uri: Uri, gallery: Boolean) {
        // If a provider refuses deletion, tell the user to check for an incomplete copy.
        runCatching {
            if (gallery) contentResolver.delete(uri, null, null)
            else if (DocumentsContract.isDocumentUri(this, uri)) DocumentsContract.deleteDocument(contentResolver, uri)
        }
    }

    private fun newFilename() = "ReelVault_${UUID.randomUUID().toString().take(12)}.mp4"

}
