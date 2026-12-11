package com.nxc.zooz.container.usecase

import com.nxc.zooz.container.model.SystemAuditReport
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.result.AppResult

class RunSystemAuditUseCase(
    private val repository: RootfsRepository
) {
    suspend operator fun invoke(): AppResult<SystemAuditReport> {
        return repository.runSystemAudit()
    }
}
