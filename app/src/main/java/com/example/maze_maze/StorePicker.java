package com.example.maze_maze;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * 매장 고르기 도우미 → 제품 추가 · 조합 등록 · 제품 정보 화면에서 같이 씀
 *
 * - showWhereBought : '어디서 샀나요?' 바텀 시트 (dialog_where_bought.xml)
 * - bindSuggestions : 시트 안 '이전에 제보된 지점' 칩
 *     · 같은 매장 종류 + 지점명(띄어쓰기 무시)은 하나로 묶고, 제보가 많은 곳부터 (같으면 최근순)
 *     · 고른 매장 종류의 지점만, 지점명 칸에 친 글자가 들어간 지점만 보여 줌 (최대 6개)
 *     · 칩을 누르면 매장 종류와 지점명이 그대로 채워짐 → 같은 매장을 같은 이름으로 기록
 * - topStore        : 그 제품에서 가장 많이 제보된 매장 (제품을 고를 때 구매처를 미리 채우는 데 씀)
 */
public final class StorePicker {

    /** 한 번에 보여 줄 추천 칩 수 */
    private static final int MAX_SUGGESTIONS = 6;
    private static final SimpleDateFormat DAY = new SimpleDateFormat("MM.dd", Locale.KOREA);

    private StorePicker() {
    }

    /** 매장을 다 골랐을 때 */
    public interface OnPicked {
        void picked(String storeType, String branch);
    }

    /** 이전에 제보된 지점 하나 */
    public static class Suggestion {
        public final String type;
        public final String branch;
        final String key;   // 띄어쓰기 없앤 지점명 (입력한 글자와 비교용)
        int count;          // 제보 수

        Suggestion(String type, String branch) {
            this.type = type == null ? "" : type;
            this.branch = branch;
            this.key = normalize(branch);
        }
    }

    /** 띄어쓰기를 없애고 소문자로 ("세븐일레븐 시부야점" → "세븐일레븐시부야점") */
    public static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    /** 제보 목록(최신순) → 추천 목록 (제보 많은 순, 같으면 최근순) */
    public static List<Suggestion> suggestionsOf(List<DocumentSnapshot> docs) {
        LinkedHashMap<String, Suggestion> byKey = new LinkedHashMap<>();
        for (DocumentSnapshot doc : docs) {
            String branch = doc.getString("branch");
            if (branch == null || branch.trim().isEmpty()) {
                continue;
            }
            Suggestion item = new Suggestion(doc.getString("storeType"), branch.trim());
            Suggestion old = byKey.putIfAbsent(item.type + "|" + item.key, item);
            (old == null ? item : old).count++;
        }
        List<Suggestion> all = new ArrayList<>(byKey.values());
        all.sort((x, y) -> Integer.compare(y.count, x.count));   // 안정 정렬: 수가 같으면 최근순 유지
        return all;
    }

    /** 가장 많이 제보된 매장 (없으면 null) */
    public static Suggestion topStore(List<DocumentSnapshot> docs) {
        List<Suggestion> all = suggestionsOf(docs);
        return all.isEmpty() ? null : all.get(0);
    }

    /** "편의점 · 세븐일레븐 시부야점" (있는 것만) */
    public static String storeText(String type, String branch) {
        String t = type == null ? "" : type;
        if (branch == null || branch.isEmpty() || branch.equals(t)) {
            return t;
        }
        return t.isEmpty() ? branch : t + " · " + branch;
    }

    /** 라디오 묶음에서 글자가 type 인 것을 고름 */
    public static void checkType(RadioGroup group, String type) {
        if (type == null || group == null) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof RadioButton && type.equals(((RadioButton) child).getText().toString())) {
                ((RadioButton) child).setChecked(true);
            }
        }
    }

    /**
     * 시트에 추천 칩 연결 (productId 가 없으면 칩 줄은 숨긴 채로 둠)
     * @param group  매장 종류 라디오 묶음
     * @param input  지점명 입력칸
     * @param scroll 칩 줄 (가로 스크롤)
     * @param box    칩이 들어갈 칸
     */
    public static void bindSuggestions(Activity activity, BottomSheetDialog dialog, String productId,
                                       RadioGroup group, EditText input, View scroll, ViewGroup box) {
        scroll.setVisibility(View.GONE);
        if (productId == null || productId.isEmpty()) {
            return;
        }
        Db.foundStoreHistory(productId).addOnSuccessListener(snapshot -> {
            if (!dialog.isShowing()) {
                return;
            }
            List<Suggestion> all = suggestionsOf(snapshot.getDocuments());
            Runnable render = () -> renderChips(activity, all, group, input, scroll, box);
            input.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    render.run();
                }
            });
            group.setOnCheckedChangeListener((g, checkedId) -> render.run());
            render.run();
        });
    }

    /** 지금 고른 매장 종류 · 입력한 글자에 맞는 지점만 칩으로 다시 그림 */
    private static void renderChips(Activity activity, List<Suggestion> all, RadioGroup group,
                                    EditText input, View scroll, ViewGroup box) {
        RadioButton checked = group.findViewById(group.getCheckedRadioButtonId());
        String type = checked == null ? "" : checked.getText().toString();
        String typed = normalize(input.getText().toString());

        box.removeAllViews();
        for (Suggestion item : all) {
            if (box.getChildCount() >= MAX_SUGGESTIONS) {
                break;
            }
            if (!type.isEmpty() && !item.type.isEmpty() && !type.equals(item.type)) {
                continue;   // 다른 매장 종류
            }
            if (!typed.isEmpty() && (!item.key.contains(typed) || item.key.equals(typed))) {
                continue;   // 입력한 글자가 안 들어 있거나, 이미 그 이름을 다 입력했음
            }
            TextView chip = (TextView) activity.getLayoutInflater().inflate(R.layout.item_branch_chip, box, false);
            chip.setText(item.count > 1 ? item.branch + " (" + item.count + ")" : item.branch);
            chip.setOnClickListener(v -> {
                input.setText(item.branch);
                input.setSelection(input.length());
                checkType(group, item.type);
            });
            box.addView(chip);
        }
        scroll.setVisibility(box.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    /**
     * '어디서 샀나요?' 바텀 시트 (dialog_where_bought.xml)
     * @param productName 시트 위에 보일 제품 이름 (없으면 "새 제품")
     * @param productId   추천 칩을 만들 제품 (새 제품이면 null → 칩 없음)
     * @param type        미리 골라 둘 매장 종류 (없으면 편의점)
     * @param branch      미리 채워 둘 지점명
     */
    public static void showWhereBought(Activity activity, String productName, String productId,
                                       String type, String branch, OnPicked onPicked) {
        BottomSheetDialog dialog = Ui.bottomSheet(activity, R.layout.dialog_where_bought);
        dialog.findViewById(R.id.btn_where_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_find_by_location).setOnClickListener(v ->
                Ui.toast(activity, "현재 위치로 매장 찾기는 준비 중이에요 (beta)"));

        ((TextView) dialog.findViewById(R.id.tv_where_product)).setText(
                productName == null || productName.isEmpty() ? "새 제품" : productName);
        ((TextView) dialog.findViewById(R.id.rb_where_today)).setText("오늘 (" + DAY.format(new Date()) + ")");

        RadioGroup group = dialog.findViewById(R.id.rg_where_store_type);
        EditText input = dialog.findViewById(R.id.et_where_branch);
        checkType(group, type);
        if (branch != null) {
            input.setText(branch);
        }
        bindSuggestions(activity, dialog, productId, group, input,
                dialog.findViewById(R.id.scroll_where_suggest), dialog.findViewById(R.id.box_where_suggest));

        dialog.findViewById(R.id.btn_where_done).setOnClickListener(v -> {
            RadioButton checked = dialog.findViewById(group.getCheckedRadioButtonId());
            if (checked == null) {
                Ui.toast(activity, "매장 종류를 골라 주세요");
                return;
            }
            dialog.dismiss();
            onPicked.picked(checked.getText().toString(), input.getText().toString().trim());
        });
        dialog.show();
    }
}
