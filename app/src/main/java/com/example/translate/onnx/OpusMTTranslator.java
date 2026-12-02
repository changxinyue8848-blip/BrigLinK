package com.example.translate.onnx;

import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Opus-MT（Helsinki-NLP MarianMT）ONNX 翻译器。
 *
 * <p>单语言对 encoder-decoder + beam search 解码。解码循环参考
 * nwdxlgzs/M2M100_418M_ONNX_Java_AndroidCoreCode 的 Polyglots，差异点：</p>
 * <ul>
 *   <li>Unigram（SentencePiece）分词，无源语言 token 前缀</li>
 *   <li>decoder 起始 token 取 config 的 decoder_start_token_id</li>
 *   <li>屏蔽 pad token（对应 config 的 bad_words_ids）</li>
 * </ul>
 */
public class OpusMTTranslator implements AutoCloseable {

    private final UnigramTokenizer tokenizer;
    private final MarianEncoder encoder;
    private final MarianDecoder decoder;
    private final ModelConfig config;

    public OpusMTTranslator(OrtEnvironment ortEnv, String modelDir) throws IOException, org.json.JSONException {
        tokenizer = new UnigramTokenizer(java.nio.file.Paths.get(modelDir, "tokenizer.json").toString());
        encoder = new MarianEncoder(ortEnv, java.nio.file.Paths.get(modelDir, "encoder_model.onnx").toString());
        decoder = new MarianDecoder(ortEnv, java.nio.file.Paths.get(modelDir, "decoder_model_merged.onnx").toString());
        config = new ModelConfig(
                java.nio.file.Paths.get(modelDir, "config.json").toString(),
                java.nio.file.Paths.get(modelDir, "generation_config.json").toString());
    }

    private void addPastKeyValues(HashMap<String, OnnxTensor> decoderFeedPast,
                                  HashMap<String, OnnxTensor> pastKeyValues,
                                  long batchSize) throws OrtException {
        if (pastKeyValues != null && !pastKeyValues.isEmpty()) {
            for (Map.Entry<String, OnnxTensor> entry : pastKeyValues.entrySet()) {
                OnnxTensor value = entry.getValue();
                if (value != null && !value.isClosed()) {
                    decoderFeedPast.put(entry.getKey(), value);
                }
            }
        } else {
            int numDecoderLayers = config.Config_getInt("decoder_layers", 6);
            int numDecoderHeads = config.Config_getInt("decoder_attention_heads", 8);
            int dModel = config.Config_getInt("d_model", 512);
            int decoderDimKv = dModel / numDecoderHeads;
            int numEncoderHeads = config.Config_getInt("encoder_attention_heads", 8);
            int encoderDimKv = dModel / numEncoderHeads;

            long[] encoderDims = new long[]{batchSize, numEncoderHeads, 0, encoderDimKv};
            long[] decoderDims = new long[]{batchSize, numDecoderHeads, 0, decoderDimKv};

            for (int i = 0; i < numDecoderLayers; i++) {
                decoderFeedPast.put(String.format(Locale.ROOT, "past_key_values.%d.encoder.key", i),
                        decoder.zeros(encoderDims, OnnxJavaType.FLOAT));
                decoderFeedPast.put(String.format(Locale.ROOT, "past_key_values.%d.encoder.value", i),
                        decoder.zeros(encoderDims, OnnxJavaType.FLOAT));
                decoderFeedPast.put(String.format(Locale.ROOT, "past_key_values.%d.decoder.key", i),
                        decoder.zeros(decoderDims, OnnxJavaType.FLOAT));
                decoderFeedPast.put(String.format(Locale.ROOT, "past_key_values.%d.decoder.value", i),
                        decoder.zeros(decoderDims, OnnxJavaType.FLOAT));
            }
        }
    }

    private static void closeMapTensors(HashMap<String, OnnxTensor> map) {
        if (map == null || map.isEmpty()) {
            return;
        }
        for (OnnxTensor tensor : map.values()) {
            if (tensor != null && !tensor.isClosed()) {
                try {
                    tensor.close();
                } catch (Exception ignored) {
                    // ignore
                }
            }
        }
        map.clear();
    }

    public String translate(String srcText, int maxLength) throws OrtException {
        int numBeams = config.Config_getInt("num_beams", 6);
        int topK = config.Config_getInt("top_k", 50);
        return translate(srcText, maxLength, numBeams, topK);
    }

    public String translate(String srcText, int maxLength, int numBeams, int topK) throws OrtException {
        if (maxLength > 512) {
            throw new IllegalArgumentException("max_length > 512 not supported");
        }
        long[] inputIdsArray = tokenizer.encode(srcText);
        long[][] inputIds = new long[][]{inputIdsArray};
        long[][] attentionMask = new long[][]{new long[inputIdsArray.length]};
        java.util.Arrays.fill(attentionMask[0], 1L);

        long decoderStartId = config.Config_getInt("decoder_start_token_id",
                Math.toIntExact(tokenizer.getPadId()));
        long padId = tokenizer.getPadId();
        long eosId = tokenizer.getEosId();

        OnnxTensor inputIdsTensor = null;
        OnnxTensor attentionMaskTensor = null;
        OnnxTensor lastHiddenStateTensor = null;
        OnnxTensor expandedEncoderOutput = null;
        OnnxTensor expandedAttentionMask = null;
        List<Beam> beams = new ArrayList<>();
        List<OnnxTensor> lastDecoderKv1 = new ArrayList<>();
        List<OnnxTensor> lastDecoderKv2 = new ArrayList<>();
        HashMap<String, OnnxTensor> encoderPastKeyValues = null;
        ArrayList<Long> initialInput = new ArrayList<>();
        initialInput.add(decoderStartId);
        try {
            inputIdsTensor = encoder.createLikeArray(inputIds, OnnxJavaType.INT64);
            attentionMaskTensor = encoder.createLikeArray(attentionMask, OnnxJavaType.INT64);
            HashMap<String, OnnxTensor> encoderOutputs = encoder.predict(inputIdsTensor, attentionMaskTensor);
            lastHiddenStateTensor = encoderOutputs.get("last_hidden_state");
            beams.add(new Beam(initialInput, 0.0f));

            long[] encoderShape = lastHiddenStateTensor.getInfo().getShape();
            long[] expandedEncoderShape = new long[]{encoderShape[0] * numBeams, encoderShape[1], encoderShape[2]};
            expandedEncoderOutput = encoder.expand(lastHiddenStateTensor, expandedEncoderShape);
            long[] attentionMaskShape = attentionMaskTensor.getInfo().getShape();
            long[] expandedAttentionMaskShape = new long[]{attentionMaskShape[0] * numBeams, attentionMaskShape[1]};
            expandedAttentionMask = encoder.expand(attentionMaskTensor, expandedAttentionMaskShape);

            for (int step = 0; step < maxLength; step++) {
                List<Beam> nextBeams = new ArrayList<>();
                for (Beam beam : beams) {
                    if (beam.isFinished()) {
                        nextBeams.add(beam);
                        continue;
                    }
                    OnnxTensor decoderInput = null;
                    try {
                        ArrayList<Long> decoderTokens = step == 0
                                ? beam.getSequence()
                                : new ArrayList<>(Collections.singletonList(
                                        beam.getSequence().get(beam.getSequence().size() - 1)));
                        decoderInput = decoder.tokens2Tensor(decoderTokens);
                        long[] decoderInputShape = decoderInput.getInfo().getShape();
                        long[] expandedDecoderInputShape =
                                new long[]{decoderInputShape[0] * numBeams, decoderInputShape[1]};
                        OnnxTensor expandedDecoderInput = encoder.expand(decoderInput, expandedDecoderInputShape);
                        decoderInput.close();
                        decoderInput = expandedDecoderInput;

                        HashMap<String, OnnxTensor> pastKeyValues = new HashMap<>();
                        if (step == 0) {
                            addPastKeyValues(pastKeyValues, null, decoderInput.getInfo().getShape()[0]);
                        } else {
                            if (encoderPastKeyValues != null) {
                                for (Map.Entry<String, OnnxTensor> entry : encoderPastKeyValues.entrySet()) {
                                    if (entry.getKey().contains(".encoder.")) {
                                        pastKeyValues.put(entry.getKey(), entry.getValue());
                                    }
                                }
                            }
                            addPastKeyValues(pastKeyValues, beam.getPastKeyValues(), decoderInput.getInfo().getShape()[0]);
                        }

                        HashMap<String, OnnxTensor> decoderOutputs;
                        try {
                            decoderOutputs = decoder.predict(
                                    decoderInput, expandedAttentionMask, expandedEncoderOutput,
                                    step > 0, pastKeyValues);
                        } catch (OrtException error) {
                            StringBuilder pastShapes = new StringBuilder();
                            for (Map.Entry<String, OnnxTensor> entry : pastKeyValues.entrySet()) {
                                if (entry.getKey().contains(".decoder.") &&
                                        !entry.getValue().isClosed()) {
                                    pastShapes.append(entry.getKey()).append('=')
                                            .append(java.util.Arrays.toString(
                                                    entry.getValue().getInfo().getShape()))
                                            .append(' ');
                                }
                            }
                            throw new IllegalStateException("Decoder step " + step +
                                    ", sequence=" + beam.getSequence().size() +
                                    ", input=" + java.util.Arrays.toString(
                                            decoderInput.getInfo().getShape()) +
                                    ", past={" + pastShapes + "}", error);
                        }

                        OnnxTensor logitsTensor = decoderOutputs.get("logits");
                        float[][][] logits = (float[][][]) logitsTensor.getValue();
                        float[] nextTokenLogits = logits[0][logits[0].length - 1];

                        if (step == 0) {
                            encoderPastKeyValues = new HashMap<>();
                            for (Map.Entry<String, OnnxTensor> entry : decoderOutputs.entrySet()) {
                                String key = entry.getKey();
                                if (key.startsWith("present.") && key.contains(".encoder.")) {
                                    String pastKey = key.replace("present.", "past_key_values.");
                                    encoderPastKeyValues.put(pastKey, entry.getValue());
                                }
                            }
                        } else {
                            for (Map.Entry<String, OnnxTensor> entry : decoderOutputs.entrySet()) {
                                String key = entry.getKey();
                                if (key.startsWith("present.") && key.contains(".encoder.")) {
                                    entry.getValue().close();
                                }
                            }
                        }

                        // 屏蔽 pad token（对应 config.bad_words_ids）
                        if (padId >= 0 && padId < nextTokenLogits.length) {
                            nextTokenLogits[(int) padId] = Float.NEGATIVE_INFINITY;
                        }

                        float[] probs = TensorBase.softmax(nextTokenLogits);
                        int[] topkIndices = TensorBase.topK(probs, topK);

                        HashMap<String, OnnxTensor> newPast = new HashMap<>();
                        for (Map.Entry<String, OnnxTensor> entry : decoderOutputs.entrySet()) {
                            String key = entry.getKey();
                            if (key.startsWith("present.")) {
                                String pastKey = key.replace("present.", "past_key_values.");
                                if (!pastKey.contains(".encoder.")) {
                                    newPast.put(pastKey, entry.getValue());
                                    if (step % 2 == 0) {
                                        lastDecoderKv1.add(entry.getValue());
                                    } else {
                                        lastDecoderKv2.add(entry.getValue());
                                    }
                                }
                            } else if (!"logits".equals(key)) {
                                entry.getValue().close();
                            }
                        }
                        logitsTensor.close();

                        for (int idx : topkIndices) {
                            ArrayList<Long> newSequence = new ArrayList<>(beam.getSequence());
                            newSequence.add((long) idx);
                            float newScore = beam.getScore() + (float) Math.log(probs[idx]);
                            HashMap<String, OnnxTensor> beamPast = new HashMap<>(newPast);
                            nextBeams.add(new Beam(newSequence, newScore, beamPast, eosId));
                        }
                    } finally {
                        if (decoderInput != null && !decoderInput.isClosed()) {
                            decoderInput.close();
                        }
                    }
                }

                for (Beam beam : beams) {
                    if (!nextBeams.contains(beam)) {
                        beam.close();
                    }
                }
                if (step % 2 == 0) {
                    for (OnnxTensor tensor : lastDecoderKv2) {
                        if (!tensor.isClosed()) {
                            tensor.close();
                        }
                    }
                    lastDecoderKv2.clear();
                } else {
                    for (OnnxTensor tensor : lastDecoderKv1) {
                        if (!tensor.isClosed()) {
                            tensor.close();
                        }
                    }
                    lastDecoderKv1.clear();
                }

                beams = selectTopBeams(nextBeams, numBeams);
                boolean allFinished = true;
                for (Beam beam : beams) {
                    if (!beam.isFinished()) {
                        allFinished = false;
                        break;
                    }
                }
                if (allFinished) {
                    break;
                }
            }

            Beam bestBeam = beams.get(0);
            for (Beam beam : beams) {
                if (beam.getScore() > bestBeam.getScore()) {
                    bestBeam = beam;
                }
            }
            return tokenizer.decode(bestBeam.getSequence(), true);
        } finally {
            closeQuietly(inputIdsTensor);
            closeQuietly(attentionMaskTensor);
            closeQuietly(lastHiddenStateTensor);
            closeQuietly(expandedEncoderOutput);
            closeQuietly(expandedAttentionMask);
            for (Beam beam : beams) {
                beam.close();
            }
            if (encoderPastKeyValues != null) {
                closeMapTensors(encoderPastKeyValues);
            }
        }
    }

    private static void closeQuietly(OnnxTensor tensor) {
        if (tensor != null && !tensor.isClosed()) {
            try {
                tensor.close();
            } catch (Exception ignored) {
                // ignore
            }
        }
    }

    class Beam {
        private final ArrayList<Long> sequence;
        private final float score;
        private HashMap<String, OnnxTensor> pastKeyValues;
        private final boolean finished;

        Beam(ArrayList<Long> sequence, float score) {
            this.sequence = sequence;
            this.score = score;
            this.pastKeyValues = null;
            this.finished = false;
        }

        Beam(ArrayList<Long> sequence, float score, HashMap<String, OnnxTensor> pastKeyValues, long eosId) {
            this.sequence = sequence;
            this.score = score;
            this.pastKeyValues = pastKeyValues;
            this.finished = sequence.get(sequence.size() - 1) == eosId;
        }

        void close() {
            if (pastKeyValues != null) {
                closeMapTensors(pastKeyValues);
                pastKeyValues = null;
            }
        }

        boolean isFinished() {
            return finished;
        }

        ArrayList<Long> getSequence() {
            return sequence;
        }

        float getScore() {
            return score;
        }

        HashMap<String, OnnxTensor> getPastKeyValues() {
            return pastKeyValues;
        }
    }

    private static List<Beam> selectTopBeams(List<Beam> beams, int numBeams) {
        Collections.sort(beams, new Comparator<Beam>() {
            @Override
            public int compare(Beam a, Beam b) {
                return Float.compare(b.getScore(), a.getScore());
            }
        });
        return beams.subList(0, Math.min(numBeams, beams.size()));
    }

    @Override
    public void close() {
        encoder.close();
        decoder.close();
    }
}
