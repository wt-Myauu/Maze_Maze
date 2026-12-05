package com.example.maze_maze;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 검색어 맞추기 (검색 화면 · 검색 결과 화면이 같이 씀)
 *
 * - 조합 이름, 또는 들어간 제품의 한국어 · 일본어 이름에 검색어가 들어 있으면 통과
 * - 띄어쓰기 · 대소문자 무시 ("몽고 탄멘" = "몽고탄멘")
 * - 한 글자 칠 때마다 찾기 때문에, 아직 조합 중인 끝 자모("몽ㄱ" 의 ㄱ)는 빼고 찾음
 * - 초성만 쳐도 찾음 ("ㅁㄱㅌㅁ" → 몽고탄멘)
 */
public final class SearchMatch {

    private static final char[] CHOSUNG = {
            'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
            'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'};

    private SearchMatch() {
    }

    /** 띄어쓰기를 없애고 소문자로 */
    public static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 글자 여러 개 중 하나라도 검색어가 들어 있으면 true (검색어가 없으면 true)
     * 제품 추가의 '다른 사용자가 올린 제품에서 찾기' 에서 한국어 · 일본어 이름에 씀
     */
    public static boolean matchesAny(String keyword, String... texts) {
        String key = normalize(keyword);
        if (key.isEmpty()) {
            return true;
        }
        boolean chosungOnly = isAllJamo(key);
        if (!chosungOnly) {
            while (!key.isEmpty() && isJamo(key.charAt(key.length() - 1))) {
                key = key.substring(0, key.length() - 1);
            }
            if (key.isEmpty()) {
                return true;
            }
        }
        for (String text : texts) {
            if (hit(text, key, chosungOnly)) {
                return true;
            }
        }
        return false;
    }

    /** 검색어가 없으면 통과 */
    @SuppressWarnings("unchecked")
    public static boolean matches(DocumentSnapshot doc, String keyword) {
        String key = normalize(keyword);
        if (key.isEmpty()) {
            return true;
        }
        boolean chosungOnly = isAllJamo(key);
        if (!chosungOnly) {
            // 끝에 남은 조합 중 자모는 떼고 찾기 ("몽ㄱ" → "몽")
            while (!key.isEmpty() && isJamo(key.charAt(key.length() - 1))) {
                key = key.substring(0, key.length() - 1);
            }
            if (key.isEmpty()) {
                return true;
            }
        }
        if (hit(doc.getString("title"), key, chosungOnly)) {
            return true;
        }
        List<Map<String, Object>> products = (List<Map<String, Object>>) doc.get("products");
        if (products != null) {
            for (Map<String, Object> p : products) {
                if (hit((String) p.get("name"), key, chosungOnly) || hit((String) p.get("nameJp"), key, chosungOnly)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hit(String text, String key, boolean chosungOnly) {
        String t = normalize(text);
        return chosungOnly ? chosungOf(t).contains(key) : t.contains(key);
    }

    /** "몽고탄멘" → "ㅁㄱㅌㅁ" (한글이 아닌 글자는 그대로) */
    static String chosungOf(String text) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= '가' && c <= '힣') {
                sb.append(CHOSUNG[(c - '가') / (21 * 28)]);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 한글 낱자모 (ㄱ ~ ㅣ) */
    private static boolean isJamo(char c) {
        return c >= 'ㄱ' && c <= 'ㅣ';
    }

    private static boolean isAllJamo(String s) {
        for (char c : s.toCharArray()) {
            if (!isJamo(c) || c >= 'ㅏ') {
                return false;
            }
        }
        return !s.isEmpty();
    }
}
