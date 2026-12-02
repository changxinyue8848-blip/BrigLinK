package com.bubblelens.app.translate

object ApiKeyValidation {
    fun isValid(value: String): Boolean =
        value.isNotBlank() && value.all { it.code in 0x21..0x7e }

    fun requireValid(value: String) {
        require(isValid(value)) {
            "API key contains non-ASCII characters or whitespace"
        }
    }
}
