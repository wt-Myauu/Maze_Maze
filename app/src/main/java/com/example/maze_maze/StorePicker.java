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
 * - suggestionsOf   : 그 제품이 팔렸던 매장 목록 (제품 추가 화면의 '이 제품을 판 곳' 칩에도 씀)
 * - 구매한 날: 오늘 / 날짜 선택(달력, 최근 30일 안) → OnPicked 로 함께 넘김
 * - 지점 고르기 화면 (part_branch_picker): 제보된 지점이 있으면 지점명 칸을 눌렀을 때
 *   시트를 겹쳐 띄우지 않고 같은 시트 안에서 '지점 고르기' 화면으로 바꿈 (검색 · 전체 목록 · 새 지점 입력)
 */
public final class StorePicker {

    /** 한 번에 보여 줄 추천 칩 수 */
    private static final int MAX_SUGGESTIONS = 6;
    private static final SimpleDateFormat DAY = new SimpleDateFormat("MM.dd", Locale.KOREA);

    private StorePicker() {
    }

    /** 매장을 다 골랐을 때 */
    public interface OnPicked {
        /** boughtAt: 구매한 날 (밀리초) */
        void picked(String storeType, String branch, long boughtAt);
    }

    /** 이전에 제보된 지점 하나 */
    public static class Suggestion {
        public final String type;
        public final String branch;
        final String key;   // 띄어쓰기 없앤 지점명 (입력한 글자와 비교용)
        int count;          // 제보 수
        long lastAt;        // 마지막 제보 시각 (밀리초, 모르면 0)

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
            com.google.firebase.Timestamp at = doc.getTimestamp("createdAt");
            item.lastAt = at == null ? 0 : at.toDate().getTime();   // 최신순이라 처음 나온 것이 마지막 제보
            Suggestion old = byKey.putIfAbsent(item.type + "|" + item.key, item);
            (old == null ? item : old).count++;
        }
        List<Suggestion> all = new ArrayList<>(byKey.values());
        all.sort((x, y) -> Integer.compare(y.count, x.count));   // 안정 정렬: 수가 같으면 최근순 유지
        return all;
    }

    /** "편의점 · 세븐일레븐 시부야점" (있는 것만, 매장 종류는 지금 언어 글자로) */
    public static String storeText(String type, String branch) {
        String t = type == null ? "" : Labels.of(type);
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
            if (child instanceof RadioButton && type.equals(Labels.keyOf(child))) {   // 저장 값(한국어)으로 비교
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
            bindBranchList(activity, dialog, all, group, input);
        });
    }

    // =====================================================================
    // 지점 고르기 화면 (같은 시트 안)
    // =====================================================================

    /**
     * 제보된 지점이 있으면 지점명 칸을 '누르면 지점 고르기 화면'으로 바꿈
     * - 시트의 다른 내용(손잡이 막대 빼고)을 숨기고 part_branch_picker 만 보여 줌, 시트는 끝까지 펼침
     * - ‹ · 뒤로 가기 → 앞 화면으로 (숨긴 내용을 원래대로)
     */
    private static void bindBranchList(Activity activity, BottomSheetDialog dialog, List<Suggestion> all,
                                       RadioGroup group, EditText input) {
        View picker = dialog.findViewById(R.id.layout_branch_picker);
        if (picker == null || all.isEmpty()) {
            return;   // 제보된 지점이 없으면 지금처럼 직접 입력
        }
        ViewGroup root = (ViewGroup) picker.getParent();
        EditText search = dialog.findViewById(R.id.et_branch_search);
        View scroll = dialog.findViewById(R.id.scroll_branch_list);
        ViewGroup.LayoutParams lp = scroll.getLayoutParams();
        lp.height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.5f);
        scroll.setLayoutParams(lp);

        int[] saved = new int[root.getChildCount()];   // 숨기기 전 visibility
        androidx.activity.OnBackPressedCallback back = new androidx.activity.OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeBranchList(activity, root, picker, saved, this, search);
            }
        };
        dialog.getOnBackPressedDispatcher().addCallback(back);

        Runnable render = () -> renderBranchList(activity, dialog, all, group, input, search,
                () -> closeBranchList(activity, root, picker, saved, back, search));
        search.addTextChangedListener(new TextWatcher() {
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
        dialog.findViewById(R.id.btn_branch_back).setOnClickListener(v -> back.handleOnBackPressed());

        // 지점명 칸: 직접 타이핑 대신 누르면 지점 고르기 화면 (새 지점은 그 화면에서 입력)
        input.setFocusable(false);
        input.setHint(activity.getString(R.string.j_branch_hint_pick));
        input.setOnClickListener(v -> {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                saved[i] = child.getVisibility();
                if (child != picker && i != 0) {   // 0번은 손잡이 막대
                    child.setVisibility(View.GONE);
                }
            }
            picker.setVisibility(View.VISIBLE);
            search.setText("");
            render.run();
            back.setEnabled(true);
            dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        });
    }

    /** 지점 고르기 화면 닫기 → 숨겼던 내용을 원래대로 */
    private static void closeBranchList(Activity activity, ViewGroup root, View picker, int[] saved,
                                        androidx.activity.OnBackPressedCallback back, EditText search) {
        for (int i = 0; i < root.getChildCount() && i < saved.length; i++) {
            View child = root.getChildAt(i);
            if (child != picker) {
                child.setVisibility(saved[i]);
            }
        }
        picker.setVisibility(View.GONE);
        back.setEnabled(false);
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        }
    }

    /** 고른 매장 종류 · 검색어에 맞는 지점 목록 + '새 지점으로 입력' */
    private static void renderBranchList(Activity activity, BottomSheetDialog dialog, List<Suggestion> all,
                                         RadioGroup group, EditText input, EditText search, Runnable close) {
        RadioButton checked = group.findViewById(group.getCheckedRadioButtonId());
        String type = checked == null ? "" : Labels.keyOf(checked);
        String raw = search.getText().toString().trim();
        String query = normalize(raw);

        ViewGroup list = dialog.findViewById(R.id.list_branches);
        list.removeAllViews();
        boolean exact = false;
        for (Suggestion item : all) {
            if (!type.isEmpty() && !item.type.isEmpty() && !type.equals(item.type)) {
                continue;
            }
            if (!query.isEmpty() && !item.key.contains(query)) {
                continue;
            }
            exact |= item.key.equals(query);
            View row = activity.getLayoutInflater().inflate(R.layout.item_branch_row, list, false);
            ((TextView) row.findViewById(R.id.tv_branch_name)).setText(item.branch);
            String meta = activity.getString(R.string.j_branch_meta, item.count) + (item.lastAt > 0 ? " · " + DAY.format(new Date(item.lastAt)) : "");
            ((TextView) row.findViewById(R.id.tv_branch_meta)).setText(meta);
            row.setOnClickListener(v -> {
                input.setText(item.branch);
                checkType(group, item.type);
                close.run();
            });
            list.addView(row);
        }
        int n = list.getChildCount();
        String label = Labels.of(activity, type);
        ((TextView) dialog.findViewById(R.id.tv_branch_count)).setText(query.isEmpty()
                ? (n > 0 ? activity.getString(R.string.j_branch_count, label, n) : activity.getString(R.string.j_branch_none, label))
                : (n > 0 ? activity.getString(R.string.j_branch_search_count, n) : activity.getString(R.string.j_branch_search_none)));

        TextView add = dialog.findViewById(R.id.btn_branch_new);
        add.setVisibility(!query.isEmpty() && !exact ? View.VISIBLE : View.GONE);
        add.setText(activity.getString(R.string.j_branch_new, raw));
        add.setOnClickListener(v -> {
            input.setText(raw);
            close.run();
        });
    }

    /** 지금 고른 매장 종류 · 입력한 글자에 맞는 지점만 칩으로 다시 그림 */
    private static void renderChips(Activity activity, List<Suggestion> all, RadioGroup group,
                                    EditText input, View scroll, ViewGroup box) {
        RadioButton checked = group.findViewById(group.getCheckedRadioButtonId());
        String type = checked == null ? "" : Labels.keyOf(checked);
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
     * [beta] '현재 위치로 매장 찾기' 버튼 연결 ('어디서 샀나요?' · '여기서 봤어요' 시트 공통)
     * - 짧게 누르기: 실제 현재 위치 주변 / 길게 누르기: 시연용 위치(시부야역) 주변
     * - 목록에서 고르면 매장 종류 라디오와 지점명 칸을 채움
     * - 시트 레이아웃에 btn_find_by_location · tv_nearby_status · scroll_nearby · list_nearby 가 있어야 함
     */
    public static void bindNearby(Activity activity, BottomSheetDialog dialog, RadioGroup group, EditText input) {
        View findButton = dialog.findViewById(R.id.btn_find_by_location);
        if (findButton == null) {
            return;
        }
        NearbyStores.OnPicked fill = store -> {
            checkType(group, store.storeType);
            input.setText(store.name);
        };
        findButton.setOnClickListener(v ->
                NearbyStores.find(activity, dialog.findViewById(R.id.tv_nearby_status),
                        dialog.findViewById(R.id.scroll_nearby), dialog.findViewById(R.id.list_nearby),
                        dialog::isShowing, fill));
        // [시연용] 길게 누르면 실제 위치 대신 시부야역 주변에서 찾기 (한국에서 발표 · 에뮬레이터 위치가 안 바뀔 때)
        findButton.setOnLongClickListener(v -> {
            Ui.toast(activity, activity.getString(R.string.j_nearby_demo));
            NearbyStores.findAtDemo(activity, dialog.findViewById(R.id.tv_nearby_status),
                    dialog.findViewById(R.id.scroll_nearby), dialog.findViewById(R.id.list_nearby),
                    dialog::isShowing, fill);
            return true;
        });
    }

    /**
     * '어디서 샀나요?' 바텀 시트 (dialog_where_bought.xml)
     * @param productName 시트 위에 보일 제품 이름 (없으면 "새 제품")
     * @param productId   추천 칩을 만들 제품 (새 제품이면 null → 칩 없음)
     * @param type        미리 골라 둘 매장 종류 (없으면 편의점)
     * @param branch      미리 채워 둘 지점명
     * @param boughtAt    미리 골라 둘 구매한 날 (0 이면 오늘)
     */
    public static void showWhereBought(Activity activity, String productName, String productId,
                                       String type, String branch, long boughtAt, OnPicked onPicked) {
        BottomSheetDialog dialog = Ui.bottomSheet(activity, R.layout.dialog_where_bought);
        dialog.findViewById(R.id.btn_where_close).setOnClickListener(v -> dialog.dismiss());

        ((TextView) dialog.findViewById(R.id.tv_where_product)).setText(
                productName == null || productName.isEmpty() ? activity.getString(R.string.j_new_product) : productName);
        long[] picked = {boughtAt > 0 && !isToday(boughtAt) ? boughtAt : 0};   // 0 = 오늘
        bindDate(activity, dialog, picked);

        RadioGroup group = dialog.findViewById(R.id.rg_where_store_type);
        EditText input = dialog.findViewById(R.id.et_where_branch);
        checkType(group, type);

        // [beta] 현재 위치로 근처 매장 찾기 → 고르면 매장 종류 · 지점명 자동 채우기 (NearbyStores, OpenStreetMap)
        bindNearby(activity, dialog, group, input);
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
            onPicked.picked(Labels.keyOf(checked), input.getText().toString().trim(),
                    picked[0] > 0 ? picked[0] : System.currentTimeMillis());
        });
        dialog.show();
    }

    // =====================================================================
    // 구매한 날
    // =====================================================================

    private static boolean isToday(long millis) {
        return DAY.format(new Date(millis)).equals(DAY.format(new Date()));
    }

    /** "12.05" */
    public static String dayText(long millis) {
        return DAY.format(new Date(millis));
    }

    /**
     * 구매한 날 라디오: [오늘 (12.05)] / [날짜 선택]
     * - '날짜 선택'을 누를 때마다 달력(DatePickerDialog)을 띄움. 오늘까지, 최근 30일 안에서만 고를 수 있음
     * - 고르면 버튼 글자가 '12.03' 처럼 바뀌고, 취소하면 원래 고른 쪽으로 되돌림
     * @param picked picked[0] 에 고른 날(밀리초)을 넣음. 0 이면 오늘
     */
    private static void bindDate(Activity activity, BottomSheetDialog dialog, long[] picked) {
        RadioButton today = dialog.findViewById(R.id.rb_where_today);
        RadioButton pick = dialog.findViewById(R.id.rb_where_pick_date);
        today.setText(activity.getString(R.string.j_today, DAY.format(new Date())));
        Runnable show = () -> {
            if (picked[0] > 0) {
                pick.setText(DAY.format(new Date(picked[0])));
                pick.setChecked(true);
            } else {
                pick.setText(activity.getString(R.string.j_pick_date));
                today.setChecked(true);
            }
        };
        show.run();
        today.setOnClickListener(v -> {
            picked[0] = 0;
            show.run();
        });
        pick.setOnClickListener(v -> {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            if (picked[0] > 0) {
                cal.setTimeInMillis(picked[0]);
            }
            android.app.DatePickerDialog dlg = new android.app.DatePickerDialog(activity, (view, y, m, d) -> {
                java.util.Calendar chosen = java.util.Calendar.getInstance();
                chosen.set(y, m, d, 12, 0, 0);
                picked[0] = isToday(chosen.getTimeInMillis()) ? 0 : chosen.getTimeInMillis();
                show.run();
            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH));
            long now = System.currentTimeMillis();
            dlg.getDatePicker().setMaxDate(now);
            dlg.getDatePicker().setMinDate(now - 30L * 24 * 60 * 60 * 1000);
            dlg.setOnCancelListener(d -> show.run());   // 취소하면 원래 고른 쪽으로
            dlg.show();
        });
    }
}
