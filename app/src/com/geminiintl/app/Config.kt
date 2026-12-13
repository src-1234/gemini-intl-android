package com.geminiintl.app

/**
 * 内置配置：API Key 在打包时注入 APK，应用界面不提供任何填写 / 查看入口。
 * 仅调用 Gemini 系列模型，不做跨厂商回落。
 */
object Config {
    const val BASE = "https://api.apibox.cc/v1"
    const val CHAT_ENDPOINT = BASE + "/chat/completions"
    const val MODELS_ENDPOINT = BASE + "/models"

    /** 打包时由 build.sh 注入真实 Key；仓库源码里保留占位符 */
    const val TOKEN = "__APIBOX_KEY__"

    /** 兜底模型列表（Key 实际可访问的 Gemini 通道），启动后会用 /models 动态刷新 */
    val FALLBACK_MODELS = arrayOf(
        "gemini-4-argon",
        "gemini-4-carbon",
        "gemini-4-hydrogen",
        "gemini-4-neon"
    )

    /** 默认模型优先级：能拿到 2.0 Flash 就用它，否则按可用列表取第一个 Gemini */
    val PREFERRED = arrayOf(
        "gemini-2.0-flash",
        "gemini-2.0-flash-001",
        "gemini-2.5-flash",
        "gemini-flash-latest"
    )

    const val SYSTEM_PROMPT =
        "You are Gemini, Google's large language model. " +
        "Answer in the same language the user writes in. " +
        "Be clear, friendly and substantive; use short paragraphs or lists when helpful."

    fun hasToken(): Boolean = TOKEN.isNotEmpty() && !TOKEN.startsWith("__")
}
