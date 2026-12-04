package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.ViewFlipper;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * [조합 상세] activity_combo_detail.xml  (와이어프레임: 조합 상세 흐름)
 *
 * 버튼 → 이동
 * - ‹ 뒤로                → 이 화면 닫기
 * - 책갈피(저장)           → 로그인했으면 SQLite 에 저장 / 해제, 아니면 로그인 안내
 * - 대표 사진 누르기        → 다음 사진 (ViewFlipper, 수업 6장)
 * - 필요한 제품 한 줄       → 제품 정보 · 발견 매장 (ProductInfoActivity)
 * - 평가 모두 보기          → (준비 중)
 * - 먹어봤어요 · 평가하기    → 로그인했으면 평가 바텀 시트, 아니면 로그인 안내
 */
public class ComboDetailActivity extends AppCompatActivity {

    /** 별점에 따라 바뀌는 말 (1점 ~ 5점) */
    private static final String[] RATING_WORDS = {"별로예요", "아쉬워요", "보통이에요", "좋아요", "최고예요"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_combo_detail);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_detail_back).setOnClickListener(v -> finish());

        // 카드에서 넘겨받은 조합 (없으면 화면에 적힌 이름으로 예시 조합을 만듦)
        SavedCombo combo = getIntent().getSerializableExtra(Ui.EXTRA_COMBO, SavedCombo.class);
        TextView name = findViewById(R.id.tv_detail_name);
        if (combo != null) {
            name.setText(combo.title);
        } else {
            String title = name.getText().toString();
            combo = new SavedCombo(SavedCombo.DEMO_PREFIX + title, title);
        }
        final SavedCombo current = combo;

        // 책갈피: 저장 여부는 SQLite saved_combos 에서 확인
        ImageButton save = findViewById(R.id.btn_detail_save);
        Ui.showSaved(save, Ui.isSaved(this, current.comboId));
        save.setOnClickListener(v -> Ui.toggleSave(this, current, save, null));

        // 대표 사진: 누를 때마다 다음 사진, 오른쪽 아래 '1 / 3' 도 같이 바뀜
        ViewFlipper flipper = findViewById(R.id.flipper_combo_photos);
        TextView photoIndex = findViewById(R.id.tv_photo_index);
        flipper.setOnClickListener(v -> {
            flipper.showNext();
            photoIndex.setText((flipper.getDisplayedChild() + 1) + " / " + flipper.getChildCount());
        });

        // 필요한 제품의 각 줄 → 제품 정보
        ViewGroup products = findViewById(R.id.list_detail_products);
        for (int i = 0; i < products.getChildCount(); i++) {
            View row = products.getChildAt(i);
            if (row.getId() == R.id.row_product) {
                row.setOnClickListener(v -> startActivity(new Intent(this, ProductInfoActivity.class)));
            }
        }

        findViewById(R.id.btn_all_reviews).setOnClickListener(v -> Ui.toast(this, "평가 모두 보기 (준비 중)"));
        findViewById(R.id.btn_detail_rate).setOnClickListener(v -> Ui.requireLogin(this, this::showRatingSheet));
    }

    /** 먹어봤어요 · 평가하기 바텀 시트 (dialog_rating.xml) */
    private void showRatingSheet() {
        BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_rating);
        dialog.findViewById(R.id.btn_rating_close).setOnClickListener(v -> dialog.dismiss());

        RatingBar ratingBar = dialog.findViewById(R.id.rb_rating);
        TextView label = dialog.findViewById(R.id.tv_rating_label);
        ratingBar.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            int score = Math.max(1, Math.round(rating));
            label.setText(RATING_WORDS[score - 1] + " (" + score + "점)");
        });

        // 평가 등록하기 → 2차에서 Firestore ratings 컬렉션에 저장할 부분
        dialog.findViewById(R.id.btn_rating_submit).setOnClickListener(v -> {
            dialog.dismiss();
            Ui.toast(this, "평가를 남겼어요");
        });
        dialog.show();
    }
}
