package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceViewModelStoreOwnerTest {

    @Test
    fun clearingWorkspaceOwnerClearsItsViewModels() {
        val owner = WorkspaceViewModelStoreOwner()
        val viewModel = ViewModelProvider(owner, TrackingViewModelFactory())
            .get(TrackingViewModel::class.java)

        assertFalse(viewModel.wasCleared)
        owner.clear()

        assertTrue("Clearing the workspace store must invoke onCleared.", viewModel.wasCleared)
    }

    @Test
    fun clearingOneWorkspaceDoesNotClearAnotherWorkspaceViewModel() {
        val ownerA = WorkspaceViewModelStoreOwner()
        val ownerB = WorkspaceViewModelStoreOwner()
        val viewModelA = ViewModelProvider(ownerA, TrackingViewModelFactory())
            .get(TrackingViewModel::class.java)
        val viewModelB = ViewModelProvider(ownerB, TrackingViewModelFactory())
            .get(TrackingViewModel::class.java)

        assertNotSame(viewModelA, viewModelB)

        ownerA.clear()
        assertTrue(viewModelA.wasCleared)
        assertFalse(viewModelB.wasCleared)

        ownerB.clear()
        assertTrue(viewModelB.wasCleared)
    }

    private class TrackingViewModel : ViewModel() {
        var wasCleared: Boolean = false
            private set

        override fun onCleared() {
            wasCleared = true
        }
    }

    private class TrackingViewModelFactory : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return TrackingViewModel() as T
        }
    }
}
