package com.example.maze_maze;

import java.io.Serializable;

/**
 * [저장한 조합 한 개] SQLite saved_combos 테이블의 한 줄과 같은 모양
 *
 * 조합 카드를 그리는 데 필요한 글자만 복사해 두어서,
 * 저장한 조합 목록은 인터넷 없이도 바로 보여 줄 수 있습니다.
 * Serializable: Intent.putExtra 로 조합 상세 화면에 통째로 넘기기 위해
 */
public class SavedCombo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Firestore 에 아직 없는 화면용 예시 조합의 id 앞에 붙는 글자 */
    public static final String DEMO_PREFIX = "demo:";

    public String comboId;      // Firestore combos 문서 id (예시 조합은 "demo:조합 이름")
    public String title;        // 조합 이름
    public String info;         // "재료 3개 · 편의점에서 모두 구매" (Db.buyInfo)
    public String tags;         // 맛 · 상황 태그, 쉼표로 구분 ("매콤,한국맛 그리울 때")
    public String photoUrl;     // 대표 사진 주소 (Firebase Storage)
    public double ratingAvg;    // 평균 별점
    public int ratingCount;     // 평가 수
    public long savedAt;        // 저장한 시각 (밀리초)

    /** 저장 수: 홈 카드에 보여 주기만 하고 SQLite 에는 저장하지 않음 (transient) */
    public transient long saveCount;

    public SavedCombo(String comboId, String title) {
        this.comboId = comboId;
        this.title = title;
    }

    public boolean isDemo() {
        return comboId != null && comboId.startsWith(DEMO_PREFIX);
    }
}
