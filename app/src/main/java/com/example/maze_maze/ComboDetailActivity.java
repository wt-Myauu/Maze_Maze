package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.text.Html;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.ViewFlipper;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

        // Firestore 에 있는 조합이면 문서를 읽어 화면을 채움 (예시 조합 demo: 은 레이아웃 그대로)
        if (!current.isDemo()) {
            Db.combo(current.comboId).get()
                    .addOnSuccessListener(doc -> {
                        if (doc.exists() && !isFinishing()) {
                            showCombo(doc);
                        }
                    })
                    .addOnFailureListener(e -> Ui.toast(this, "조합을 불러오지 못했어요"));
        }
    }

    /** combos/{comboId} 문서 내용으로 화면 채우기 */
    @SuppressWarnings("unchecked")
    private void showCombo(DocumentSnapshot doc) {
        SavedCombo card = Db.cardOf(doc);

        // ----- 이름 · 작성자 · 별점 · 태그 -----
        ((TextView) findViewById(R.id.tv_detail_name)).setText(card.title);
        String writer = doc.getString("authorNickname");
        Timestamp createdAt = doc.getTimestamp("createdAt");
        String date = createdAt == null ? "" : " · " + new SimpleDateFormat("MM.dd", Locale.KOREA).format(createdAt.toDate());
        ((TextView) findViewById(R.id.tv_detail_writer)).setText((writer == null ? "" : writer) + date);

        TextView rating = findViewById(R.id.tv_detail_rating);
        TextView reviewSummary = findViewById(R.id.tv_review_summary);
        if (card.ratingCount > 0) {
            rating.setText(Html.fromHtml(String.format(Locale.KOREA, "<b>%.1f</b> (%d)", card.ratingAvg, card.ratingCount),
                    Html.FROM_HTML_MODE_LEGACY));
            reviewSummary.setText(String.format(Locale.KOREA, "%.1f · %d개", card.ratingAvg, card.ratingCount));
        } else {
            rating.setText("아직 평가가 없어요");
            reviewSummary.setText("첫 평가를 남겨 주세요");
            // 평가 목록 불러오기는 다음 단계: 지금은 예시 평가를 숨김
            findViewById(R.id.list_detail_reviews).setVisibility(View.GONE);
            findViewById(R.id.btn_all_reviews).setVisibility(View.GONE);
        }
        String[] tags = card.tags.isEmpty() ? new String[0] : card.tags.split(",");
        Ui.fillTags(findViewById(R.id.layout_detail_tags), tags);

        // ----- 대표 사진: 1장만 있으므로 넘겨 보기 칸을 1개로 -----
        ViewFlipper flipper = findViewById(R.id.flipper_combo_photos);
        if (flipper.getChildCount() > 1) {
            flipper.removeViews(1, flipper.getChildCount() - 1);
        }
        Ui.loadPhoto((ImageView) flipper.getChildAt(0), card.photoUrl);
        ((TextView) findViewById(R.id.tv_photo_index)).setText("1 / 1");

        // ----- 필요한 제품 (item_product_row.xml 을 개수만큼) -----
        List<Map<String, Object>> products = (List<Map<String, Object>>) doc.get("products");
        ViewGroup productList = findViewById(R.id.list_detail_products);
        productList.removeAllViews();
        if (products != null) {
            for (Map<String, Object> p : products) {
                View row = getLayoutInflater().inflate(R.layout.item_product_row, productList, false);
                ((TextView) row.findViewById(R.id.tv_product_name)).setText(textOf(p, "name"));
                ((TextView) row.findViewById(R.id.tv_product_name_jp)).setText(textOf(p, "nameJp"));
                ((TextView) row.findViewById(R.id.tv_product_store)).setText(textOf(p, "storeName"));
                Ui.loadPhoto(row.findViewById(R.id.iv_product_photo), textOf(p, "photoUrl"));
                row.setOnClickListener(v -> startActivity(new Intent(this, ProductInfoActivity.class)));
                productList.addView(row);
            }
        }
        ((TextView) findViewById(R.id.tv_product_count)).setText(String.valueOf(products == null ? 0 : products.size()));

        // ----- 조리 순서 (item_cook_step.xml 을 단계 수만큼) -----
        List<Map<String, Object>> steps = (List<Map<String, Object>>) doc.get("steps");
        ViewGroup stepList = findViewById(R.id.list_detail_steps);
        stepList.removeAllViews();
        if (steps != null) {
            for (int i = 0; i < steps.size(); i++) {
                Map<String, Object> s = steps.get(i);
                View row = getLayoutInflater().inflate(R.layout.item_cook_step, stepList, false);
                ((TextView) row.findViewById(R.id.tv_step_number)).setText(String.valueOf(i + 1));
                ((TextView) row.findViewById(R.id.tv_step_text)).setText(textOf(s, "text"));
                ImageView photo = row.findViewById(R.id.iv_step_photo);
                String photoUrl = textOf(s, "photoUrl");
                photo.setVisibility(photoUrl.isEmpty() ? View.GONE : View.VISIBLE);   // 순서 사진이 없으면 글자만
                Ui.loadPhoto(photo, photoUrl);
                stepList.addView(row);
            }
        }
        ((TextView) findViewById(R.id.tv_step_count)).setText((steps == null ? 0 : steps.size()) + "단계");
    }

    private static String textOf(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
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
