package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * [검색 탭] fragment_search.xml  (와이어프레임: 검색 화면 흐름 > 검색(메인))
 *
 * 버튼 → 이동
 * - ‹ 뒤로             → 홈 탭
 * - 키보드의 검색 키      → 검색 결과 (SearchResultFragment)
 * - 최근 검색어 · 맛/상황 태그 → 그 글자로 바로 검색 결과
 * - 전체 삭제           → 최근 검색어 목록 숨김
 */
public class SearchFragment extends Fragment {

    /** 맛 · 상황 태그 id (누르면 태그 글자로 검색) */
    private static final int[] TAG_IDS = {
            R.id.tag_spicy, R.id.tag_sweet, R.id.tag_salty, R.id.tag_nutty, R.id.tag_light,
            R.id.tag_energy, R.id.tag_meal, R.id.tag_snack, R.id.tag_hangover, R.id.tag_korean
    };

    public SearchFragment() {
        super(R.layout.fragment_search);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();

        view.findViewById(R.id.btn_search_back).setOnClickListener(v -> main.selectTab(R.id.tab_home));

        // 키보드의 '검색(돋보기)' 키를 누르면 → 검색 결과
        EditText search = view.findViewById(R.id.et_search);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                main.openSearchResult(search.getText().toString().trim());
                return true;
            }
            return false;
        });

        // 최근 검색어(목록 안의 글자들) → 그 검색어로 검색
        ViewGroup recent = view.findViewById(R.id.list_recent_keywords);
        for (int i = 0; i < recent.getChildCount(); i++) {
            View child = recent.getChildAt(i);
            if (child instanceof TextView) {
                child.setOnClickListener(v -> main.openSearchResult(((TextView) v).getText().toString().trim()));
            }
        }
        view.findViewById(R.id.btn_recent_clear).setOnClickListener(v -> recent.setVisibility(View.GONE));

        // 맛 · 상황 태그 → 태그 글자로 검색
        for (int id : TAG_IDS) {
            TextView tag = view.findViewById(id);
            tag.setOnClickListener(v -> main.openSearchResult(tag.getText().toString()));
        }
    }
}
