package com.sakana.timetable.ai

data class AiProviderPreset(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val isAnthropicNative: Boolean = false,
    val supportsVision: Boolean = true,
    val apiKeyOptional: Boolean = false,
)

object AiProviderPresets {
    val all: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "OPENAI",
            displayName = "OpenAI",
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4.1-mini",
            suggestedModels = listOf("gpt-4.1-mini", "gpt-4o", "gpt-4o-mini"),
        ),
        AiProviderPreset(
            id = "GEMINI",
            displayName = "Google Gemini",
            defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            defaultModel = "gemini-2.5-flash",
            suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        ),
        AiProviderPreset(
            id = "CLAUDE",
            displayName = "Anthropic Claude",
            defaultBaseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-sonnet-4-20250514",
            suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-latest"),
            isAnthropicNative = true,
        ),
        AiProviderPreset(
            id = "ZHIPU",
            displayName = "智谱 GLM",
            defaultBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
            defaultModel = "glm-4v-flash",
            suggestedModels = listOf("glm-4v-flash", "glm-4v-plus", "glm-4.5-air"),
        ),
        AiProviderPreset(
            id = "QWEN",
            displayName = "通义千问 Qwen",
            defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            defaultModel = "qwen-vl-max",
            suggestedModels = listOf("qwen-vl-max", "qwen-vl-plus", "qwen-plus"),
        ),
        AiProviderPreset(
            id = "DEEPSEEK",
            displayName = "DeepSeek（文本解析）",
            defaultBaseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
            supportsVision = false,
        ),
        AiProviderPreset(
            id = "OPENROUTER",
            displayName = "OpenRouter",
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "google/gemini-2.5-flash",
            suggestedModels = listOf("google/gemini-2.5-flash", "openai/gpt-4o-mini", "anthropic/claude-sonnet-4"),
        ),
        AiProviderPreset(
            id = "OLLAMA",
            displayName = "Ollama 本地模型",
            defaultBaseUrl = "http://127.0.0.1:11434/v1",
            defaultModel = "qwen2.5vl:7b",
            suggestedModels = listOf("qwen2.5vl:7b", "llama3.2-vision", "gemma3:12b"),
            apiKeyOptional = true,
        ),
        AiProviderPreset(
            id = "CUSTOM",
            displayName = "自定义 OpenAI 兼容接口",
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            suggestedModels = emptyList(),
        ),
    )

    fun byId(id: String): AiProviderPreset =
        all.firstOrNull { it.id == id } ?: all.last()
}
