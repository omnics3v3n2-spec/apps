package com.example.data.firebase

import android.content.Context
import android.content.Intent

internal fun installDebugAppCheckProvider(context: Context, intent: Intent?) {
    // Release builds strictly use RecaptchaAppCheckProviderFactory without bundling firebase-appcheck-debug.
}
