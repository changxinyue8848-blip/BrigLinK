package com.bubblelens.app.translate

enum class TranslationEngine {
    LOCAL,
    GOOGLE,
    DEEPL,
    DEEPSEEK,
    OPENAI_COMPATIBLE,
    ANTHROPIC,
}

enum class GoogleTranslationModel {
    STANDARD,
    LLM,
}

enum class DeepLEndpoint {
    FREE,
    PRO,
}

enum class TranslationEffort {
    LOW,
    MEDIUM,
    HIGH,
}
