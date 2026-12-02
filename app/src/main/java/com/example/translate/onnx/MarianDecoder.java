package com.example.translate.onnx;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.util.HashMap;
import java.util.Map;

/**
 * Opus-MT decoder（decoder_model_merged.onnx，带 past_key_values 缓存，CPU 推理）。
 */
public class MarianDecoder extends TensorBase {

    private volatile OrtSession session;
    private final String modelPath;

    public MarianDecoder(OrtEnvironment env, String decoderOnnxPath) {
        super(env);
        this.modelPath = decoderOnnxPath;
    }

    public HashMap<String, OnnxTensor> predict(OnnxTensor inputIds,
                                               OnnxTensor encoderAttentionMask,
                                               OnnxTensor encoderHiddenStates,
                                               boolean useCacheBranch,
                                               HashMap<String, OnnxTensor> pastKeyValues) throws OrtException {
        OrtSession ortSession = getSession();
        HashMap<String, OnnxTensor> inputs = new HashMap<>();
        OnnxTensor useCacheBranchTensor = createLikeArray(new boolean[]{useCacheBranch});
        for (String name : ortSession.getInputNames()) {
            if ("input_ids".equals(name)) {
                inputs.put(name, inputIds);
            } else if ("encoder_attention_mask".equals(name)) {
                inputs.put(name, encoderAttentionMask);
            } else if ("use_cache_branch".equals(name)) {
                inputs.put(name, useCacheBranchTensor);
            } else if ("encoder_hidden_states".equals(name)) {
                inputs.put(name, encoderHiddenStates);
            } else {
                OnnxTensor past = pastKeyValues.get(name);
                if (past != null && !past.isClosed()) {
                    inputs.put(name, past);
                }
            }
        }
        OrtSession.Result result = ortSession.run(inputs);
        HashMap<String, OnnxTensor> outputs = new HashMap<>();
        for (Map.Entry<String, OnnxValue> entry : result) {
            String name = entry.getKey();
            OnnxValue value = entry.getValue();
            if (value instanceof OnnxTensor) {
                outputs.put(name, (OnnxTensor) value);
            } else {
                value.close();
            }
        }
        useCacheBranchTensor.close();
        return outputs;
    }

    private OrtSession getSession() {
        if (session == null) {
            synchronized (this) {
                if (session == null) {
                    try {
                        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
                        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
                        options.addCPU(true);
                        session = ortEnv.createSession(modelPath, options);
                    } catch (Exception e) {
                        throw new RuntimeException("Failed to create decoder session for " + modelPath, e);
                    }
                }
            }
        }
        return session;
    }

    public void close() {
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
            session = null;
        }
    }
}
