package com.ylsoftware.fb3droid

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.View
import android.text.style.ClickableSpan
import android.widget.Toast

/** A link that opens [url] in another application. */
class ExternalLinkSpan(private val url: String) : ClickableSpan() {
    override fun onClick(widget: View) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            widget.context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(widget.context, R.string.error_no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }
}
