package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.ContextMenu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * [마이 > 올린 조합] fragment_my_uploaded.xml  (와이어프레임 ①, ④, ⑤, ⑥, ①-1)
 *
 * - 목록: Firestore combos 에서 작성자(authorUid)가 나인 조합을 불러와 최신순으로 그림
 * - 카드 누르기           → 조합 상세
 * - 카드 길게 누르기 / ⋮  → 컨텍스트 메뉴(수업 7장): 수정하기 · 삭제하기
 *     수정하기 → 조합 등록 화면을 '수정 모드'로
 *     삭제하기 → 확인 대화상자 → Firestore 문서 · Storage 대표 사진 삭제 → 목록에서 제거
 * - 올린 조합이 없으면    → 빈 상태(①-1) '첫 조합 올리기' → 조합 등록
 */
public class MyUploadedFragment extends Fragment {

    private View root;
    private ViewGroup list;
    /** 컨텍스트 메뉴를 연 카드 (수정 · 삭제할 대상) */
    private View selectedCard;

    public MyUploadedFragment() {
        super(R.layout.fragment_my_uploaded);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;
        list = view.findViewById(R.id.list_my_uploaded);
        list.removeAllViews();   // 미리보기용 예시 카드 지우기

        view.findViewById(R.id.btn_first_upload).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ComboRegisterActivity.class)));
        updateEmptyState();
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    /** 내가 올린 조합 불러오기 */
    private void load() {
        if (!AppState.isLoggedIn()) {
            list.removeAllViews();
            updateEmptyState();
            return;
        }
        Db.myCombos(AppState.user().getUid()).addOnSuccessListener(snapshot -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            // 정렬 조건까지 걸면 Firestore 색인을 따로 만들어야 해서, 받아 온 뒤 앱에서 최신순으로 정렬
            List<DocumentSnapshot> docs = new ArrayList<>(snapshot.getDocuments());
            docs.sort((a, b) -> Long.compare(Db.createdMillis(b), Db.createdMillis(a)));

            list.removeAllViews();
            for (DocumentSnapshot doc : docs) {
                View card = getLayoutInflater().inflate(R.layout.item_my_combo_card, list, false);
                SavedCombo combo = Db.cardOf(doc);
                Ui.fillComboCard(card, combo);
                card.setOnClickListener(v -> Ui.openComboDetail(requireContext(), combo));
                // 길게 누르면 컨텍스트 메뉴가 뜨도록 등록
                registerForContextMenu(card);
                // ⋮ 버튼은 길게 누르기와 같은 메뉴를 띄움 (길게 누르기를 모르는 사용자를 위한 대체 버튼)
                card.findViewById(R.id.btn_combo_more).setOnClickListener(v -> card.showContextMenu());
                list.addView(card);
            }
            updateEmptyState();
        }).addOnFailureListener(e -> {
            if (isAdded()) {
                Ui.toast(requireContext(), "올린 조합을 불러오지 못했어요");
            }
        });
    }

    @Override
    public void onCreateContextMenu(@NonNull ContextMenu menu, @NonNull View v,
                                    @Nullable ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        selectedCard = v;
        requireActivity().getMenuInflater().inflate(R.menu.menu_my_card_context, menu);
        // 메뉴 제목 = 조합 이름
        menu.setHeaderTitle(Ui.comboOf(v).title);
    }

    @Override
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        if (selectedCard == null) {
            return super.onContextItemSelected(item);
        }
        View card = selectedCard;
        SavedCombo combo = Ui.comboOf(card);
        if (item.getItemId() == R.id.context_edit) {
            Intent intent = new Intent(requireContext(), ComboRegisterActivity.class);
            intent.putExtra(ComboRegisterActivity.EXTRA_EDIT_ID, combo.comboId);
            startActivity(intent);
            return true;
        }
        if (item.getItemId() == R.id.context_delete) {
            Ui.showConfirm(requireContext(), getString(R.string.j_delete_title),
                    getString(R.string.j_delete_message), getString(R.string.j_delete), () -> delete(card, combo));
            return true;
        }
        return super.onContextItemSelected(item);
    }

    /** Firestore 문서 삭제 → 성공하면 Storage 대표 사진도 지우고 카드 제거 */
    private void delete(View card, SavedCombo combo) {
        Db.combo(combo.comboId).delete()
                .addOnSuccessListener(unused -> {
                    FirebaseStorage.getInstance().getReference("combos/" + combo.comboId + "/main.jpg").delete();
                    list.removeView(card);
                    updateEmptyState();
                    Ui.toast(requireContext(), "조합을 삭제했어요");
                })
                .addOnFailureListener(e -> Ui.toast(requireContext(), "삭제하지 못했어요. 잠시 후 다시 시도해 주세요"));
    }

    /** 카드가 하나도 없으면 빈 상태(①-1)를 보여 줌 */
    private void updateEmptyState() {
        boolean empty = list.getChildCount() == 0;
        root.findViewById(R.id.scroll_uploaded).setVisibility(empty ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_uploaded_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
