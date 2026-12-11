package com.nxc.zooz.core.testing.fakes

import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.UserAccountConfig
import com.nxc.zooz.container.repository.ConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

class FakeConfigRepository(
    initialProotConfig: ProotConfig = ProotConfig(),
    initialUserConfig: UserAccountConfig = UserAccountConfig()
) : ConfigRepository {

    private val _prootConfig = MutableStateFlow(initialProotConfig)
    override val prootConfig: Flow<ProotConfig> = _prootConfig.asStateFlow()

    private val _userAccountConfig = MutableStateFlow(initialUserConfig)
    override val userAccountConfig: Flow<UserAccountConfig> = _userAccountConfig.asStateFlow()

    private val containerProotConfigs = ConcurrentHashMap<String, ProotConfig>()
    private val containerUserConfigs = ConcurrentHashMap<String, UserAccountConfig>()

    override suspend fun getProotConfigOnce(): ProotConfig = _prootConfig.value

    override suspend fun getUserAccountConfigOnce(): UserAccountConfig = _userAccountConfig.value

    override suspend fun updateProotConfig(config: ProotConfig) {
        _prootConfig.value = config
    }

    override suspend fun updateUserAccountConfig(config: UserAccountConfig) {
        _userAccountConfig.value = config
    }

    override suspend fun getProotConfigForContainer(containerId: String): ProotConfig {
        return containerProotConfigs[containerId] ?: _prootConfig.value
    }

    override suspend fun updateProotConfigForContainer(containerId: String, config: ProotConfig) {
        containerProotConfigs[containerId] = config
    }

    override suspend fun getUserAccountConfigForContainer(containerId: String): UserAccountConfig {
        return containerUserConfigs[containerId] ?: _userAccountConfig.value
    }

    override suspend fun updateUserAccountConfigForContainer(containerId: String, config: UserAccountConfig) {
        containerUserConfigs[containerId] = config
    }
}
