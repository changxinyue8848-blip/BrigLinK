package com.example.translate.onnx;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Marian/Opus-MT 模型配置（config.json + generation_config.json 合并读取）。
 */
public class ModelConfig extends HashMap<String, Object> {

    public ModelConfig(String configJsonPath, String generationConfigJsonPath) {
        loadJson(configJsonPath);
        loadJson(generationConfigJsonPath);
        autoConfig();
    }

    private void autoConfig() {
        Config_putIfAbsent("max_length", 512);
        Config_putIfAbsent("num_beams", 6);
        Config_putIfAbsent("do_sample", false);
        Config_putIfAbsent("use_cache", true);
        Config_putIfAbsent("temperature", 1.0);
        Config_putIfAbsent("top_k", 50);
        Config_putIfAbsent("top_p", 1.0);
        Config_putIfAbsent("repetition_penalty", 1.0);
        Config_putIfAbsent("length_penalty", 1.0);
        Config_putIfAbsent("no_repeat_ngram_size", 0);
        Config_putIfAbsent("early_stopping", false);
    }

    public void Config_putIfAbsent(String key, Object defaultValue) {
        if (!containsKey(key)) {
            put(key, defaultValue);
        }
    }

    /** 读取配置：key 存在且值非 null 时返回真实值，否则返回默认值。 */
    public Object Config_get(String key, Object defaultValue) {
        Object v = get(key);
        return v != null ? v : defaultValue;
    }

    /** 读取整数配置（兼容 JSON 中 Integer / Long / Double 三种形态）。 */
    public int Config_getInt(String key, int defaultValue) {
        Object v = Config_get(key, null);
        if (v instanceof Number n) {
            return n.intValue();
        }
        return defaultValue;
    }

    private static Object toJavaObject(Object json) throws JSONException {
        if (json == null) {
            return null;
        }
        if (json instanceof JSONObject jo) {
            Map<String, Object> map = new HashMap<>();
            Iterator<String> keys = jo.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                map.put(k, toJavaObject(jo.get(k)));
            }
            return map;
        }
        if (json instanceof JSONArray ja) {
            java.util.List<Object> list = new java.util.ArrayList<>();
            for (int i = 0; i < ja.length(); i++) {
                list.add(toJavaObject(ja.get(i)));
            }
            return list;
        }
        return json;
    }

    private void loadJson(String jsonPath) {
        try {
            String content = new String(Files.readAllBytes(java.nio.file.Paths.get(jsonPath)), StandardCharsets.UTF_8);
            JSONObject src = new JSONObject(content);
            Iterator<String> keys = src.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                put(k, toJavaObject(src.get(k)));
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Failed to load config json: " + jsonPath, e);
        }
    }
}
