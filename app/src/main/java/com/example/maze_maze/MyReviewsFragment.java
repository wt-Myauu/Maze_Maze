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
 * - 평가하기(Firestore ratings 저장)를 아직 연결하지 않아서, 지금은 빈 상태 안내만 보여 줌
 * - 평가하기를 연결하면: 내가 남긴 ratings 를 불러와 item_my_review 를 개수만큼 채우고,
 *   한 줄을 누르면 그 조합의 상세 화면으로 이동
 */
public class MyReviewsFragment extends Fragment {

    public MyReviewsFragment() {
        super(R.layout.fragment_my_reviews);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ViewGroup list = view.findViewById(R.id.list_my_reviews);
        list.removeAllViews();   // 미리보기용 예시 평가 지우기

        boolean empty = list.getChildCount() == 0;
        view.findViewById(R.id.scroll_reviews).setVisibility(empty ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.layout_reviews_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
