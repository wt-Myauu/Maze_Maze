package com.example.maze_maze;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [데이터베이스] Cloud Firestore 컬렉션 이름과 문서 만들기를 한곳에 모은 클래스
 *
 * 계정에 남아야 하는 데이터와 다른 사용자도 보는 데이터를 여기에 둡니다.
 * '저장한 조합'은 원본이 users/{uid}/saved 에 있고, SQLite(LocalDb) 에 사본을 둡니다.
 * '최근 검색어'는 SQLite 에만 있습니다.
 * 자세한 필드 설명: docs/database.md,  보안 규칙: firestore.rules
 *
 *   users/{uid}                          회원 정보
 *     └ saved/{comboId}                  저장한 조합 (원본, SQLite saved_combos 는 사본)
 *   combos/{comboId}                     조합 게시글
 *     └ ratings/{uid}                    평가 (한 사람이 한 조합에 하나)
 *   products/{productId}                 제품 (다른 사용자가 올린 제품을 다시 고를 수 있음)
 *     ├ foundStores/{자동 id}             발견 매장 제보
 *     └ reports/{uid}                    단종 · 품절 신고 (한 사람이 한 제품에 하나)
 *
 * 지금은 users, users/{uid}/saved, combos 의 saveCount 만 사용합니다. 나머지는 이후 기능에서 같은 이름으로 씁니다.
 */
public final class Db {

    private Db() {
    }

    // ----- 컬렉션 이름 -----
    public static final String USERS = "users";
    public static final String SAVED = "saved";
    public static final String MY_RATINGS = "myRatings";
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

    // =====================================================================
    // combos : 조합 게시글
    // =====================================================================

    /** 인기순 정렬 칸 / 최신순 정렬 칸 */
    public static final String SORT_POPULAR = "saveCount";
    public static final String SORT_LATEST = "createdAt";

    public static DocumentReference combo(String comboId) {
        return store().collection(COMBOS).document(comboId);
    }

    /** 홈 '조합 둘러보기' 목록: sortField(saveCount / createdAt) 큰 순서로 최대 30개 (실시간 구독용 Query) */
    public static Query combosQuery(String sortField) {
        return store().collection(COMBOS)
                .orderBy(sortField, Query.Direction.DESCENDING)
                .limit(30);
    }

    /**
     * 검색 후보: 태그가 있으면 첫 태그가 들어간 조합만, 없으면 전체 (최대 100개)
     * - Firestore 는 '이름에 글자가 들어간' 검색과 '태그 여러 개 모두' 검색을 못 해서
     *   후보만 여기서 받아 오고, 조합 이름 · 나머지 태그는 SearchResultFragment 에서 걸러 냄
     * - orderBy 를 같이 쓰면 복합 색인이 필요해서 정렬도 앱에서 함
     */
    public static Task<QuerySnapshot> searchCombos(List<String> tags) {
        Query query = store().collection(COMBOS);
        if (tags != null && !tags.isEmpty()) {
            query = query.whereArrayContains("tags", tags.get(0));
        }
        return query.limit(100).get();
    }

    /** 태그별 조합 수 (조합 최대 300개를 읽어 tags 를 셈) → 인기 태그 · 태그 옆 숫자 */
    @SuppressWarnings("unchecked")
    public static Task<Map<String, Integer>> tagCounts() {
        return store().collection(COMBOS).limit(300).get().continueWith(task -> {
            Map<String, Integer> counts = new HashMap<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                List<String> tags = (List<String>) doc.get("tags");
                if (tags != null) {
                    for (String t : tags) {
                        counts.merge(t, 1, Integer::sum);
                    }
                }
            }
            return counts;
        });
    }

    /** 마이 > 올린 조합: 작성자가 uid 인 조합 */
    public static Task<QuerySnapshot> myCombos(String uid) {
        return store().collection(COMBOS).whereEqualTo("authorUid", uid).get();
    }

    /** 문서의 createdAt 을 밀리초로 (없으면 0) → 앱에서 최신순 정렬할 때 사용 */
    public static long createdMillis(DocumentSnapshot doc) {
        Timestamp t = doc.getTimestamp("createdAt");
        return t == null ? 0 : t.toDate().getTime();
    }

    /** 대표 사진 주소 목록: photoUrls 배열이 있으면 그것, 없으면(예시 조합) mainPhotoUrl 한 장 */
    @SuppressWarnings("unchecked")
    public static List<String> photoUrlsOf(DocumentSnapshot doc) {
        List<String> urls = new ArrayList<>();
        List<String> list = (List<String>) doc.get("photoUrls");
        if (list != null) {
            for (String url : list) {
                if (url != null && !url.isEmpty()) {
                    urls.add(url);
                }
            }
        }
        String main = doc.getString("mainPhotoUrl");
        if (urls.isEmpty() && main != null && !main.isEmpty()) {
            urls.add(main);
        }
        return urls;
    }

    /**
     * 카드의 '어디서 사는지' 한 줄 (지점명 대신 매장 종류로)
     * - 모두 같은 종류       → "재료 3개 · 편의점에서 모두 구매"
     * - 여러 종류            → "재료 3개 · 편의점, 돈키호테에서 구매"
     * - '기타'가 섞임        → "재료 2개 · 편의점 외 1곳에서 구매" ('기타'는 이름 대신 곳 수로)
     * - 모두 '기타'          → "재료 2개 · 매장 2곳에서 구매"
     * - 구매처 정보 없음      → "재료 2개"
     * 지점명은 조합 상세의 제품 줄에서 보여 줌
     */
    public static String buyInfo(List<Map<String, Object>> products) {
        android.content.Context c = MazeApp.get();   // 지금 앱 언어의 글자로 만듦 (values / values-ja)
        int count = products == null ? 0 : products.size();
        String head = c.getString(R.string.j_buy_head, count);
        if (count == 0) {
            return head;
        }
        java.util.LinkedHashSet<String> types = new java.util.LinkedHashSet<>();   // 이름 있는 매장 종류 (화면 글자)
        java.util.HashSet<String> etcStores = new java.util.HashSet<>();         // '기타' 매장 (지점명으로 구분)
        int withType = 0;
        for (Map<String, Object> p : products) {
            Object typeValue = p.get("storeType");
            String type = typeValue == null ? "" : typeValue.toString().trim();
            if (type.isEmpty()) {
                continue;
            }
            withType++;
            if (type.equals("기타")) {   // 저장 값(한국어)으로 비교
                Object name = p.get("storeName");
                etcStores.add(name == null || name.toString().trim().isEmpty()
                        ? "#" + etcStores.size() : name.toString().replaceAll("\\s+", ""));
            } else {
                types.add(Labels.of(c, type));
            }
        }
        if (types.isEmpty() && etcStores.isEmpty()) {
            return head;
        }
        String where;
        if (types.isEmpty()) {
            where = c.getString(R.string.j_buy_stores_only_etc, etcStores.size());
        } else {
            where = String.join(c.getString(R.string.j_list_sep), types);
            if (!etcStores.isEmpty()) {
                where = c.getString(R.string.j_buy_and_more, where, etcStores.size());
            }
        }
        boolean allOne = types.size() == 1 && etcStores.isEmpty() && withType == count;
        return c.getString(allOne ? R.string.j_buy_all : R.string.j_buy_some, head, where);
    }

    /** combos 문서 → 카드 한 장에 필요한 내용 (SavedCombo 모양) */
    @SuppressWarnings("unchecked")
    public static SavedCombo cardOf(DocumentSnapshot doc) {
        SavedCombo combo = new SavedCombo(doc.getId(), doc.getString("title"));
        combo.photoUrl = doc.getString("mainPhotoUrl");
        Double avg = doc.getDouble("ratingAvg");
        Long count = doc.getLong("ratingCount");
        Long saves = doc.getLong("saveCount");
        combo.ratingAvg = avg == null ? 0 : avg;
        combo.ratingCount = count == null ? 0 : count.intValue();
        combo.saveCount = saves == null ? 0 : saves;

        List<Map<String, Object>> products = (List<Map<String, Object>>) doc.get("products");
        combo.info = buyInfo(products);

        List<String> tags = (List<String>) doc.get("tags");
        combo.tags = tags == null ? "" : String.join(",", tags);
        return combo;
    }

    // =====================================================================
    // products : 제품 (사용자가 올린 제품을 다른 사용자가 검색해서 다시 고를 수 있음)
    // =====================================================================

    /** 이름이 keyword 로 시작하는 제품 (최대 20개). '\uf8ff' 는 아주 큰 글자라서 "keyword..." 범위를 만듦 */
    public static Task<QuerySnapshot> searchProducts(String keyword) {
        return store().collection(PRODUCTS)
                .whereGreaterThanOrEqualTo("name", keyword)
                .whereLessThanOrEqualTo("name", keyword + "\uf8ff")
                .orderBy("name")
                .limit(20)
                .get();
    }

    /**
     * 제품 추가 화면의 검색 후보: 제품 전체 (최대 500개)
     * → 앱 안에서 SearchMatch 로 이름 중간 글자 · 일본어 이름 · 초성까지 거름 (Firestore 는 '중간에 들어 있음' 검색을 못 함)
     */
    public static Task<QuerySnapshot> allProducts() {
        return store().collection(PRODUCTS).limit(500).get();
    }

    /** products 문서 → 조합에 넣을 제품 모양 (combos.products 배열의 원소) */
    public static Map<String, Object> productOf(DocumentSnapshot doc) {
        Map<String, Object> p = new HashMap<>();
        p.put("productId", doc.getId());
        p.put("name", doc.getString("name"));
        p.put("nameJp", doc.getString("nameJp"));
        p.put("photoUrl", doc.getString("photoUrl"));
        p.put("storeType", doc.getString("storeType"));
        p.put("storeName", doc.getString("storeName"));
        return p;
    }

    /**
     * 새 제품 등록: products/{id} 와 첫 발견 매장 products/{id}/foundStores/{자동 id} 를 한 번에 저장 (WriteBatch)
     * 성공하면 조합에 넣을 제품 모양(Map)을 돌려줌
     */
    public static Task<Map<String, Object>> createProduct(DocumentReference doc, String name, String nameJp,
                                                          String photoUrl, String storeType, String storeName,
                                                          long boughtAt) {
        String uid = AppState.user().getUid();

        Map<String, Object> product = new HashMap<>();
        product.put("name", name);
        product.put("nameJp", nameJp);
        product.put("photoUrl", photoUrl);
        product.put("storeType", storeType);
        product.put("storeName", storeName);
        product.put("createdBy", uid);
        product.put("reportCount", 0);
        product.put("lastSeenAt", FieldValue.serverTimestamp());
        product.put("createdAt", FieldValue.serverTimestamp());

        Map<String, Object> found = new HashMap<>();
        found.put("uid", uid);
        found.put("storeType", storeType);
        found.put("branch", storeName);
        // 며칠 전에 산 제품이면 그 날짜로 (오늘이면 서버 시각)
        boolean recent = boughtAt <= 0 || System.currentTimeMillis() - boughtAt < 24L * 60 * 60 * 1000;
        found.put("createdAt", recent ? FieldValue.serverTimestamp() : new Timestamp(new java.util.Date(boughtAt)));

        WriteBatch batch = store().batch();
        batch.set(doc, product);
        batch.set(doc.collection(FOUND_STORES).document(), found);
        return batch.commit().continueWith(task -> {
            if (!task.isSuccessful()) {
                throw task.getException();
            }
            Map<String, Object> result = new HashMap<>();
            result.put("productId", doc.getId());
            result.put("name", name);
            result.put("nameJp", nameJp);
            result.put("photoUrl", photoUrl);
            result.put("storeType", storeType);
            result.put("storeName", storeName);
            return result;
        });
    }

    public static DocumentReference product(String productId) {
        return store().collection(PRODUCTS).document(productId);
    }

    /** 이 제품에 들어온 제보 최근 300개 (기간 제한 없음) → 제보 창의 '이전에 제보된 지점' 칩 (제보 수 세기용) */
    public static Task<QuerySnapshot> foundStoreHistory(String productId) {
        return product(productId).collection(FOUND_STORES)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(300)
                .get();
    }

    /** 최근 10일 동안 들어온 발견 매장 제보 (최신순, 최대 10개) */
    public static Task<QuerySnapshot> recentFoundStores(String productId) {
        Timestamp tenDaysAgo = new Timestamp(new java.util.Date(System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000));
        return product(productId).collection(FOUND_STORES)
                .whereGreaterThanOrEqualTo("createdAt", tenDaysAgo)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)   // 같은 매장 묶기용으로 넉넉히 받고, 화면에는 매장 5곳만 (ProductInfoActivity)
                .get();
    }

    /**
     * '여기서 봤어요' 제보 (WriteBatch):
     * ① products/{id}/foundStores 에 제보 추가  ② 제품의 품절 · 단종 신고 수를 0 으로, 마지막 발견 시각을 지금으로
     */
    public static Task<Void> reportFound(String productId, String storeType, String branch) {
        return reportFound(productId, storeType, branch, 0);
    }

    /**
     * 발견 매장 제보 (seenAt: 본 · 산 날 밀리초, 0 이면 지금)
     * - 하루 안에 본 것이면 품절 신고 수를 0 으로 되돌리고 lastSeenAt 을 지금으로 (지금 매장에 있다는 뜻)
     * - 며칠 전에 산 것이면 제보만 남김 (지금도 있는지는 모르므로 품절 표시는 그대로)
     */
    public static Task<Void> reportFound(String productId, String storeType, String branch, long seenAt) {
        DocumentReference productRef = product(productId);
        boolean recent = seenAt <= 0 || System.currentTimeMillis() - seenAt < 24L * 60 * 60 * 1000;
        Map<String, Object> found = new HashMap<>();
        found.put("uid", AppState.user().getUid());
        found.put("storeType", storeType);
        found.put("branch", branch);
        found.put("createdAt", seenAt > 0 && !recent ? new Timestamp(new java.util.Date(seenAt)) : FieldValue.serverTimestamp());

        WriteBatch batch = store().batch();
        batch.set(productRef.collection(FOUND_STORES).document(), found);
        if (recent) {
            Map<String, Object> reset = new HashMap<>();
            reset.put("reportCount", 0);
            reset.put("lastSeenAt", FieldValue.serverTimestamp());
            batch.update(productRef, reset);
        }
        return batch.commit();
    }

    /**
     * 이 신고가 아직 '살아 있는' 신고인지
     * - 신고한 뒤로 아무도 '여기서 봤어요'(lastSeenAt)를 누르지 않았으면 살아 있음 → 같은 계정은 다시 신고 불가
     * - 그 뒤에 누가 매장에서 봤다고 제보했으면 신고 수가 0 으로 돌아가므로, 그때는 다시 신고할 수 있음
     */
    private static boolean isActiveReport(DocumentSnapshot report, DocumentSnapshot product) {
        if (!report.exists()) {
            return false;
        }
        Timestamp reportedAt = report.getTimestamp("createdAt");
        Timestamp lastSeenAt = product.getTimestamp("lastSeenAt");
        return reportedAt == null || lastSeenAt == null
                || reportedAt.toDate().getTime() >= lastSeenAt.toDate().getTime();
    }

    /** 지금 로그인한 계정이 이 제품을 이미 신고했는지 (매장에 없어요 창을 열기 전 확인) */
    public static Task<Boolean> hasReported(String productId) {
        String uid = AppState.user().getUid();
        DocumentReference productRef = product(productId);
        Task<DocumentSnapshot> report = productRef.collection(REPORTS).document(uid).get();
        Task<DocumentSnapshot> product = productRef.get();
        return Tasks.whenAll(Arrays.asList(report, product))
                .continueWith(t -> isActiveReport(report.getResult(), product.getResult()));
    }

    /**
     * '매장에 없어요' 신고 (1계정당 1제품 1번): reports/{uid} 저장 + reportCount + 1
     * - 이미 살아 있는 신고가 있으면 아무것도 쓰지 않고 false (화면에서 '이미 신고한 제품이에요')
     * - 트랜잭션: 여러 사람이 동시에 신고해도 reportCount 가 정확히 늘어남
     */
    public static Task<Boolean> reportMissing(String productId, String type, String memo) {
        return reportMissing(productId, type, memo, null, null);
    }

    /** storeType · branch: 어느 매장에 없었는지 (고르지 않았으면 null) */
    public static Task<Boolean> reportMissing(String productId, String type, String memo,
                                              String storeType, String branch) {
        String uid = AppState.user().getUid();
        DocumentReference productRef = product(productId);
        DocumentReference reportRef = productRef.collection(REPORTS).document(uid);
        return store().runTransaction(transaction -> {
            DocumentSnapshot old = transaction.get(reportRef);
            DocumentSnapshot productDoc = transaction.get(productRef);
            if (isActiveReport(old, productDoc)) {
                return false;
            }
            Map<String, Object> report = new HashMap<>();
            report.put("type", type);
            report.put("memo", memo);
            if (branch != null && !branch.isEmpty()) {
                report.put("storeType", storeType);   // 한국어 저장 값 (편의점 등)
                report.put("branch", branch);
            }
            report.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(reportRef, report);
            transaction.update(productRef, "reportCount", FieldValue.increment(1));
            return true;
        });
    }

    // =====================================================================
    // combos/{comboId}/ratings/{uid} : 평가  +  users/{uid}/myRatings/{comboId} : 내 평가 사본
    // =====================================================================

    /** 이 조합의 평가 목록 (최신순, limit 개까지) */
    public static Task<QuerySnapshot> loadRatings(String comboId, long limit) {
        return combo(comboId).collection(RATINGS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get();
    }

    /** 내가 이 조합에 남긴 평가 (없으면 exists() == false) */
    public static Task<DocumentSnapshot> myRatingOf(String comboId, String uid) {
        return combo(comboId).collection(RATINGS).document(uid).get();
    }

    /** 마이 > 내 평가 목록 (최신순) */
    public static Task<QuerySnapshot> myRatings(String uid) {
        return user(uid).collection(MY_RATINGS).orderBy("createdAt", Query.Direction.DESCENDING).get();
    }

    /**
     * combos/{id}/ratings 를 모두 읽어 실제 평균 별점과 개수를 계산 → {평균(소수 첫째 자리), 개수}
     * - 조합 문서의 ratingAvg · ratingCount 는 평가할 때마다 바꿔 두는 '요약'이라
     *   예시 조합을 다시 등록하는 등으로 0 이 되어도 실제 평가(하위 컬렉션)는 남아 있음 → 이걸로 다시 맞춤
     */
    public static Task<double[]> ratingStats(String comboId) {
        return combo(comboId).collection(RATINGS).get().continueWith(task -> {
            QuerySnapshot snapshot = task.getResult();
            long sum = 0;
            int count = 0;
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Long score = doc.getLong("score");
                if (score != null) {
                    sum += score;
                    count++;
                }
            }
            double avg = count == 0 ? 0 : Math.round((double) sum / count * 10) / 10.0;
            return new double[]{avg, count};
        });
    }

    /**
     * 프로필 사진을 바꾼 뒤: users/{uid}.photoUrl 과, 내가 남긴 평가(combos/{id}/ratings/{uid})의 photoUrl 을 새 주소로
     * - 평가 문서에 사진 주소를 같이 적어 두는 까닭: 로그인 안 한 사람도 평가 목록에서 사진을 볼 수 있게
     *   (users 문서는 로그인해야 읽을 수 있음)
     */
    public static Task<Void> updateProfilePhoto(String uid, String photoUrl) {
        Map<String, Object> data = new HashMap<>();
        data.put("photoUrl", photoUrl);
        Task<Void> userTask = user(uid).set(data, com.google.firebase.firestore.SetOptions.merge());
        return Tasks.whenAll(Arrays.asList(userTask, updateMyRatings(uid, "photoUrl", photoUrl)));
    }

    /**
     * 닉네임을 바꾼 뒤: users/{uid}.nickname + 내가 올린 조합의 authorNickname + 내가 남긴 평가의 nickname 을 새 닉네임으로
     * - 조합 · 평가에는 화면에 바로 보여 주려고 닉네임 복사본을 적어 두므로, 바꿀 때 함께 고쳐야 맞음
     * - 규칙: 조합은 작성자 본인이, 평가는 쓴 사람 본인이 고칠 수 있음
     */
    public static Task<Void> updateNickname(String uid, String nickname) {
        Task<Void> userTask = user(uid).update("nickname", nickname);
        Task<Void> combosTask = myCombos(uid).continueWithTask(task -> {
            List<Task<Void>> updates = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                updates.add(doc.getReference().update("authorNickname", nickname));
            }
            return Tasks.whenAllComplete(updates).continueWith(t -> (Void) null);
        });
        return Tasks.whenAll(Arrays.asList(userTask, combosTask, updateMyRatings(uid, "nickname", nickname)));
    }

    /**
     * 내가 남긴 평가들(users/{uid}/myRatings 로 찾음)의 combos/{id}/ratings/{uid} 한 칸을 value 로
     * - 지워진 조합의 평가처럼 고칠 수 없는 것이 있어도 나머지는 그대로 진행 (실패로 치지 않음)
     */
    private static Task<Void> updateMyRatings(String uid, String field, Object value) {
        return myRatings(uid).continueWithTask(task -> {
            List<Task<Void>> updates = new ArrayList<>();
            for (DocumentSnapshot mine : task.getResult().getDocuments()) {
                String comboId = mine.getString("comboId");
                if (comboId == null) {
                    comboId = mine.getId();
                }
                updates.add(combo(comboId).collection(RATINGS).document(uid).update(field, value));
            }
            return Tasks.whenAllComplete(updates).continueWith(t -> (Void) null);
        });
    }

    /**
     * 조합 하나를 사진까지 지우기 (마이 > 올린 조합의 삭제 · 회원 탈퇴)
     * - combos/{id} 문서를 지운 뒤 대표 사진(photoUrls · mainPhotoUrl)과 조리 순서 사진 파일도 Storage 에서 지움
     * - 다른 사람이 이 조합에 남긴 평가(ratings)는 그 사람 것이라 규칙상 지울 수 없음 → 조합이 없어져 화면에는 안 보임
     */
    @SuppressWarnings("unchecked")
    public static Task<Void> deleteComboWithPhotos(DocumentSnapshot doc) {
        List<String> urls = new ArrayList<>(photoUrlsOf(doc));
        List<Map<String, Object>> steps = (List<Map<String, Object>>) doc.get("steps");
        if (steps != null) {
            for (Map<String, Object> step : steps) {
                Object url = step.get("photoUrl");
                if (url != null) {
                    urls.add(url.toString());
                }
            }
        }
        return doc.getReference().delete().addOnSuccessListener(unused -> {
            for (String url : urls) {
                Photos.deleteByUrl(url);   // 사진 파일 정리 (실패해도 괜찮음)
            }
        });
    }

    /**
     * 회원 탈퇴 전에 내 데이터를 모두 지우기 (계정을 지우기 전에 해야 함: 로그인이 풀리면 규칙상 못 지움)
     * 1. 내가 남긴 평가: 조합의 평가 원본(combos/{id}/ratings/{uid}) 삭제 → 그 조합의 평균 별점 다시 계산 → 내 평가 사본 삭제
     * 2. 내가 올린 조합: 문서 + 사진 삭제
     * 3. 저장한 조합 원본(users/{uid}/saved) 삭제
     * 4. users/{uid} 문서 삭제
     * - 일부가 실패해도(이미 지워진 조합 등) 나머지는 계속 진행
     * - 제품 정보와 매장 제보는 다른 사용자도 함께 쓰는 정보라 남김 (닉네임 없이 uid 만 남음)
     */
    public static Task<Void> deleteAllMyData(String uid) {
        Task<Void> ratings = myRatings(uid).continueWithTask(task -> {
            List<Task<?>> jobs = new ArrayList<>();
            for (DocumentSnapshot mine : task.getResult().getDocuments()) {
                String comboId = mine.getString("comboId");
                String id = comboId == null ? mine.getId() : comboId;
                DocumentReference comboRef = combo(id);
                jobs.add(comboRef.collection(RATINGS).document(uid).delete()
                        .continueWithTask(t -> ratingStats(id))
                        .continueWithTask(t -> {
                            if (!t.isSuccessful()) {
                                return Tasks.<Void>forResult(null);
                            }
                            double[] stats = t.getResult();
                            return comboRef.update("ratingAvg", stats[0], "ratingCount", (long) stats[1]);
                        })
                        .continueWithTask(t -> mine.getReference().delete()));
            }
            return Tasks.whenAllComplete(jobs).continueWith(t -> (Void) null);
        });
        Task<Void> combos = ratings.continueWithTask(t -> myCombos(uid)).continueWithTask(task -> {
            List<Task<?>> jobs = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                jobs.add(deleteComboWithPhotos(doc));
            }
            return Tasks.whenAllComplete(jobs).continueWith(t -> (Void) null);
        });
        Task<Void> saved = combos.continueWithTask(t -> savedOf(uid).get()).continueWithTask(task -> {
            List<Task<?>> jobs = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                jobs.add(doc.getReference().delete());
            }
            return Tasks.whenAllComplete(jobs).continueWith(t -> (Void) null);
        });
        return saved.continueWithTask(t -> user(uid).delete());
    }

    /** 조합 문서의 요약(ratingAvg · ratingCount)이 실제 평가와 다른지 */
    public static boolean ratingDiffers(DocumentSnapshot doc, double[] stats) {
        Double avg = doc.getDouble("ratingAvg");
        Long count = doc.getLong("ratingCount");
        return (count == null ? 0 : count) != (long) stats[1]
                || Math.abs((avg == null ? 0 : avg) - stats[0]) > 0.001;
    }

    /** 요약이 실제와 다르면 문서를 고쳐 둠 (규칙상 로그인한 사용자는 이 두 칸만 바꿀 수 있음) */
    public static void repairRating(DocumentSnapshot doc, double[] stats) {
        if (AppState.isLoggedIn() && ratingDiffers(doc, stats)) {
            doc.getReference().update("ratingAvg", stats[0], "ratingCount", (long) stats[1]);
        }
    }

    /**
     * 평가 저장 (트랜잭션: 아래 세 가지가 모두 되거나, 하나도 안 되거나)
     * ① combos/{comboId}/ratings/{uid}      평가 원본 (다시 평가하면 덮어씀 → 계정당 하나)
     * ② combos/{comboId} 의 ratingAvg · ratingCount 다시 계산
     * ③ users/{uid}/myRatings/{comboId}      마이 > 내 평가에 보여 줄 사본 (조합 이름 · 사진 포함)
     */
    public static Task<Void> submitRating(String comboId, String comboTitle, String comboPhotoUrl,
                                          int score, String comment) {
        String uid = AppState.user().getUid();
        String nickname = AppState.nickname();
        DocumentReference comboRef = combo(comboId);
        DocumentReference ratingRef = comboRef.collection(RATINGS).document(uid);
        DocumentReference mineRef = user(uid).collection(MY_RATINGS).document(comboId);

        return store().runTransaction(transaction -> {
            DocumentSnapshot comboDoc = transaction.get(comboRef);
            DocumentSnapshot oldRating = transaction.get(ratingRef);

            Double avg = comboDoc.getDouble("ratingAvg");
            Long count = comboDoc.getLong("ratingCount");
            double sum = (avg == null ? 0 : avg) * (count == null ? 0 : count);
            long newCount = count == null ? 0 : count;
            if (oldRating.exists()) {
                Long oldScore = oldRating.getLong("score");   // 다시 평가: 예전 점수를 빼고 새 점수로
                sum -= oldScore == null ? 0 : oldScore;
            } else {
                newCount++;                                    // 처음 평가: 개수 +1
            }
            sum += score;
            double newAvg = newCount == 0 ? 0 : Math.round(sum / newCount * 10) / 10.0;   // 소수 첫째 자리

            Map<String, Object> rating = new HashMap<>();
            rating.put("uid", uid);
            rating.put("nickname", nickname);
            rating.put("photoUrl", AppState.photoUrl());   // 평가 목록에 작성자 프로필 사진
            rating.put("score", score);
            rating.put("comment", comment);
            rating.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(ratingRef, rating);

            transaction.update(comboRef, "ratingAvg", newAvg, "ratingCount", newCount);

            Map<String, Object> mine = new HashMap<>();
            mine.put("comboId", comboId);
            mine.put("comboTitle", comboTitle);
            mine.put("comboPhotoUrl", comboPhotoUrl);
            mine.put("score", score);
            mine.put("comment", comment);
            mine.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(mineRef, mine);
            return null;
        });
    }

    // =====================================================================
    // users/{uid}/saved : 저장한 조합 (원본)
    // =====================================================================

    public static CollectionReference savedOf(String uid) {
        return user(uid).collection(SAVED);
    }

    /** 문서 id 에는 '/' 를 쓸 수 없어서 바꿔 줌 (예시 조합 "demo:이름" 대비) */
    private static String savedDocId(String comboId) {
        return comboId.replace('/', '_');
    }

    /** 저장한 조합 원본 쓰기: 목록을 그릴 글자도 같이 저장해 두어, 다른 휴대폰에서도 그대로 사본을 만들 수 있게 함 */
    public static Task<Void> putSaved(String uid, SavedCombo combo) {
        Map<String, Object> data = new HashMap<>();
        data.put("comboId", combo.comboId);
        data.put("title", combo.title);
        data.put("info", combo.info);
        data.put("tags", combo.tags);
        data.put("photoUrl", combo.photoUrl);
        data.put("ratingAvg", combo.ratingAvg);
        data.put("ratingCount", combo.ratingCount);
        data.put("savedAt", combo.savedAt);   // 밀리초 (SQLite saved_at 과 같은 값)
        return savedOf(uid).document(savedDocId(combo.comboId)).set(data);
    }

    public static Task<Void> deleteSaved(String uid, String comboId) {
        return savedOf(uid).document(savedDocId(comboId)).delete();
    }

    /** 이 계정이 저장한 조합 원본 전체 읽기 */
    public static Task<List<SavedCombo>> fetchSaved(String uid) {
        return savedOf(uid).get().continueWith(task -> {
            List<SavedCombo> list = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                SavedCombo combo = new SavedCombo(doc.getString("comboId"), doc.getString("title"));
                combo.info = doc.getString("info");
                combo.tags = doc.getString("tags");
                combo.photoUrl = doc.getString("photoUrl");
                Double avg = doc.getDouble("ratingAvg");
                Long count = doc.getLong("ratingCount");
                Long savedAt = doc.getLong("savedAt");
                combo.ratingAvg = avg == null ? 0 : avg;
                combo.ratingCount = count == null ? 0 : count.intValue();
                combo.savedAt = savedAt == null ? 0 : savedAt;
                if (combo.comboId != null && combo.title != null) {
                    list.add(combo);
                }
            }
            return list;
        });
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
