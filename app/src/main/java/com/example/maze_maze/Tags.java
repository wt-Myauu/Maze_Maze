package com.example.maze_maze;

import java.util.Arrays;
import java.util.List;

/**
 * 맛 · 상황 · 조리 방법 태그 목록 (각 10개, 한곳에서 관리)
 *
 * - 여기 적힌 한국어가 Firestore combos.tags 에 저장되는 값 (필터 · 검색이 이 값으로 비교)
 * - 화면 글자는 Labels.of 로 지금 언어(values / values-ja)의 글자로 바뀜
 * - 조합 등록 · 필터 · 검색 화면의 태그 칩은 이 목록으로 만들어짐 (Ui.fillTagChips)
 * - 태그를 더하려면: 여기에 넣고 → strings.xml · values-ja 에 글자 → Labels 에 연결
 */
public final class Tags {

    private Tags() {
    }

    /** 맛 */
    public static final List<String> TASTE = Arrays.asList(
            "매운맛", "달달한 맛", "짭짤한 맛", "고소한 맛", "덜 느끼한 맛",
            "새콤한 맛", "담백한 맛", "진한 맛", "쌉쌀한 맛", "크리미한 맛");

    /** 상황 */
    public static final List<String> SITUATION = Arrays.asList(
            "활력 충전", "든든한 한 끼", "가벼운 간식", "해장", "한국 맛 그리울 때",
            "야식", "아침 식사", "술안주", "디저트", "나눠 먹기");

    /** 조리 방법 (호텔 방에서 만들 수 있는지 고를 때) */
    public static final List<String> COOKING = Arrays.asList(
            "그냥 섞기", "뜨거운 물", "전자레인지", "3분 완성", "도구 없이",
            "차갑게 먹기", "얼음 필요", "그릇 하나로", "칼 · 가위 없이", "걸으면서 먹기");

    /** 한 조합에 붙일 수 있는 태그 수 */
    public static final int MAX_PER_COMBO = 5;

    /** 30개 전부 (맛 → 상황 → 조리 방법 순) */
    public static List<String> all() {
        java.util.List<String> all = new java.util.ArrayList<>(TASTE);
        all.addAll(SITUATION);
        all.addAll(COOKING);
        return all;
    }

    /**
     * 인기 태그 n 개: 조합 수가 많은 순 (같으면 목록 순서)
     * - counts 가 비어 있으면(아직 못 셌음) 맛 태그 앞에서부터
     * - 조합이 0개인 태그는 뺌 (counts 를 센 뒤에만)
     */
    public static List<String> popular(java.util.Map<String, Integer> counts, int n) {
        java.util.List<String> list = all();
        list.sort((a, b) -> Integer.compare(countOf(counts, b), countOf(counts, a)));   // 안정 정렬
        if (!counts.isEmpty()) {
            list.removeIf(t -> countOf(counts, t) == 0);
        }
        return new java.util.ArrayList<>(list.subList(0, Math.min(n, list.size())));
    }

    public static int countOf(java.util.Map<String, Integer> counts, String tag) {
        Integer c = counts.get(tag);
        return c == null ? 0 : c;
    }
}
