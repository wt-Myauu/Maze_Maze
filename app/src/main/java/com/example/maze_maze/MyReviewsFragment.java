package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * [마이 > 내 평가] fragment_my_reviews.xml  (와이어프레임 ③)
 *
 * - 평가 카드 누르기 → 그 조합의 상세 화면
 */
public class MyReviewsFragment extends Fragment {

    public MyReviewsFragment() {
        super(R.layout.fragment_my_reviews);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ViewGroup list = view.findViewById(R.id.list_my_reviews);
        for (int i = 0; i < list.getChildCount(); i++) {
            View card = list.getChildAt(i);
            if (card.getId() == R.id.card_my_review) {
                card.setOnClickListener(v -> Ui.openComboDetail(requireContext()));
            }
        }
    }
}
