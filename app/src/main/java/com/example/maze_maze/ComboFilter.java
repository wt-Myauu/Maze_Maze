package com.example.maze_maze;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 필터 바텀 시트(dialog_filter)에서 고른 조건 → 홈 '조합 둘러보기', 검색 결과에서 같이 씀
 *
 * 거르는 규칙
 * - 같은 줄(맛 / 상황 / 조리 방법 / 구매처) 안에서는 '하나라도' 맞으면 통과  (매운맛 또는 달달한 맛)
 * - 줄끼리는 '모두' 맞아야 통과                                (맛 조건 그리고 구매처 조건)
 * - 맛 · 상황 · 조리 방법: combos.tags 에 그 태그가 있는지
 * - 구매처: combos.products 중 storeType 이 그 매장 종류인 제품이 하나라도 있는지
 */
public class ComboFilter {

    public final Set<String> tastes = new LinkedHashSet<>();
    public final Set<String> situations = new LinkedHashSet<>();
    public final Set<String> cooking = new LinkedHashSet<>();
    public final Set<String> stores = new LinkedHashSet<>();

    public boolean isEmpty() {
        return count() == 0;
    }

    /** 고른 조건 수 → '필터 N' */
    public int count() {
        return tastes.size() + situations.size() + cooking.size() + stores.size();
    }

    /** 고른 조건 글자 전부 (적용된 필터 칩 줄에 씀) */
    public List<String> labels() {
        List<String> all = new ArrayList<>(tastes);
        all.addAll(situations);
        all.addAll(cooking);
        all.addAll(stores);
        return all;
    }

    /** 조건 하나 빼기 (칩의 × 를 눌렀을 때) */
    public void remove(String label) {
        tastes.remove(label);
        situations.remove(label);
        cooking.remove(label);
        stores.remove(label);
    }

    public void clear() {
        tastes.clear();
        situations.clear();
        cooking.clear();
        stores.clear();
    }

    /** other 의 조건으로 바꾸기 (필터 창에서 '조합 N개 보기'를 눌렀을 때) */
    public void setFrom(ComboFilter other) {
        clear();
        tastes.addAll(other.tastes);
        situations.addAll(other.situations);
        cooking.addAll(other.cooking);
        stores.addAll(other.stores);
    }

    public ComboFilter copy() {
        ComboFilter f = new ComboFilter();
        f.tastes.addAll(tastes);
        f.situations.addAll(situations);
        f.cooking.addAll(cooking);
        f.stores.addAll(stores);
        return f;
    }

    /** combos 문서가 조건에 맞는지 */
    @SuppressWarnings("unchecked")
    public boolean matches(DocumentSnapshot doc) {
        List<String> tags = (List<String>) doc.get("tags");
        if (!anyIn(tastes, tags) || !anyIn(situations, tags) || !anyIn(cooking, tags)) {
            return false;
        }
        if (stores.isEmpty()) {
            return true;
        }
        List<Map<String, Object>> products = (List<Map<String, Object>>) doc.get("products");
        if (products != null) {
            for (Map<String, Object> p : products) {
                if (stores.contains(p.get("storeType"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** wanted 가 비어 있으면 통과, 아니면 have 에 하나라도 들어 있어야 통과 */
    private static boolean anyIn(Set<String> wanted, List<String> have) {
        if (wanted.isEmpty()) {
            return true;
        }
        if (have == null) {
            return false;
        }
        for (String w : wanted) {
            if (have.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /** 이 조건들 중 docs 에서 맞는 개수 → '조합 N개 보기' */
    public int countIn(List<DocumentSnapshot> docs) {
        int n = 0;
        if (docs != null) {
            for (DocumentSnapshot doc : docs) {
                if (matches(doc)) {
                    n++;
                }
            }
        }
        return n;
    }
}
