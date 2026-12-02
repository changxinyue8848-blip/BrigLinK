package com.bubblelens.app.translate.offline

enum class OfflineBackend {
    ML_KIT,
    OPUS_MT,
    M2M_100,
    NLLB_200,
}

data class RemoteModelFile(
    val url: String,
    val outputName: String,
    val alternateUrl: String? = null,
    val sha256: String? = null,
) {
    fun downloadUrls(): List<String> =
        listOfNotNull(url, alternateUrl).distinct()
}

data class OfflineModelPack(
    val id: String,
    val title: String,
    val backend: OfflineBackend,
    val sourceCode: String? = null,
    val targetCode: String? = null,
    val estimatedBytes: Long,
    val licenseLabel: String,
    val sourceUrl: String,
    val files: List<RemoteModelFile> = emptyList(),
    val userImport: Boolean = false,
    val requiresLicenseAcceptance: Boolean = false,
) {
    val requiredFiles: List<String>
        get() = listOf(
            "config.json",
            "generation_config.json",
            "tokenizer.json",
            "encoder_model.onnx",
            "decoder_model_merged.onnx",
        )
}

object OfflineModelCatalog {
    const val ML_KIT_ID = "mlkit"
    const val AUTO_ID = "auto"

    private const val OPUS_EN_ZH_REPO = "Xenova/opus-mt-en-zh"
    private const val OPUS_ZH_EN_REPO = "Xenova/opus-mt-zh-en"
    private const val M2M_REPO = "Xenova/m2m100_418M"
    private const val NLLB_REPO = "Xenova/nllb-200-distilled-600M"

    val packs = listOf(
        opusPack(
            id = "opus_en_zh",
            title = "Opus-MT 英语 → 简体中文",
            repo = OPUS_EN_ZH_REPO,
            source = "en",
            target = "zh",
            encoderSha256 = "262c0319bd0d8a6570f287211bf962035788954f20697e022cd60aaf62209b9c",
            decoderSha256 = "84f71e0787bddb7e654dbf7235b56c429f13db4ee4c5a1f8d1cc347642a59604",
        ),
        opusPack(
            id = "opus_zh_en",
            title = "Opus-MT 简体中文 → 英语",
            repo = OPUS_ZH_EN_REPO,
            source = "zh",
            target = "en",
            encoderSha256 = "c285f52c59ae2dee7778050a805ce6af9d6e1579edd9d36e92cd68b58f61ca70",
            decoderSha256 = "cc632b896b0248fdf15a2cac2daa4c57cc99447810b58f781196dc962e21592f",
        ),
        OfflineModelPack(
            id = "m2m100",
            title = "M2M-100 多语种兜底",
            backend = OfflineBackend.M2M_100,
            estimatedBytes = 631_256_245L,
            licenseLabel = "MIT · M2M-100",
            sourceUrl = "https://huggingface.co/Xenova/m2m100_418M",
            files = modelFiles(
                repo = M2M_REPO,
                encoderFile = "encoder_model_quantized.onnx",
                decoderFile = "decoder_model_merged_quantized.onnx",
                encoderSha256 = "13a94e354a9140764eb81102d77d3ec6952d796e6f113c651eeb3c3443da0386",
                decoderSha256 = "007654bcabb6cea6fd3bde34ce933137b431330b3755781145d7b6906270b45a",
            ),
        ),
        OfflineModelPack(
            id = "nllb",
            title = "NLLB-200 用户自行安装",
            backend = OfflineBackend.NLLB_200,
            estimatedBytes = 894_626_254L,
            licenseLabel = "CC-BY-NC 4.0 · 仅限非商业用途",
            sourceUrl = "https://huggingface.co/facebook/nllb-200-distilled-600M",
            files = modelFiles(
                repo = NLLB_REPO,
                encoderFile = "encoder_model_quantized.onnx",
                decoderFile = "decoder_model_merged_quantized.onnx",
                encoderSha256 = "5cde664eacba07a62f198857ec6c06e09572b1ebb77c8137f1fa99ac604a3a28",
                decoderSha256 = "dd66608c2a4194e78f95548fa0e64f24302303698c5b09fa8e1f9e16ec00676b",
            ),
            userImport = true,
            requiresLicenseAcceptance = true,
        ),
    )

    fun byId(id: String): OfflineModelPack? = packs.firstOrNull { it.id == id }

    private fun opusPack(
        id: String,
        title: String,
        repo: String,
        source: String,
        target: String,
        encoderSha256: String,
        decoderSha256: String,
    ) = OfflineModelPack(
        id = id,
        title = title,
        backend = OfflineBackend.OPUS_MT,
        sourceCode = source,
        targetCode = target,
        estimatedBytes = 113_510_000L,
        licenseLabel = "CC-BY 4.0 · Helsinki-NLP / Xenova",
        sourceUrl = "https://huggingface.co/$repo",
        files = modelFiles(
            repo = repo,
            encoderFile = "encoder_model_int8.onnx",
            decoderFile = "decoder_model_merged_int8.onnx",
            encoderSha256 = encoderSha256,
            decoderSha256 = decoderSha256,
        ),
    )

    private fun modelFiles(
        repo: String,
        encoderFile: String,
        decoderFile: String,
        encoderSha256: String,
        decoderSha256: String,
    ): List<RemoteModelFile> {
        val base = "https://huggingface.co/$repo/resolve/main"
        val alternateBase = "https://hf-mirror.com/$repo/resolve/main"
        return listOf(
            RemoteModelFile(
                "$base/config.json",
                "config.json",
                "$alternateBase/config.json",
            ),
            RemoteModelFile(
                "$base/generation_config.json",
                "generation_config.json",
                "$alternateBase/generation_config.json",
            ),
            RemoteModelFile(
                "$base/tokenizer.json",
                "tokenizer.json",
                "$alternateBase/tokenizer.json",
            ),
            RemoteModelFile(
                "$base/onnx/$encoderFile",
                "encoder_model.onnx",
                "$alternateBase/onnx/$encoderFile",
                encoderSha256,
            ),
            RemoteModelFile(
                "$base/onnx/$decoderFile",
                "decoder_model_merged.onnx",
                "$alternateBase/onnx/$decoderFile",
                decoderSha256,
            ),
        )
    }
}
