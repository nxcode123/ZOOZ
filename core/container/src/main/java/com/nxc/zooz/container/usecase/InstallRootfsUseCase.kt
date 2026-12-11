package com.nxc.zooz.container.usecase

import android.net.Uri
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class InstallRootfsUseCase(
    private val rootfsRepository: RootfsRepository,
    private val configRepository: ConfigRepository
) {
    operator fun invoke(
        archiveUri: Uri,
        prootConfig: ProotConfig,
        userConfig: UserAccountConfig,
        expectedSha256: String? = null,
        containerId: String? = null,
        containerName: String? = null,
        distroLabel: String? = null
    ): Flow<AppResult<RootfsState.Ready>> = flow {
        val validatedProot = prootConfig.validated()
        configRepository.updateProotConfig(validatedProot)
        configRepository.updateUserAccountConfig(userConfig)

        rootfsRepository.installRootfs(
            archiveUri = archiveUri,
            prootConfig = validatedProot,
            userConfig = userConfig,
            expectedSha256 = expectedSha256?.trim()?.takeIf { it.isNotEmpty() },
            containerId = containerId,
            containerName = containerName,
            distroLabel = distroLabel
        ).collect { result ->
            emit(result)
        }
    }
}
