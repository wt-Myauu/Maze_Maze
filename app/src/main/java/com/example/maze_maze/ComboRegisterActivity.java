package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [조합 등록] activity_combo_register.xml  (와이어프레임: 조합 등록 흐름)
 *
 * - 로그인 안 한 상태로 들어오면 → '로그인이 필요해요' 대화상자 (나중에 → 닫기, 로그인 → 로그인 화면)
 * - ✕ 닫기                  → 이 화면 닫기
 * - 대표 사진 칸 · 순서의 사진 칸 → 사진 추가 시트
 * - 제품 추가                  → 제품 추가 화면 (AddProductActivity)
 * - 제품 줄의 ✕               → 그 제품 빼기
 * - 순서 추가                  → 조리 순서 한 칸 더 (item_register_step.xml)
 * - 맛 · 상황 태그              → 최대 3개 (넘으면 토스트)
 * - 등록하기                   → 조합 상세(등록 완료)로 이동
 * - 마이 > 올린 조합의 '수정하기'로 들어오면 제목 · 버튼이 '수정' 으로 바뀜 (EXTRA_EDIT_MODE)
 */
public class ComboRegisterActivity extends AppCompatActivity {

    /** 수정 모드로 열 때 putExtra 에 쓰는 이름표 */
    public static final String EXTRA_EDIT_MODE = "edit_mode";

    private static final int MAX_TAGS = 3;
    private static final int[] TAG_IDS = {
            R.id.tag_reg_spicy, R.id.tag_reg_sweet, R.id.tag_reg_salty, R.id.tag_reg_nutty, R.id.tag_reg_light,
            R.id.tag_reg_energy, R.id.tag_reg_meal, R.id.tag_reg_snack, R.id.tag_reg_hangover, R.id.tag_reg_korean
    };

    private ViewGroup steps;
    private ViewGroup products;
    private AlertDialog loginDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_combo_register);
        Ui.fitSystemBars(this, true);

        if (getIntent().getBooleanExtra(EXTRA_EDIT_MODE, false)) {
            ((TextView) findViewById(R.id.tv_register_title)).setText("조합 수정");
            ((TextView) findViewById(R.id.btn_register_submit)).setText("수정하기");
        }

        findViewById(R.id.btn_register_close).setOnClickListener(v -> finish());
        findViewById(R.id.btn_add_main_photo).setOnClickListener(v -> Ui.showPhotoAdd(this));

        // ----- 필요한 제품 -----
        products = findViewById(R.id.list_register_products);
        for (int i = 0; i < products.getChildCount(); i++) {
            bindProductRow(products.getChildAt(i));
        }
        findViewById(R.id.btn_add_product).setOnClickListener(v ->
                startActivity(new Intent(this, AddProductActivity.class)));

        // ----- 조리 순서 -----
        steps = findViewById(R.id.list_register_steps);
        for (int i = 0; i < steps.getChildCount(); i++) {
            bindStep(steps.getChildAt(i));
        }
        findViewById(R.id.btn_add_step).setOnClickListener(v -> addStep());

        // ----- 맛 · 상황 태그 (최대 3개) -----
        for (int id : TAG_IDS) {
            CheckBox tag = findViewById(id);
            tag.setOnCheckedChangeListener((button, isChecked) -> {
                if (isChecked && countCheckedTags() > MAX_TAGS) {
                    button.setChecked(false);
                    Ui.toast(this, "태그는 최대 " + MAX_TAGS + "개까지 고를 수 있어요");
                }
                updateTagCount();
            });
        }
        updateTagCount();

        // ----- 등록하기 → 2차에서 Firestore combos 에 저장할 부분 -----
        findViewById(R.id.btn_register_submit).setOnClickListener(v -> {
            Ui.toast(this, "조합을 등록했어요");
            Ui.openComboDetail(this);
            finish();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 로그인 안 했으면 등록할 수 없으므로 안내 (로그인 화면에서 그냥 돌아와도 다시 안내)
        if (!AppState.isLoggedIn() && (loginDialog == null || !loginDialog.isShowing())) {
            loginDialog = Ui.showLoginRequired(this, null, this::finish);
            loginDialog.setCancelable(false);
        }
    }

    /** 제품 줄의 ✕ → 그 줄 빼기 */
    private void bindProductRow(View row) {
        View remove = row.findViewById(R.id.btn_reg_product_remove);
        if (remove != null) {
            remove.setOnClickListener(v -> {
                products.removeView(row);
                updateProductCount();
            });
        }
    }

    private void updateProductCount() {
        int count = 0;
        for (int i = 0; i < products.getChildCount(); i++) {
            if (products.getChildAt(i).findViewById(R.id.btn_reg_product_remove) != null) {
                count++;
            }
        }
        ((TextView) findViewById(R.id.tv_register_product_count)).setText(count + "개");
    }

    /** 조리 순서 한 칸: 사진 칸을 누르면 사진 추가 시트 */
    private void bindStep(View step) {
        View photo = step.findViewById(R.id.btn_reg_step_photo);
        if (photo != null) {
            photo.setOnClickListener(v -> Ui.showPhotoAdd(this));
        }
    }

    /** 순서 추가 → item_register_step.xml 을 한 칸 더 붙이고 번호를 매김 */
    private void addStep() {
        View step = getLayoutInflater().inflate(R.layout.item_register_step, steps, false);
        int number = 1;
        for (int i = 0; i < steps.getChildCount(); i++) {
            if (steps.getChildAt(i).findViewById(R.id.tv_reg_step_number) != null) {
                number++;
            }
        }
        ((TextView) step.findViewById(R.id.tv_reg_step_number)).setText(String.valueOf(number));
        bindStep(step);
        steps.addView(step);
    }

    private int countCheckedTags() {
        int count = 0;
        for (int id : TAG_IDS) {
            if (((CheckBox) findViewById(id)).isChecked()) {
                count++;
            }
        }
        return count;
    }

    private void updateTagCount() {
        ((TextView) findViewById(R.id.tv_tag_count)).setText("최대 " + MAX_TAGS + "개 · " + countCheckedTags() + "개 선택");
    }
}
