# Adding an offline model pack

Offline model weights stay outside Git. The catalog contains only metadata and download
locations.

## Catalog entry

Edit
`app/src/main/java/com/bubblelens/app/translate/offline/OfflineModelCatalog.kt` and add an
`OfflineModelPack` with:

- A stable reverse-DNS or architecture-specific `id`
- Display title and source/target language pair
- Backend type (`OPUS_MT`, `M2M_100` or `NLLB_200`)
- Official source page and license label
- Estimated download size
- One official and one mirror URL when available
- SHA-256 checksums for ONNX weights
- License acceptance requirements

Every pack directory must produce these normalized files:

```text
config.json
generation_config.json
tokenizer.json
encoder_model.onnx
decoder_model_merged.onnx
```

## Contribution checklist

1. Confirm redistribution and commercial-use rights. If redistribution is not allowed,
   keep the pack user-imported or user-downloaded only.
2. Verify the tokenizer type and ONNX input/output names.
3. Test a short sentence and a realistic long paragraph on a physical device.
4. Verify SHA-256 rejection for a corrupted file.
5. Verify official-source failure falls back to the mirror.
6. Confirm the app records actual storage growth after download.
7. Document the license and source in `THIRD_PARTY_LICENSES.md`.

NLLB-200 weights commonly use CC-BY-NC 4.0. Do not host or distribute those weights from
the project unless the legal basis is explicit.
