package com.example.maze_maze;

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
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.HashMap;
import java.util.Map;

/**
 * [제품 추가] activity_add_product.xml  (와이어프레임: 제품 추가 · 새 제품 직접 입력 / 다른 사용자가 올린 제품에서 찾기)
 *
 * - 검색칸에 글자를 쓰면        → '다른 사용자가 올린 제품' 목록이 보이고, 새 제품 입력칸은 숨김
 * - 검색칸을 비우면 · '새 제품으로 직접 입력' → 다시 새 제품 입력칸
 * - 검색 결과 한 줄 누르기       → 그 제품을 고름 (라디오 표시)
 * - 사진 칸                    → 사진 추가 시트
 * - 매장 선택                  → '어디서 샀나요?' 시트 → 고른 매장이 버튼에 표시됨
 * - 추가하기                   → 고른 제품 · 새로 적은 제품을 조합 등록 화면에 돌려줌 (setResult)
 */
public class AddProductActivity extends AppCompatActivity {

    private EditText search;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_add_product);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_add_product_back).setOnClickListener(v -> finish());

        // ----- 검색 ↔ 새 제품 입력 바꾸기 -----
        search = findViewById(R.id.et_product_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                showSearchResult(s.length() > 0);
            }
        });
        findViewById(R.id.btn_product_search_clear).setOnClickListener(v -> search.setText(""));
        findViewById(R.id.btn_go_new_product).setOnClickListener(v -> search.setText(""));
        showSearchResult(false);

        // ----- 검색 결과에서 하나 고르기 -----
        ViewGroup results = findViewById(R.id.list_product_results);
        for (int i = 0; i < results.getChildCount(); i++) {
            View row = results.getChildAt(i);
            RadioButton radio = row.findViewById(R.id.rb_select_product);
            if (radio != null) {
                row.setOnClickListener(v -> selectOnly(results, radio));
                radio.setOnClickListener(v -> selectOnly(results, radio));
            }
        }

        // ----- 새 제품 직접 입력 -----
        findViewById(R.id.btn_new_product_photo).setOnClickListener(v -> Ui.showPhotoAdd(this));
        findViewById(R.id.btn_select_store).setOnClickListener(v -> showWhereBought());

        // 추가하기 → 고른 제품(또는 새로 적은 제품)을 조합 등록 화면에 돌려줌
        findViewById(R.id.btn_add_product_submit).setOnClickListener(v -> submit());
    }

    // ----- 조합 등록 화면에 돌려줄 때 쓰는 이름표 -----
    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_NAME_JP = "name_jp";
    public static final String EXTRA_STORE_TYPE = "store_type";
    public static final String EXTRA_STORE_NAME = "store_name";

    /** '어디서 샀나요?' 시트에서 고른 매장 (안 골랐으면 null) */
    private String storeType;
    private String storeName;

    /** 돌려받은 Intent → combos.products 배열의 원소 모양 (조합 등록 화면에서 사용) */
    public static Map<String, Object> productOf(Intent data) {
        Map<String, Object> p = new HashMap<>();
        p.put("name", data.getStringExtra(EXTRA_NAME));
        p.put("nameJp", data.getStringExtra(EXTRA_NAME_JP));
        p.put("storeType", data.getStringExtra(EXTRA_STORE_TYPE));
        p.put("storeName", data.getStringExtra(EXTRA_STORE_NAME));
        return p;
    }

    private void submit() {
        Intent result = new Intent();
        if (findViewById(R.id.layout_product_search_result).getVisibility() == View.VISIBLE) {
            // 검색 결과에서 고른 제품 (지금은 레이아웃에 적힌 예시 3개 중 하나)
            ViewGroup results = findViewById(R.id.list_product_results);
            View picked = null;
            for (int i = 0; i < results.getChildCount(); i++) {
                RadioButton radio = results.getChildAt(i).findViewById(R.id.rb_select_product);
                if (radio != null && radio.isChecked()) {
                    picked = results.getChildAt(i);
                }
            }
            if (picked == null) {
                Ui.toast(this, "목록에서 제품을 골라 주세요");
                return;
            }
            result.putExtra(EXTRA_NAME, ((TextView) picked.findViewById(R.id.tv_select_product_name)).getText().toString());
            result.putExtra(EXTRA_NAME_JP, ((TextView) picked.findViewById(R.id.tv_select_product_name_jp)).getText().toString());
            result.putExtra(EXTRA_STORE_TYPE, getString(R.string.store_cvs));
            result.putExtra(EXTRA_STORE_NAME, "");
        } else {
            // 새 제품 직접 입력
            EditText name = findViewById(R.id.et_new_product_name);
            EditText nameJp = findViewById(R.id.et_new_product_name_jp);
            if (name.getText().toString().trim().isEmpty()) {
                name.setError("제품 이름을 입력해 주세요");
                name.requestFocus();
                return;
            }
            if (storeType == null) {
                Ui.toast(this, "어디서 샀는지 매장을 골라 주세요");
                showWhereBought();
                return;
            }
            result.putExtra(EXTRA_NAME, name.getText().toString().trim());
            result.putExtra(EXTRA_NAME_JP, nameJp.getText().toString().trim());
            result.putExtra(EXTRA_STORE_TYPE, storeType);
            result.putExtra(EXTRA_STORE_NAME, storeName);
        }
        setResult(RESULT_OK, result);
        finish();
    }

    /** true: 검색 결과 보이기 / false: 새 제품 입력칸 보이기 */
    private void showSearchResult(boolean show) {
        findViewById(R.id.layout_product_search_result).setVisibility(show ? View.VISIBLE : View.GONE);
        findViewById(R.id.layout_new_product).setVisibility(show ? View.GONE : View.VISIBLE);
    }

    /** 검색 결과의 라디오 버튼은 줄마다 따로 있으므로, 고른 것만 켜고 나머지는 끔 */
    private void selectOnly(ViewGroup results, RadioButton picked) {
        for (int i = 0; i < results.getChildCount(); i++) {
            RadioButton radio = results.getChildAt(i).findViewById(R.id.rb_select_product);
            if (radio != null) {
                radio.setChecked(radio == picked);
            }
        }
    }

    /** '어디서 샀나요?' 바텀 시트 (dialog_where_bought.xml) */
    private void showWhereBought() {
        BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_where_bought);
        dialog.findViewById(R.id.btn_where_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_find_by_location).setOnClickListener(v ->
                Ui.toast(this, "현재 위치로 매장 찾기는 준비 중이에요 (beta)"));

        dialog.findViewById(R.id.btn_where_done).setOnClickListener(v -> {
            // 고른 매장 종류 + 지점명 → '매장 선택' 버튼 글자로
            RadioGroup storeType = dialog.findViewById(R.id.rg_where_store_type);
            EditText branch = dialog.findViewById(R.id.et_where_branch);
            RadioButton checked = dialog.findViewById(storeType.getCheckedRadioButtonId());
            if (checked == null) {
                Ui.toast(this, "매장 종류를 골라 주세요");
                return;
            }
            this.storeType = checked.getText().toString();
            this.storeName = branch.getText().toString().trim();
            String store = this.storeType + (this.storeName.isEmpty() ? "" : " · " + this.storeName);
            TextView selected = findViewById(R.id.tv_selected_store);
            selected.setText(store);
            selected.setTextColor(getColor(R.color.text_main));
            dialog.dismiss();
        });
        dialog.show();
    }
}
