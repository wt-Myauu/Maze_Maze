package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * [마이 > 저장한 조합] fragment_my_saved.xml  (와이어프레임 ②, ②-1)
 *
 * - 카드 누르기            → 조합 상세
 * - (비었을 때) 조합 둘러보기 → 홈 탭
 */
public class MySavedFragment extends Fragment {

    public MySavedFragment() {
        super(R.layout.fragment_my_saved);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Ui.bindComboCards(requireActivity(), view);
        view.findViewById(R.id.btn_browse_combos).setOnClickListener(v ->
                ((MainActivity) requireActivity()).selectTab(R.id.tab_home));
    }
}
