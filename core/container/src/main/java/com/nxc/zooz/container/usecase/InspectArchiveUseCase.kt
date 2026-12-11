package com.nxc.zooz.container.usecase

import android.net.Uri
import com.nxc.zooz.container.model.ArchiveInspectionReport
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.flow.Flow

class InspectArchiveUseCase(
    private val repository: RootfsRepository
) {
    operator fun invoke(
        archiveUri: Uri,
        expectedSha256: String? = null
    ): Flow<AppResult<ArchiveInspectionReport>> {
        return repository.inspectArchive(
            archiveUri = archiveUri,
            expectedSha256 = expectedSha256?.trim()?.takeIf { it.isNotEmpty() }
        )
    }
}
