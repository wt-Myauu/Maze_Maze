package com.example.maze_maze;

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

/**
 * [제품 추가] activity_add_product.xml  (와이어프레임: 제품 추가 · 새 제품 직접 입력 / 다른 사용자가 올린 제품에서 찾기)
 *
 * - 검색칸에 글자를 쓰면        → '다른 사용자가 올린 제품' 목록이 보이고, 새 제품 입력칸은 숨김
 * - 검색칸을 비우면 · '새 제품으로 직접 입력' → 다시 새 제품 입력칸
 * - 검색 결과 한 줄 누르기       → 그 제품을 고름 (라디오 표시)
 * - 사진 칸                    → 사진 추가 시트
 * - 매장 선택                  → '어디서 샀나요?' 시트 → 고른 매장이 버튼에 표시됨
 * - 추가하기                   → 조합 등록 화면으로 돌아감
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

        // 추가하기 → 2차에서 Firestore products 에 저장(새 제품일 때)하고 등록 화면에 넘길 부분
        findViewById(R.id.btn_add_product_submit).setOnClickListener(v -> {
            Ui.toast(this, "제품을 추가했어요");
            finish();
        });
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
            String store = "매장";
            RadioButton checked = dialog.findViewById(storeType.getCheckedRadioButtonId());
            if (checked != null) {
                store = checked.getText().toString();
            }
            if (branch.length() > 0) {
                store += " · " + branch.getText().toString().trim();
            }
            TextView selected = findViewById(R.id.tv_selected_store);
            selected.setText(store);
            dialog.dismiss();
        });
        dialog.show();
    }
}
