package com.bubblelens.app.translate.offline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

class OfflineModelRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun acceptsSmallConfigFilesButRejectsTinyOnnxFiles() {
        val config = temporaryFolder.newFile("generation_config.json").apply {
            writeText("{}")
        }
        val onnx = temporaryFolder.newFile("encoder_model.onnx").apply {
            writeBytes(ByteArray(32))
        }

        assertTrue(OfflineModelRepository.isValidFile(config))
        assertFalse(OfflineModelRepository.isValidFile(onnx))
    }

    @Test
    fun acceptsSubstantialOnnxFile() {
        val onnx = temporaryFolder.newFile("decoder_model_merged.onnx")
        RandomAccessFile(onnx, "rw").use { it.setLength(1_000_001) }
        assertTrue(OfflineModelRepository.isValidFile(onnx))
    }

    @Test
    fun rejectsMissingFile() {
        assertFalse(
            OfflineModelRepository.isValidFile(
                File(temporaryFolder.root, "missing.onnx"),
            ),
        )
    }
}
