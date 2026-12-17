package app.dariush.autofix

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = TextView(this).apply {
            text = "Dariush AutoFix\n\nFoundation build"
            textSize = 22f
            setPadding(32, 48, 32, 32)
        }
        setContentView(message)
    }
}
