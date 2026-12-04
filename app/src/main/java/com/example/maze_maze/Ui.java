package com.example.maze_maze;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * [여러 화면에서 같이 쓰는 도우미 모음]
 * 화면마다 똑같이 반복되는 코드(토스트, 대화상자 띄우기, 카드 누르기 등)를 한곳에 모았습니다.
 * 모든 메소드가 static 이라서 Ui.toast(this, "...") 처럼 바로 부르면 됩니다.
 */
public final class Ui {

    private Ui() {
    }

    // =====================================================================
    // 1. 화면 기본
    // =====================================================================

    /**
     * 화면이 상태 표시줄(맨 위 시계 줄) · 내비게이션 바(맨 아래) 밑으로 들어가지 않게
     * 루트(id = main)에 그만큼 안쪽 여백을 줍니다.
     *
     * @param includeBottom 아래쪽 여백도 줄지 (하단 탭이 있는 MainActivity 는 false)
     */
    public static void fitSystemBars(Activity activity, boolean includeBottom) {
        View root = activity.findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, includeBottom ? bars.bottom : 0);
            return insets;
        });
    }

    /** 화면 아래에 잠깐 떴다 사라지는 안내 글 (수업 7장 Toast) */
    public static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    // =====================================================================
    // 2. 조합 카드
    // =====================================================================

    /**
     * root 안에 있는 조합 카드(item_combo_card / item_my_combo_card)를 모두 찾아서
     * - 카드 누르기      → 조합 상세 화면
     * - 책갈피(저장) 누르기 → 로그인했으면 저장 / 해제, 안 했으면 로그인 안내
     * 를 연결합니다. 카드는 <include> 로 여러 장 들어 있어서 id 가 같기 때문에 하나씩 찾아 돕니다.
     */
    public static void bindComboCards(Activity activity, View root) {
        if (root.getId() == R.id.card_combo || root.getId() == R.id.card_my_combo) {
            root.setOnClickListener(v -> openComboDetail(activity));

            ImageButton save = root.findViewById(R.id.btn_combo_save);
            if (save != null) {
                save.setOnClickListener(v -> requireLogin(activity, () -> {
                    boolean nowSaved = !save.isSelected();
                    save.setSelected(nowSaved);
                    save.setImageResource(nowSaved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
                    toast(activity, nowSaved ? "저장한 조합에 담았어요" : "저장을 취소했어요");
                }));
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                bindComboCards(activity, group.getChildAt(i));
            }
        }
    }

    /** 조합 상세 화면 열기 (2차에서는 어떤 조합인지 id 를 putExtra 로 넘김) */
    public static void openComboDetail(Context context) {
        context.startActivity(new Intent(context, ComboDetailActivity.class));
    }

    // =====================================================================
    // 3. 대화상자 (수업 7장: AlertDialog + setView, 바텀 시트)
    // =====================================================================

    /** 화면 아래에서 올라오는 시트. 레이아웃에 둥근 흰 배경이 있으므로 시트 기본 배경은 투명하게 */
    public static BottomSheetDialog bottomSheet(Context context, int layoutRes) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        dialog.setContentView(layoutRes);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });
        return dialog;
    }

    /** 화면 가운데 뜨는 대화상자. 직접 만든 레이아웃(content)을 setView 로 넣음 (실습 7-3 방식) */
    public static AlertDialog centerDialog(Context context, View content) {
        AlertDialog dialog = new AlertDialog.Builder(context).setView(content).create();
        if (dialog.getWindow() != null) {
            // 레이아웃 자체에 둥근 흰 배경이 있으므로 대화상자 기본 배경은 투명하게
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        return dialog;
    }

    /** 레이아웃 파일을 View 로 만들기 (대화상자 안에 넣을 때 사용) */
    public static View inflate(Context context, int layoutRes) {
        return LayoutInflater.from(context).inflate(layoutRes, null);
    }

    /**
     * 로그인이 필요한 기능을 누를 때 사용.
     * 로그인했으면 action 을 바로 실행하고, 아니면 '로그인이 필요해요' 대화상자를 띄웁니다.
     */
    public static void requireLogin(Activity activity, Runnable action) {
        if (AppState.isLoggedIn()) {
            action.run();
        } else {
            showLoginRequired(activity, "저장 · 평가 · 신고는 로그인 후 이용할 수 있어요", null);
        }
    }

    /**
     * '로그인이 필요해요' 대화상자 (dialog_login_required.xml)
     * - 나중에  → 닫기 (onLater 가 있으면 실행)
     * - 로그인  → 로그인 화면
     */
    public static AlertDialog showLoginRequired(Activity activity, String message, Runnable onLater) {
        View view = inflate(activity, R.layout.dialog_login_required);
        AlertDialog dialog = centerDialog(activity, view);
        if (message != null) {
            TextView tvMessage = view.findViewById(R.id.tv_login_required_message);
            tvMessage.setText(message);
        }
        view.findViewById(R.id.btn_login_later).setOnClickListener(v -> {
            dialog.dismiss();
            if (onLater != null) {
                onLater.run();
            }
        });
        view.findViewById(R.id.btn_login_now).setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, LoginActivity.class));
        });
        dialog.show();
        return dialog;
    }

    /**
     * 확인 대화상자 (dialog_confirm.xml) : 삭제 · 로그아웃 · 회원 탈퇴에 같이 씀
     * - 취소 → 닫기,  확인 버튼(okText) → onOk 실행
     */
    public static void showConfirm(Context context, String title, String message, String okText, Runnable onOk) {
        View view = inflate(context, R.layout.dialog_confirm);
        AlertDialog dialog = centerDialog(context, view);
        ((TextView) view.findViewById(R.id.tv_confirm_title)).setText(title);
        ((TextView) view.findViewById(R.id.tv_confirm_message)).setText(message);
        ((TextView) view.findViewById(R.id.btn_confirm_ok)).setText(okText);
        view.findViewById(R.id.btn_confirm_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_confirm_ok).setOnClickListener(v -> {
            dialog.dismiss();
            onOk.run();
        });
        dialog.show();
    }

    /** 사진 추가 시트 (dialog_photo_add.xml) : 카메라 · 갤러리는 2차에서 연결 */
    public static void showPhotoAdd(Context context) {
        BottomSheetDialog dialog = bottomSheet(context, R.layout.dialog_photo_add);
        dialog.findViewById(R.id.btn_photo_camera).setOnClickListener(v -> {
            dialog.dismiss();
            toast(context, "카메라로 촬영 (준비 중)");
        });
        dialog.findViewById(R.id.btn_photo_gallery).setOnClickListener(v -> {
            dialog.dismiss();
            toast(context, "갤러리에서 선택 (준비 중)");
        });
        dialog.findViewById(R.id.btn_photo_cancel).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    // =====================================================================
    // 4. 필터 · 정렬 (홈과 검색 결과에서 같이 씀)
    // =====================================================================

    /** 필터를 적용했을 때 몇 개를 골랐는지 알려 주는 연결 고리 */
    public interface OnFilterApplied {
        void onApplied(int checkedCount);
    }

    /** 필터 칩 id 목록 (dialog_filter.xml) */
    private static final int[] FILTER_IDS = {
            R.id.filter_spicy, R.id.filter_sweet, R.id.filter_salty, R.id.filter_nutty, R.id.filter_light,
            R.id.filter_energy, R.id.filter_meal, R.id.filter_snack, R.id.filter_hangover, R.id.filter_korean,
            R.id.filter_store_cvs, R.id.filter_store_donki, R.id.filter_store_super, R.id.filter_store_department
    };

    /**
     * 필터 바텀 시트 (dialog_filter.xml)
     * - 초기화 → 모든 칩 해제,  '조합 N개 보기' → 고른 개수를 알려 주고 닫기
     */
    public static void showFilter(Context context, OnFilterApplied listener) {
        BottomSheetDialog dialog = bottomSheet(context, R.layout.dialog_filter);
        dialog.findViewById(R.id.btn_filter_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_filter_reset).setOnClickListener(v -> {
            for (int id : FILTER_IDS) {
                CheckBox chip = dialog.findViewById(id);
                if (chip != null) {
                    chip.setChecked(false);
                }
            }
        });
        dialog.findViewById(R.id.btn_filter_apply).setOnClickListener(v -> {
            int count = 0;
            for (int id : FILTER_IDS) {
                CheckBox chip = dialog.findViewById(id);
                if (chip != null && chip.isChecked()) {
                    count++;
                }
            }
            dialog.dismiss();
            listener.onApplied(count);
        });
        dialog.show();
    }

    /** '인기순 ⌄' 버튼 → 작은 목록(menu_sort.xml)에서 고르면 버튼 글자가 바뀜 */
    public static void showSortMenu(View anchor, TextView label) {
        PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
        popup.getMenuInflater().inflate(R.menu.menu_sort, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            item.setChecked(true);
            label.setText(item.getTitle());
            return true;
        });
        popup.show();
    }
}
