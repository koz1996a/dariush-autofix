package app.dariush.autofix.core

import android.content.Context
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions

/** Initializes native libbox once per app process using consistent private paths. */
object LibboxRuntime {
    @Volatile private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        val options = SetupOptions().apply {
            basePath = app.filesDir.absolutePath
            workingPath = app.filesDir.absolutePath
            tempPath = app.cacheDir.absolutePath
            fixAndroidStack = true
        }
        Libbox.setup(options)
        initialized = true
    }
}
