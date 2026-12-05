package com.example.maze_maze;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

/**
 * [검색 탭] fragment_search.xml  (와이어프레임: 검색 화면 흐름 > 검색(메인))
 *
 * 버튼 → 이동
 * - ‹ 뒤로             → 홈 탭
 * - 키보드의 검색 키      → 최근 검색어(SQLite)에 남기고 → 검색 결과 (SearchResultFragment)
 *                        검색창의 태그 칩 + 검색어를 같이 넘김 (검색어 없이 태그만으로도 검색)
 * - 최근 검색어 글자      → 그 단어 + 고른 태그로 검색,  × → 그 검색어만 삭제
 * - 전체 삭제           → 최근 검색어 모두 삭제
 * - 맛/상황 태그         → 검색창에 태그 칩으로 붙음 (최대 3개), 다시 누르거나 칩을 누르면 빠짐
 */
public class SearchFragment extends Fragment {

    /** 맛 · 상황 태그 id (누르면 태그 글자로 검색) */
    private static final int[] TAG_IDS = {
            R.id.tag_spicy, R.id.tag_sweet, R.id.tag_salty, R.id.tag_nutty, R.id.tag_light,
            R.id.tag_energy, R.id.tag_meal, R.id.tag_snack, R.id.tag_hangover, R.id.tag_korean
    };

    /** 한 번에 고를 수 있는 태그 수 (조합 등록과 같음) */
    private static final int MAX_TAGS = 3;

    private MainActivity main;
    private ViewGroup recentList;
    private EditText search;

    /** 검색창에 붙은 태그 (결과 화면에서 뒤로 돌아와도 남도록 필드에 둠) */
    private final ArrayList<String> selectedTags = new ArrayList<>();

    public SearchFragment() {
        super(R.layout.fragment_search);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        main = (MainActivity) requireActivity();
        recentList = view.findViewById(R.id.list_recent_keywords);

        view.findViewById(R.id.btn_search_back).setOnClickListener(v -> main.selectTab(R.id.tab_home));

        // 키보드의 '검색(돋보기)' 키를 누르면 → 검색 결과
        search = view.findViewById(R.id.et_search);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchAndRemember(search.getText().toString().trim());
                return true;
            }
            return false;
        });

        view.findViewById(R.id.btn_recent_clear).setOnClickListener(v -> {
            LocalDb.get(requireContext()).clearRecentSearches();
            renderRecent();
        });

        // 맛 · 상황 태그 → 검색창에 칩으로 붙이기 / 빼기
        for (int id : TAG_IDS) {
            TextView tag = view.findViewById(id);
            tag.setOnClickListener(v -> toggleTag(Labels.keyOf(tag)));   // 저장 값(한국어)으로
        }
        renderTags();
    }

    /** 태그를 고르거나 빼기 (최대 MAX_TAGS 개) */
    private void toggleTag(String tag) {
        if (selectedTags.contains(tag)) {
            selectedTags.remove(tag);
        } else if (selectedTags.size() >= MAX_TAGS) {
            Ui.toast(requireContext(), "태그는 " + MAX_TAGS + "개까지 고를 수 있어요");
            return;
        } else {
            selectedTags.add(tag);
        }
        renderTags();
    }

    /** 검색창 안 태그 칩 + 아래 태그 버튼의 '골랐음' 모양을 selectedTags 에 맞춤 */
    private void renderTags() {
        View view = requireView();
        Ui.fillSearchTags(view, selectedTags, tag -> {
            selectedTags.remove(tag);
            renderTags();
        });
        for (int id : TAG_IDS) {
            TextView tag = view.findViewById(id);
            boolean on = selectedTags.contains(Labels.keyOf(tag));
            tag.setBackgroundResource(on ? R.drawable.bg_tag_green_selected : R.drawable.bg_tag_green_outline);
            tag.setTextColor(requireContext().getColor(on ? R.color.white : R.color.green));
        }
        search.setHint(selectedTags.isEmpty() ? getString(R.string.search_hint) : getString(R.string.j_search_hint_tags));
    }

    @Override
    public void onResume() {
        super.onResume();
        renderRecent();
    }

    /** 검색어를 SQLite 최근 검색어에 남기고 결과 화면 열기 (검색창의 태그도 같이 넘김) */
    private void searchAndRemember(String keyword) {
        if (keyword.isEmpty() && selectedTags.isEmpty()) {
            Ui.toast(requireContext(), "검색어를 입력하거나 태그를 골라 주세요");
            return;
        }
        if (!keyword.isEmpty()) {
            LocalDb.get(requireContext()).addRecentSearch(keyword);
        }
        main.openSearchResult(keyword, new ArrayList<>(selectedTags));
    }

    /** SQLite recent_searches 를 읽어 칩(item_recent_keyword.xml)을 다시 그림 */
    private void renderRecent() {
        List<String> keywords = LocalDb.get(requireContext()).getRecentSearches();
        recentList.removeAllViews();   // 미리보기 예시 칩까지 지움
        LayoutInflater inflater = getLayoutInflater();
        for (String keyword : keywords) {
            TextView chip = (TextView) inflater.inflate(R.layout.item_recent_keyword, recentList, false);
            chip.setText(keyword);
            chip.setOnClickListener(v -> searchAndRemember(keyword));
            // 칩의 오른쪽 × 부분을 눌렀는지 확인 → 그 검색어만 삭제
            chip.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_UP && isOnCloseIcon(chip, event.getX())) {
                    LocalDb.get(requireContext()).deleteRecentSearch(keyword);
                    renderRecent();
                    return true;
                }
                return false;   // 나머지 부분은 평소처럼 클릭(검색)으로 처리
            });
            recentList.addView(chip);
        }
        boolean empty = keywords.isEmpty();
        requireView().findViewById(R.id.scroll_recent_keywords).setVisibility(empty ? View.GONE : View.VISIBLE);
        requireView().findViewById(R.id.tv_recent_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
        requireView().findViewById(R.id.btn_recent_clear).setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /** x 위치가 칩 오른쪽 × 아이콘 위인지 (아이콘 너비 + 오른쪽 여백 안쪽) */
    private boolean isOnCloseIcon(TextView chip, float x) {
        Drawable close = chip.getCompoundDrawablesRelative()[2];
        if (close == null) {
            return false;
        }
        int touchWidth = close.getBounds().width() + chip.getPaddingEnd() + chip.getCompoundDrawablePadding();
        return x >= chip.getWidth() - touchWidth;
    }
}
