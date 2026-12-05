package com.example.maze_maze;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * 맛 · 상황 태그와 매장 종류: '저장하는 값'과 '화면에 보이는 글자' 나누기
 *
 * - Firestore 에는 언제나 한국어 값("매운맛", "편의점")으로 저장하고 비교함 (필터 · 검색이 이 값으로 동작)
 * - 화면에는 지금 앱 언어의 글자로 보여 줌 (일본어면 "辛い", "コンビニ")
 * - 레이아웃의 태그 칩 · 매장 라디오에는 android:tag 에 한국어 값을 적어 두었고, keyOf(view) 로 꺼냄
 */
public final class Labels {

    private Labels() {
    }

    /** 한국어 값 → 화면 글자 리소스 */
    private static final Map<String, Integer> RES = new HashMap<>();

    static {
        RES.put("매운맛", R.string.taste_spicy);
        RES.put("달달한 맛", R.string.taste_sweet);
        RES.put("짭짤한 맛", R.string.taste_salty);
        RES.put("고소한 맛", R.string.taste_nutty);
        RES.put("덜 느끼한 맛", R.string.taste_light);
        RES.put("활력 충전", R.string.situation_energy);
        RES.put("든든한 한 끼", R.string.situation_meal);
        RES.put("가벼운 간식", R.string.situation_snack);
        RES.put("해장", R.string.situation_hangover);
        RES.put("한국 맛 그리울 때", R.string.situation_korean);
        RES.put("새콤한 맛", R.string.taste_sour);
        RES.put("담백한 맛", R.string.taste_plain);
        RES.put("진한 맛", R.string.taste_rich);
        RES.put("쌉쌀한 맛", R.string.taste_bitter);
        RES.put("크리미한 맛", R.string.taste_creamy);
        RES.put("야식", R.string.situation_late_night);
        RES.put("아침 식사", R.string.situation_breakfast);
        RES.put("술안주", R.string.situation_drinks);
        RES.put("디저트", R.string.situation_dessert);
        RES.put("나눠 먹기", R.string.situation_share);
        RES.put("그냥 섞기", R.string.cooking_mix);
        RES.put("뜨거운 물", R.string.cooking_hot_water);
        RES.put("전자레인지", R.string.cooking_microwave);
        RES.put("3분 완성", R.string.cooking_3min);
        RES.put("도구 없이", R.string.cooking_no_tools);
        RES.put("차갑게 먹기", R.string.cooking_cold);
        RES.put("얼음 필요", R.string.cooking_ice);
        RES.put("그릇 하나로", R.string.cooking_one_bowl);
        RES.put("칼 · 가위 없이", R.string.cooking_no_knife);
        RES.put("걸으면서 먹기", R.string.cooking_walk);
        RES.put("편의점", R.string.store_cvs);
        RES.put("돈키호테", R.string.store_donki);
        RES.put("슈퍼마켓", R.string.store_super);
        RES.put("백화점", R.string.store_department);
        RES.put("기타", R.string.store_etc);
    }

    /** 저장된 값("매운맛" · "편의점") → 지금 언어의 화면 글자. 모르는 값이면 그대로 */
    public static String of(Context context, String key) {
        if (key == null) {
            return "";
        }
        Integer res = RES.get(key);
        return res == null ? key : context.getString(res);
    }

    /** 앱 전체 언어로 (화면이 없는 곳: 카드 안내 문구 등) */
    public static String of(String key) {
        return of(MazeApp.get(), key);
    }

    /** 칩 · 라디오의 저장 값: android:tag 에 적어 둔 한국어 값, 없으면 글자 그대로 */
    public static String keyOf(View view) {
        Object tag = view.getTag();
        if (tag instanceof String) {
            return (String) tag;
        }
        return view instanceof TextView ? ((TextView) view).getText().toString() : "";
    }
}
