package com.interview.app.data.chat

import com.interview.app.core.platform.DefaultDispatcherProvider
import com.interview.app.core.platform.DispatcherProvider
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.repository.ChatEngine
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.headers
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 远程大模型流式对话引擎：OpenAI 兼容的 /chat/completions + SSE。
 *
 * 兼容任意实现了该协议的服务：OpenAI 官方、DeepSeek、通义、Ollama（/v1）、vLLM、各类中转站。
 * Ktor 的 HttpClient() 不指定引擎时会用当前 classpath 里唯一的平台引擎
 * （Android=OkHttp，JVM=Java，iOS=Darwin），所以这里不用 expect/actual。
 */
class RemoteChatEngine(
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
) : ChatEngine {

    private val json = Json { ignoreUnknownKeys = true }

    // 流式场景一次性客户端即可：每个 App 生命周期复用一个实例，
    // 但不同 baseUrl/Key 都在请求头里带，客户端本身无状态
    /**
     * 超时策略：连接 15s、流式读空闲 30s（大模型首 token 可能较慢，但 30s 无输出
     * 基本就是断连了）；总时长不限。失败要可见，不能无限挂着。
     */
    private val client by lazy {
        HttpClient {
            expectSuccess = true
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
                requestTimeoutMillis = null
            }
        }
    }

    /** 请求体（OpenAI chat 协议，只放我们用得到的字段） */
    @Serializable
    private data class ChatRequest(
        val model: String,
        val messages: List<RoleMessage>,
        val stream: Boolean = true,
        val temperature: Float = 0.7f,
        @SerialName("max_tokens") val maxTokens: Int = 2048,
    )

    @Serializable
    private data class RoleMessage(val role: String, val content: String)

    /**
     * 流式对话：产出**增量**文本片段。
     * 取消 Flow（如用户点停止）会中断请求。
     * 出错时抛异常（网络错误 / 非 200 / 协议解析失败），由上层转成错误提示。
     */
    override fun stream(
        settings: ChatSettings,
        history: List<ChatMessage>,
    ): Flow<String> = callbackFlow {
        val base = settings.remoteBaseUrl.trimEnd('/')
        require(base.isNotBlank()) { "远程大模型 base url 未配置" }
        require(settings.remoteModel.isNotBlank()) { "远程大模型模型名未配置" }

        // 历史消息裁剪：只带最近 20 条，防止超长上下文把请求打爆
        val recent = history.takeLast(20).map { RoleMessage(it.role.name.lowercase(), it.content) }

        launch(dispatchers.io) {
            try {
                client.preparePost("$base/chat/completions") {
                    contentType(ContentType.Application.Json)
                    headers {
                        append(HttpHeaders.Authorization, "Bearer ${settings.remoteApiKey}")
                        append(HttpHeaders.Accept, "text/event-stream")
                    }
                    setBody(
                        buildRequest(
                            ChatRequest(
                                model = settings.remoteModel,
                                messages = recent,
                                temperature = settings.temperature,
                                maxTokens = settings.maxTokens,
                            ),
                        ),
                    )
                }.execute { response ->
                    val channel = response.bodyAsChannel()
                    while (!channel.isClosedForRead) {
                        val line = channel.readUTF8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]") break
                        val delta = parseDelta(payload)
                        if (delta.isNotEmpty()) trySend(delta)
                    }
                    close()
                }
            } catch (e: Throwable) {
                // Flow 被取消（用户点了停止）时不要把取消当成错误上报
                if (e is kotlinx.coroutines.CancellationException) throw e
                close(IllegalStateException(e.message ?: e.toString(), e))
            }
        }

        awaitClose { /* preparePost.execute 的取消由外层协程取消联动 */ }
    }.flowOn(Dispatchers.IO)

    /** 用 JsonObject 手工拼请求体：免去为 RoleMessage 配置整套序列化顺序 */
    private fun buildRequest(request: ChatRequest): JsonObject = buildJsonObject {
        put("model", request.model)
        put("stream", true)
        put("temperature", request.temperature)
        put("max_tokens", request.maxTokens)
        putJsonArray("messages") {
            request.messages.forEach { m ->
                add(
                    buildJsonObject {
                        put("role", m.role)
                        put("content", m.content)
                    },
                )
            }
        }
    }

    /** 从一条 SSE data 行里取 choices[0].delta.content，取不到返回空串 */
    private fun parseDelta(payload: String): String = try {
        val root = json.parseToJsonElement(payload).jsonObject
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        choice?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull ?: ""
    } catch (_: Exception) {
        // 心跳行 / 注释行等非标准负载，静默跳过
        ""
    }

    override fun close() {
        client.close()
    }
}
