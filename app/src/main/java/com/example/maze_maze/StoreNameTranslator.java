package com.example.maze_maze;

import android.util.Log;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * [beta] 일본 매장 지점명 → 한국어 (근처 매장 찾기 목록에서 사용)
 *
 * 1. 규칙: 정해 둔 체인 이름은 표로 정확하게 바꿈 (セブン-イレブン → 세븐일레븐)
 * 2. 번역: 남은 부분(동네 · 역 이름 등)은 Google ML Kit 로 일본어 → 한국어 번역
 *    - 휴대폰 안에서 번역 (무료, API 키 없음). 처음 한 번 번역 모델(약 30MB)을 내려받음
 *    - 모델을 아직 못 받았거나 번역이 실패하면 1번 결과만 씀
 *
 * 예: "セブン-イレブン 渋谷道玄坂店" → 규칙 "세븐일레븐" + 번역 "시부야 도겐자카점"
 */
public final class StoreNameTranslator {

    private StoreNameTranslator() {
    }

    private static final String TAG = "MazeNearby";

    /** 체인 이름 표 (앞에서부터 찾음: 긴 이름을 먼저) */
    private static final Map<String, String> CHAINS = new LinkedHashMap<>();

    static {
        CHAINS.put("セブン-イレブン", "세븐일레븐");
        CHAINS.put("セブンイレブン", "세븐일레븐");
        CHAINS.put("ナチュラルローソン", "내추럴 로손");
        CHAINS.put("ローソンストア100", "로손 스토어 100");
        CHAINS.put("ローソン", "로손");
        CHAINS.put("ファミリーマート", "패밀리마트");
        CHAINS.put("ミニストップ", "미니스톱");
        CHAINS.put("デイリーヤマザキ", "데일리 야마자키");
        CHAINS.put("ニューデイズ", "뉴데이즈");
        CHAINS.put("NewDays", "뉴데이즈");
        CHAINS.put("MEGAドン・キホーテ", "메가 돈키호테");
        CHAINS.put("ドン・キホーテ", "돈키호테");
        CHAINS.put("まいばすけっと", "마이바스켓");
        CHAINS.put("成城石井", "세이조이시이");
        CHAINS.put("イオン", "이온");
        CHAINS.put("ライフ", "라이프");
        CHAINS.put("西友", "세이유");
        CHAINS.put("イトーヨーカドー", "이토요카도");
        CHAINS.put("マルエツ", "마루에츠");
        CHAINS.put("東急ストア", "도큐스토어");
        CHAINS.put("ダイソー", "다이소");
        CHAINS.put("無印良品", "무인양품");
    }

    /** 일본어 → 한국어 번역기 (한 번 만들어서 계속 씀) */
    private static Translator translator;

    /** 체인 이름 + 나머지(일본어)로 나눈 결과 */
    private static final class Split {
        final String chainKo;   // 바꾼 체인 이름 (없으면 "")
        final String rest;      // 번역할 나머지 (없으면 "")

        Split(String chainKo, String rest) {
            this.chainKo = chainKo;
            this.rest = rest;
        }
    }

    private static Split split(String name) {
        for (Map.Entry<String, String> e : CHAINS.entrySet()) {
            int i = name.indexOf(e.getKey());
            if (i >= 0) {
                String rest = (name.substring(0, i) + " " + name.substring(i + e.getKey().length())).trim();
                return new Split(e.getValue(), rest);
            }
        }
        return new Split("", name.trim());
    }

    /** 1번(규칙)만 적용한 이름: 체인 이름을 바꾸고, 끝의 '店' 은 '점' 으로 (바로 보여 주는 용도) */
    public static String byRule(String name) {
        Split s = split(name);
        String rest = s.rest.replaceAll("店$", "점").replaceAll("[()（）]", " ").replaceAll("\\s+", " ").trim();
        return (s.chainKo + " " + rest).trim();
    }

    /** 일본어 글자(가나 · 한자)가 남아 있는지 */
    private static boolean hasJapanese(String text) {
        return text.codePoints().anyMatch(c ->
                (c >= 0x3040 && c <= 0x30FF) || (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF));
    }

    /**
     * 1번 + 2번: 체인 이름은 표로, 나머지는 ML Kit 로 번역해서 done 에 넘김 (화면 스레드에서 불림)
     * - 번역할 것이 없거나 실패하면 byRule 결과를 넘김
     */
    public static void translate(String name, Consumer<String> done) {
        Split s = split(name);
        String rest = s.rest.replaceAll("[()（）]", " ").replaceAll("\\s+", " ").trim();
        if (rest.isEmpty() || !hasJapanese(rest)) {
            done.accept(byRule(name));
            return;
        }
        Translator t = translator();
        t.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        throw task.getException();
                    }
                    return t.translate(rest);
                })
                .addOnSuccessListener(ko -> done.accept((s.chainKo + " " + ko).replaceAll("\\s+", " ").trim()))
                .addOnFailureListener(e -> {
                    Log.w(TAG, "지점명 번역 실패, 규칙 결과로: " + name, e);
                    done.accept(byRule(name));
                });
    }

    private static synchronized Translator translator() {
        if (translator == null) {
            translator = Translation.getClient(new TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.JAPANESE)
                    .setTargetLanguage(TranslateLanguage.KOREAN)
                    .build());
        }
        return translator;
    }
}
