package com.amni.drive.display
import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display
import android.view.View
class RearPresentation(
    context: Context,
    display: Display,
    private val createContent: (Context) -> View,
    private val onRelease: (() -> Unit)? = null
) : Presentation(context, display) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createContent(context))
        setCancelable(false)
    }
    override fun dismiss() {
        runCatching { onRelease?.invoke() }
        super.dismiss()
    }
}
