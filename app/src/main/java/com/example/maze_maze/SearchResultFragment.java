package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * [검색 결과] fragment_search_result.xml  (와이어프레임: 검색 결과 / 검색 결과 없음)
 *
 * 버튼 → 이동
 * - ‹ 뒤로             → 검색 화면 (뒤로 가기 기록에서 꺼냄)
 * - 키보드의 검색 키      → 새 검색어로 다시 검색 결과
 * - 필터 · 인기순        → 홈과 같은 필터 시트 · 정렬 메뉴 (와이어프레임 B 재사용)
 * - 조합 카드           → 조합 상세
 * - (결과 없음) 조합 등록하기 → 조합 등록 화면
 */
public class SearchResultFragment extends Fragment {

    private static final String ARG_KEYWORD = "keyword";

    /**
     * 1차 임시 규칙: 이 글자가 들어간 검색어만 '결과 있음'으로 보여 줌. 나머지는 '결과 없음'.
     * 2차(백엔드)에서 Firestore 검색 결과 개수로 바꿀 부분입니다.
     */
    private static final String[] DEMO_WORDS = {
            "라면", "푸딩", "김밥", "맛", "충전", "끼", "간식", "해장", "그리울"
    };

    /** 검색어를 담아 프래그먼트를 만드는 방법 (프래그먼트에 값 넘기기: setArguments) */
    public static SearchResultFragment newInstance(String keyword) {
        SearchResultFragment fragment = new SearchResultFragment();
        Bundle args = new Bundle();
        args.putString(ARG_KEYWORD, keyword);
        fragment.setArguments(args);
        return fragment;
    }

    public SearchResultFragment() {
        super(R.layout.fragment_search_result);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();
        String keyword = getArguments() != null ? getArguments().getString(ARG_KEYWORD, "") : "";

        view.findViewById(R.id.btn_result_back).setOnClickListener(v -> getParentFragmentManager().popBackStack());

        EditText search = view.findViewById(R.id.et_result_search);
        search.setText(keyword);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                // 지금 결과 화면을 빼고, 새 검색어로 결과 화면을 다시 엶 (최근 검색어에도 남김)
                String newKeyword = search.getText().toString().trim();
                if (newKeyword.isEmpty()) {
                    return true;
                }
                LocalDb.get(requireContext()).addRecentSearch(newKeyword);
                getParentFragmentManager().popBackStack();
                main.openSearchResult(newKeyword);
                return true;
            }
            return false;
        });
        view.findViewById(R.id.btn_result_clear).setOnClickListener(v -> search.setText(""));

        // 결과 있음 / 없음
        boolean found = hasResult(keyword);
        view.findViewById(R.id.layout_result).setVisibility(found ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.layout_empty).setVisibility(found ? View.GONE : View.VISIBLE);
        TextView emptyTitle = view.findViewById(R.id.tv_empty_title);
        emptyTitle.setText("‘" + keyword + "’에 맞는 조합이 없어요");

        // 필터 · 정렬 (홈과 같은 시트 · 메뉴)
        TextView filter = view.findViewById(R.id.btn_result_filter);
        filter.setOnClickListener(v -> Ui.showFilter(requireContext(),
                count -> filter.setText(count > 0 ? "필터 " + count : "필터")));
        TextView sort = view.findViewById(R.id.btn_result_sort);
        sort.setOnClickListener(v -> Ui.showSortMenu(v, sort));


        view.findViewById(R.id.btn_empty_register).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ComboRegisterActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        // 상세 화면에서 저장 · 취소하고 돌아와도 책갈피 모양이 맞도록 여기서 연결
        Ui.bindComboCards(requireActivity(), requireView());
    }

    private boolean hasResult(String keyword) {
        for (String word : DEMO_WORDS) {
            if (keyword.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
