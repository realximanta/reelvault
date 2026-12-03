package com.ximanta.reelvault

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.text.HtmlCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.text.method.LinkMovementMethod
import com.ximanta.reelvault.databinding.ActivityPolicyBinding

internal class Acceptance(context: Context) {
    private val preferences = context.getSharedPreferences("legal", Context.MODE_PRIVATE)

    fun current() = preferences.getInt("accepted_revision", 0) == REVISION
    fun accept() = preferences.edit().putInt("accepted_revision", REVISION).apply()
    fun reset() = preferences.edit().remove("accepted_revision").apply()

    companion object {
        // Increment whenever the packaged Terms or Privacy Policy materially change.
        private const val REVISION = 1
    }
}

internal fun respectInsets(view: View) {
    ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
        val area = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                WindowInsetsCompat.Type.ime()
        )
        target.setPadding(area.left, area.top, area.right, area.bottom)
        insets
    }
    ViewCompat.requestApplyInsets(view)
}

class PolicyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityPolicyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        respectInsets(binding.root)
        val terms = intent.getBooleanExtra(SHOW_TERMS, false)
        binding.policyTitle.setText(if (terms) R.string.terms else R.string.privacy)
        val asset = if (terms) "terms.html" else "privacy.html"
        val html = assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
        binding.policyBody.text = HtmlCompat.fromHtml(
            html.substringAfter("<main>").substringBefore("</main>"),
            HtmlCompat.FROM_HTML_MODE_COMPACT
        )
        binding.policyBody.movementMethod = LinkMovementMethod.getInstance()
        binding.policyBack.setOnClickListener { finish() }
    }

    companion object {
        private const val SHOW_TERMS = "show_terms"
        fun intent(context: Context, terms: Boolean) =
            Intent(context, PolicyActivity::class.java).putExtra(SHOW_TERMS, terms)
    }
}
