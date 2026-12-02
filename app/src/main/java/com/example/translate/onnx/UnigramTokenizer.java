package com.example.translate.onnx;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unigram（SentencePiece）分词器，用于 Helsinki-NLP Opus-MT 系列模型。
 *
 * <p>实现 Hugging Face tokenizer.json 中 model.type == "Unigram" 的分词流程：</p>
 * <ol>
 *   <li>pre_tokenizer：按空白切分 + Metaspace（每个词前加 ▁）</li>
 *   <li>Unigram Viterbi：在拼接串上找总分数最高的切分</li>
 *   <li>post_processor：末尾追加 &lt;/s&gt;（eos）</li>
 * </ol>
 */
public class UnigramTokenizer {

    private final Map<String, Long> tokenToId = new HashMap<>();
    private final Map<String, Float> tokenToScore = new HashMap<>();
    private final Map<Long, String> idToToken = new HashMap<>();
    private long unkId;
    private long eosId;
    private long padId;
    private int maxTokenLen = 1;

    public UnigramTokenizer(String tokenizerJsonPath) throws IOException, JSONException {
        String content = new String(
                Files.readAllBytes(java.nio.file.Paths.get(tokenizerJsonPath)),
                StandardCharsets.UTF_8
        );
        JSONObject cfg = new JSONObject(content);

        JSONObject model = cfg.getJSONObject("model");
        JSONArray vocab = model.getJSONArray("vocab");
        for (int i = 0; i < vocab.length(); i++) {
            JSONArray entry = vocab.getJSONArray(i);
            String token = entry.getString(0);
            float score = (float) entry.getDouble(1);
            long id = i;
            tokenToId.put(token, id);
            tokenToScore.put(token, score);
            idToToken.put(id, token);
            maxTokenLen = Math.max(maxTokenLen, token.codePointCount(0, token.length()));
        }
        unkId = model.getLong("unk_id");

        // added_tokens 中识别 </s> 和 <pad>
        JSONArray addedTokens = cfg.optJSONArray("added_tokens");
        if (addedTokens != null) {
            for (int i = 0; i < addedTokens.length(); i++) {
                JSONObject t = addedTokens.getJSONObject(i);
                String contentStr = t.getString("content");
                long id = t.getLong("id");
                if ("</s>".equals(contentStr)) {
                    eosId = id;
                } else if ("<pad>".equals(contentStr)) {
                    padId = id;
                }
            }
        }
        // 兜底：从词表常见 id 推断
        if (!idToToken.containsKey(eosId) && tokenToId.containsKey("</s>")) {
            eosId = tokenToId.get("</s>");
        }
        if (!idToToken.containsKey(padId) && tokenToId.containsKey("<pad>")) {
            padId = tokenToId.get("<pad>");
        }
    }

    public long getUnkId() {
        return unkId;
    }

    public long getEosId() {
        return eosId;
    }

    public long getPadId() {
        return padId;
    }

    /**
     * 编码文本（含末尾 &lt;/s&gt;）。
     *
     * @return token id 序列（含 eos）
     */
    public long[] encode(String text) {
        List<String> words = new ArrayList<>();
        for (String w : text.trim().split("\\s+")) {
            if (!w.isEmpty()) {
                words.add("▁" + w);
            }
        }
        String s = String.join("", words);
        int[] cps = s.codePoints().toArray();
        int n = cps.length;

        double negInf = Double.NEGATIVE_INFINITY;
        double[] dp = new double[n + 1];
        int[] prev = new int[n + 1];
        Arrays.fill(dp, negInf);
        Arrays.fill(prev, -1);
        dp[0] = 0;

        for (int i = 0; i < n; i++) {
            if (dp[i] == negInf) {
                continue;
            }
            StringBuilder sb = new StringBuilder();
            int maxLen = Math.min(maxTokenLen, n - i);
            for (int len = 1; len <= maxLen; len++) {
                sb.appendCodePoint(cps[i + len - 1]);
                String tok = sb.toString();
                Float score = tokenToScore.get(tok);
                if (score != null) {
                    double nd = dp[i] + score;
                    if (nd > dp[i + len]) {
                        dp[i + len] = nd;
                        prev[i + len] = i;
                    }
                }
            }
        }

        // 回溯；无覆盖的字符用 <unk>
        List<Long> idsRev = new ArrayList<>();
        int pos = n;
        while (pos > 0) {
            int p = prev[pos];
            if (p >= 0) {
                String tok = new String(cps, p, pos - p);
                Long id = tokenToId.get(tok);
                idsRev.add(id != null ? id : unkId);
                pos = p;
            } else {
                idsRev.add(unkId);
                pos--;
            }
        }
        Collections.reverse(idsRev);
        idsRev.add(eosId);
        long[] out = new long[idsRev.size()];
        for (int i = 0; i < idsRev.size(); i++) {
            out[i] = idsRev.get(i);
        }
        return out;
    }

    /**
     * 解码 token id 序列为文本（Metaspace：▁ → 空格）。
     */
    public String decode(long[] ids, boolean skipSpecialTokens) {
        StringBuilder sb = new StringBuilder();
        for (long id : ids) {
            String t = idToToken.get(id);
            if (t == null) {
                continue;
            }
            if (skipSpecialTokens && (t.equals("</s>") || t.equals("<unk>") || t.equals("<pad>"))) {
                continue;
            }
            sb.append(t);
        }
        return sb.toString().replace("▁", " ").trim();
    }

    public String decode(List<Long> ids, boolean skipSpecialTokens) {
        long[] arr = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            arr[i] = ids.get(i);
        }
        return decode(arr, skipSpecialTokens);
    }
}
