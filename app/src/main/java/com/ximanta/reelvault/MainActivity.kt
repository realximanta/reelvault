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
import kotlin.coroutines.coroutineContext

class MainActivity : AppCompatActivity() {
    private lateinit var acceptance: Acceptance
    private var home: ActivityMainBinding? = null
    private var incomingLink: String? = null
    private var readyLink: String? = null
    private var sourceForDestination: Uri? = null
    private var busy = false

    private val sourcePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), ::onSourcePicked
    )

    private val destinationPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { destination ->
        val source = sourceForDestination
        sourceForDestination = null
        if (destination != null && destination.scheme == ContentResolver.SCHEME_CONTENT) {
            if (source != null && source != destination && acceptance.current()) {
                saveVideo(source, destination)
            } else if (source != destination) {
                lifecycleScope.launch(Dispatchers.IO) { removeUnfinished(destination, false) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acceptance = Acceptance(this)
        savedInstanceState?.getString(SOURCE_FOR_DESTINATION)?.let { value ->
            sourceForDestination = Uri.parse(value).takeIf {
                acceptance.current() && it.scheme == ContentResolver.SCHEME_CONTENT
            }
        }
        if (savedInstanceState == null) acceptSharedText(intent)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Only retain an in-progress system file-picker handoff, never the Instagram input.
        sourceForDestination?.let { outState.putString(SOURCE_FOR_DESTINATION, it.toString()) }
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
            ReelLink.canonicalize(text.toString())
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
        readyLink = null
        setContentView(binding.root)
        respectInsets(binding.root)
        binding.urlInput.doAfterTextChanged {
            readyLink = null
            binding.openInstagram.isEnabled = false
            binding.linkStatus.setText(R.string.status_idle)
        }
        binding.pasteButton.setOnClickListener { paste() }
        binding.fetchButton.setOnClickListener { fetch() }
        binding.openInstagram.setOnClickListener { openOnInstagram() }
        binding.importVideo.setOnClickListener { importVideo() }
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
                    readyLink = null
                    sourceForDestination = null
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
            ReelLink.canonicalize(text.toString())
        } else null
        if (link == null) {
            readyLink = null
            binding.openInstagram.isEnabled = false
            binding.linkStatus.setText(R.string.clipboard_no_link)
            return
        }
        binding.urlInput.setText(link)
    }

    private fun fetch() {
        if (!acceptance.current() || busy) return
        val binding = home ?: return
        val text = binding.urlInput.text?.toString().orEmpty()
        val link = ReelLink.canonicalize(text)
        if (link != null) binding.urlInput.setText(link)
        readyLink = link
        binding.openInstagram.isEnabled = link != null
        binding.linkStatus.setText(when {
            link != null -> R.string.status_ready
            text.isBlank() -> R.string.status_empty
            else -> R.string.status_invalid
        })
    }

    private fun openOnInstagram() {
        if (!acceptance.current() || busy) return
        val link = readyLink ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            home?.linkStatus?.setText(R.string.no_link_handler)
        }
    }

    private fun importVideo() {
        if (!acceptance.current() || busy) return
        try {
            sourcePicker.launch(arrayOf("video/mp4"))
        } catch (_: ActivityNotFoundException) {
            home?.fileStatus?.setText(R.string.no_file_picker)
        }
    }

    private fun onSourcePicked(uri: Uri?) {
        if (uri == null || uri.scheme != ContentResolver.SCHEME_CONTENT || !acceptance.current() || busy) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveVideo(uri)
        } else {
            sourceForDestination = uri
            try {
                destinationPicker.launch(newFilename())
            } catch (_: ActivityNotFoundException) {
                sourceForDestination = null
                home?.fileStatus?.setText(R.string.no_file_picker)
            }
        }
    }

    private fun saveVideo(source: Uri, document: Uri? = null) {
        if (!acceptance.current() || busy) return
        val binding = home ?: return
        setBusy(binding, true)
        binding.fileStatus.setText(R.string.saving)
        lifecycleScope.launch {
            val status = try {
                withContext(Dispatchers.IO) { copyVideo(source, document) }
                if (document == null) R.string.saved_gallery else R.string.saved_document
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            prefillSharedText()
        }
    }

    private fun setBusy(binding: ActivityMainBinding, value: Boolean) {
        busy = value
        binding.progressBar.visibility = if (value) android.view.View.VISIBLE else android.view.View.GONE
        binding.urlInput.isEnabled = !value
        binding.pasteButton.isEnabled = !value
        binding.fetchButton.isEnabled = !value
        binding.openInstagram.isEnabled = !value && readyLink != null
        binding.importVideo.isEnabled = !value
        binding.resetAgreement.isEnabled = !value
    }

    private suspend fun copyVideo(source: Uri, document: Uri?) {
        val worker = coroutineContext
        val resolver = applicationContext.contentResolver
        var target = document
        var completed = false
        try {
            worker.ensureActive()
            val stream = resolver.openInputStream(source) ?: throw IOException("No input stream")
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

    companion object {
        private const val SOURCE_FOR_DESTINATION = "source_for_destination"
    }
}
