package com.example.maze_maze;

import android.content.Context;
import android.net.Uri;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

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
 * [예시 조합 등록] 시연용 조합 5개를 Firestore combos 에 넣는 임시 기능
 *
 * - 홈 화면의 '마제마제' 로고를 길게 누르면 실행 (로그인 필요, 작성자 = 지금 로그인한 계정)
 * - 사진은 앱 안(res/drawable-nodpi/seed_combo_*.jpg)에 넣어 둔 것을 Firebase Storage 에 올린 뒤,
 *   받은 다운로드 주소를 combos 문서의 mainPhotoUrl 에 저장
 * - 문서 id 를 고정(seed-1 ~ seed-5)해 두어서, 여러 번 눌러도 5개가 늘어나지 않고 덮어씀
 *
 * 시연 · 제출 전에 이 클래스와 HomeFragment 의 길게 누르기 연결을 지우면 됩니다.
 */
public final class SeedData {

    private SeedData() {
    }

    /** 제품 한 개 (combos.products 배열의 원소) */
    private static Map<String, Object> product(String name, String nameJp, String storeType, String storeName) {
        Map<String, Object> p = new HashMap<>();
        p.put("name", name);
        p.put("nameJp", nameJp);
        p.put("storeType", storeType);   // 편의점 · 돈키호테 · 슈퍼마켓 · 백화점 · 기타
        p.put("storeName", storeName);   // 화면에 보이는 매장 이름
        return p;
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

    private static final class Seed {
        final String id;
        final int photoRes;
        final String title;
        final List<Map<String, Object>> products;
        final List<Map<String, Object>> steps;
        final List<String> tags;
        final int order;   // 최신순 정렬용 (숫자가 클수록 나중에 올린 것처럼)

        Seed(String id, int photoRes, String title, List<Map<String, Object>> products,
             List<Map<String, Object>> steps, List<String> tags, int order) {
            this.id = id;
            this.photoRes = photoRes;
            this.title = title;
            this.products = products;
            this.steps = steps;
            this.tags = tags;
            this.order = order;
        }
    }

    private static List<Seed> seeds() {
        List<Seed> list = new ArrayList<>();

        list.add(new Seed("seed-1", R.drawable.seed_combo_1_dongpa_mongo, "동파육 몽고탄멘",
                Arrays.asList(
                        product("몽고탄멘 나카모토 컵라면", "蒙古タンメン中本", "편의점", "세븐일레븐"),
                        product("부타노 가쿠니 (돼지고기 조림)", "豚の角煮", "편의점", "세븐일레븐")),
                steps(
                        "컵라면 뚜껑을 반쯤 열고 매운 오일 봉지는 꺼내 뚜껑 위에 올려 둬요. 뜨거운 물을 안쪽 선까지 붓고 용기에 적힌 시간만큼 기다려요.",
                        "기다리는 동안 가쿠니를 포장에 적힌 시간만큼 전자레인지에 데워요.",
                        "면을 한 번 풀어 준 뒤 데운 가쿠니를 조림 국물까지 통째로 올려요.",
                        "매운 오일을 뿌려 섞어 먹어요. 매운 걸 잘 못 먹으면 오일은 반만 넣어도 충분해요."),
                Arrays.asList("매운맛", "든든한 한 끼"), 5));

        list.add(new Seed("seed-2", R.drawable.seed_combo_2_mukumi_konjac, "무쿠미 곤약 에이드",
                Arrays.asList(
                        product("키레토 레몬 무쿠미", "キレートレモン MUKUMI", "편의점", "세븐일레븐"),
                        product("곤약바타케 포도맛", "蒟蒻畑 ぶどう味", "편의점", "세븐일레븐"),
                        product("세븐카페 얼음컵", "セブンカフェ アイスカップ", "편의점", "세븐일레븐")),
                steps(
                        "냉동 코너에서 얼음컵을 꺼내 준비해요.",
                        "곤약바타케 파우치를 손으로 몇 번 주물러 젤리를 잘게 부순 뒤 얼음컵 바닥에 짜 넣어요.",
                        "키레토 레몬 무쿠미를 천천히 부어요. 보라색 젤리 층과 레몬 층이 나뉘어 보여요.",
                        "굵은 빨대로 한 번 저은 뒤 젤리와 같이 마셔요."),
                Arrays.asList("달달한 맛", "가벼운 간식"), 4));

        list.add(new Seed("seed-3", R.drawable.seed_combo_3_yaki_galbi_soba, "야끼 갈비 소바",
                Arrays.asList(
                        product("페양구 야키소바", "ペヤング ソースやきそば", "편의점", "세븐일레븐"),
                        product("숯불 규카루비야키", "炭火で焼いた牛カルビ焼", "편의점", "세븐일레븐"),
                        product("온센타마고", "温泉たまご", "편의점", "세븐일레븐")),
                steps(
                        "페양구 뚜껑을 열어 소스와 후레이크를 꺼내고, 뜨거운 물을 안쪽 선까지 부어 3분 기다려요.",
                        "기다리는 동안 규카루비야키를 포장에 적힌 시간만큼 전자레인지에 데워요.",
                        "뚜껑의 물 빼는 구멍으로 물을 버리고 소스를 넣어 골고루 비벼요.",
                        "데운 갈비를 면 위에 올리고, 온센타마고를 깨서 가운데 얹은 뒤 함께 들어 있는 소스를 뿌려요.",
                        "노른자를 터뜨려 면과 갈비에 비벼 먹어요."),
                Arrays.asList("짭짤한 맛", "든든한 한 끼"), 3));

        list.add(new Seed("seed-4", R.drawable.seed_combo_4_egg_chicken_sand, "에그 치킨 샌드",
                Arrays.asList(
                        product("타마고 산도", "たまごサンド", "편의점", "세븐일레븐"),
                        product("나나치키 (계산대 핫스낵)", "ななチキ", "편의점", "세븐일레븐")),
                steps(
                        "계산대에서 나나치키를 따뜻할 때 사요.",
                        "타마고 산도 포장을 벗기고 빵 사이를 살짝 벌려요.",
                        "나나치키를 달걀 샐러드 위에 끼워 넣고 손바닥으로 꾹 눌러요.",
                        "취향에 따라 머스터드나 케첩을 조금 뿌려 먹어요."),
                Arrays.asList("고소한 맛", "든든한 한 끼"), 2));

        list.add(new Seed("seed-5", R.drawable.seed_combo_5_pucchin_shake, "푸칭 밀크쉐이크",
                Arrays.asList(
                        product("푸칭 푸딩", "プッチンプリン", "편의점", "세븐일레븐"),
                        product("맥쉐이크 바닐라", "マックシェイク バニラ", "기타", "맥도날드")),
                steps(
                        "맥도날드에서 맥쉐이크 바닐라를 사요.",
                        "쉐이크 뚜껑을 열고, 푸칭 푸딩을 컵 위에서 뒤집어 바닥의 손잡이를 똑 꺾으면 푸딩이 쏙 떨어져요.",
                        "숟가락으로 푸딩을 대충 으깨 쉐이크와 섞어요. 캐러멜 소스가 섞이면서 맛이 진해져요.",
                        "굵은 빨대로 마시거나 숟가락으로 떠먹어요."),
                Arrays.asList("달달한 맛", "가벼운 간식"), 1));

        return list;
    }

    /** 예시 5개 등록 → 모두 끝나면 onDone(성공 여부) */
    public static void upload(Context context, Consumer<Boolean> onDone) {
        FirebaseUser user = AppState.user();
        if (user == null) {
            onDone.accept(false);
            return;
        }
        Context app = context.getApplicationContext();
        List<Task<Void>> tasks = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Seed seed : seeds()) {
            tasks.add(uploadOne(app, user, seed, now));
        }
        Tasks.whenAll(tasks).addOnCompleteListener(task -> onDone.accept(task.isSuccessful()));
    }

    /** ① 사진을 Storage combos/{id}/main.jpg 에 올리고 ② 받은 주소로 combos/{id} 문서 쓰기 */
    private static Task<Void> uploadOne(Context context, FirebaseUser user, Seed seed, long now) {
        byte[] bytes;
        try (InputStream in = context.getResources().openRawResource(seed.photoRes)) {
            bytes = in.readAllBytes();
        } catch (IOException e) {
            return Tasks.forException(e);
        }
        StorageReference photo = FirebaseStorage.getInstance().getReference("combos/" + seed.id + "/main.jpg");
        StorageMetadata metadata = new StorageMetadata.Builder().setContentType("image/jpeg").build();

        return photo.putBytes(bytes, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        throw task.getException();
                    }
                    return photo.getDownloadUrl();
                })
                .continueWithTask(task -> {
                    Uri url = task.getResult();
                    Map<String, Object> combo = new HashMap<>();
                    combo.put("authorUid", user.getUid());
                    combo.put("authorNickname", AppState.nickname());
                    combo.put("title", seed.title);
                    combo.put("mainPhotoUrl", url.toString());
                    combo.put("photoUrls", Arrays.asList(url.toString()));
                    combo.put("products", seed.products);
                    combo.put("steps", seed.steps);
                    combo.put("tags", seed.tags);
                    combo.put("ratingAvg", 0);
                    combo.put("ratingCount", 0);
                    combo.put("saveCount", 0);
                    // 최신순이 seed-1 → seed-5 순서로 보이도록 1분씩 차이를 둠
                    combo.put("createdAt", new Timestamp(new Date(now - (5 - seed.order) * 60_000L)));
                    combo.put("updatedAt", FieldValue.serverTimestamp());
                    return Db.store().collection(Db.COMBOS).document(seed.id).set(combo);
                });
    }
}
