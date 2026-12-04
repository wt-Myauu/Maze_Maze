package com.example.maze_maze;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * [데이터베이스] Cloud Firestore 컬렉션 이름과 문서 만들기를 한곳에 모은 클래스
 *
 * 구조 (자세한 필드는 프로젝트 맨 위 폴더의 firestore.rules 와 데이터베이스 설계도 참고)
 *
 *   users/{uid}                          회원 정보
 *     └ saved/{comboId}                  내가 저장한 조합
 *   combos/{comboId}                     조합 게시글
 *     └ ratings/{uid}                    평가 (한 사람이 한 조합에 하나)
 *   products/{productId}                 제품 (다른 사용자가 올린 제품을 다시 고를 수 있음)
 *     ├ foundStores/{자동 id}             발견 매장 제보
 *     └ reports/{uid}                    단종 · 품절 신고 (한 사람이 한 제품에 하나)
 *
 * 1차에서는 users 만 사용합니다. 나머지는 2차 이후 기능에서 같은 이름으로 씁니다.
 */
public final class Db {

    private Db() {
    }

    // ----- 컬렉션 이름 -----
    public static final String USERS = "users";
    public static final String SAVED = "saved";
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
}
