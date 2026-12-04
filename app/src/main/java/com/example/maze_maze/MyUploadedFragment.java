package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.ContextMenu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * [마이 > 올린 조합] fragment_my_uploaded.xml  (와이어프레임 ①, ④, ⑤, ⑥, ①-1)
 *
 * - 카드 누르기           → 조합 상세
 * - 카드 길게 누르기 / ⋮  → 컨텍스트 메뉴(수업 7장): 수정하기 · 삭제하기
 *     수정하기 → 조합 등록 화면을 '수정 모드'로
 *     삭제하기 → 확인 대화상자 → 카드 제거 + 토스트
 * - 카드가 하나도 없으면   → 빈 상태(①-1) '첫 조합 올리기' → 조합 등록
 */
public class MyUploadedFragment extends Fragment {

    private View root;
    /** 컨텍스트 메뉴를 연 카드 (수정 · 삭제할 대상) */
    private View selectedCard;

    public MyUploadedFragment() {
        super(R.layout.fragment_my_uploaded);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;

        ViewGroup list = view.findViewById(R.id.list_my_uploaded);
        for (int i = 0; i < list.getChildCount(); i++) {
            View card = list.getChildAt(i);
            if (card.getId() != R.id.card_my_combo) {
                continue;
            }
            card.setOnClickListener(v -> Ui.openComboDetail(requireContext()));
            // 길게 누르면 컨텍스트 메뉴가 뜨도록 등록
            registerForContextMenu(card);
            // ⋮ 버튼은 길게 누르기와 같은 메뉴를 띄움 (길게 누르기를 모르는 사용자를 위한 대체 버튼)
            card.findViewById(R.id.btn_combo_more).setOnClickListener(v -> card.showContextMenu());
        }

        view.findViewById(R.id.btn_first_upload).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ComboRegisterActivity.class)));
        updateEmptyState();
    }

    @Override
    public void onCreateContextMenu(@NonNull ContextMenu menu, @NonNull View v,
                                    @Nullable ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        selectedCard = v;
        requireActivity().getMenuInflater().inflate(R.menu.menu_my_card_context, menu);
        // 메뉴 제목 = 조합 이름
        TextView name = v.findViewById(R.id.tv_combo_name);
        menu.setHeaderTitle(name.getText());
    }

    @Override
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        if (selectedCard == null) {
            return super.onContextItemSelected(item);
        }
        View card = selectedCard;
        if (item.getItemId() == R.id.context_edit) {
            Intent intent = new Intent(requireContext(), ComboRegisterActivity.class);
            intent.putExtra(ComboRegisterActivity.EXTRA_EDIT_MODE, true);
            startActivity(intent);
            return true;
        }
        if (item.getItemId() == R.id.context_delete) {
            Ui.showConfirm(requireContext(), "이 조합을 삭제할까요?",
                    "이 조합에 달린 평가와 저장도 함께 사라지고, 되돌릴 수 없어요.", "삭제", () -> {
                        ((ViewGroup) card.getParent()).removeView(card);
                        Ui.toast(requireContext(), "조합을 삭제했어요");
                        updateEmptyState();
                    });
            return true;
        }
        return super.onContextItemSelected(item);
    }

    /** 카드가 하나도 없으면 빈 상태(①-1)를 보여 줌 */
    private void updateEmptyState() {
        ViewGroup list = root.findViewById(R.id.list_my_uploaded);
        boolean empty = true;
        for (int i = 0; i < list.getChildCount(); i++) {
            if (list.getChildAt(i).getId() == R.id.card_my_combo) {
                empty = false;
                break;
            }
        }
        root.findViewById(R.id.scroll_uploaded).setVisibility(empty ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_uploaded_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
