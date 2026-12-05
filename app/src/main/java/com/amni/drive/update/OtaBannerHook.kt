package com.amni.drive.update
object OtaBannerHook {
    @Volatile var forceAvailable = false
    fun actionable(real: Boolean): Boolean = real || forceAvailable
}
