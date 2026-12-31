package com.ylsoftware.fb3droid

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Spanned
import androidx.lifecycle.ViewModel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Keeps the reader state across configuration changes such as rotation. The converted text
 * is held here, so it is not rebuilt when the activity is recreated.
 *
 * Loads run on a background thread. A result is applied only if no newer load was started,
 * so an older book cannot replace the one the user opened last.
 */
class ReaderViewModel : ViewModel() {

    sealed interface State {
        /** Nothing is open. */
        data object Empty : State

        data object Loading : State

        class Ready(val text: Spanned) : State

        class Failed(val reason: String) : State
    }

    var state: State = State.Empty
        private set

    private val mainThread = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private var listener: ((State) -> Unit)? = null
    private var request = 0

    /** Sets the observer and calls it at once with the current state. Pass null to stop observing. */
    fun observe(onChange: ((State) -> Unit)?) {
        listener = onChange
        onChange?.invoke(state)
    }

    /** Opens the book behind [uri] and stores it in app storage. */
    fun open(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        load { BookOpener.open(appContext, uri) }
    }

    /** Shows the stored book, if there is one and nothing is open yet. */
    fun restoreStored(context: Context) {
        if (state !is State.Empty) return
        val appContext = context.applicationContext
        load { BookOpener.openStored(appContext) }
    }

    /** [block] returns null when there is nothing to show. */
    private fun load(block: () -> Spanned?) {
        val id = ++request
        setState(State.Loading)
        worker.execute {
            val result = runCatching(block)
            mainThread.post { if (id == request) applyResult(result) }
        }
    }

    private fun applyResult(result: Result<Spanned?>) {
        setState(
            result.fold(
                onSuccess = { text -> if (text != null) State.Ready(text) else State.Empty },
                onFailure = { error -> State.Failed(error.message ?: error.javaClass.simpleName) },
            ),
        )
    }

    private fun setState(newState: State) {
        state = newState
        listener?.invoke(newState)
    }

    override fun onCleared() {
        worker.shutdownNow()
    }
}
