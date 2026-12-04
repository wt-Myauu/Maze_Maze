package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.List;

/**
 * [홈 탭] fragment_home.xml  (와이어프레임: 홈 화면 흐름)
 *
 * 버튼 → 이동
 * - 오른쪽 위 '로그인', 저장한 조합의 '로그인'  → 로그인 화면 (LoginActivity)
 * - 검색창                                   → 검색 탭
 * - 저장한 조합 칸 (로그인 후)                → SQLite 에서 가장 최근에 저장한 조합 1장
 * - 저장한 조합 '전체보기'                     → 마이 > 저장한 조합
 * - 필터                                     → 필터 바텀 시트 → 적용하면 '필터 적용된 홈'
 * - 인기순 ⌄                                 → 정렬 메뉴
 * - 조합 카드                                 → 조합 상세 (ComboDetailActivity)
 */
public class HomeFragment extends Fragment {

    private View root;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;
        MainActivity main = (MainActivity) requireActivity();

        View.OnClickListener goLogin = v -> startActivity(new Intent(requireContext(), LoginActivity.class));
        view.findViewById(R.id.btn_home_login).setOnClickListener(goLogin);
        view.findViewById(R.id.btn_saved_login).setOnClickListener(goLogin);

        view.findViewById(R.id.btn_home_search).setOnClickListener(v -> main.selectTab(R.id.tab_search));
        view.findViewById(R.id.btn_saved_all).setOnClickListener(v -> main.openMyTab(MyFragment.TAB_SAVED));

        // 필터 → 바텀 시트에서 '조합 N개 보기' 를 누르면 적용된 필터 줄이 나타남
        view.findViewById(R.id.btn_home_filter).setOnClickListener(v ->
                Ui.showFilter(requireContext(), this::showActiveFilters));
        view.findViewById(R.id.btn_clear_filters).setOnClickListener(v -> showActiveFilters(0));

        TextView sort = view.findViewById(R.id.btn_home_sort);
        sort.setOnClickListener(v -> Ui.showSortMenu(v, sort));
    }

    @Override
    public void onResume() {
        super.onResume();
        // 로그인 화면에서 돌아왔을 때 로그인 전 / 후 모습을 다시 맞춤
        boolean loggedIn = AppState.isLoggedIn();
        root.findViewById(R.id.btn_home_login).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_out).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_in).setVisibility(loggedIn ? View.VISIBLE : View.GONE);

        // onResume 에서 다시 그림: 상세 화면에서 저장 · 취소하고 돌아오면 책갈피 모양과 저장한 조합을 맞추기 위해
        refreshCards();
    }

    /**
     * 조합 카드 다시 연결 + '저장한 조합' 칸 다시 그리기
     * - 조합 둘러보기 카드 → 조합 상세, 책갈피 → 저장 (저장 여부는 SQLite)
     * - 저장한 조합 칸 → SQLite saved_combos 에서 가장 최근 1개
     */
    private void refreshCards() {
        Ui.bindComboCards(requireActivity(), root, this::refreshCards);
        renderSaved();
    }

    private void renderSaved() {
        ViewGroup list = root.findViewById(R.id.list_home_saved);
        list.removeAllViews();   // 미리보기 예시 카드까지 지움
        if (!AppState.isLoggedIn()) {
            return;
        }
        List<SavedCombo> saved = LocalDb.get(requireContext()).getSavedCombos(AppState.user().getUid());
        if (!saved.isEmpty()) {
            View card = getLayoutInflater().inflate(R.layout.item_combo_card, list, false);
            Ui.fillComboCard(card, saved.get(0));   // 최근에 저장한 것부터 정렬되어 있음
            list.addView(card);
            Ui.bindComboCards(requireActivity(), card, this::refreshCards);
        }
        root.findViewById(R.id.tv_home_saved_empty).setVisibility(saved.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.btn_saved_all).setVisibility(saved.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** 필터를 count 개 적용했을 때의 모습 (0 이면 원래대로) */
    private void showActiveFilters(int count) {
        TextView filter = root.findViewById(R.id.btn_home_filter);
        filter.setText(count > 0 ? "필터 " + count : "필터");
        root.findViewById(R.id.layout_active_filters).setVisibility(count > 0 ? View.VISIBLE : View.GONE);
    }
}
