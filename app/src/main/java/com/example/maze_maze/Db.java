package com.example.maze_maze;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * [데이터베이스] Cloud Firestore 컬렉션 이름과 문서 만들기를 한곳에 모은 클래스
 *
 * 온라인(모든 사용자가 같이 보는) 데이터만 여기에 둡니다.
 * 이 휴대폰에서만 쓰는 '저장한 조합', '최근 검색어'는 SQLite(LocalDb) 에 있습니다.
 * 자세한 필드 설명: docs/database.md,  보안 규칙: firestore.rules
 *
 *   users/{uid}                          회원 정보
 *   combos/{comboId}                     조합 게시글
 *     └ ratings/{uid}                    평가 (한 사람이 한 조합에 하나)
 *   products/{productId}                 제품 (다른 사용자가 올린 제품을 다시 고를 수 있음)
 *     ├ foundStores/{자동 id}             발견 매장 제보
 *     └ reports/{uid}                    단종 · 품절 신고 (한 사람이 한 제품에 하나)
 *
 * 지금은 users 와 combos 의 saveCount 만 사용합니다. 나머지는 이후 기능에서 같은 이름으로 씁니다.
 */
public final class Db {

    private Db() {
    }

    // ----- 컬렉션 이름 -----
    public static final String USERS = "users";
    public static final String COMBOS = "combos";
    public static final String RATINGS = "ratings";
    public static final String PRODUCTS = "products";
    public static final String FOUND_STORES = "foundStores";
    public static final String REPORTS = "reports";

    public static FirebaseFirestore store() {
        return FirebaseFirestore.getInstance();
    }

    /** users/{uid} 문서 */
    public static DocumentReference user(String uid) {
        return store().collection(USERS).document(uid);
    }

    /** 회원가입할 때 users/{uid} 에 저장할 내용 */
    public static Map<String, Object> newUser(String nickname, String email) {
        Map<String, Object> data = new HashMap<>();
        data.put("nickname", nickname);
        data.put("email", email);
        data.put("language", "ko");                          // 설정 > 언어 (ko / ja)
        data.put("createdAt", FieldValue.serverTimestamp()); // 가입 시각 (서버 시간)
        return data;
    }

    /**
     * 조합의 저장 수(combos/{comboId}.saveCount)를 delta 만큼 늘리거나 줄임 (홈 인기순에 쓰임)
     * 화면용 예시 조합(demo:)은 Firestore 에 문서가 없으므로 건너뜀
     */
    public static void changeSaveCount(SavedCombo combo, int delta) {
        if (combo.isDemo()) {
            return;
        }
        store().collection(COMBOS).document(combo.comboId).update("saveCount", FieldValue.increment(delta));
    }
}
