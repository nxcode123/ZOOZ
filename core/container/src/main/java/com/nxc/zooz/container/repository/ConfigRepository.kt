package com.nxc.zooz.container.repository

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import kotlinx.coroutines.flow.Flow

interface ConfigRepository {
    val prootConfig: Flow<ProotConfig>
    val userAccountConfig: Flow<UserAccountConfig>

    suspend fun getProotConfigOnce(): ProotConfig
    suspend fun getUserAccountConfigOnce(): UserAccountConfig

    suspend fun updateProotConfig(config: ProotConfig)
    suspend fun updateUserAccountConfig(config: UserAccountConfig)

    suspend fun getProotConfigForContainer(containerId: String): ProotConfig
    suspend fun updateProotConfigForContainer(containerId: String, config: ProotConfig)
    suspend fun getUserAccountConfigForContainer(containerId: String): UserAccountConfig
    suspend fun updateUserAccountConfigForContainer(containerId: String, config: UserAccountConfig)
}
