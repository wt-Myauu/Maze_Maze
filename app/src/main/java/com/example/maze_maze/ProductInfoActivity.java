package com.example.maze_maze;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * [제품 정보 · 발견 매장] activity_product_info.xml  (와이어프레임: 조합 상세 흐름 > 제품 정보)
 *
 * 화면 내용: Firestore products/{productId}
 * - 사진 · 한국어 이름 · 일본어 상품명 · 판매처(매장 종류 · 매장 이름)
 * - 품절 · 단종 신고가 3건 이상이면 '! 품절 많음 · 신고 N건' 표시
 * - 최근 10일 발견 매장: products/{id}/foundStores
 *
 * 버튼 (둘 다 로그인 필요)
 * - 여기서 봤어요 → 발견 매장 제보 시트 → foundStores 추가 + 신고 수 0 으로 (품절 표시 해제)
 * - 매장에 없어요 → 단종 · 품절 신고 대화상자 → reports/{uid} 저장 + 신고 수 +1 (계정당 한 번)
 *
 * 제품 id 가 없는 제품(예전에 조합 안에만 적어 둔 제품)은 넘겨받은 이름 · 사진만 보여 주고 제보 · 신고는 막음
 */
public class ProductInfoActivity extends AppCompatActivity {

    /** 제품 정보(이름 · 사진 · 매장 · productId)를 Map 으로 넘길 때 쓰는 이름표 */
    public static final String EXTRA_PRODUCT = "product";
    /** 신고가 이만큼 쌓이면 '품절 많음' */
    /** '최근 10일 발견 매장'에 보여 줄 매장 수 (같은 매장은 한 줄로 묶은 뒤) */
    private static final int MAX_FOUND_STORES = 5;

    /** 제보 창의 '이전에 제보된 지점' 칩 수 */
    private static final int MAX_BRANCH_SUGGESTIONS = 6;

    private static final int WARNING_COUNT = 3;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("MM.dd", Locale.KOREA);

    private String productId;
    private String productName = "";

    /** 조합 상세의 제품 줄에서 이 화면 열기 */
    public static void open(Context context, Map<String, Object> product) {
        Intent intent = new Intent(context, ProductInfoActivity.class);
        intent.putExtra(EXTRA_PRODUCT, new HashMap<>(product));
        context.startActivity(intent);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_product_info);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_product_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_found_here).setOnClickListener(v -> Ui.requireLogin(this, this::showFoundStoreSheet));
        findViewById(R.id.btn_not_in_store).setOnClickListener(v -> Ui.requireLogin(this, this::checkAndReport));

        HashMap<String, Object> product = getIntent().getSerializableExtra(EXTRA_PRODUCT, HashMap.class);
        if (product == null) {
            return;   // 예시 화면: 레이아웃 그대로
        }
        // 넘겨받은 내용으로 먼저 채우고 (빠르게 보이도록), 제품 id 가 있으면 Firestore 최신 내용으로 다시 채움
        showProduct(product, 0);
        productId = text(product, "productId");
        if (!productId.isEmpty()) {
            loadProduct();
        } else {
            productId = null;
            showFoundStores(null);
        }
    }

    // =====================================================================
    // 화면 채우기
    // =====================================================================

    private void loadProduct() {
        Db.product(productId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists() && !isFinishing()) {
                        Long count = doc.getLong("reportCount");
                        showProduct(Db.productOf(doc), count == null ? 0 : count);
                    }
                })
                .addOnFailureListener(e -> Ui.toast(this, "제품 정보를 불러오지 못했어요"));
        Db.recentFoundStores(productId)
                .addOnSuccessListener(snapshot -> showFoundStores(snapshot.isEmpty() ? null : snapshot.getDocuments()))
                .addOnFailureListener(e -> showFoundStores(null));
    }

    private void showProduct(Map<String, Object> product, long reportCount) {
        productName = text(product, "name");
        ((TextView) findViewById(R.id.tv_info_name)).setText(productName);
        TextView nameJp = findViewById(R.id.tv_info_name_jp);
        nameJp.setText(text(product, "nameJp"));
        nameJp.setVisibility(text(product, "nameJp").isEmpty() ? View.GONE : View.VISIBLE);
        Ui.loadPhoto(findViewById(R.id.iv_product_big), text(product, "photoUrl"));

        // 판매처: 매장 종류 · 매장 이름 알약
        showStore(text(product, "storeType"), text(product, "storeName"));

        // 품절 · 단종 신고 경고
        TextView warning = findViewById(R.id.tv_info_warning);
        warning.setVisibility(reportCount >= WARNING_COUNT ? View.VISIBLE : View.GONE);
        warning.setText("! 품절 많음 · 신고 " + reportCount + "건");
    }

    /** "처음 등록된 구매처 · 세븐일레븐 시부야점 (편의점)" 한 줄. 둘 다 없으면 숨김 */
    private void showStore(String type, String name) {
        TextView store = findViewById(R.id.tv_info_store);
        String where;
        if (!name.isEmpty() && !type.isEmpty()) {
            where = name + " (" + type + ")";
        } else {
            where = name.isEmpty() ? type : name;
        }
        store.setText("처음 등록된 구매처 · " + where);
        store.setVisibility(where.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** 최근 10일 발견 매장 (item_found_store.xml). 없으면 안내 한 줄 */
    private void showFoundStores(java.util.List<DocumentSnapshot> docs) {
        ViewGroup list = findViewById(R.id.list_found_stores);
        list.removeAllViews();
        if (docs == null) {
            View row = getLayoutInflater().inflate(R.layout.item_found_store, list, false);
            ((TextView) row.findViewById(R.id.tv_found_store)).setText(productId == null
                    ? "이 제품은 발견 매장을 모을 수 없어요"
                    : "아직 제보가 없어요. 매장에서 보면 알려 주세요");
            ((TextView) row.findViewById(R.id.tv_found_date)).setText("");
            list.addView(row);
            return;
        }
        // 같은 매장(종류 · 지점명)은 한 줄로 묶음. 최신순으로 받았으니 처음 나온 날짜가 그 매장의 최근 제보 날짜
        java.util.LinkedHashMap<String, DocumentSnapshot> latest = new java.util.LinkedHashMap<>();
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (DocumentSnapshot doc : docs) {
            String store = storeText(doc);
            String key = store.replaceAll("\\s+", "");
            latest.putIfAbsent(key, doc);
            counts.merge(key, 1, Integer::sum);
        }
        int shown = 0;
        for (java.util.Map.Entry<String, DocumentSnapshot> entry : latest.entrySet()) {
            if (shown++ >= MAX_FOUND_STORES) {
                break;
            }
            DocumentSnapshot doc = entry.getValue();
            View row = getLayoutInflater().inflate(R.layout.item_found_store, list, false);
            ((TextView) row.findViewById(R.id.tv_found_store)).setText(storeText(doc));
            int count = counts.get(entry.getKey());
            TextView countView = row.findViewById(R.id.tv_found_count);
            countView.setText("제보 " + count + "건");
            countView.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
            Timestamp createdAt = doc.getTimestamp("createdAt");
            ((TextView) row.findViewById(R.id.tv_found_date)).setText(createdAt == null ? "" : DATE.format(createdAt.toDate()));
            list.addView(row);
        }
    }

    /** "편의점 · 세븐일레븐 시부야점" (종류나 지점명이 없으면 있는 것만) */
    private static String storeText(DocumentSnapshot doc) {
        String type = doc.getString("storeType");
        String branch = doc.getString("branch");
        String store = type == null ? "" : type;
        if (branch != null && !branch.isEmpty()) {
            store = store.isEmpty() ? branch : store + " · " + branch;
        }
        return store;
    }

    /** 제품 id 가 없으면 제보 · 신고를 막음 */
    private boolean canReport() {
        if (productId == null) {
            Ui.toast(this, "이 제품은 제보 · 신고를 받을 수 없어요");
            return false;
        }
        return true;
    }

    // =====================================================================
    // 여기서 봤어요
    // =====================================================================

    private void showFoundStoreSheet() {
        if (!canReport()) {
            return;
        }
        BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_found_store);
        dialog.findViewById(R.id.btn_found_close).setOnClickListener(v -> dialog.dismiss());
        Db.foundStoreHistory(productId).addOnSuccessListener(snapshot ->
                showBranchSuggestions(dialog, snapshot.getDocuments()));
        dialog.findViewById(R.id.btn_found_submit).setOnClickListener(v -> {
            RadioGroup typeGroup = dialog.findViewById(R.id.rg_found_store_type);
            RadioButton checked = dialog.findViewById(typeGroup.getCheckedRadioButtonId());
            if (checked == null) {
                Ui.toast(this, "매장 종류를 골라 주세요");
                return;
            }
            EditText branch = dialog.findViewById(R.id.et_found_branch);
            v.setEnabled(false);
            Db.reportFound(productId, checked.getText().toString(), branch.getText().toString().trim())
                    .addOnSuccessListener(unused -> {
                        dialog.dismiss();
                        Ui.toast(this, "제보해 주셔서 고마워요");
                        loadProduct();
                    })
                    .addOnFailureListener(e -> {
                        v.setEnabled(true);
                        Ui.toast(this, "제보하지 못했어요. 잠시 후 다시 시도해 주세요");
                    });
        });
        dialog.show();
    }

    /** 이전에 제보된 지점 하나 (같은 매장 종류 + 지점명은 하나로 묶음) */
    private static class BranchSuggestion {
        final String type;
        final String branch;
        final String key;     // 띄어쓰기 없앤 지점명 (입력한 글자와 비교용)
        int count;            // 제보 수 (많은 곳부터 보여 줌)

        BranchSuggestion(String type, String branch) {
            this.type = type == null ? "" : type;
            this.branch = branch;
            this.key = normalize(branch);
        }
    }

    /** 띄어쓰기를 없애고 소문자로 ("세븐일레븐 시부야점" → "세븐일레븐시부야점") */
    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 제보 창의 '이전에 제보된 지점' 칩
     * - 같은 매장 종류 + 지점명은 하나로 묶고, 제보가 많은 곳부터 (같으면 최근 제보순)
     * - 고른 매장 종류의 지점만 보여 줌 (편의점을 고르면 편의점 지점만)
     * - 지점명 칸에 글자를 치면 그 글자가 들어간 지점만 남김 (자동 완성처럼)
     * - 한 번에 최대 MAX_BRANCH_SUGGESTIONS 개
     */
    private void showBranchSuggestions(BottomSheetDialog dialog, java.util.List<DocumentSnapshot> docs) {
        if (!dialog.isShowing()) {
            return;
        }
        // 최신순으로 받았으니 처음 나온 순서 = 최근 제보순. 이 순서를 유지한 채 제보 수를 셈
        java.util.LinkedHashMap<String, BranchSuggestion> byKey = new java.util.LinkedHashMap<>();
        for (DocumentSnapshot doc : docs) {
            String branch = doc.getString("branch");
            if (branch == null || branch.trim().isEmpty()) {
                continue;
            }
            BranchSuggestion item = new BranchSuggestion(doc.getString("storeType"), branch.trim());
            BranchSuggestion old = byKey.putIfAbsent(item.type + "|" + item.key, item);
            (old == null ? item : old).count++;
        }
        java.util.List<BranchSuggestion> all = new java.util.ArrayList<>(byKey.values());
        all.sort((x, y) -> Integer.compare(y.count, x.count));   // 안정 정렬: 제보 수가 같으면 최근순 유지

        EditText input = dialog.findViewById(R.id.et_found_branch);
        RadioGroup typeGroup = dialog.findViewById(R.id.rg_found_store_type);
        Runnable render = () -> renderBranchChips(dialog, all);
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
        typeGroup.setOnCheckedChangeListener((group, checkedId) -> render.run());
        render.run();
    }

    /** 지금 고른 매장 종류 · 입력한 글자에 맞는 지점만 칩으로 다시 그림 */
    private void renderBranchChips(BottomSheetDialog dialog, java.util.List<BranchSuggestion> all) {
        ViewGroup box = dialog.findViewById(R.id.box_found_suggest);
        EditText input = dialog.findViewById(R.id.et_found_branch);
        RadioGroup typeGroup = dialog.findViewById(R.id.rg_found_store_type);
        RadioButton checked = dialog.findViewById(typeGroup.getCheckedRadioButtonId());
        String type = checked == null ? "" : checked.getText().toString();
        String typed = normalize(input.getText().toString());

        box.removeAllViews();
        for (BranchSuggestion item : all) {
            if (box.getChildCount() >= MAX_BRANCH_SUGGESTIONS) {
                break;
            }
            if (!type.isEmpty() && !item.type.isEmpty() && !type.equals(item.type)) {
                continue;   // 다른 매장 종류
            }
            if (!typed.isEmpty() && (!item.key.contains(typed) || item.key.equals(typed))) {
                continue;   // 입력한 글자가 안 들어 있거나, 이미 그 이름을 다 입력했음
            }
            TextView chip = (TextView) getLayoutInflater().inflate(R.layout.item_branch_chip, box, false);
            chip.setText(item.count > 1 ? item.branch + " (" + item.count + ")" : item.branch);
            chip.setOnClickListener(v -> {
                input.setText(item.branch);
                input.setSelection(input.length());
                checkStoreType(dialog, item.type);
            });
            box.addView(chip);
        }
        dialog.findViewById(R.id.scroll_found_suggest)
                .setVisibility(box.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    /** 매장 종류 라디오 중 글자가 type 인 것을 고름 */
    private static void checkStoreType(BottomSheetDialog dialog, String type) {
        RadioGroup group = dialog.findViewById(R.id.rg_found_store_type);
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

    // =====================================================================
    // 매장에 없어요
    // =====================================================================

    /** 이미 신고한 제품이면 토스트만, 아니면 신고 창 열기 (1계정당 1제품 1번) */
    private void checkAndReport() {
        if (!canReport()) {
            return;
        }
        Db.hasReported(productId)
                .addOnSuccessListener(reported -> {
                    if (reported) {
                        Ui.toast(this, "이미 신고한 제품이에요");
                    } else {
                        showReportDialog();
                    }
                })
                .addOnFailureListener(e -> showReportDialog());   // 확인 못 해도 신고할 때 한 번 더 막힘
    }

    /** 단종 · 품절 신고 (가운데 대화상자, 수업 실습 7-3 방식) */
    private void showReportDialog() {
        if (!canReport()) {
            return;
        }
        View view = Ui.inflate(this, R.layout.dialog_report_missing);
        AlertDialog dialog = Ui.centerDialog(this, view);
        ((TextView) view.findViewById(R.id.tv_report_product)).setText(productName + "의 상태를 알려주세요");

        EditText memo = view.findViewById(R.id.et_report_memo);
        TextView counter = view.findViewById(R.id.tv_report_count);
        memo.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                counter.setText(s.length() + " / 100");
            }
        });

        view.findViewById(R.id.btn_report_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_report_submit).setOnClickListener(v -> {
            RadioGroup typeGroup = view.findViewById(R.id.rg_report_type);
            int checked = typeGroup.getCheckedRadioButtonId();
            if (checked == View.NO_ID) {
                Ui.toast(this, "품절인지 단종인지 골라 주세요");
                return;
            }
            String type = checked == R.id.rb_discontinued ? "discontinued" : "soldout";
            v.setEnabled(false);
            Db.reportMissing(productId, type, memo.getText().toString().trim())
                    .addOnSuccessListener(accepted -> {
                        dialog.dismiss();
                        Ui.toast(this, accepted ? "신고가 접수됐어요" : "이미 신고한 제품이에요");
                        loadProduct();
                    })
                    .addOnFailureListener(e -> {
                        v.setEnabled(true);
                        Ui.toast(this, "신고하지 못했어요. 잠시 후 다시 시도해 주세요");
                    });
        });
        dialog.show();
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }
}
