package com.example.maze_maze;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Html;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
            // 키보드가 올라오면 그 높이만큼 아래 여백 (화면 끝까지 그리기(EdgeToEdge)에서는 adjustResize 가 저절로 안 되기 때문)
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(bars.left, bars.top, bars.right, includeBottom ? Math.max(bars.bottom, ime) : 0);
            return insets;
        });
    }

    /**
     * 아래에 떠 있는 버튼 (조합 상세 · 조합 등록 · 제품 추가 · 제품 정보 공통)
     * - 화면 아래쪽은 끝까지 그리고(fitSystemBars(activity, false)), 내용은 버튼 뒤로 스크롤되어 지나감
     * - 버튼(또는 버튼을 담은 칸)만 내비게이션 바(제스처 막대) 높이 + baseMarginDp 만큼 올림
     * - 스크롤 아래 여백 = 레이아웃에 적어 둔 여백 + 내비게이션 바 높이 → 맨 아래 내용이 버튼에 가리지 않음
     */
    public static void floatBottomBar(Activity activity, View bar, View scroll, int baseMarginDp) {
        fitSystemBars(activity, false);
        float density = activity.getResources().getDisplayMetrics().density;
        int baseMargin = Math.round(baseMarginDp * density);
        int basePadding = scroll.getPaddingBottom();
        int[] keyboardHeight = {0};
        // 키보드가 떠 있는 채로 다른 칸을 누르면(한국어 이름 → 일본어 이름) 그 칸도 키보드 위로 올림
        activity.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (keyboardHeight[0] > 0 && newFocus != null) {
                scroll.postDelayed(() -> showAboveKeyboard(scroll, newFocus, keyboardHeight[0], density), 50);
            }
        });
        ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int nav = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;   // 키보드 높이 (안 올라왔으면 0)
            boolean typing = ime > 0;
            keyboardHeight[0] = ime;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = baseMargin + nav;
            v.setLayoutParams(lp);
            // 글자 입력 중에는 떠 있는 버튼을 숨기고, 스크롤 아래 여백을 키보드 높이만큼 → 키보드에 가린 칸도 올려서 볼 수 있음
            v.setVisibility(typing ? View.INVISIBLE : View.VISIBLE);
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(), scroll.getPaddingRight(),
                    typing ? ime + baseMargin : basePadding + nav);
            if (typing) {
                // 지금 입력 중인 칸이 키보드 위로 보이게 스크롤
                // 여백이 늘어난 뒤(다음 레이아웃) 계산해야 끝까지 올릴 수 있음
                scroll.postDelayed(() -> showAboveKeyboard(scroll, activity.getCurrentFocus(), ime, density), 50);
            }
            return insets;
        });
    }

    /**
     * 입력 칸이 키보드 위로 보이게 스크롤
     * - 화면에서 입력 칸 아래쪽 위치와 키보드 윗선(화면 높이 - 키보드 높이)을 비교해서, 가려진 만큼 스크롤을 내림
     * - (ScrollView 는 키보드가 덮은 부분도 '보이는 곳'으로 알기 때문에 직접 계산함)
     */
    private static void showAboveKeyboard(View scroll, View focused, int keyboardHeight, float density) {
        if (focused == null || keyboardHeight <= 0) {
            return;
        }
        int[] field = new int[2];
        focused.getLocationOnScreen(field);
        int fieldBottom = field[1] + focused.getHeight() + Math.round(24 * density);   // 칸 아래로 24dp 여유
        int keyboardTop = scroll.getRootView().getHeight() - keyboardHeight;
        int hidden = fieldBottom - keyboardTop;
        if (hidden > 0) {
            if (scroll instanceof android.widget.ScrollView) {
                ((android.widget.ScrollView) scroll).smoothScrollBy(0, hidden);
            } else {
                scroll.scrollBy(0, hidden);
            }
        }
    }

    /** 화면 아래에 잠깐 떴다 사라지는 안내 글 (수업 7장 Toast) */
    public static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    // =====================================================================
    // 2. 조합 카드 · 저장하기 (원본: Firestore users/{uid}/saved, 사본: SQLite saved_combos)
    // =====================================================================

    /** 조합 상세로 넘길 때 쓰는 이름표 (SavedCombo 를 통째로 넘김) */
    public static final String EXTRA_COMBO = "combo";

    /** 별점 글자 "4.5 (3)" 에서 숫자 두 개를 꺼내는 규칙 */
    private static final Pattern RATING = Pattern.compile("([0-9.]+)\\s*\\((\\d+)\\)");

    public static void bindComboCards(Activity activity, View root) {
        bindComboCards(activity, root, null);
    }

    /**
     * root 안에 있는 조합 카드(item_combo_card / item_my_combo_card)를 모두 찾아서
     * - 카드 누르기         → 조합 상세 화면 (카드 내용을 같이 넘김)
     * - 책갈피(저장) 누르기  → 로그인했으면 SQLite 에 저장 / 삭제, 안 했으면 로그인 안내
     * 를 연결합니다. 카드는 <include> 로 여러 장 들어 있어서 id 가 같기 때문에 하나씩 찾아 돕니다.
     *
     * @param onSaveChanged 저장 · 취소한 뒤 실행할 일 (저장한 조합 탭에서 목록 새로 그리기), 없으면 null
     */
    public static void bindComboCards(Activity activity, View root, Runnable onSaveChanged) {
        if (root.getId() == R.id.card_combo || root.getId() == R.id.card_my_combo) {
            root.setOnClickListener(v -> openComboDetail(activity, comboOf(root)));

            ImageButton save = root.findViewById(R.id.btn_combo_save);
            if (save != null) {
                showSaved(save, isSaved(activity, comboOf(root).comboId));
                save.setOnClickListener(v -> toggleSave(activity, comboOf(root), save, onSaveChanged));
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                bindComboCards(activity, group.getChildAt(i), onSaveChanged);
            }
        }
    }

    /**
     * 카드에 적힌 글자로 SavedCombo 만들기.
     * Firestore 에서 불러온 카드는 setTag(SavedCombo) 로 진짜 id 를 달아 두고,
     * 아직 레이아웃에 적힌 예시 카드는 "demo:조합 이름" 을 id 로 씁니다.
     */
    public static SavedCombo comboOf(View card) {
        if (card.getTag() instanceof SavedCombo) {
            return (SavedCombo) card.getTag();
        }
        String title = textOf(card, R.id.tv_combo_name);
        SavedCombo combo = new SavedCombo(SavedCombo.DEMO_PREFIX + title, title);
        combo.info = textOf(card, R.id.tv_combo_info);

        Matcher m = RATING.matcher(textOf(card, R.id.tv_combo_rating));
        if (m.find()) {
            combo.ratingAvg = Double.parseDouble(m.group(1));
            combo.ratingCount = Integer.parseInt(m.group(2));
        }

        ViewGroup tagBox = card.findViewById(R.id.layout_combo_tags);
        if (tagBox != null) {
            List<String> tags = new ArrayList<>();
            for (int i = 0; i < tagBox.getChildCount(); i++) {
                View tag = tagBox.getChildAt(i);
                if (tag instanceof TextView && tag.getVisibility() == View.VISIBLE) {
                    tags.add(((TextView) tag).getText().toString());
                }
            }
            combo.tags = String.join(",", tags);
        }
        return combo;
    }

    /** SavedCombo 내용을 카드(item_combo_card)에 채우기 → 홈 목록 · 저장한 조합에서 사용 */
    public static void fillComboCard(View card, SavedCombo combo) {
        card.setTag(combo);
        loadPhoto(card.findViewById(R.id.iv_combo_photo), combo.photoUrl);
        TextView saveCount = card.findViewById(R.id.tv_combo_save_count);
        if (saveCount != null) {
            saveCount.setText(String.valueOf(combo.saveCount));
            saveCount.setVisibility(combo.saveCount > 0 ? View.VISIBLE : View.INVISIBLE);
        }
        ((TextView) card.findViewById(R.id.tv_combo_name)).setText(combo.title);
        ((TextView) card.findViewById(R.id.tv_combo_info)).setText(combo.info);
        ((TextView) card.findViewById(R.id.tv_combo_rating)).setText(Html.fromHtml(
                String.format(Locale.KOREA, "<b>%.1f</b> (%d)", combo.ratingAvg, combo.ratingCount),
                Html.FROM_HTML_MODE_LEGACY));

        String[] tags = combo.tags == null || combo.tags.isEmpty() ? new String[0] : combo.tags.split(",");
        fillTags(card.findViewById(R.id.layout_combo_tags), tags, 2);   // 카드는 2개 + '+N'
    }

    /** 태그를 전부 보여 줌 (조합 상세) */
    public static void fillTags(ViewGroup tagBox, String[] tags) {
        fillTags(tagBox, tags, Integer.MAX_VALUE);
    }

    /**
     * 태그 칸을 태그 수만큼 채움 (item_tag_small)
     * - 글자는 지금 언어, 누르면 그 태그로 검색 결과 (searchByTag)
     * - max 개까지만 보여 주고 남는 개수는 '+N' (조합 카드: 2개 + '+N')
     */
    public static void fillTags(ViewGroup tagBox, String[] tags, int max) {
        tagBox.removeAllViews();   // 레이아웃의 미리보기 예시 태그까지 지움
        Context context = tagBox.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        int shown = Math.min(tags.length, max);
        for (int i = 0; i < shown; i++) {
            String key = tags[i];
            TextView tag = (TextView) inflater.inflate(R.layout.item_tag_small, tagBox, false);
            tag.setText(Labels.of(context, key));   // 저장 값(한국어) → 지금 언어 글자
            tag.setOnClickListener(v -> searchByTag(context, key));
            tagBox.addView(tag);
        }
        if (tags.length > shown) {
            TextView more = (TextView) inflater.inflate(R.layout.item_tag_small, tagBox, false);
            more.setText(context.getString(R.string.j_tags_more, tags.length - shown));
            tagBox.addView(more);   // 누르면 카드처럼 상세로 (클릭을 따로 달지 않음)
        }
    }

    /**
     * 태그 하나로 검색 결과 열기 (태그를 눌렀을 때)
     * - 홈 · 검색 · 마이(MainActivity) 안이면 바로 검색 결과로
     * - 조합 상세처럼 다른 화면이면 MainActivity 로 돌아가면서 검색 결과를 열게 함 (EXTRA_SEARCH_TAG)
     */
    public static void searchByTag(Context context, String key) {
        if (context instanceof MainActivity) {
            ((MainActivity) context).searchByTag(key);
            return;
        }
        Intent intent = new Intent(context, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_SEARCH_TAG, key);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(intent);
    }

    /**
     * 검색창 안에 고른 태그 칩(item_search_tag_chip)을 다시 그림 → 검색 화면 · 검색 결과 화면에서 같이 씀
     * - 칩을 누르면 onRemove 에 그 태그 글자를 넘김
     * - 칩이 검색창 너비의 60% 를 넘으면 칩 칸을 그 너비로 고정하고 옆으로 밀어서 보게 함 (입력칸 자리 남기기)
     */
    public static void fillSearchTags(View root, List<String> tags, java.util.function.Consumer<String> onRemove) {
        android.widget.HorizontalScrollView scroll = root.findViewById(R.id.scroll_search_tags);
        ViewGroup box = root.findViewById(R.id.box_search_tags);
        box.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(root.getContext());
        for (String tag : tags) {
            TextView chip = (TextView) inflater.inflate(R.layout.item_search_tag_chip, box, false);
            chip.setText("#" + Labels.of(root.getContext(), tag));
            chip.setOnClickListener(v -> onRemove.accept(tag));
            box.addView(chip);
        }
        scroll.setVisibility(tags.isEmpty() ? View.GONE : View.VISIBLE);

        ViewGroup.LayoutParams params = scroll.getLayoutParams();
        params.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(params);
        scroll.post(() -> {
            View bar = (View) scroll.getParent();
            box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int max = (int) (bar.getWidth() * 0.6f);
            if (max > 0 && box.getMeasuredWidth() > max) {
                params.width = max;
                scroll.setLayoutParams(params);
            }
            scroll.scrollTo(box.getMeasuredWidth(), 0);   // 마지막에 고른 태그가 보이도록
        });
    }

    /**
     * 프로필 사진: 주소가 있으면 동그랗게 잘라 보여 주고 첫 글자 동그라미(fallback)는 숨김,
     * 없으면 사진 칸을 숨기고 첫 글자 동그라미를 보여 줌 → 마이 프로필 · 평가 목록
     */
    public static void loadProfilePhoto(ImageView photo, View fallback, String url) {
        boolean has = url != null && !url.isEmpty();
        photo.setVisibility(has ? View.VISIBLE : View.GONE);
        fallback.setVisibility(has ? View.INVISIBLE : View.VISIBLE);
        if (has) {
            Glide.with(photo).load(url).circleCrop().into(photo);
        }
    }

    /**
     * 사진 크게 보기 (화면 전체, dialog_photo_viewer.xml)
     * - 두 손가락으로 확대 · 이동 (ZoomImageView), 한 번 톡 · × · 뒤로 가기로 닫기
     * - 위쪽 상태 표시줄 높이만큼 × 버튼을 내려서 가리지 않게 함
     */
    public static void showPhotoViewer(Activity activity, String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        showPhotoViewer(activity, java.util.Collections.singletonList(url), 0);
    }

    /**
     * 여러 장을 크게 보기 (조합 대표 사진): start 번째부터, 확대하지 않은 상태에서 좌우로 밀면 앞 · 뒤 사진
     * - 아래 가운데 '2 / 3' (사진이 2장 이상일 때만)
     */
    public static void showPhotoViewer(Activity activity, List<String> urls, int start) {
        if (urls == null || urls.isEmpty()) {
            return;
        }
        android.app.Dialog dialog = new android.app.Dialog(activity, R.style.Theme_MazeMaze_PhotoViewer);
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_photo_viewer, null);
        dialog.setContentView(view);
        ZoomImageView photo = view.findViewById(R.id.iv_viewer_photo);
        TextView index = view.findViewById(R.id.tv_viewer_index);
        int[] current = {Math.max(0, Math.min(start, urls.size() - 1))};
        Runnable show = () -> {
            Glide.with(activity).load(urls.get(current[0])).into(photo);
            index.setText((current[0] + 1) + " / " + urls.size());
            index.setVisibility(urls.size() > 1 ? View.VISIBLE : View.GONE);
        };
        show.run();
        photo.setOnSwipeListener(direction -> {   // direction: +1 다음, -1 이전
            int next = current[0] + direction;
            if (next >= 0 && next < urls.size()) {
                current[0] = next;
                show.run();
            }
        });
        photo.setOnClickListener(v -> dialog.dismiss());
        View close = view.findViewById(R.id.btn_viewer_close);
        close.setOnClickListener(v -> dialog.dismiss());
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) close.getLayoutParams();
            lp.topMargin = bars.top + Math.round(12 * activity.getResources().getDisplayMetrics().density);
            close.setLayoutParams(lp);
            return insets;
        });
        dialog.show();
    }

    /** 인터넷 주소(Firebase Storage)의 사진을 ImageView 에 불러오기 (Glide). 주소가 없으면 회색 빈 칸 그대로 */
    public static void loadPhoto(ImageView view, String url) {
        if (view == null) {
            return;
        }
        if (url == null || url.isEmpty()) {
            // 사진이 없으면 회분홍 칸 가운데에 로고 (빈 회색 칸보다 '사진 없음'이 분명하게 보임)
            view.setImageDrawable(null);
            view.setBackgroundResource(R.drawable.bg_photo_empty);
            return;
        }
        Glide.with(view).load(url).centerCrop().into(view);
    }

    /**
     * 조합 안 제품의 사진: 조합에 복사해 둔 photoUrl 을 먼저 보여 주고,
     * products/{productId} 원본에 더 새 사진이 있으면 그것으로 바꿔 보여 줌
     * (조합에는 등록할 때의 제품 정보가 '복사'되어 있어서, 나중에 제품 사진을 넣어도 조합 쪽은 그대로이기 때문)
     */
    public static void loadProductPhoto(ImageView view, java.util.Map<String, Object> product) {
        Object copied = product.get("photoUrl");
        String copiedUrl = copied == null ? "" : copied.toString();
        loadPhoto(view, copiedUrl);
        Object id = product.get("productId");
        if (id == null || id.toString().isEmpty()) {
            return;
        }
        Db.product(id.toString()).get().addOnSuccessListener(doc -> {
            String live = doc.getString("photoUrl");
            if (live != null && !live.isEmpty() && !live.equals(copiedUrl) && view.isAttachedToWindow()) {
                product.put("photoUrl", live);   // 제품 정보 화면으로 넘길 때도 새 사진으로
                loadPhoto(view, live);
            }
        });
    }

    private static String textOf(View card, int id) {
        TextView view = card.findViewById(id);
        return view == null ? "" : view.getText().toString();
    }

    /** 로그인한 사용자가 이 조합을 저장했는지 (로그인 안 했으면 false) */
    public static boolean isSaved(Context context, String comboId) {
        return AppState.isLoggedIn() && LocalDb.get(context).isSaved(AppState.user().getUid(), comboId);
    }

    /** 책갈피 아이콘 모양 바꾸기 (저장됨: 채운 모양 / 아님: 테두리만) */
    public static void showSaved(ImageButton button, boolean saved) {
        button.setSelected(saved);
        button.setImageResource(saved ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
    }

    /**
     * 저장 / 저장 취소 (조합 카드와 조합 상세의 책갈피에서 같이 씀)
     * ① SQLite 사본에 넣거나 지움 → 화면이 바로 바뀜
     * ② Firestore users/{uid}/saved 원본에 넣거나 지움 → 앱을 지우거나 휴대폰을 바꿔도 계정에 남음
     *    (인터넷이 끊겨 있으면 Firestore 가 기기에 모아 두었다가 연결되면 올림)
     * ③ Firestore combos 의 저장 수(saveCount)를 ±1
     */
    public static void toggleSave(Activity activity, SavedCombo combo, ImageButton button, Runnable onChanged) {
        requireLogin(activity, () -> {
            String uid = AppState.user().getUid();
            LocalDb db = LocalDb.get(activity);
            boolean nowSaved = !db.isSaved(uid, combo.comboId);
            if (nowSaved) {
                combo.savedAt = System.currentTimeMillis();
                db.saveCombo(uid, combo);
                Db.putSaved(uid, combo);
            } else {
                db.unsaveCombo(uid, combo.comboId);
                Db.deleteSaved(uid, combo.comboId);
            }
            Db.changeSaveCount(combo, nowSaved ? 1 : -1);
            showSaved(button, nowSaved);
            toast(activity, nowSaved ? "저장한 조합에 담았어요" : "저장을 취소했어요");
            if (onChanged != null) {
                onChanged.run();
            }
        });
    }

    /** 조합 상세 화면 열기 (넘길 조합 정보가 없을 때: 등록 완료 · 내 평가 등) */
    public static void openComboDetail(Context context) {
        context.startActivity(new Intent(context, ComboDetailActivity.class));
    }

    /** 조합 상세 화면 열기 (카드에서 누른 조합을 같이 넘김) */
    public static void openComboDetail(Context context, SavedCombo combo) {
        Intent intent = new Intent(context, ComboDetailActivity.class);
        intent.putExtra(EXTRA_COMBO, combo);
        context.startActivity(intent);
    }

    // =====================================================================
    // 3. 대화상자 (수업 7장: AlertDialog + setView, 바텀 시트)
    // =====================================================================

    /** 화면 아래에서 올라오는 시트. 레이아웃에 둥근 흰 배경이 있으므로 시트 기본 배경은 투명하게 */
    public static BottomSheetDialog bottomSheet(Context context, int layoutRes) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_MazeMaze_BottomSheetDialog);
        dialog.setContentView(layoutRes);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet == null) {
                return;
            }
            // 시트가 휴대폰 바닥(제스처 막대 자리)까지 내려오게:
            // 시트 바깥 상자에도 흰 배경을 깔고, 아래쪽 안쪽 여백을 내비게이션 바(키보드가 뜨면 키보드) 높이만큼 줌
            // → 내용은 막대 위에 있고, 막대 뒤까지 흰색이 이어짐 (전에는 투명이라 어두운 배경이 비쳤음)
            sheet.setBackgroundResource(R.drawable.bg_bottom_sheet);
            ViewCompat.setOnApplyWindowInsetsListener(sheet, (v, insets) -> {
                int nav = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
                int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                v.setPadding(0, 0, 0, Math.max(nav, ime));
                return insets;
            });
            ViewCompat.requestApplyInsets(sheet);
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
            showLoginRequired(activity, activity.getString(R.string.j_login_required_rate), null);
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

    /** 사진 추가 시트 (dialog_photo_add.xml) : 카메라로 촬영 → onCamera, 갤러리에서 선택 → onGallery */
    public static void showPhotoAdd(Context context, Runnable onCamera, Runnable onGallery) {
        BottomSheetDialog dialog = bottomSheet(context, R.layout.dialog_photo_add);
        dialog.findViewById(R.id.btn_photo_camera).setOnClickListener(v -> {
            dialog.dismiss();
            onCamera.run();
        });
        dialog.findViewById(R.id.btn_photo_gallery).setOnClickListener(v -> {
            dialog.dismiss();
            onGallery.run();
        });
        dialog.findViewById(R.id.btn_photo_cancel).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    /** 사진 추가 시트 (아직 사진을 받지 않는 곳: 제품 사진) */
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

    /**
     * 태그 칩 만들기: keys(Tags.TASTE 등) 를 하나씩 layoutRes(item_tag_check / item_tag_button)로 만들어 group 에 넣음
     * - 칩의 tag 에 저장 값(한국어), 글자는 지금 언어 (Labels)
     * - 만든 칩 목록을 돌려줌 (체크 · 클릭 연결은 부르는 쪽에서)
     */
    public static List<TextView> fillTagChips(ViewGroup group, List<String> keys, int layoutRes) {
        group.removeAllViews();
        List<TextView> chips = new ArrayList<>();
        LayoutInflater inflater = LayoutInflater.from(group.getContext());
        for (String key : keys) {
            TextView chip = (TextView) inflater.inflate(layoutRes, group, false);
            chip.setTag(key);
            chip.setText(Labels.of(group.getContext(), key));
            group.addView(chip);
            chips.add(chip);
        }
        return chips;
    }

    /** group 안의 체크된 칩들의 저장 값 */
    public static List<String> checkedKeys(ViewGroup group) {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof CheckBox && ((CheckBox) child).isChecked()) {
                keys.add(Labels.keyOf(child));
            }
        }
        return keys;
    }

    /** 필터 창(dialog_filter.xml) 구매처 칩 id (맛 · 상황 · 조리 방법 칩은 Tags.java 목록으로 만듦) */
    private static final int[] STORE_IDS = {
            R.id.filter_store_cvs, R.id.filter_store_donki, R.id.filter_store_super,
            R.id.filter_store_department, R.id.filter_store_etc
    };

    /** 필터 조건으로 맞는 조합 수를 세는 방법 (화면마다 가진 목록이 달라서 밖에서 넘겨받음) */
    public interface FilterCounter {
        int count(ComboFilter filter);
    }

    /**
     * 필터 바텀 시트 (dialog_filter.xml)
     * - 열 때 지금 적용된 조건대로 칩을 체크해 둠
     * - 칩을 누를 때마다 '조합 N개 보기' 의 N 을 바로 다시 셈
     * - 초기화 → 모든 칩 해제,  '조합 N개 보기' → 고른 조건을 onApply 로 넘기고 닫기
     */
    public static void showFilter(Context context, ComboFilter current, FilterCounter counter,
                                  java.util.function.Consumer<ComboFilter> onApply) {
        showFilter(context, current, counter, onApply, null, null);
    }

    /** 검색 결과 화면용: 필터 시트에서 태그를 누르면 곧바로 검색창 태그 칩에 붙이기 / 빼기 */
    public interface TagToggle {
        /**
         * @param recount 검색이 끝난 뒤 시트의 '조합 N개 보기' 숫자를 다시 셀 때 부름
         * @return 받아들였으면 true (최대 개수라 못 붙이면 false → 칩 체크를 되돌림)
         */
        boolean toggle(String tag, boolean on, Runnable recount);
    }

    /**
     * @param searchTags 검색창에 붙은 태그 (onTag 가 있을 때 이 태그들이 체크된 채로 열림)
     * @param onTag      null 이 아니면 맛 · 상황 · 조리 방법 칩은 필터 조건이 아니라 검색창 태그로 바로 반영
     */
    public static void showFilter(Context context, ComboFilter current, FilterCounter counter,
                                  java.util.function.Consumer<ComboFilter> onApply,
                                  java.util.Collection<String> searchTags, TagToggle onTag) {
        BottomSheetDialog dialog = bottomSheet(context, R.layout.dialog_filter);
        TextView apply = dialog.findViewById(R.id.btn_filter_apply);
        boolean tagMode = onTag != null;
        Runnable recount = () -> apply.setText(context.getString(R.string.j_filter_apply, counter.count(readFilter(dialog, tagMode))));

        // 맛 · 상황 · 조리 방법 칩 만들기 + 지금 적용된 조건(검색 결과에서는 검색창 태그)대로 체크
        List<CheckBox> tagChips = new ArrayList<>();
        int[] groups = {R.id.group_filter_taste, R.id.group_filter_situation, R.id.group_filter_cooking};
        List<List<String>> lists = java.util.Arrays.asList(Tags.TASTE, Tags.SITUATION, Tags.COOKING);
        java.util.Set<?>[] applied = {current.tastes, current.situations, current.cooking};
        for (int i = 0; i < groups.length; i++) {
            for (TextView chip : fillTagChips(dialog.findViewById(groups[i]), lists.get(i), R.layout.item_tag_check)) {
                String key = Labels.keyOf(chip);
                ((CheckBox) chip).setChecked(tagMode ? searchTags.contains(key) : applied[i].contains(key));
                tagChips.add((CheckBox) chip);
            }
        }
        List<CheckBox> chips = new ArrayList<>(tagChips);
        setChecked(dialog, STORE_IDS, current.stores);
        for (int id : STORE_IDS) {
            chips.add(dialog.findViewById(id));
        }
        boolean[] reverting = {false};   // 못 붙여서 체크를 되돌리는 중이면 다시 부르지 않음
        for (CheckBox chip : chips) {
            if (tagMode && tagChips.contains(chip)) {
                String key = Labels.keyOf(chip);
                chip.setOnCheckedChangeListener((b, checked) -> {
                    if (reverting[0]) {
                        return;
                    }
                    if (!onTag.toggle(key, checked, recount)) {
                        reverting[0] = true;
                        b.setChecked(!checked);
                        reverting[0] = false;
                        return;
                    }
                    recount.run();
                });
            } else {
                chip.setOnCheckedChangeListener((b, checked) -> recount.run());
            }
        }
        recount.run();

        dialog.findViewById(R.id.btn_filter_close).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_filter_reset).setOnClickListener(v -> {
            for (CheckBox chip : chips) {
                chip.setChecked(false);   // 검색 결과에서는 검색창 태그도 같이 빠짐
            }
        });
        apply.setOnClickListener(v -> {
            ComboFilter chosen = readFilter(dialog, tagMode);
            dialog.dismiss();
            onApply.accept(chosen);
        });
        dialog.show();
    }

    private static void setChecked(BottomSheetDialog dialog, int[] ids, java.util.Set<String> on) {
        for (int id : ids) {
            CheckBox chip = dialog.findViewById(id);
            chip.setChecked(on.contains(Labels.keyOf(chip)));   // 비교는 저장 값(한국어)으로
        }
    }

    /** 시트에 체크된 칩 → ComboFilter */
    private static ComboFilter readFilter(BottomSheetDialog dialog, boolean tagMode) {
        ComboFilter f = new ComboFilter();
        if (!tagMode) {   // 검색 결과에서는 태그가 필터가 아니라 검색창 태그 (이미 결과에 반영됨)
            f.tastes.addAll(checkedKeys(dialog.findViewById(R.id.group_filter_taste)));
            f.situations.addAll(checkedKeys(dialog.findViewById(R.id.group_filter_situation)));
            f.cooking.addAll(checkedKeys(dialog.findViewById(R.id.group_filter_cooking)));
        }
        addChecked(dialog, STORE_IDS, f.stores);
        return f;
    }

    private static void addChecked(BottomSheetDialog dialog, int[] ids, java.util.Set<String> into) {
        for (int id : ids) {
            CheckBox chip = dialog.findViewById(id);
            if (chip.isChecked()) {
                into.add(Labels.keyOf(chip));
            }
        }
    }

    /** [필터] 버튼 모양: 조건이 있으면 '필터 N' + 분홍 테두리, 없으면 원래대로 */
    public static void showFilterButton(TextView button, ComboFilter filter) {
        int n = filter.count();
        Context c = button.getContext();
        button.setText(n > 0 ? c.getString(R.string.j_filter_n, n) : c.getString(R.string.j_filter));
        button.setBackgroundResource(n > 0 ? R.drawable.bg_pill_outline_primary : R.drawable.bg_pill_outline);
        button.setTextColor(button.getContext().getColor(n > 0 ? R.color.primary : R.color.text_main));
    }

    /** '인기순 ⌄' 버튼 → 작은 목록(menu_sort.xml)에서 고르면 버튼 글자가 바뀜 */
    public static void showSortMenu(View anchor, TextView label) {
        showSortMenu(anchor, label, null);
    }

    /** onChanged: 고른 정렬이 최신순이면 true 를 받아 목록을 다시 불러올 때 사용 */
    public static void showSortMenu(View anchor, TextView label, java.util.function.Consumer<Boolean> onChanged) {
        PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
        popup.getMenuInflater().inflate(R.menu.menu_sort, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            item.setChecked(true);
            label.setText(item.getTitle());
            if (onChanged != null) {
                onChanged.accept(item.getItemId() == R.id.sort_latest);
            }
            return true;
        });
        popup.show();
    }

    /** 키보드 닫기 */
    public static void hideKeyboard(View view) {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                view.getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }
}
