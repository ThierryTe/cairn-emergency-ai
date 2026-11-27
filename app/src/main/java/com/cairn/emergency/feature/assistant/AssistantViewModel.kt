package com.cairn.emergency.feature.assistant

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cairn.emergency.BuildConfig
import com.cairn.emergency.R
import com.cairn.emergency.ai.AiRouter
import com.cairn.emergency.ai.Engine
import com.cairn.emergency.ai.LocalModelPreparation
import com.cairn.emergency.ai.firebaseFailureSummary
import com.cairn.emergency.ui.sos.EmergencyGuide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class AssistantTurn(
    val id: Long,
    val question: String,
    val match: GuideMatch,
    val order: List<Int>? = null,
    val engine: Engine? = null,
)

internal class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private var nextTurn = 0L
    var turns by mutableStateOf(emptyList<AssistantTurn>())
        private set
    var ranking by mutableStateOf(false)
        private set
    var preparingLocalModel by mutableStateOf(false)
        private set
    @get:StringRes
    var localModelMessage by mutableStateOf<Int?>(null)
        private set

    fun prepareLocalModel() {
        if (preparingLocalModel || ranking) return
        preparingLocalModel = true
        localModelMessage = R.string.assistant_local_checking
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(10 * 60_000L) {
                    AiRouter.prepareLocalModel(isConnected(getApplication<Application>())) {
                        localModelMessage = R.string.assistant_local_downloading
                    }
                }
                localModelMessage = when (result) {
                    LocalModelPreparation.Ready -> R.string.assistant_local_ready
                    LocalModelPreparation.Unavailable -> R.string.assistant_local_unavailable
                    LocalModelPreparation.Downloading -> R.string.assistant_local_downloading
                    LocalModelPreparation.NeedsConnection -> R.string.assistant_local_connect
                    null -> R.string.assistant_local_setup_failed
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (BuildConfig.DEBUG) Log.d("CairnAi", "LOCAL: Setup failed (${firebaseFailureSummary(error)})")
                localModelMessage = R.string.assistant_local_setup_failed
            } finally {
                preparingLocalModel = false
            }
        }
    }

    fun ask(question: String, context: Context, simplified: Boolean, allowCloud: Boolean) {
        val submitted = question.trim()
        if (submitted.isEmpty() || ranking) return
        val online = isConnected(context)
        val plan = planAssistant(submitted, allowCloud, online)
        if (BuildConfig.DEBUG) {
            Log.d(
                "CairnAi",
                "Assistant: cloudConsent=$allowCloud, validatedNetwork=$online, preferCloud=${plan.preferCloud}, " +
                    "topic=${plan.match.topic ?: "none"}, urgent=${plan.match.urgent}",
            )
        }
        val turn = AssistantTurn(++nextTurn, submitted, plan.match)
        turns = turns.takeLast(7) + turn
        val topic = turn.match.topic ?: return
        val guide = EmergencyGuide.entries.first { it.topic == topic }
        val passages = context.resources.getStringArray(guide.stepsFor(simplified))
        ranking = true
        viewModelScope.launch {
            try {
                rankPublishedGuidance(submitted, plan, passages.toList(), context.assets)?.let { (order, engine) ->
                    turns = turns.dropLast(1) + turn.copy(order = order, engine = engine)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (BuildConfig.DEBUG) Log.d("CairnAi", "Could not prepare inference (${error.javaClass.simpleName})")
                // The source passages are already visible and usable.
            } finally {
                ranking = false
            }
        }
    }

    private fun isConnected(context: Context): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
