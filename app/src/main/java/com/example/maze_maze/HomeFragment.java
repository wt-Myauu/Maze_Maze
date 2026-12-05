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
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [홈 탭] fragment_home.xml  (와이어프레임: 홈 화면 흐름)
 *
 * 버튼 → 이동
 * - 오른쪽 위 '로그인', 저장한 조합의 '로그인'  → 로그인 화면 (LoginActivity)
 * - 검색창                                   → 검색 탭
 * - 저장한 조합 칸 (로그인 후)                → SQLite 에서 가장 최근에 저장한 조합 1장
 * - 저장한 조합 '전체보기'                     → 마이 > 저장한 조합
 * - 필터                                     → 필터 바텀 시트 → 적용하면 고른 조건(ComboFilter)에 맞는 카드만 보임
 *                                              + 적용된 필터 칩 줄 (칩 누르면 그 조건만 해제, '전체 해제')
 * - 인기순 ⌄                                 → 정렬 메뉴
 * - 조합 둘러보기                              → Firestore combos 를 인기순 / 최신순으로 불러와 카드로 그림
 *                                              화면에 들어올 때마다(onStart) 각 조합의 평가(ratings)를 다시 읽어
 *                                              별점을 실제 값으로 맞춤 (조합 문서의 요약이 틀려 있으면 고쳐 둠)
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

    /** 조합 목록 실시간 구독 (화면을 떠날 때 끊기 위해 보관) */
    private ListenerRegistration combosListener;

    /** 지금 정렬 기준 (인기순: saveCount / 최신순: createdAt) */
    private String sortField = Db.SORT_POPULAR;

    /** 지금 적용된 필터 */
    private final ComboFilter filter = new ComboFilter();

    /** 마지막으로 받은 조합 문서들 (필터를 바꾸면 이것으로 다시 그림) */
    private List<DocumentSnapshot> combos = new ArrayList<>();

    /** 조합 id → 평가 하위 컬렉션에서 계산한 {평균, 개수} */
    private final Map<String, double[]> ratingCache = new HashMap<>();
    /** 이번에 화면에 들어온 뒤 평가를 읽었거나 읽는 중인 조합 id. 화면에 들어올 때마다(onStart) 비워서 다시 읽음 */
    private final Set<String> ratingChecked = new HashSet<>();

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

        // 필터 → 바텀 시트에서 고르고 '조합 N개 보기' 를 누르면 그 조건으로 목록을 거름
        view.findViewById(R.id.btn_home_filter).setOnClickListener(v ->
                Ui.showFilter(requireContext(), filter, f -> f.countIn(combos), chosen -> {
                    filter.clear();
                    filter.tastes.addAll(chosen.tastes);
                    filter.situations.addAll(chosen.situations);
                    filter.stores.addAll(chosen.stores);
                    renderCombos();
                }));
        view.findViewById(R.id.btn_clear_filters).setOnClickListener(v -> {
            filter.clear();
            renderCombos();
        });
        showActiveFilters();

        // 인기순 / 최신순 → 고른 기준으로 Firestore 에서 다시 불러옴
        TextView sort = view.findViewById(R.id.btn_home_sort);
        sort.setOnClickListener(v -> Ui.showSortMenu(v, sort, latest -> {
            sortField = latest ? Db.SORT_LATEST : Db.SORT_POPULAR;
            loadCombos();
        }));

        // 미리보기용 예시 카드는 지우고 '불러오는 중' 안내를 먼저 보여 줌
        ((ViewGroup) view.findViewById(R.id.list_home_combos)).removeAllViews();
        showCombosMessage(getString(R.string.j_home_loading));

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

    /** 로그인 전 / 후 모습과 저장한 조합 칸을 다시 맞춤 (조합 목록은 실시간 구독이 알아서 갱신) */
    private void refreshAll() {
        // 로그인 화면에서 돌아왔을 때 로그인 전 / 후 모습을 다시 맞춤
        boolean loggedIn = AppState.isLoggedIn();
        root.findViewById(R.id.btn_home_login).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_out).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_saved_logged_in).setVisibility(loggedIn ? View.VISIBLE : View.GONE);

        // 상세 화면에서 저장 · 취소하고 돌아오면 책갈피 모양과 저장한 조합을 맞추기 위해
        refreshCards();
    }

    @Override
    public void onStart() {
        super.onStart();
        AppState.auth().addAuthStateListener(authListener);
        // 홈에 들어올 때마다 · 앱을 켤 때마다 평가를 새로 읽음
        ratingChecked.clear();
        loadCombos();
        // '저장한 조합' 사본이 조합 원본과 달라졌으면(구매처 문구 · 별점 등) 고치고 다시 그림
        if (AppState.isLoggedIn()) {
            AppState.refreshSavedCombos(requireContext(),
                    LocalDb.get(requireContext()).getSavedCombos(AppState.user().getUid()), () -> {
                        if (isAdded() && getView() != null) {
                            renderSaved();
                        }
                    });
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        AppState.auth().removeAuthStateListener(authListener);
        stopListening();
    }

    /**
     * Firestore combos 를 정렬 기준대로 '실시간 구독' (addSnapshotListener)
     * - 한 번 받아 오고 끝나는 get() 과 달리, 연결이 잠깐 끊겼다 다시 이어지면 자동으로 다시 채워짐
     * - 누가 새 조합을 올리거나 저장 수가 바뀌어도 화면이 바로 바뀜
     * - 화면을 떠나면(onStop) 구독을 끊음
     */
    private void loadCombos() {
        stopListening();
        combosListener = Db.combosQuery(sortField).addSnapshotListener((snapshot, e) -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            if (e != null) {
                // Logcat 에서 'MazeHome' 으로 검색하면 실패한 까닭을 볼 수 있음
                Log.w("MazeHome", "조합 목록 불러오기 실패", e);
                showCombosMessage(getString(R.string.j_home_error));
                return;
            }
            combos = snapshot.getDocuments();
            if (snapshot.isEmpty() && snapshot.getMetadata().isFromCache()) {
                // 서버 연결 전 기기 캐시가 비어 있는 상태: 연결되면 이 구독이 다시 불림
                ((ViewGroup) root.findViewById(R.id.list_home_combos)).removeAllViews();
                showCombosMessage(getString(R.string.j_home_loading));
                return;
            }
            renderCombos();
            loadRatings();
        });
    }

    /** combos 중 필터에 맞는 것만 카드로 그림 (별점은 평가에서 다시 계산한 값이 있으면 그것) */
    private void renderCombos() {
        if (root == null) {
            return;
        }
        ViewGroup list = root.findViewById(R.id.list_home_combos);
        list.removeAllViews();
        int shown = 0;
        for (DocumentSnapshot doc : combos) {
            if (!filter.matches(doc)) {
                continue;
            }
            View card = getLayoutInflater().inflate(R.layout.item_combo_card, list, false);
            Ui.fillComboCard(card, cardWithRating(doc));
            list.addView(card);
            shown++;
        }
        if (combos.isEmpty()) {
            showCombosMessage(getString(R.string.j_home_empty));
        } else if (shown == 0) {
            showCombosMessage(getString(R.string.j_filter_empty));
        } else {
            showCombosMessage(null);
        }
        showActiveFilters();
        refreshCards();
    }

    /** 카드 내용 + 평가에서 다시 계산한 별점 */
    private SavedCombo cardWithRating(DocumentSnapshot doc) {
        SavedCombo card = Db.cardOf(doc);
        double[] stats = ratingCache.get(doc.getId());
        if (stats != null) {
            card.ratingAvg = stats[0];
            card.ratingCount = (int) stats[1];
        }
        return card;
    }

    /**
     * 아직 읽지 않은 조합의 평가(ratings)를 읽어 별점을 실제 값으로 맞춤
     * - 조합 문서의 요약과 다르면 카드를 다시 그리고, 로그인했으면 문서도 고쳐 둠
     */
    private void loadRatings() {
        for (DocumentSnapshot doc : combos) {
            String id = doc.getId();
            if (!ratingChecked.add(id)) {
                continue;   // 이번에 이미 읽었음
            }
            Db.ratingStats(id).addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    ratingChecked.remove(id);   // 다음 갱신 때 다시 시도
                    return;
                }
                double[] stats = task.getResult();
                double[] old = ratingCache.put(id, stats);
                boolean changed = old == null ? Db.ratingDiffers(doc, stats)
                        : old[0] != stats[0] || old[1] != stats[1];
                Db.repairRating(doc, stats);   // 문서 요약과 같으면 아무것도 안 함
                if (changed && isAdded() && getView() != null) {
                    renderCombos();
                }
            });
        }
    }

    /** 적용된 필터 칩 줄 + [필터] 버튼 모양 */
    private void showActiveFilters() {
        Ui.showFilterButton(root.findViewById(R.id.btn_home_filter), filter);
        root.findViewById(R.id.layout_active_filters).setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
        ViewGroup chips = root.findViewById(R.id.layout_active_filter_chips);
        chips.removeAllViews();   // 미리보기 예시 칩까지 지움
        for (String label : filter.labels()) {
            TextView chip = (TextView) getLayoutInflater().inflate(R.layout.item_search_tag_chip, chips, false);
            chip.setText(Labels.of(requireContext(), label));
            chip.setOnClickListener(v -> {
                filter.remove(label);
                renderCombos();
            });
            chips.addView(chip);
        }
    }


    private void stopListening() {
        if (combosListener != null) {
            combosListener.remove();
            combosListener = null;
        }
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
            // 최근에 저장한 것부터 정렬되어 있음. 지금 목록에 같은 조합이 있으면 최신 내용 · 별점으로 보여 줌
            SavedCombo latest = saved.get(0);
            for (DocumentSnapshot doc : combos) {
                if (doc.getId().equals(latest.comboId)) {
                    latest = cardWithRating(doc);
                    break;
                }
            }
            Ui.fillComboCard(card, latest);
            list.addView(card);
            Ui.bindComboCards(requireActivity(), card, this::refreshCards);
        }
        root.findViewById(R.id.tv_home_saved_empty).setVisibility(saved.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.btn_saved_all).setVisibility(saved.isEmpty() ? View.GONE : View.VISIBLE);
    }

}
