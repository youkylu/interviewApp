package com.interview.app.data.chat

import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.repository.ChatSettingsStore as ChatSettingsStoreContract

/**
 * [ChatSettingsStoreContract]（domain 接口）与平台 expect 类 [ChatSettingsStore] 的适配器。
 * domain 层只认接口，expect/actual 类留在数据层内部。
 */
class ChatSettingsStoreAdapter(
    private val platform: ChatSettingsStore = ChatSettingsStore(),
) : ChatSettingsStoreContract {

    override fun load(): ChatSettings = platform.load()

    override fun save(settings: ChatSettings) = platform.save(settings)
}
