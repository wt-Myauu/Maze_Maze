package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * [마이 > 내 평가] fragment_my_reviews.xml  (와이어프레임 ③)
 *
 * - 목록: Firestore users/{uid}/myRatings (평가할 때 함께 저장한 사본: 조합 이름 · 사진 · 점수 · 한 줄 평)
 * - 한 줄 누르기 → 그 조합의 상세 화면
 * - 남긴 평가가 없으면 빈 상태 안내
 */
public class MyReviewsFragment extends Fragment {

    private static final SimpleDateFormat DATE = new SimpleDateFormat("MM.dd", Locale.KOREA);

    private View root;
    private ViewGroup list;

    public MyReviewsFragment() {
        super(R.layout.fragment_my_reviews);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;
        list = view.findViewById(R.id.list_my_reviews);
        list.removeAllViews();   // 미리보기용 예시 평가 지우기
        updateEmptyState();
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        if (!AppState.isLoggedIn()) {
            return;
        }
        Db.myRatings(AppState.user().getUid()).addOnSuccessListener(snapshot -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            list.removeAllViews();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                View row = getLayoutInflater().inflate(R.layout.item_my_review, list, false);
                String comboId = doc.getString("comboId");
                String title = doc.getString("comboTitle");
                String photoUrl = doc.getString("comboPhotoUrl");

                ((TextView) row.findViewById(R.id.tv_my_review_combo)).setText(title);
                Timestamp createdAt = doc.getTimestamp("createdAt");
                ((TextView) row.findViewById(R.id.tv_my_review_date)).setText(createdAt == null ? "" : DATE.format(createdAt.toDate()));
                Long score = doc.getLong("score");
                ((RatingBar) row.findViewById(R.id.rb_my_review)).setRating(score == null ? 0 : score);
                String comment = doc.getString("comment");
                TextView commentView = row.findViewById(R.id.tv_my_review_comment);
                commentView.setText(comment);
                commentView.setVisibility(comment == null || comment.isEmpty() ? View.GONE : View.VISIBLE);
                Ui.loadPhoto(row.findViewById(R.id.iv_my_review_photo), photoUrl);

                if (comboId != null) {
                    SavedCombo combo = new SavedCombo(comboId, title);
                    combo.photoUrl = photoUrl;
                    row.setOnClickListener(v -> Ui.openComboDetail(requireContext(), combo));
                }
                list.addView(row);
            }
            updateEmptyState();
        }).addOnFailureListener(e -> {
            if (isAdded()) {
                Ui.toast(requireContext(), "내 평가를 불러오지 못했어요");
            }
        });
    }

    private void updateEmptyState() {
        boolean empty = list.getChildCount() == 0;
        root.findViewById(R.id.scroll_reviews).setVisibility(empty ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_reviews_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
