package com.konradmalinowski.gymtracker.ui

import android.util.Log
import com.konradmalinowski.gymtracker.domain.tr
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class Message(val text: String, val action: String? = null, val onAction: suspend () -> Unit = {})

/** Snackbars and writes that must outlive the screen that started them, such as undo after navigating back. */
@Singleton
class Messenger @Inject constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = Channel<Message>(Channel.UNLIMITED)
    val messages = queue.receiveAsFlow()

    fun show(text: String) = show(Message(text))
    fun show(message: Message) {
        queue.trySend(message)
    }

    fun undo(text: String, restore: suspend () -> Unit) = show(Message(text, tr("Undo", "Cofnij"), restore))

    /** Runs user work to the end and reports a failure instead of crashing. */
    fun run(failure: String = tr("That did not work. Try again.", "Nie udało się. Spróbuj ponownie."), block: suspend () -> Unit) = scope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("GymTracker", failure, e)
            show(failure)
        }
    }
}
