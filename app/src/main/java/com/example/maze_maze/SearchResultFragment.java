package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * [검색 결과] fragment_search_result.xml  (와이어프레임: 검색 결과 / 검색 결과 없음)
 *
 * 검색 방법 (태그 칩 + 검색어)
 * 1. Firestore 에서 첫 태그가 들어간 조합을 받아 옴 (태그가 없으면 전체) → Db.searchCombos
 * 2. 앱에서 나머지 태그도 모두 들어 있는지 확인
 * 3. 검색어가 있으면 조합 이름(또는 들어간 제품 이름)에 검색어가 들어 있는지 확인 (SearchMatch)
 *    - 띄어쓰기 · 대소문자 무시, 초성 검색("ㅁㄱㅌㅁ"), 조합 중인 끝 자모는 빼고 찾음
 * 4. 필터(ComboFilter)를 적용하고 인기순(저장 수) / 최신순으로 정렬해서 카드로 보여 줌
 * 5. 결과 조합의 평가(ratings)를 다시 읽어 별점을 실제 값으로 맞춤
 *
 * 버튼 → 이동
 * - ‹ 뒤로             → 검색 화면 (뒤로 가기 기록에서 꺼냄, 고른 태그는 그대로)
 * - 검색어 입력          → 한 글자 칠 때마다 결과가 바로 바뀜 (엔터 필요 없음, 받아 둔 후보 안에서 거름)
 * - 키보드의 검색 키      → 최근 검색어에 남기고 키보드 닫기
 * - 검색창의 태그 칩      → 그 태그를 빼고 다시 검색
 * - ⊗                 → 검색어 + 검색창 태그 칩 모두 지우기 (전체 조합)
 * - 필터 · 인기순        → 홈과 같은 필터 시트 · 정렬 메뉴
 *                        (필터 시트의 태그는 누르는 즉시 검색창 태그 칩으로 붙음 / 빠짐, 최대 5개)
 * - 조합 카드           → 조합 상세
 * - (결과 없음) 조합 등록하기 → 조합 등록 화면
 */
public class SearchResultFragment extends Fragment {

    private static final String ARG_KEYWORD = "keyword";
    private static final String ARG_TAGS = "tags";

    private String keyword = "";
    private ArrayList<String> tags = new ArrayList<>();
    private boolean sortLatest = false;
    private final ComboFilter filter = new ComboFilter();
    /** 조합 id → 평가에서 다시 계산한 {평균, 개수} */
    private final java.util.Map<String, double[]> ratingCache = new java.util.HashMap<>();

    /** Firestore 에서 받은 후보 (태그로만 거른 것). 글자를 칠 때마다 이 안에서 검색어로 다시 거름 */
    private List<DocumentSnapshot> candidates;
    /** 글자 입력이 잠깐 멈추면 거르기 (한 글자마다 바로 하면 화면이 깜빡임) */
    private final Runnable liveFilter = this::filterCandidates;

    /** 필터 시트에서 태그를 바꾼 뒤, 검색이 끝나면 시트 숫자를 다시 세는 일 */
    private Runnable sheetRecount;

    /** 마지막 검색 결과 (정렬을 바꾸거나 상세에서 돌아왔을 때 다시 그리는 데 씀). null 이면 아직 검색 중 */
    private List<DocumentSnapshot> results;
    /** 검색 순서 번호: 빨리 여러 번 검색했을 때 늦게 도착한 옛 결과는 버리기 위함 */
    private int searchSeq = 0;

    /** 검색어 + 태그를 담아 프래그먼트를 만드는 방법 (프래그먼트에 값 넘기기: setArguments) */
    public static SearchResultFragment newInstance(String keyword, ArrayList<String> tags) {
        SearchResultFragment fragment = new SearchResultFragment();
        Bundle args = new Bundle();
        args.putString(ARG_KEYWORD, keyword);
        args.putStringArrayList(ARG_TAGS, tags);
        fragment.setArguments(args);
        return fragment;
    }

    public static SearchResultFragment newInstance(String keyword) {
        return newInstance(keyword, new ArrayList<>());
    }

    public SearchResultFragment() {
        super(R.layout.fragment_search_result);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            keyword = args.getString(ARG_KEYWORD, "");
            ArrayList<String> argTags = args.getStringArrayList(ARG_TAGS);
            if (argTags != null) {
                tags = new ArrayList<>(argTags);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        view.findViewById(R.id.btn_result_back).setOnClickListener(v -> getParentFragmentManager().popBackStack());

        EditText search = view.findViewById(R.id.et_result_search);
        search.setText(keyword);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                // 결과는 이미 글자마다 바뀌어 있으니, 검색 키는 최근 검색어에 남기고 키보드만 닫음
                String newKeyword = search.getText().toString().trim();
                if (!newKeyword.isEmpty()) {
                    LocalDb.get(requireContext()).addRecentSearch(newKeyword);
                }
                keyword = newKeyword;
                search.removeCallbacks(liveFilter);
                filterCandidates();
                Ui.hideKeyboard(search);
                return true;
            }
            return false;
        });
        // 한 글자 칠 때마다 결과 새로고침 (엔터 없이)
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                String typed = s.toString().trim();
                if (typed.equals(keyword)) {
                    return;
                }
                keyword = typed;
                search.removeCallbacks(liveFilter);
                search.postDelayed(liveFilter, 150);
            }
        });
        // ⊗ : 검색어와 검색창 태그 칩을 모두 지우고 전체 조합 다시 보기
        view.findViewById(R.id.btn_result_clear).setOnClickListener(v -> {
            search.removeCallbacks(liveFilter);
            keyword = "";
            search.setText("");
            boolean hadTags = !tags.isEmpty();
            tags.clear();
            renderTags();
            if (hadTags) {
                runSearch();   // 태그로 거른 후보였으니 다시 받아 옴
            } else {
                filterCandidates();
            }
        });

        // 필터 · 정렬 (홈과 같은 시트 · 메뉴)
        TextView filterButton = view.findViewById(R.id.btn_result_filter);
        Ui.showFilterButton(filterButton, filter);
        // 필터 시트의 맛 · 상황 · 조리 방법 태그는 누르는 즉시 검색창 태그 칩으로 붙음 / 빠짐 (다시 검색)
        filterButton.setOnClickListener(v -> Ui.showFilter(requireContext(), filter,
                this::countWith, chosen -> {
                    filter.setFrom(chosen);
                    Ui.showFilterButton(filterButton, filter);
                    render();
                }, tags, this::toggleSearchTag));
        TextView sort = view.findViewById(R.id.btn_result_sort);
        sort.setText(getString(sortLatest ? R.string.j_sort_latest : R.string.j_sort_popular));
        sort.setOnClickListener(v -> Ui.showSortMenu(v, sort, latest -> {
            sortLatest = latest;
            render();
        }));

        view.findViewById(R.id.btn_empty_register).setOnClickListener(v ->
                Ui.requireLogin(requireActivity(), () ->
                        startActivity(new Intent(requireContext(), ComboRegisterActivity.class))));

        renderTags();
        runSearch();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (results != null) {
            loadRatings(results, true);   // 상세에서 평가하고 돌아왔을 수 있으니 다시 읽음
        }
        // 상세 화면에서 저장 · 평가하고 돌아와도 카드가 맞도록 다시 그림
        if (results != null) {
            render();
        }
    }

    /** 필터 시트에서 태그를 눌렀을 때: 검색창 태그에 붙이기 / 빼기 → 다시 검색 */
    private boolean toggleSearchTag(String tag, boolean on, Runnable recount) {
        if (on == tags.contains(tag)) {
            return true;
        }
        if (on && tags.size() >= Tags.MAX_PER_COMBO) {
            // 조합 하나에 태그가 최대 5개라 그보다 많이 붙이면 결과가 늘 0개
            Ui.toast(requireContext(), "검색 태그는 최대 " + Tags.MAX_PER_COMBO + "개까지 붙일 수 있어요");
            return false;
        }
        if (on) {
            tags.add(tag);
        } else {
            tags.remove(tag);
        }
        sheetRecount = recount;
        renderTags();
        runSearch();
        return true;
    }

    /** 필터 시트의 '조합 N개 보기' 숫자: 받아 둔 후보 중 검색창 태그 · 검색어 · 고른 필터에 모두 맞는 수 */
    private int countWith(ComboFilter f) {
        if (candidates == null) {
            return 0;
        }
        int n = 0;
        for (DocumentSnapshot doc : candidates) {
            if (hasAllTags(doc, tags) && SearchMatch.matches(doc, keyword) && f.matches(doc)) {
                n++;
            }
        }
        return n;
    }

    /** 검색창 안 태그 칩 (누르면 그 태그를 빼고 다시 검색) */
    private void renderTags() {
        Ui.fillSearchTags(requireView(), tags, tag -> {
            tags.remove(tag);
            renderTags();
            if (keyword.isEmpty() && tags.isEmpty()) {
                // 검색할 것이 없으면 검색 화면으로 돌아감
                getParentFragmentManager().popBackStack();
                return;
            }
            runSearch();
        });
    }

    /** Firestore 에서 후보를 받아 태그 · 검색어로 거르기 */
    private void runSearch() {
        int seq = ++searchSeq;
        results = null;
        showLoading();
        List<String> searchTags = new ArrayList<>(tags);

        Db.searchCombos(searchTags).addOnCompleteListener(task -> {
            if (seq != searchSeq || !isAdded() || getView() == null) {
                return;   // 그사이 다른 검색을 시작했거나 화면을 떠남
            }
            if (!task.isSuccessful()) {
                Log.w("MazeSearch", "검색 실패", task.getException());
                showError();
                return;
            }
            List<DocumentSnapshot> withTags = new ArrayList<>();
            for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                if (hasAllTags(doc, searchTags)) {
                    withTags.add(doc);
                }
            }
            candidates = withTags;
            filterCandidates();
            if (sheetRecount != null) {
                sheetRecount.run();   // 필터 시트가 열려 있으면 숫자 다시 세기
                sheetRecount = null;
            }
        });
    }

    /** 받아 둔 후보에서 지금 검색어로 거르기 (Firestore 를 다시 읽지 않음) */
    private void filterCandidates() {
        if (candidates == null || getView() == null) {
            return;
        }
        List<DocumentSnapshot> found = new ArrayList<>();
        for (DocumentSnapshot doc : candidates) {
            if (SearchMatch.matches(doc, keyword)) {
                found.add(doc);
            }
        }
        results = found;
        render();
        loadRatings(found, false);
    }

    /** 결과 조합의 평가를 읽어 별점을 맞춤 (요약과 다르면 카드를 다시 그리고 문서도 고쳐 둠) */
    private void loadRatings(List<DocumentSnapshot> docs, boolean again) {
        for (DocumentSnapshot doc : docs) {
            if (!again && ratingCache.containsKey(doc.getId())) {
                continue;
            }
            Db.ratingStats(doc.getId()).addOnSuccessListener(stats -> {
                double[] old = ratingCache.put(doc.getId(), stats);
                boolean changed = old == null ? Db.ratingDiffers(doc, stats)
                        : old[0] != stats[0] || old[1] != stats[1];
                Db.repairRating(doc, stats);   // 요약과 같으면 아무것도 안 함
                if (changed && isAdded() && getView() != null) {
                    render();
                }
            });
        }
    }

    /** 조합의 tags 배열에 고른 태그가 모두 들어 있는지 */
    @SuppressWarnings("unchecked")
    private static boolean hasAllTags(DocumentSnapshot doc, List<String> wanted) {
        List<String> comboTags = (List<String>) doc.get("tags");
        return wanted.isEmpty() || (comboTags != null && comboTags.containsAll(wanted));
    }

    /** 결과 목록을 정렬해서 카드로 그리기 (결과가 없으면 '결과 없음' 화면) */
    private void render() {
        View view = getView();
        if (view == null || results == null) {
            return;
        }
        List<DocumentSnapshot> sorted = new ArrayList<>();
        for (DocumentSnapshot doc : results) {
            if (filter.matches(doc)) {
                sorted.add(doc);
            }
        }
        if (sortLatest) {
            sorted.sort((a, b) -> Long.compare(Db.createdMillis(b), Db.createdMillis(a)));
        } else {
            sorted.sort((a, b) -> Long.compare(saveCountOf(b), saveCountOf(a)));
        }

        boolean found = !sorted.isEmpty();
        view.findViewById(R.id.layout_result).setVisibility(found ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.layout_empty).setVisibility(found ? View.GONE : View.VISIBLE);
        ((TextView) view.findViewById(R.id.tv_result_count)).setText(getString(R.string.j_result_count, sorted.size()));
        ((TextView) view.findViewById(R.id.tv_empty_title)).setText(!results.isEmpty() && !filter.isEmpty()
                ? getString(R.string.j_filter_no_result)
                : getString(R.string.j_search_no_result, searchLabel()));

        ViewGroup list = view.findViewById(R.id.list_result_combos);
        list.removeAllViews();
        for (DocumentSnapshot doc : sorted) {
            View card = getLayoutInflater().inflate(R.layout.item_combo_card, list, false);
            SavedCombo combo = Db.cardOf(doc);
            double[] stats = ratingCache.get(doc.getId());
            if (stats != null) {
                combo.ratingAvg = stats[0];
                combo.ratingCount = (int) stats[1];
            }
            Ui.fillComboCard(card, combo);
            list.addView(card);
        }
        Ui.bindComboCards(requireActivity(), list);
    }

    private static long saveCountOf(DocumentSnapshot doc) {
        Long count = doc.getLong("saveCount");
        return count == null ? 0 : count;
    }

    /** "‘#매운맛 #해장 라면’" 처럼 태그와 검색어를 묶은 글자 */
    private String searchLabel() {
        StringBuilder label = new StringBuilder();
        for (String tag : tags) {
            label.append('#').append(Labels.of(requireContext(), tag)).append(' ');
        }
        label.append(keyword);
        return "‘" + label.toString().trim() + "’";
    }

    private void showLoading() {
        View view = requireView();
        view.findViewById(R.id.layout_result).setVisibility(View.VISIBLE);
        view.findViewById(R.id.layout_empty).setVisibility(View.GONE);
        ((TextView) view.findViewById(R.id.tv_result_count)).setText(getString(R.string.j_searching));
        ((ViewGroup) view.findViewById(R.id.list_result_combos)).removeAllViews();
    }

    private void showError() {
        ((TextView) requireView().findViewById(R.id.tv_result_count))
                .setText(getString(R.string.j_search_error));
    }
}
