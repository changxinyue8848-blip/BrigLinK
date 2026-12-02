package com.example.translate.onnx;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.util.HashMap;
import java.util.Map;

/**
 * Opus-MT encoder（encoder_model.onnx，CPU 推理）。
 */
public class MarianEncoder extends TensorBase {

    private volatile OrtSession session;
    private final String modelPath;

    public MarianEncoder(OrtEnvironment env, String encoderOnnxPath) {
        super(env);
        this.modelPath = encoderOnnxPath;
    }

    public HashMap<String, OnnxTensor> predict(OnnxTensor inputIds, OnnxTensor attentionMask) throws OrtException {
        OrtSession ortSession = getSession();
        HashMap<String, OnnxTensor> inputs = new HashMap<>();
        for (String name : ortSession.getInputNames()) {
            if ("input_ids".equals(name)) {
                inputs.put(name, inputIds);
            } else if ("attention_mask".equals(name)) {
                inputs.put(name, attentionMask);
            }
        }
        OrtSession.Result result = ortSession.run(inputs);
        HashMap<String, OnnxTensor> outputs = new HashMap<>();
        OnnxValue value = result.get(0);
        outputs.put("last_hidden_state", (OnnxTensor) value);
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
                        throw new RuntimeException("Failed to create encoder session for " + modelPath, e);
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
