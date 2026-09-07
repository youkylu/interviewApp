package com.interview.app.data.di

import com.interview.app.data.chat.ChatRepositoryImpl
import com.interview.app.data.chat.ChatSettingsStore
import com.interview.app.data.chat.ChatSettingsStoreAdapter
import com.interview.app.data.chat.HttpModelDownloader
import com.interview.app.data.chat.OnDeviceChatEngine
import com.interview.app.data.chat.PlatformOnDeviceModelInfo
import com.interview.app.data.chat.RemoteChatEngine
import com.interview.app.data.db.AppDatabase
import com.interview.app.data.db.buildDatabase
import com.interview.app.data.db.getDatabaseBuilder
import com.interview.app.data.voice.VoiceInput
import com.interview.app.data.voice.VoiceInputAdapter
import com.interview.app.data.voice.TtsEngineFactoryImpl
import com.interview.app.data.QuestionRepositoryImpl
import com.interview.app.domain.repository.ChatEngine
import com.interview.app.domain.repository.ChatRepository
import com.interview.app.domain.repository.ChatSettingsStore as ChatSettingsStoreContract
import com.interview.app.domain.repository.ModelDownloader
import com.interview.app.domain.repository.OnDeviceModelController
import com.interview.app.domain.repository.OnDeviceModelInfo
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.domain.repository.TtsEngineFactory
import com.interview.app.domain.repository.VoiceInputFactory
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * 数据层 DI 模块：所有「接口 → 实现」的绑定都在这里。
 * 上层（feature / 壳）只依赖接口——替换任何实现（如换数据库、换网络栈）只动这个文件。
 */
val dataModule = module {
    // ---- 存储 ----
    // Room 数据库：惰性单例，build() 只建对象不打开数据库文件
    single { buildDatabase(getDatabaseBuilder()) }
    // 绑定 impl 本身 + 接口：种子同步（seedIfNeeded）需要 impl 的内部方法
    single { QuestionRepositoryImpl(get()) } bind QuestionRepository::class
    single<ChatRepository> { ChatRepositoryImpl(get<AppDatabase>().chatMessageDao()) }
    // ChatSettingsStore（expect，平台实现）绑到 domain 的接口契约上——
    // 两处同名类，用别名区分：data 层的是实现，domain 层的是契约
    single<ChatSettingsStoreContract> { ChatSettingsStoreAdapter(ChatSettingsStore()) }

    // ---- 大模型引擎 ----
    single<ChatEngine>(named("remote")) { RemoteChatEngine() }
    single { OnDeviceChatEngine() } // 同时满足 ChatEngine(on_device) 与 OnDeviceModelController
    single<ChatEngine>(named("on_device")) { get<OnDeviceChatEngine>() }
    single<OnDeviceModelController> { get<OnDeviceChatEngine>() }
    single<ModelDownloader> { HttpModelDownloader() }
    single<OnDeviceModelInfo> { PlatformOnDeviceModelInfo() }

    // ---- 语音 ----
    // 这里两个都是「工厂单例」，不是「产品单例」——注意 single 修饰的是工厂对象本身：
    //   · 工厂无状态（只持有一个构造 lambda），全局一份就够，每次注入新建毫无意义；
    //   · 真正的引擎实例由 create() 每次新建，生命周期归调用方（会话 / 页面），
    //     用完必须 destroy() / shutdown() 释放 native 引擎与 AudioTrack。
    // 若把产品直接注册成 single（single<VoiceInputEngine> / single<TtsEngine>），
    // native 模型会常驻内存、AudioTrack 被独占，且跨页面状态互相串台——那是错的。
    // 语音识别：会话级生命周期，UI 用完 destroy
    single<VoiceInputFactory> { VoiceInputFactory { VoiceInputAdapter(VoiceInput()) } }
    // TTS 播放：页面级生命周期（VM 创建 / onCleared 释放）
    single<TtsEngineFactory> { TtsEngineFactoryImpl() }
}
