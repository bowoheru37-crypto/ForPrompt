package com.example

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * A ViewModelStore dedicated to one authenticated or local-guest workspace.
 * Clearing it cancels that workspace's viewModelScope and disposes owned resources.
 */
internal class WorkspaceViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    fun clear() {
        viewModelStore.clear()
    }
}
