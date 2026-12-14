package com.example.data.services

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SentinelObservedEvent(
    val id: Long,
    val timestampMs: Long,
    val eventTypeLabel: String,
    val packageName: String,
    val summary: String,
    val isAnomaly: Boolean
)

data class SentinelServiceRuntimeState(
    val serviceConnected: Boolean = true,
    val connectedSinceMs: Long = System.currentTimeMillis(),
    val activePackageName: String = "com.fairchild.trustagent",
    val activeWindowClass: String = "MainActivity",
    val totalEventsObserved: Long = 0L,
    val lastWindowUnlabeledNodes: Int = 0,
    val lastWindowSmallTargets: Int = 0,
    val totalAnomaliesDetected: Int = 0,
    val recentEvents: List<SentinelObservedEvent> = emptyList()
)

object AccessibilitySentinelBus {
    private const val MAX_EVENTS = 25
    private val _state = MutableStateFlow(SentinelServiceRuntimeState())
    val state: StateFlow<SentinelServiceRuntimeState> = _state.asStateFlow()

    fun recordEvent(
        eventTypeLabel: String,
        packageName: String,
        windowClass: String,
        summary: String,
        isAnomaly: Boolean,
        unlabeledNodes: Int? = null,
        smallTargets: Int? = null
    ) {
        _state.update { current ->
            val nextCount = current.totalEventsObserved + 1L
            val newEvent = SentinelObservedEvent(
                id = nextCount,
                timestampMs = System.currentTimeMillis(),
                eventTypeLabel = eventTypeLabel,
                packageName = packageName,
                summary = summary,
                isAnomaly = isAnomaly
            )
            current.copy(
                serviceConnected = true,
                activePackageName = if (packageName.isNotBlank()) packageName else current.activePackageName,
                activeWindowClass = if (windowClass.isNotBlank()) windowClass else current.activeWindowClass,
                totalEventsObserved = nextCount,
                lastWindowUnlabeledNodes = unlabeledNodes ?: current.lastWindowUnlabeledNodes,
                lastWindowSmallTargets = smallTargets ?: current.lastWindowSmallTargets,
                totalAnomaliesDetected = current.totalAnomaliesDetected + if (isAnomaly) 1 else 0,
                recentEvents = (listOf(newEvent) + current.recentEvents).take(MAX_EVENTS)
            )
        }
    }

    fun clearEvents() {
        _state.update {
            it.copy(
                recentEvents = emptyList(),
                lastWindowUnlabeledNodes = 0,
                lastWindowSmallTargets = 0,
                totalAnomaliesDetected = 0
            )
        }
    }
}

/**
 * Play-compliant in-app Accessibility Hygiene Scanner for Fairchild Protiot.
 * Inspects strictly this app's own active View hierarchy on-device without
 * declaring or requesting any prohibited system accessibility service permissions.
 */
object FairchildAccessibilitySentinelScanner {

    fun isOsAccessibilityActive(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return am?.isEnabled == true
    }

    fun scanInAppViewTree(rootView: View, screenLabel: String = "Fairchild Protiot"): Pair<Int, Int> {
        val density = rootView.resources.displayMetrics.density
        val minTouchPx = (48f * density).toInt()
        val queue = ArrayDeque<Pair<View, Int>>()
        queue.add(rootView to 0)

        var visited = 0
        var unlabeled = 0
        var smallTargets = 0

        while (queue.isNotEmpty() && visited < 80) {
            val (node, depth) = queue.removeFirst()
            visited += 1

            val isSensitiveInput = node is EditText
            if (!isSensitiveInput && node.visibility == View.VISIBLE && node.isClickable) {
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val text = (node as? TextView)?.text?.toString()?.trim().orEmpty()
                if (desc.isEmpty() && text.isEmpty()) {
                    unlabeled += 1
                }
                if (node.width in 1 until minTouchPx || node.height in 1 until minTouchPx) {
                    smallTargets += 1
                }
            }

            if (node is ViewGroup && depth < 8) {
                val count = node.childCount.coerceAtMost(20)
                for (i in 0 until count) {
                    queue.add(node.getChildAt(i) to depth + 1)
                }
            }
        }

        val isAnomaly = unlabeled > 0 || smallTargets > 0
        AccessibilitySentinelBus.recordEvent(
            eventTypeLabel = "IN_APP_SCAN",
            packageName = rootView.context.packageName,
            windowClass = screenLabel,
            summary = "Scanned $visited in-app node(s) in $screenLabel • $unlabeled unlabeled • $smallTargets <48dp targets",
            isAnomaly = isAnomaly,
            unlabeledNodes = unlabeled,
            smallTargets = smallTargets
        )
        return unlabeled to smallTargets
    }
}
