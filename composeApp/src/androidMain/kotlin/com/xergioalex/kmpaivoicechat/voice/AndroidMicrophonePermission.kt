package com.xergioalex.kmpaivoicechat.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicReference

/**
 * Wraps the runtime RECORD_AUDIO permission for Android. The activity registers
 * a single [ActivityResultContracts.RequestPermission] launcher in onCreate and
 * passes itself in. Subsequent calls to [request] reuse that launcher and
 * suspend on a [CompletableDeferred] until the system dialog returns.
 */
class AndroidMicrophonePermission(
    private val context: Context,
) : MicrophonePermission {

    private val pending = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private var launcher: ((String) -> Unit)? = null

    override suspend fun isGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    override suspend fun request(): Boolean {
        if (isGranted()) return true
        val launch = launcher ?: return false
        val deferred = CompletableDeferred<Boolean>()
        if (!pending.compareAndSet(null, deferred)) {
            return pending.get()?.await() ?: false
        }
        launch(Manifest.permission.RECORD_AUDIO)
        return deferred.await()
    }

    fun bind(activity: ComponentActivity) {
        val l = activity.registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            pending.getAndSet(null)?.complete(granted)
        }
        launcher = { perm -> l.launch(perm) }
    }
}
