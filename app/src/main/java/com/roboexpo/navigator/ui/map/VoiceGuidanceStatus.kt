package com.roboexpo.navigator.ui.map

import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

/** Lifecycle-aware TTS state for route guidance. */
enum class VoiceGuidanceStatus {
    DISABLED,
    INITIALIZING,
    READY,
    UNAVAILABLE,
}

private class TtsHolder {
    var instance: TextToSpeech? = null
}

/**
 * Manages optional TextToSpeech initialization, language validation, duplicate-utterance
 * prevention, and lifecycle cleanup. Navigation remains fully usable if TTS is unavailable.
 */
@Composable
fun rememberRouteVoiceStatus(
    voiceEnabled: Boolean,
    utteranceKey: String,
    spokenText: String,
): VoiceGuidanceStatus {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { TtsHolder() }
    var initStatus by remember(voiceEnabled) { mutableStateOf<Int?>(null) }
    var status by remember(voiceEnabled) {
        mutableStateOf(
            if (voiceEnabled) VoiceGuidanceStatus.INITIALIZING else VoiceGuidanceStatus.DISABLED,
        )
    }
    var isStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var lastSpokenKey by rememberSaveable { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, holder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isStarted = true
                Lifecycle.Event.ON_STOP -> {
                    isStarted = false
                    holder.instance?.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(voiceEnabled, context) {
        if (!voiceEnabled) {
            holder.instance?.stop()
            holder.instance?.shutdown()
            holder.instance = null
            status = VoiceGuidanceStatus.DISABLED
            return@DisposableEffect onDispose {}
        }

        val appContext = context.applicationContext
        val created = try {
            TextToSpeech(appContext) { callbackStatus ->
                initStatus = callbackStatus
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "TextToSpeech initialization threw an exception.", error)
            status = VoiceGuidanceStatus.UNAVAILABLE
            null
        }
        holder.instance = created

        onDispose {
            holder.instance?.stop()
            holder.instance?.shutdown()
            holder.instance = null
            initStatus = null
        }
    }

    LaunchedEffect(voiceEnabled, initStatus) {
        if (!voiceEnabled) return@LaunchedEffect
        val engine = holder.instance ?: return@LaunchedEffect
        val callbackStatus = initStatus ?: return@LaunchedEffect

        if (callbackStatus != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TextToSpeech initialization failed with status $callbackStatus.")
            engine.shutdown()
            holder.instance = null
            status = VoiceGuidanceStatus.UNAVAILABLE
            return@LaunchedEffect
        }

        val languageReady = selectSupportedLanguage(engine)
        if (!languageReady) {
            Log.w(TAG, "TextToSpeech has no supported language data on this device.")
            engine.shutdown()
            holder.instance = null
            status = VoiceGuidanceStatus.UNAVAILABLE
        } else {
            status = VoiceGuidanceStatus.READY
        }
    }

    LaunchedEffect(status, voiceEnabled, isStarted, utteranceKey, spokenText) {
        if (!voiceEnabled || !isStarted || status != VoiceGuidanceStatus.READY) return@LaunchedEffect
        val engine = holder.instance ?: return@LaunchedEffect
        if (spokenText.isBlank() || utteranceKey == lastSpokenKey) return@LaunchedEffect

        val speakResult = try {
            engine.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, utteranceKey)
        } catch (error: RuntimeException) {
            Log.w(TAG, "TextToSpeech speak failed.", error)
            TextToSpeech.ERROR
        }

        if (speakResult == TextToSpeech.SUCCESS) {
            lastSpokenKey = utteranceKey
        } else {
            Log.w(TAG, "TextToSpeech speak returned error $speakResult.")
            status = VoiceGuidanceStatus.UNAVAILABLE
        }
    }

    return status
}

private fun selectSupportedLanguage(engine: TextToSpeech): Boolean {
    val candidates = listOf(Locale.getDefault(), Locale.US, Locale.ENGLISH).distinct()
    for (locale in candidates) {
        val result = try {
            engine.setLanguage(locale)
        } catch (error: RuntimeException) {
            Log.w(TAG, "TextToSpeech setLanguage failed for $locale.", error)
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED &&
            result != TextToSpeech.ERROR
        ) {
            return true
        }
    }
    return false
}

private const val TAG = "RouteVoiceController"
