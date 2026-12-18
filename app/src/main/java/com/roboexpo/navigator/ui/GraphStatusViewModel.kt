package com.roboexpo.navigator.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roboexpo.navigator.data.GraphRepository
import com.roboexpo.navigator.data.VenueDataException
import com.roboexpo.navigator.data.model.VenueGraph
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Loads the venue graph once and exposes its state to Compose. */
@HiltViewModel
class GraphStatusViewModel @Inject constructor(
    private val graphRepository: GraphRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow<GraphLoadState>(GraphLoadState.Loading)
    val state: StateFlow<GraphLoadState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value = try {
                GraphLoadState.Ready(withContext(Dispatchers.IO) { graphRepository.loadGraph() })
            } catch (error: VenueDataException) {
                Log.e(TAG, "Venue graph failed startup validation: ${error.message}", error)
                GraphLoadState.Failed(error.message ?: "Venue data is invalid.")
            }
        }
    }

    private companion object {
        const val TAG = "GraphStatusViewModel"
    }
}

/** Current state of loading and validating the packaged venue graph. */
sealed interface GraphLoadState {
    data object Loading : GraphLoadState
    data class Ready(val graph: VenueGraph) : GraphLoadState
    data class Failed(val message: String) : GraphLoadState
}
