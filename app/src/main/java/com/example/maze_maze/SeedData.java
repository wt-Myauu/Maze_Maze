package com.example.maze_maze;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.DocumentSnapshot;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * [예시 조합 등록] 시연용 제품 12개와 조합 5개를 Firestore 에 넣는 임시 기능
 *
 * - 홈 화면의 '마제마제' 로고를 길게 누르면 실행 (로그인 필요, 작성자 = 지금 로그인한 계정)
 * - ① 제품: 앱 안(res/drawable-nodpi/seed_product_*.jpg)의 사진을 Storage products/{id}.jpg 에 올리고
 *          products/{id} + 첫 발견 매장(foundStores)을 저장.  이미 있는 제품은 건드리지 않고 그대로 씀
 * - ② 조합: 사진(seed_combo_*.jpg)을 Storage combos/{id}/main.jpg 에 올리고 combos/{id} 를 저장.
 *          필요한 제품 줄에는 ①의 제품 id · 사진 · 구매처가 들어감
 * - 문서 id 를 고정(seed-p01 ~ seed-p12, seed-1 ~ seed-5)해 두어서, 여러 번 눌러도 늘어나지 않음
 *   (조합은 다시 덮어써서 저장 수 · 별점이 0 으로 돌아감)
 *
 * 시연 · 제출 전에 이 클래스와 HomeFragment 의 길게 누르기 연결을 지우면 됩니다.
 */
public final class SeedData {

    private SeedData() {
    }

    // ----- 구매처 -----
    private static final String CVS = "편의점";
    private static final String SEVEN = "세븐일레븐 시부야점";
    private static final String LAWSON = "로손 신주쿠점";

    /** 예시 제품 한 개 */
    private static final class Product {
        final String id;
        final int photoRes;   // 0 이면 사진 없음
        final String name;
        final String nameJp;
        final String storeType;
        final String storeName;

        Product(String id, int photoRes, String name, String nameJp, String storeType, String storeName) {
            this.id = id;
            this.photoRes = photoRes;
            this.name = name;
            this.nameJp = nameJp;
            this.storeType = storeType;
            this.storeName = storeName;
        }
    }

    private static List<Product> products() {
        return Arrays.asList(
                new Product("seed-p01", R.drawable.seed_product_01_mongo_tanmen,
                        "몽고탄멘 나카모토 컵라면", "蒙古タンメン中本 辛旨味噌", CVS, SEVEN),
                new Product("seed-p02", R.drawable.seed_product_02_buta_kakuni,
                        "금의 부타카쿠니 (돼지고기 조림)", "金の豚角煮", CVS, SEVEN),
                new Product("seed-p03", R.drawable.seed_product_03_mukumi,
                        "키레토 레몬 무쿠미", "キレートレモン MUKUMI", CVS, SEVEN),
                new Product("seed-p04", R.drawable.seed_product_04_konjac_jelly,
                        "곤약바타케 라이트 포도맛", "蒟蒻畑ライト ぶどう味", CVS, SEVEN),
                new Product("seed-p05", 0,
                        "세븐카페 얼음컵", "セブンカフェ アイスカップ", CVS, SEVEN),
                new Product("seed-p06", R.drawable.seed_product_06_peyoung,
                        "페양구 야키소바", "ペヤング ソースやきそば", CVS, SEVEN),
                new Product("seed-p07", R.drawable.seed_product_07_gyu_kalbi,
                        "규카루비야키", "牛カルビ焼き", CVS, SEVEN),
                new Product("seed-p08", R.drawable.seed_product_08_onsen_tamago,
                        "온센타마고", "たれ付き温泉たまご", CVS, SEVEN),
                new Product("seed-p09", R.drawable.seed_product_09_tamago_sando,
                        "타마고 산도", "たまごサンド", CVS, SEVEN),
                new Product("seed-p10", R.drawable.seed_product_10_nanachiki,
                        "나나치키 (계산대 핫스낵)", "ななチキ", CVS, SEVEN),
                new Product("seed-p11", R.drawable.seed_product_11_pucchin_pudding,
                        "빅 푸칭 푸딩", "Bigプッチンプリン", CVS, LAWSON),
                new Product("seed-p12", R.drawable.seed_product_12_mac_shake,
                        "맥쉐이크 바닐라", "マックシェイク バニラ", "기타", "맥도날드 시부야점"));
    }

    /** 예시 조합 한 개 */
    private static final class Combo {
        final String id;
        final int photoRes;
        final String title;
        final List<String> productIds;
        final List<Map<String, Object>> steps;
        final List<String> tags;
        final int order;   // 최신순 정렬용 (숫자가 클수록 나중에 올린 것처럼)

        Combo(String id, int photoRes, String title, List<String> productIds,
              List<Map<String, Object>> steps, List<String> tags, int order) {
            this.id = id;
            this.photoRes = photoRes;
            this.title = title;
            this.productIds = productIds;
            this.steps = steps;
            this.tags = tags;
            this.order = order;
        }
    }

    /** 조리 순서를 combos.steps 배열 모양으로 */
    private static List<Map<String, Object>> steps(String... texts) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < texts.length; i++) {
            Map<String, Object> step = new HashMap<>();
            step.put("order", i + 1);
            step.put("text", texts[i]);
            list.add(step);
        }
        return list;
    }

    private static List<Combo> combos() {
        return Arrays.asList(
                new Combo("seed-1", R.drawable.seed_combo_1_dongpa_mongo, "동파육 몽고탄멘",
                        Arrays.asList("seed-p01", "seed-p02"),
                        steps(
                                "컵라면 뚜껑을 반쯤 열고 매운 오일 봉지는 꺼내 뚜껑 위에 올려 둬요. 뜨거운 물을 안쪽 선까지 붓고 용기에 적힌 시간만큼 기다려요.",
                                "기다리는 동안 부타카쿠니를 포장에 적힌 시간만큼 전자레인지에 데워요.",
                                "면을 한 번 풀어 준 뒤 데운 부타카쿠니를 조림 국물까지 통째로 올려요.",
                                "매운 오일을 뿌려 섞어 먹어요. 매운 걸 잘 못 먹으면 오일은 반만 넣어도 충분해요."),
                        Arrays.asList("매운맛", "든든한 한 끼"), 5),
                new Combo("seed-2", R.drawable.seed_combo_2_mukumi_konjac, "무쿠미 곤약 에이드",
                        Arrays.asList("seed-p03", "seed-p04", "seed-p05"),
                        steps(
                                "냉동 코너에서 얼음컵을 꺼내 준비해요.",
                                "곤약바타케 파우치를 손으로 몇 번 주물러 젤리를 잘게 부순 뒤 얼음컵 바닥에 짜 넣어요.",
                                "키레토 레몬 무쿠미를 천천히 부어요. 보라색 젤리 층과 레몬 층이 나뉘어 보여요.",
                                "굵은 빨대로 한 번 저은 뒤 젤리와 같이 마셔요."),
                        Arrays.asList("달달한 맛", "가벼운 간식"), 4),
                new Combo("seed-3", R.drawable.seed_combo_3_yaki_galbi_soba, "야끼 갈비 소바",
                        Arrays.asList("seed-p06", "seed-p07", "seed-p08"),
                        steps(
                                "페양구 뚜껑을 열어 소스와 후레이크를 꺼내고, 뜨거운 물을 안쪽 선까지 부어 3분 기다려요.",
                                "기다리는 동안 규카루비야키를 포장에 적힌 시간만큼 전자레인지에 데워요.",
                                "뚜껑의 물 빼는 구멍으로 물을 버리고 소스를 넣어 골고루 비벼요.",
                                "데운 갈비를 면 위에 올리고, 온센타마고를 깨서 가운데 얹은 뒤 함께 들어 있는 소스를 뿌려요.",
                                "노른자를 터뜨려 면과 갈비에 비벼 먹어요."),
                        Arrays.asList("짭짤한 맛", "든든한 한 끼"), 3),
                new Combo("seed-4", R.drawable.seed_combo_4_egg_chicken_sand, "에그 치킨 샌드",
                        Arrays.asList("seed-p09", "seed-p10"),
                        steps(
                                "계산대에서 나나치키를 따뜻할 때 사요.",
                                "타마고 산도 포장을 벗기고 빵 사이를 살짝 벌려요.",
                                "나나치키를 달걀 샐러드 위에 끼워 넣고 손바닥으로 꾹 눌러요.",
                                "취향에 따라 머스터드나 케첩을 조금 뿌려 먹어요."),
                        Arrays.asList("고소한 맛", "든든한 한 끼"), 2),
                new Combo("seed-5", R.drawable.seed_combo_5_pucchin_shake, "푸칭 밀크쉐이크",
                        Arrays.asList("seed-p11", "seed-p12"),
                        steps(
                                "맥도날드에서 맥쉐이크 바닐라를 사요.",
                                "쉐이크 뚜껑을 열고, 푸칭 푸딩을 컵 위에서 뒤집어 바닥의 손잡이를 똑 꺾으면 푸딩이 쏙 떨어져요.",
                                "숟가락으로 푸딩을 대충 으깨 쉐이크와 섞어요. 캐러멜 소스가 섞이면서 맛이 진해져요.",
                                "굵은 빨대로 마시거나 숟가락으로 떠먹어요."),
                        Arrays.asList("달달한 맛", "가벼운 간식"), 1));
    }

    /** 예시 등록 → 모두 끝나면 onDone(성공 여부) */
    public static void upload(Context context, Consumer<Boolean> onDone) {
        FirebaseUser user = AppState.user();
        if (user == null) {
            onDone.accept(false);
            return;
        }
        Context app = context.getApplicationContext();

        // ① 제품 12개 (있으면 그대로, 없으면 사진 올리고 새로 저장)
        List<Task<Map<String, Object>>> productTasks = new ArrayList<>();
        for (Product p : products()) {
            productTasks.add(ensureProduct(app, p));
        }
        Tasks.<Map<String, Object>>whenAllSuccess(productTasks)
                // ② 조합 5개: 제품 id → 제품 정보 표를 만들어 각 조합의 제품 줄에 넣음
                .continueWithTask(task -> {
                    Map<String, Map<String, Object>> byId = new HashMap<>();
                    for (Map<String, Object> product : task.getResult()) {
                        byId.put(String.valueOf(product.get("productId")), product);
                    }
                    long now = System.currentTimeMillis();
                    List<Task<Void>> comboTasks = new ArrayList<>();
                    for (Combo c : combos()) {
                        comboTasks.add(uploadCombo(app, user, c, byId, now));
                    }
                    return Tasks.whenAll(comboTasks);
                })
                .addOnCompleteListener(task -> onDone.accept(task.isSuccessful()));
    }

    /** 제품이 이미 있으면 그 내용을, 없으면 사진을 올리고 새로 만든 내용을 돌려줌 */
    private static Task<Map<String, Object>> ensureProduct(Context context, Product p) {
        DocumentReference doc = Db.store().collection(Db.PRODUCTS).document(p.id);
        return doc.get().continueWithTask(task -> {
            if (task.isSuccessful() && task.getResult().exists()) {
                return Tasks.forResult(Db.productOf(task.getResult()));
            }
            Task<String> photo = p.photoRes == 0
                    ? Tasks.forResult("")
                    : Photos.upload("products/" + p.id + ".jpg", readRaw(context, p.photoRes));
            return photo.continueWithTask(t ->
                    Db.createProduct(doc, p.name, p.nameJp, t.getResult(), p.storeType, p.storeName, 0));
        });
    }

    /** 대표 사진을 올리고 combos/{id} 문서 쓰기 */
    private static Task<Void> uploadCombo(Context context, FirebaseUser user, Combo c,
                                          Map<String, Map<String, Object>> productsById, long now) {
        List<Map<String, Object>> productList = new ArrayList<>();
        for (String id : c.productIds) {
            productList.add(new HashMap<>(productsById.get(id)));
        }
        return Photos.upload("combos/" + c.id + "/main.jpg", readRaw(context, c.photoRes))
                .continueWithTask(task -> {
                    String url = task.getResult();
                    Map<String, Object> combo = new HashMap<>();
                    combo.put("authorUid", user.getUid());
                    combo.put("authorNickname", AppState.nickname());
                    combo.put("title", c.title);
                    combo.put("mainPhotoUrl", url);
                    combo.put("photoUrls", Arrays.asList(url));
                    combo.put("products", productList);
                    combo.put("steps", c.steps);
                    combo.put("tags", c.tags);
                    // 별점 · 저장 수는 넣지 않음: merge 로 저장해서 다시 등록해도 기존 값이 그대로 남음
                    // (처음 등록하는 조합은 아래 ensureCounters 에서 0 으로 채움)
                    // 최신순이 seed-1 → seed-5 순서로 보이도록 1분씩 차이를 둠
                    combo.put("createdAt", new Timestamp(new Date(now - (5 - c.order) * 60_000L)));
                    combo.put("updatedAt", FieldValue.serverTimestamp());
                    return Db.combo(c.id).set(combo, SetOptions.merge())
                            .continueWithTask(t -> Db.combo(c.id).get())
                            .continueWithTask(t -> ensureCounters(t.getResult()));
                });
    }

    /** 별점 · 저장 수 칸이 없는(처음 등록한) 조합이면 0 으로 채우기 */
    private static Task<Void> ensureCounters(DocumentSnapshot doc) {
        Map<String, Object> zero = new HashMap<>();
        for (String field : new String[]{"ratingAvg", "ratingCount", "saveCount"}) {
            if (!doc.contains(field)) {
                zero.put(field, 0);
            }
        }
        return zero.isEmpty() ? Tasks.<Void>forResult(null) : doc.getReference().update(zero);
    }

    /** 앱 안 사진 파일 → 바이트 */
    private static byte[] readRaw(Context context, int res) {
        try (InputStream in = context.getResources().openRawResource(res)) {
            // (readAllBytes 는 안드로이드 13 이상 전용이라 직접 읽음)
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("사진을 읽지 못했어요", e);
        }
    }
}
