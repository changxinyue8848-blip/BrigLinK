package com.bubblelens.app.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyValidationTest {
    @Test
    fun acceptsProviderStyleAsciiKey() {
        assertTrue(ApiKeyValidation.isValid("provider-test-key-123"))
    }

    @Test
    fun rejectsChineseTextWhitespaceAndControlCharacters() {
        assertFalse(ApiKeyValidation.isValid("sk-密钥"))
        assertFalse(ApiKeyValidation.isValid("sk-123 456"))
        assertFalse(ApiKeyValidation.isValid("sk-123\n456"))
    }
}
