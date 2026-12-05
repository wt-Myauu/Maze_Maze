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
 * - 검색어 입력          → 한 글자 칠 때마다 아래에 바로 결과 카드 (엔터 필요 없음, SearchMatch)
 * - 키보드의 검색 키      → 최근 검색어(SQLite)에 남기고 → 검색 결과 (SearchResultFragment, 필터 · 정렬)
 * - 최근 검색어 글자      → 그 단어로 검색,  × → 그 검색어만 삭제
 * - 전체 삭제           → 최근 검색어 모두 삭제
 * - 인기 태그 (6개)      → 누르면 바로 그 태그로 검색 결과 (검색창에 글자가 있으면 같이)
 * - 모든 태그 보기 ›     → 맛 · 상황 · 조리 방법 30개 시트 → 누르면 바로 그 태그로 검색 결과
 *   (태그 옆 숫자 = 그 태그가 붙은 조합 수, 0개는 흐리게)
 */
public class SearchFragment extends Fragment {

    /** 인기 태그로 보여 줄 개수 */
    private static final int POPULAR_COUNT = 6;

    /** 태그 → 그 태그가 붙은 조합 수 (화면에 들어올 때 Firestore 에서 세어 둠) */
    private final java.util.Map<String, Integer> tagCounts = new java.util.HashMap<>();

    private MainActivity main;
    private ViewGroup recentList;
    private EditText search;
    /** 바로 결과용 조합 후보 (화면에 들어올 때 한 번 받아 둠, 글자마다 이 안에서 거름). null 이면 받는 중 */
    private List<com.google.firebase.firestore.DocumentSnapshot> candidates;
    private boolean candidatesFailed = false;
    /** 글자 입력이 잠깐(0.15초) 멈추면 거르기 */
    private final Runnable liveFilter = this::renderLive;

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

        // 한 글자 칠 때마다 바로 결과 (엔터 없이)
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                search.removeCallbacks(liveFilter);
                search.postDelayed(liveFilter, 150);
            }
        });
        loadCandidates();

        view.findViewById(R.id.btn_recent_clear).setOnClickListener(v -> {
            LocalDb.get(requireContext()).clearRecentSearches();
            renderRecent();
        });

        // 인기 태그 · 모든 태그 (누르면 바로 검색 결과)
        view.findViewById(R.id.btn_all_tags).setOnClickListener(v -> showAllTags());
        renderPopular();
        loadTagCounts();
    }

    /** 바로 결과용 조합 후보 받기 (최대 100개, Db.searchCombos) */
    private void loadCandidates() {
        candidatesFailed = false;
        Db.searchCombos(new ArrayList<>()).addOnCompleteListener(task -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            if (task.isSuccessful()) {
                candidates = task.getResult().getDocuments();
            } else {
                candidatesFailed = true;
            }
            renderLive();
        });
    }

    /** 검색창 글자로 바로 결과 그리기 (비어 있으면 최근 검색어 · 인기 태그 화면) */
    private void renderLive() {
        View view = getView();
        if (view == null) {
            return;
        }
        String keyword = search.getText().toString().trim();
        boolean typing = !keyword.isEmpty();
        view.findViewById(R.id.scroll_search_home).setVisibility(typing ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.scroll_live_results).setVisibility(typing ? View.VISIBLE : View.GONE);
        ViewGroup list = view.findViewById(R.id.list_live_combos);
        list.removeAllViews();
        if (!typing) {
            return;
        }
        TextView count = view.findViewById(R.id.tv_live_count);
        if (candidates == null) {
            count.setText(getString(candidatesFailed ? R.string.j_search_error : R.string.j_searching));
            if (candidatesFailed) {
                loadCandidates();   // 다시 시도
            }
            return;
        }
        List<com.google.firebase.firestore.DocumentSnapshot> found = new ArrayList<>();
        for (com.google.firebase.firestore.DocumentSnapshot doc : candidates) {
            if (SearchMatch.matches(doc, keyword)) {
                found.add(doc);
            }
        }
        // 인기순 (저장 수 많은 순)
        found.sort((a, b) -> Long.compare(saveCountOf(b), saveCountOf(a)));
        count.setText(found.isEmpty()
                ? getString(R.string.j_search_no_result, "‘" + keyword + "’")
                : getString(R.string.j_result_count, found.size()));
        for (com.google.firebase.firestore.DocumentSnapshot doc : found) {
            View card = getLayoutInflater().inflate(R.layout.item_combo_card, list, false);
            Ui.fillComboCard(card, Db.cardOf(doc));
            list.addView(card);
        }
        Ui.bindComboCards(requireActivity(), list);
    }

    private static long saveCountOf(com.google.firebase.firestore.DocumentSnapshot doc) {
        Long n = doc.getLong("saveCount");
        return n == null ? 0 : n;
    }

    /** 태그별 조합 수 세기 (Db.tagCounts) → 인기 태그 다시 그리기 */
    private void loadTagCounts() {
        Db.tagCounts().addOnSuccessListener(counts -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            tagCounts.clear();
            tagCounts.putAll(counts);
            renderPopular();
        });
    }

    /** 인기 태그 6개: 조합 수가 많은 순 (Tags.popular) */
    private void renderPopular() {
        List<TextView> chips = Ui.fillTagChips(requireView().findViewById(R.id.group_popular_tags),
                Tags.popular(tagCounts, POPULAR_COUNT), R.layout.item_tag_button);
        bindTagButtons(chips);
    }

    /** 태그 버튼: '매운맛 12' 글자, 0개는 흐리게, 누르면 바로 검색 */
    private void bindTagButtons(List<TextView> chips) {
        for (TextView chip : chips) {
            String key = Labels.keyOf(chip);
            String label = Labels.of(requireContext(), key);
            chip.setText(tagCounts.isEmpty() ? label : getString(R.string.j_tag_with_count, label, count(key)));
            chip.setAlpha(!tagCounts.isEmpty() && count(key) == 0 ? 0.45f : 1f);
            chip.setOnClickListener(v -> openTagSearch(key));
        }
    }

    private int count(String tag) {
        return Tags.countOf(tagCounts, tag);
    }

    /** '모든 태그 보기' 시트 (dialog_tag_picker): 맛 · 상황 · 조리 방법 30개, 누르면 닫고 바로 검색 */
    private void showAllTags() {
        com.google.android.material.bottomsheet.BottomSheetDialog dialog = Ui.bottomSheet(requireContext(), R.layout.dialog_tag_picker);
        dialog.findViewById(R.id.btn_tags_close).setOnClickListener(v -> dialog.dismiss());
        List<TextView> chips = new ArrayList<>();
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_taste), Tags.TASTE, R.layout.item_tag_button));
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_situation), Tags.SITUATION, R.layout.item_tag_button));
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_cooking), Tags.COOKING, R.layout.item_tag_button));
        bindTagButtons(chips);
        for (TextView chip : chips) {
            String key = Labels.keyOf(chip);
            chip.setOnClickListener(v -> {
                dialog.dismiss();
                openTagSearch(key);
            });
        }
        // 태그가 많아 시트가 화면보다 길어지지 않게 스크롤 높이를 화면의 60% 까지로
        View scroll = dialog.findViewById(R.id.scroll_tags);
        scroll.post(() -> {
            int max = (int) (getResources().getDisplayMetrics().heightPixels * 0.6f);
            if (scroll.getHeight() > max) {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = max;
                scroll.setLayoutParams(lp);
            }
        });
        dialog.show();
    }

    /** 태그로 바로 검색 결과 (검색창에 글자가 있으면 같이 검색, 최근 검색어에도 남김) */
    private void openTagSearch(String tag) {
        String keyword = search.getText().toString().trim();
        if (!keyword.isEmpty()) {
            LocalDb.get(requireContext()).addRecentSearch(keyword);
        }
        ArrayList<String> tags = new ArrayList<>();
        tags.add(tag);
        main.openSearchResult(keyword, tags);
    }

    @Override
    public void onResume() {
        super.onResume();
        renderRecent();
        if (candidates != null) {
            loadCandidates();   // 상세에서 저장 · 평가하고 돌아왔을 수 있으니 다시 받아 둠
        }
    }

    /** 검색어를 SQLite 최근 검색어에 남기고 결과 화면 열기 */
    private void searchAndRemember(String keyword) {
        if (keyword.isEmpty()) {
            Ui.toast(requireContext(), getString(R.string.j_err_keyword));
            return;
        }
        LocalDb.get(requireContext()).addRecentSearch(keyword);
        main.openSearchResult(keyword);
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
