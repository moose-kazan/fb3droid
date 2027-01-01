package com.ylsoftware.fb3droid

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.MenuItem
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.ViewModelProvider
import android.text.method.LinkMovementMethod
import com.ylsoftware.fb3droid.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var reader: ReaderViewModel

    /** Scroll position from before a configuration change; applied once the text is shown again. */
    private var pendingScrollY = 0

    private val observer: (ReaderViewModel.State) -> Unit = ::render

    // The system file picker (SAF) cannot filter by extension, so every file is offered
    // and the extension is checked after selection. No storage permissions are required.
    private val openFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onFilePicked(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.textBook.movementMethod = LinkMovementMethod.getInstance()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        binding.toolbar.setNavigationOnClickListener { showMenu() }

        reader = ViewModelProvider(this)[ReaderViewModel::class.java]
        pendingScrollY = savedInstanceState?.getInt(KEY_SCROLL_Y) ?: 0

        // A new launch may carry a file from another app; otherwise show the stored book.
        // After a rotation the ViewModel already holds the state, so nothing is reloaded.
        val openedFromIntent = savedInstanceState == null && handleIncomingIntent(intent)
        if (!openedFromIntent) reader.restoreStored(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        reader.observe(observer)
    }

    override fun onStop() {
        reader.observe(null)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_SCROLL_Y, binding.scrollBook.scrollY)
        super.onSaveInstanceState(outState)
    }

    private fun render(state: ReaderViewModel.State) {
        when (state) {
            is ReaderViewModel.State.Empty ->
                binding.textBook.text = getString(R.string.book_placeholder)
            is ReaderViewModel.State.Loading ->
                binding.textBook.text = getString(R.string.book_loading)
            is ReaderViewModel.State.Failed ->
                binding.textBook.text = getString(R.string.error_open_failed, state.reason)
            is ReaderViewModel.State.Ready -> {
                binding.textBook.text = state.text
                restorePendingScroll()
            }
        }
    }

    private fun restorePendingScroll() {
        if (pendingScrollY == 0) return
        val y = pendingScrollY
        pendingScrollY = 0
        binding.scrollBook.post { binding.scrollBook.scrollTo(0, y) }
    }

    private fun showMenu() {
        PopupMenu(this, binding.toolbar).apply {
            menuInflater.inflate(R.menu.main_menu, menu)
            setOnMenuItemClickListener(::onMenuItemSelected)
            show()
        }
    }

    private fun onMenuItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_open_file -> {
                openFileLauncher.launch(arrayOf("*/*"))
                true
            }
            R.id.action_about -> {
                showAboutDialog()
                true
            }
            else -> false
        }
    }

    /** Shows the app name, and the version name from the manifest with the version code in brackets. */
    private fun showAboutDialog() {
        val info = packageManager.getPackageInfo(packageName, 0)
        val message = getString(
            R.string.about_version,
            info.versionName.orEmpty(),
            PackageInfoCompat.getLongVersionCode(info),
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.about_title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    /** Handles a file sent to the app by another app ("Open with" or "Share"). Returns true if a book is being opened. */
    private fun handleIncomingIntent(incoming: Intent?): Boolean {
        val uri = when (incoming?.action) {
            Intent.ACTION_VIEW -> incoming.data
            Intent.ACTION_SEND -> incomingStream(incoming)
            else -> null
        } ?: return false
        return onFilePicked(uri)
    }

    private fun incomingStream(incoming: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        }
    }

    /** Starts opening the file. Returns false if the name is rejected. */
    private fun onFilePicked(uri: Uri): Boolean {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment
        if (!BookFile.mayBeBook(fileName)) {
            Toast.makeText(this, getString(R.string.error_unsupported_file, fileName ?: ""), Toast.LENGTH_LONG).show()
            return false
        }
        pendingScrollY = 0
        reader.open(this, uri)
        return true
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    private companion object {
        const val KEY_SCROLL_Y = "scroll_y"
    }
}
