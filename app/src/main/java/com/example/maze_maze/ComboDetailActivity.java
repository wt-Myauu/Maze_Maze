package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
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
import com.google.firebase.firestore.QuerySnapshot;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * [조합 상세] activity_combo_detail.xml  (와이어프레임: 조합 상세 흐름)
 *
 * 화면 내용: Firestore combos/{comboId} 문서 (이름 · 작성자 · 별점 · 태그 · 대표 사진 · 제품 · 조리 순서)
 *          + combos/{comboId}/ratings (평가 목록, 처음엔 최근 3개)
 *
 * 버튼 → 이동
 * - ‹ 뒤로                → 이 화면 닫기
 * - 책갈피(저장)           → 로그인했으면 저장 / 해제, 아니면 로그인 안내
 * - 대표 사진 누르기        → 다음 사진 (ViewFlipper, 수업 6장)
 * - 필요한 제품 한 줄       → 제품 정보 · 발견 매장 (ProductInfoActivity)
 * - 평가 모두 보기          → 평가 전체 불러오기
 * - 평가하기    → 로그인했으면 평가 바텀 시트 (내가 올린 조합은 평가 불가), 아니면 로그인 안내
 */
public class ComboDetailActivity extends AppCompatActivity {

    /** 별점에 따라 바뀌는 말 (1점 ~ 5점) */
    private static final String[] RATING_WORDS = {"별로예요", "아쉬워요", "보통이에요", "좋아요", "최고예요"};
    /** 처음 보여 줄 평가 개수 */
    private static final int REVIEW_PREVIEW = 3;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("MM.dd", Locale.KOREA);

    private SavedCombo current;
    /** 조합 작성자 uid (문서를 읽은 뒤 채워짐, 내 조합인지 확인용) */
    private String authorUid;
    private boolean showAllReviews = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_combo_detail);
        // 아래쪽은 화면 끝까지 그려서 내용이 내비게이션 바 뒤까지 이어지게 하고,
        // 떠 있는 평가하기 버튼과 스크롤 아래 여백만 내비게이션 바 높이만큼 올림
        Ui.fitSystemBars(this, false);
        View rate = findViewById(R.id.btn_detail_rate);
        View scroll = findViewById(R.id.scroll_detail);
        int margin = Math.round(12 * getResources().getDisplayMetrics().density);
        int padding = Math.round(76 * getResources().getDisplayMetrics().density);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rate, (v, insets) -> {
            int nav = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = margin + nav;
            v.setLayoutParams(lp);
            scroll.setPadding(0, 0, 0, padding + nav);
            return insets;
        });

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
        current = combo;

        // 책갈피: 저장 여부는 SQLite saved_combos 사본에서 확인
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

        // 필요한 제품의 각 줄 → 제품 정보 (예시 조합일 때)
        ViewGroup products = findViewById(R.id.list_detail_products);
        for (int i = 0; i < products.getChildCount(); i++) {
            View row = products.getChildAt(i);
            if (row.getId() == R.id.row_product) {
                row.setOnClickListener(v -> startActivity(new Intent(this, ProductInfoActivity.class)));
            }
        }

        findViewById(R.id.btn_all_reviews).setOnClickListener(v -> {
            showAllReviews = true;
            loadReviews();
        });
        findViewById(R.id.btn_detail_rate).setOnClickListener(v -> Ui.requireLogin(this, this::openRating));

        loadCombo();
    }

    /** Firestore 에 있는 조합이면 문서와 평가를 읽어 화면을 채움 (예시 조합 demo: 은 레이아웃 그대로) */
    private void loadCombo() {
        if (current.isDemo()) {
            return;
        }
        Db.combo(current.comboId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists() && !isFinishing()) {
                        showCombo(doc);
                        loadReviews();
                    } else if (!doc.exists()) {
                        Ui.toast(this, "삭제된 조합이에요");
                    }
                })
                .addOnFailureListener(e -> Ui.toast(this, "조합을 불러오지 못했어요"));
    }

    /** combos/{comboId} 문서 내용으로 화면 채우기 */
    @SuppressWarnings("unchecked")
    private void showCombo(DocumentSnapshot doc) {
        SavedCombo card = Db.cardOf(doc);
        authorUid = doc.getString("authorUid");
        // 저장할 때 쓸 글자 · 사진도 최신으로 (카드에서 넘겨받은 값이 옛것일 수 있음)
        current.title = card.title;
        current.info = card.info;
        current.tags = card.tags;
        current.photoUrl = card.photoUrl;
        current.ratingAvg = card.ratingAvg;
        current.ratingCount = card.ratingCount;

        // ----- 이름 · 작성자 · 별점 · 태그 -----
        ((TextView) findViewById(R.id.tv_detail_name)).setText(card.title);
        String writer = doc.getString("authorNickname");
        Timestamp createdAt = doc.getTimestamp("createdAt");
        String date = createdAt == null ? "" : " · " + DATE.format(createdAt.toDate());
        ((TextView) findViewById(R.id.tv_detail_writer)).setText((writer == null ? "" : writer) + date);

        showRatingSummary();
        // 문서의 별점 요약이 실제 평가(ratings)와 다르면 실제 값으로 바꾸고 문서도 고쳐 둠
        Db.ratingStats(current.comboId).addOnSuccessListener(stats -> {
            if (Db.ratingDiffers(doc, stats) && !isFinishing()) {
                current.ratingAvg = stats[0];
                current.ratingCount = (int) stats[1];
                showRatingSummary();
                Db.repairRating(doc, stats);
                loadReviews();   // '평가 모두 보기' 표시 여부도 다시 맞춤
            }
        });
        String[] tags = card.tags.isEmpty() ? new String[0] : card.tags.split(",");
        Ui.fillTags(findViewById(R.id.layout_detail_tags), tags);

        // ----- 대표 사진 (여러 장이면 눌러서 넘겨 보기) -----
        showPhotos(Db.photoUrlsOf(doc));

        // ----- 필요한 제품 (item_product_row.xml 을 개수만큼) -----
        List<Map<String, Object>> products = (List<Map<String, Object>>) doc.get("products");
        ViewGroup productList = findViewById(R.id.list_detail_products);
        productList.removeAllViews();
        if (products != null) {
            for (Map<String, Object> p : products) {
                View row = getLayoutInflater().inflate(R.layout.item_product_row, productList, false);
                ((TextView) row.findViewById(R.id.tv_product_name)).setText(textOf(p, "name"));
                ((TextView) row.findViewById(R.id.tv_product_name_jp)).setText(textOf(p, "nameJp"));
                String store = textOf(p, "storeName");
                ((TextView) row.findViewById(R.id.tv_product_store)).setText(store.isEmpty() ? textOf(p, "storeType") : store);
                Ui.loadPhoto(row.findViewById(R.id.iv_product_photo), textOf(p, "photoUrl"));
                // 제품 줄 → 그 제품의 정보 · 발견 매장 화면
                row.setOnClickListener(v -> ProductInfoActivity.open(this, p));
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

    /** ViewFlipper 칸을 사진 수만큼 맞추고 사진 불러오기 */
    private void showPhotos(List<String> urls) {
        ViewFlipper flipper = findViewById(R.id.flipper_combo_photos);
        View first = flipper.getChildAt(0);
        ViewGroup.LayoutParams params = first.getLayoutParams();
        flipper.removeAllViews();
        int count = Math.max(1, urls.size());
        for (int i = 0; i < count; i++) {
            ImageView photo = new ImageView(this);
            photo.setLayoutParams(new ViewGroup.LayoutParams(params));
            photo.setBackgroundResource(R.color.photo_placeholder);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (i < urls.size()) {
                Ui.loadPhoto(photo, urls.get(i));
            }
            flipper.addView(photo);
        }
        ((TextView) findViewById(R.id.tv_photo_index)).setText("1 / " + count);
    }

    // =====================================================================
    // 평가 목록
    // =====================================================================

    /** combos/{comboId}/ratings 를 최신순으로 (처음엔 3개, '모두 보기'를 누르면 전부) */
    private void loadReviews() {
        Db.loadRatings(current.comboId, showAllReviews ? 500 : REVIEW_PREVIEW)
                .addOnSuccessListener(this::showReviews)
                .addOnFailureListener(e -> Ui.toast(this, "평가를 불러오지 못했어요"));
    }

    private void showReviews(QuerySnapshot snapshot) {
        ViewGroup list = findViewById(R.id.list_detail_reviews);
        list.removeAllViews();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            View row = getLayoutInflater().inflate(R.layout.item_review, list, false);
            String nickname = doc.getString("nickname");
            nickname = nickname == null || nickname.isEmpty() ? "익명" : nickname;
            ((TextView) row.findViewById(R.id.tv_review_initial)).setText(nickname.substring(0, 1));
            ((TextView) row.findViewById(R.id.tv_review_nickname)).setText(nickname);
            Timestamp createdAt = doc.getTimestamp("createdAt");
            ((TextView) row.findViewById(R.id.tv_review_date)).setText(createdAt == null ? "" : DATE.format(createdAt.toDate()));
            Long score = doc.getLong("score");
            ((RatingBar) row.findViewById(R.id.rb_review)).setRating(score == null ? 0 : score);
            String comment = doc.getString("comment");
            TextView commentView = row.findViewById(R.id.tv_review_comment);
            commentView.setText(comment);
            commentView.setVisibility(comment == null || comment.isEmpty() ? View.GONE : View.VISIBLE);
            list.addView(row);
        }
        list.setVisibility(snapshot.isEmpty() ? View.GONE : View.VISIBLE);
        // 전체 평가 수가 미리보기보다 많을 때만 '모두 보기'
        boolean more = !showAllReviews && current.ratingCount > REVIEW_PREVIEW;
        findViewById(R.id.btn_all_reviews).setVisibility(more ? View.VISIBLE : View.GONE);
    }

    /** 이름 아래 별점과 평가 칸 제목 (current 의 평균 · 개수로) */
    private void showRatingSummary() {
        TextView rating = findViewById(R.id.tv_detail_rating);
        TextView reviewSummary = findViewById(R.id.tv_review_summary);
        if (current.ratingCount > 0) {
            rating.setText(Html.fromHtml(String.format(Locale.KOREA, "<b>%.1f</b> (%d)", current.ratingAvg, current.ratingCount),
                    Html.FROM_HTML_MODE_LEGACY));
            reviewSummary.setText(String.format(Locale.KOREA, "%.1f · %d개", current.ratingAvg, current.ratingCount));
        } else {
            rating.setText("아직 평가가 없어요");
            reviewSummary.setText("첫 평가를 남겨 주세요");
        }
    }

    // =====================================================================
    // 평가하기
    // =====================================================================

    /** 평가 시트를 열기 전 확인: 예시 조합 · 내가 올린 조합은 평가할 수 없음 */
    private void openRating() {
        if (current.isDemo()) {
            Ui.toast(this, "예시 화면이라 평가를 남길 수 없어요");
            return;
        }
        String uid = AppState.user().getUid();
        if (uid.equals(authorUid)) {
            Ui.toast(this, "내가 올린 조합에는 평가할 수 없어요");
            return;
        }
        // 이미 남긴 평가가 있으면 그 내용을 채워서 '수정'으로 열기
        Db.myRatingOf(current.comboId, uid)
                .addOnSuccessListener(doc -> showRatingSheet(doc.exists() ? doc : null))
                .addOnFailureListener(e -> showRatingSheet(null));
    }

    /** 평가하기 바텀 시트 (dialog_rating.xml). mine: 이미 남긴 평가 (없으면 null) */
    private void showRatingSheet(DocumentSnapshot mine) {
        BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_rating);
        dialog.findViewById(R.id.btn_rating_close).setOnClickListener(v -> dialog.dismiss());

        RatingBar ratingBar = dialog.findViewById(R.id.rb_rating);
        TextView label = dialog.findViewById(R.id.tv_rating_label);
        EditText comment = dialog.findViewById(R.id.et_rating_comment);
        TextView counter = dialog.findViewById(R.id.tv_rating_count);
        Button submit = dialog.findViewById(R.id.btn_rating_submit);

        ratingBar.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            int score = Math.round(rating);
            label.setText(score < 1 ? "별을 눌러 점수를 골라 주세요" : RATING_WORDS[score - 1] + " (" + score + "점)");
        });
        comment.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                counter.setText(s.length() + " / 50");
            }
        });

        // 처음 상태: 새 평가는 0점(고르게), 이미 남긴 평가는 그 점수 · 한 줄 평
        if (mine != null) {
            Long score = mine.getLong("score");
            ratingBar.setRating(score == null ? 0 : score);
            comment.setText(mine.getString("comment"));
            submit.setText("평가 수정하기");
        } else {
            ratingBar.setRating(0);
        }

        submit.setOnClickListener(v -> {
            int score = Math.round(ratingBar.getRating());
            if (score < 1) {
                Ui.toast(this, "별점을 1점 이상 골라 주세요");
                return;
            }
            submit.setEnabled(false);
            Db.submitRating(current.comboId, current.title, current.photoUrl, score, comment.getText().toString().trim())
                    .addOnSuccessListener(unused -> {
                        dialog.dismiss();
                        Ui.toast(this, mine != null ? "평가를 수정했어요" : "평가를 남겼어요");
                        loadCombo();   // 평균 별점 · 평가 목록 다시 불러오기
                    })
                    .addOnFailureListener(e -> {
                        submit.setEnabled(true);
                        Ui.toast(this, "평가를 저장하지 못했어요. 잠시 후 다시 시도해 주세요");
                    });
        });
        dialog.show();
    }

    private static String textOf(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }
}
