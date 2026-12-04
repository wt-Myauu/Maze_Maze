package com.example.maze_maze;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;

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
 * - 조합 둘러보기                              → Firestore combos 를 인기순 / 최신순으로 불러와 카드로 그림
 * - 조합 카드                                 → 조합 상세 (ComboDetailActivity)
 */
public class HomeFragment extends Fragment {

    private View root;

    /** 로그인 · 로그아웃되면 목록과 '저장한 조합' 칸을 다시 그림 */
    private final FirebaseAuth.AuthStateListener authListener = auth -> {
        if (isAdded() && getView() != null) {
            refreshAll();
        }
    };

    /** 목록 불러오기를 몇 번까지 다시 시도할지 */
    private static final int MAX_TRY = 3;

    /** 지금 정렬 기준 (인기순: saveCount / 최신순: createdAt) */
    private String sortField = Db.SORT_POPULAR;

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

        // 인기순 / 최신순 → 고른 기준으로 Firestore 에서 다시 불러옴
        TextView sort = view.findViewById(R.id.btn_home_sort);
        sort.setOnClickListener(v -> Ui.showSortMenu(v, sort, latest -> {
            sortField = latest ? Db.SORT_LATEST : Db.SORT_POPULAR;
            loadCombos();
        }));

        // 미리보기용 예시 카드는 지우고 '불러오는 중' 안내를 먼저 보여 줌
        ((ViewGroup) view.findViewById(R.id.list_home_combos)).removeAllViews();
        showCombosMessage("조합을 불러오는 중이에요");

        // [임시 · 시연 준비용] 로고를 길게 누르면 예시 조합 5개 등록 (SeedData 참고, 제출 전에 지우기)
        view.findViewById(R.id.tv_home_logo).setOnLongClickListener(v -> {
            Ui.requireLogin(requireActivity(), this::confirmSeed);
            return true;
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshAll();
    }

    /** 로그인 전 / 후 모습, 저장한 조합 칸, 조합 목록을 모두 다시 맞춤 */
    private void refreshAll() {
        // 로그인 화면에서 돌아왔을 때 로그인 전 / 후 모습을 다시 맞춤
        boolean loggedIn = AppState.isLoggedIn();
        root.findViewById(R.id.btn_home_login).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_out).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_in).setVisibility(loggedIn ? View.VISIBLE : View.GONE);

        // onResume 에서 다시 그림: 상세 화면에서 저장 · 취소하고 돌아오면 책갈피 모양과 저장한 조합을 맞추기 위해
        refreshCards();
        // 조합 목록도 다시 불러옴: 다른 사람이 새로 올렸거나 저장 수가 바뀌었을 수 있음
        loadCombos();
    }

    @Override
    public void onStart() {
        super.onStart();
        AppState.auth().addAuthStateListener(authListener);
    }

    @Override
    public void onStop() {
        super.onStop();
        AppState.auth().removeAuthStateListener(authListener);
    }

    /** Firestore combos 를 정렬 기준대로 불러와 '조합 둘러보기' 카드로 그림 */
    private void loadCombos() {
        loadCombos(1);
    }

    /** attempt: 몇 번째 시도인지. 실패하면 1.5초 뒤 다시 (최대 MAX_TRY 번) */
    private void loadCombos(int attempt) {
        Db.loadCombos(sortField)
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || getView() == null) {
                        return;   // 불러오는 사이에 다른 탭으로 옮겨 간 경우
                    }
                    ViewGroup list = root.findViewById(R.id.list_home_combos);
                    list.removeAllViews();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        View card = getLayoutInflater().inflate(R.layout.item_combo_card, list, false);
                        Ui.fillComboCard(card, Db.cardOf(doc));
                        list.addView(card);
                    }
                    if (snapshot.isEmpty()) {
                        showCombosMessage("아직 등록된 조합이 없어요.\n첫 조합을 올려 보세요!");
                    } else {
                        showCombosMessage(null);
                    }
                    refreshCards();
                })
                .addOnFailureListener(e -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }
                    // 로그인 · 로그아웃 직후에는 Firebase 가 서버에 다시 연결하는 중이라 잠깐 실패할 수 있음 → 다시 시도
                    if (attempt < MAX_TRY) {
                        root.postDelayed(() -> {
                            if (isAdded() && getView() != null) {
                                loadCombos(attempt + 1);
                            }
                        }, 1500);
                        return;
                    }
                    // Logcat 에서 'MazeHome' 으로 검색하면 실패한 까닭을 볼 수 있음
                    Log.w("MazeHome", "조합 목록 불러오기 실패", e);
                    showCombosMessage("조합을 불러오지 못했어요. 인터넷 연결을 확인해 주세요");
                });
    }

    /** 목록 아래 안내 글자 (null 이면 숨김) */
    private void showCombosMessage(String message) {
        TextView view = root.findViewById(R.id.tv_home_combos_message);
        view.setVisibility(message == null ? View.GONE : View.VISIBLE);
        if (message != null) {
            view.setText(message);
        }
    }

    /** [임시] 예시 조합 등록 확인 → SeedData.upload */
    private void confirmSeed() {
        Ui.showConfirm(requireContext(), "예시 조합을 등록할까요?",
                "시연용 조합 5개와 사진을 지금 계정으로 올려요. 이미 등록돼 있으면 새로 덮어써요.", "등록", () -> {
                    Ui.toast(requireContext(), "예시 조합을 올리는 중이에요…");
                    Context app = requireContext().getApplicationContext();
                    SeedData.upload(app, ok -> {
                        Ui.toast(app, ok ? "예시 조합 5개를 등록했어요"
                                : "등록하지 못했어요. Storage 와 Firestore 규칙을 확인해 주세요");
                        if (ok && isAdded() && getView() != null) {
                            loadCombos();
                        }
                    });
                });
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
