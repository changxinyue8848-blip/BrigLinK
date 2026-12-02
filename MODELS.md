# Model sources and licenses

BubbleLens does not bundle Opus-MT, M2M-100 or NLLB-200 weights in the APK. The application downloads distributable packs on demand or imports a model package selected by the user.

| Pack | Upstream model | License | Commercial use | Distribution |
| --- | --- | --- | --- | --- |
| Opus-MT English → Chinese | [Helsinki-NLP/opus-mt-en-zh](https://huggingface.co/Helsinki-NLP/opus-mt-en-zh), ONNX conversion by [Xenova](https://huggingface.co/Xenova/opus-mt-en-zh) | CC-BY 4.0 | Allowed with attribution | Downloaded by the app from the model repository |
| Opus-MT Chinese → English | [Helsinki-NLP/opus-mt-zh-en](https://huggingface.co/Helsinki-NLP/opus-mt-zh-en), ONNX conversion by [Xenova](https://huggingface.co/Xenova/opus-mt-zh-en) | CC-BY 4.0 | Allowed with attribution | Downloaded by the app from the model repository |
| M2M-100 418M | [facebook/m2m100_418M](https://huggingface.co/facebook/m2m100_418M), ONNX conversion by [Xenova](https://huggingface.co/Xenova/m2m100_418M) | MIT | Allowed | Downloaded by the app from the model repository |
| NLLB-200 distilled 600M | [facebook/nllb-200-distilled-600M](https://huggingface.co/facebook/nllb-200-distilled-600M), ONNX conversion by [Xenova](https://huggingface.co/Xenova/nllb-200-distilled-600M) | CC-BY-NC 4.0 | Not allowed | User-initiated download or ZIP import; never hosted or bundled by this project |

The ONNX inference code is adapted from:

- `nwdxlgzs/M2M100_418M_ONNX_Java_AndroidCoreCode` (MIT)
- `wuyuan/opusmt-translate` (MIT), which also builds on the project above

The model card and upstream training-data terms must be reviewed separately. This file is not legal advice.

## ONNX file verification

The app verifies SHA-256 before activating downloaded ONNX weights:

| Model | File | SHA-256 |
| --- | --- | --- |
| Opus-MT en→zh | encoder_model.onnx | `262c0319bd0d8a6570f287211bf962035788954f20697e022cd60aaf62209b9c` |
| Opus-MT en→zh | decoder_model_merged.onnx | `84f71e0787bddb7e654dbf7235b56c429f13db4ee4c5a1f8d1cc347642a59604` |
| Opus-MT zh→en | encoder_model.onnx | `c285f52c59ae2dee7778050a805ce6af9d6e1579edd9d36e92cd68b58f61ca70` |
| Opus-MT zh→en | decoder_model_merged.onnx | `cc632b896b0248fdf15a2cac2daa4c57cc99447810b58f781196dc962e21592f` |
| M2M-100 | encoder_model.onnx | `13a94e354a9140764eb81102d77d3ec6952d796e6f113c651eeb3c3443da0386` |
| M2M-100 | decoder_model_merged.onnx | `007654bcabb6cea6fd3bde34ce933137b431330b3755781145d7b6906270b45a` |
| NLLB-200 | encoder_model.onnx | `5cde664eacba07a62f198857ec6c06e09572b1ebb77c8137f1fa99ac604a3a28` |
| NLLB-200 | decoder_model_merged.onnx | `dd66608c2a4194e78f95548fa0e64f24302303698c5b09fa8e1f9e16ec00676b` |
