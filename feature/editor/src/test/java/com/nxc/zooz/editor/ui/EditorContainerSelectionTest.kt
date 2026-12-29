package com.nxc.zooz.editor.ui

import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.core.testing.TestDispatcherProvider
import com.nxc.zooz.core.testing.fakes.FakeRootfsRepository
import com.nxc.zooz.editor.ui.screens.EditorViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorContainerSelectionTest {

    @Test
    fun testEditorViewModelExplicitContainerId() = runTest {
        val container1 = ProotContainer(id = "alpine-1", name = "Alpine", distroLabel = "Alpine Linux", architecture = "aarch64", rootfsPath = "/tmp/alpine")
        val container2 = ProotContainer(id = "ubuntu-1", name = "Ubuntu", distroLabel = "Ubuntu 26.04", architecture = "aarch64", rootfsPath = "/tmp/ubuntu")
        val repository = FakeRootfsRepository(initialContainers = listOf(container1, container2))
        val dispatcherProvider = TestDispatcherProvider()

        val viewModel = EditorViewModel(
            requestedContainerId = "ubuntu-1",
            initialFilePath = null,
            rootfsRepository = repository,
            dispatchers = dispatcherProvider
        )

        val state = viewModel.uiState.value
        assertEquals("ubuntu-1", state.containerId)
        assertEquals("Ubuntu", state.containerName)
    }

    @Test
    fun testEditorViewModelFallbackToFirstContainer() = runTest {
        val container1 = ProotContainer(id = "alpine-1", name = "Alpine", distroLabel = "Alpine Linux", architecture = "aarch64", rootfsPath = "/tmp/alpine")
        val container2 = ProotContainer(id = "ubuntu-1", name = "Ubuntu", distroLabel = "Ubuntu 26.04", architecture = "aarch64", rootfsPath = "/tmp/ubuntu")
        val repository = FakeRootfsRepository(initialContainers = listOf(container1, container2))
        val dispatcherProvider = TestDispatcherProvider()

        val viewModel = EditorViewModel(
            requestedContainerId = null,
            initialFilePath = null,
            rootfsRepository = repository,
            dispatchers = dispatcherProvider
        )

        val state = viewModel.uiState.value
        assertEquals("alpine-1", state.containerId)
        assertEquals("Alpine", state.containerName)
    }
}
