package com.example.maze_maze;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

/**
 * [마이 > 저장한 조합] fragment_my_saved.xml  (와이어프레임 ②, ②-1)
 *
 * - 목록은 SQLite saved_combos 에서 읽어서 item_combo_card 로 한 장씩 그림 (인터넷 없이도 보임)
 * - 인터넷이 되면 조합 원본의 최신 내용으로 사본을 고치고 다시 그림 (AppState.refreshSavedCombos)
 * - 카드 누르기            → 조합 상세
 * - 책갈피 다시 누르기       → 저장 취소 → 목록에서 빠짐
 * - (비었을 때) 조합 둘러보기 → 홈 탭
 */
public class MySavedFragment extends Fragment {

    private ViewGroup list;

    public MySavedFragment() {
        super(R.layout.fragment_my_saved);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        list = view.findViewById(R.id.list_my_saved);
        view.findViewById(R.id.btn_browse_combos).setOnClickListener(v ->
                ((MainActivity) requireActivity()).selectTab(R.id.tab_home));
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
        // 저장한 뒤에 바뀐 내용(구매처 문구 · 별점 등)이 있으면 사본을 고치고 다시 그림
        if (AppState.isLoggedIn()) {
            AppState.refreshSavedCombos(requireContext(),
                    LocalDb.get(requireContext()).getSavedCombos(AppState.user().getUid()), () -> {
                        if (isAdded() && getView() != null) {
                            render();
                        }
                    });
        }
    }

    /** SQLite 에서 저장한 조합을 읽어 카드로 다시 그림 */
    private void render() {
        List<SavedCombo> saved = AppState.isLoggedIn()
                ? LocalDb.get(requireContext()).getSavedCombos(AppState.user().getUid())
                : new ArrayList<>();

        // 레이아웃에 미리보기로 넣어 둔 카드까지 모두 지우고 새로 채움
        list.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        for (SavedCombo combo : saved) {
            View card = inflater.inflate(R.layout.item_combo_card, list, false);
            Ui.fillComboCard(card, combo);
            list.addView(card);
        }
        Ui.bindComboCards(requireActivity(), list, this::render);

        boolean empty = saved.isEmpty();
        requireView().findViewById(R.id.scroll_saved).setVisibility(empty ? View.GONE : View.VISIBLE);
        requireView().findViewById(R.id.layout_saved_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
