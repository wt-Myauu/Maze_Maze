package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * [설정] activity_settings.xml  (와이어프레임: 마이페이지 흐름 ⑨ ~ ⑬)
 *
 * 줄 → 이동
 * - 닉네임         → 닉네임 변경 대화상자 (⑩, 직접 만든 레이아웃 대화상자) → 계정 · Firestore 에 저장
 * - 비밀번호 변경    → 비밀번호 찾기 화면 재사용
 * - 언어            → 언어 선택 대화상자 (⑪) → 앱 화면 글자를 한국어 / 일본어로 (AppCompatDelegate.setApplicationLocales)
 * - 알림 받을 항목   → 알림 대화상자 (⑫)
 * - 다크 모드 (beta) → 토스트 (준비 중)
 * - 이용약관 · 개인정보처리방침 → 웹 화면 (⑬, WebView)
 * - 회원 탈퇴        → 확인 대화상자 → Firestore 문서 · Firebase 계정 삭제 → 홈
 */
public class SettingsActivity extends AppCompatActivity {

    private static final int NICKNAME_MAX = 10;

    private TextView tvNickname;
    private TextView tvLanguage;
    private TextView tvNotification;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_settings_back).setOnClickListener(v -> finish());

        tvNickname = findViewById(R.id.tv_setting_nickname);
        tvLanguage = findViewById(R.id.tv_setting_language);
        tvNotification = findViewById(R.id.tv_setting_notification);
        tvNickname.setText(AppState.nickname());
        tvLanguage.setText(getString(isJapanese() ? R.string.j_language_ja : R.string.j_language_ko));
        ((TextView) findViewById(R.id.tv_setting_email)).setText(AppState.email());

        findViewById(R.id.row_nickname).setOnClickListener(v -> showNicknameDialog());
        findViewById(R.id.row_change_password).setOnClickListener(v ->
                startActivity(new Intent(this, FindPasswordActivity.class)));
        findViewById(R.id.row_language).setOnClickListener(v -> showLanguageDialog());
        findViewById(R.id.row_notification).setOnClickListener(v -> showNotificationDialog());

        CompoundButton darkMode = findViewById(R.id.switch_dark_mode);
        darkMode.setOnCheckedChangeListener((button, isChecked) ->
                Ui.toast(this, "다크 모드는 준비 중이에요 (beta)"));

        findViewById(R.id.row_terms).setOnClickListener(v -> openWeb(WebActivity.DOC_TERMS));
        findViewById(R.id.row_privacy).setOnClickListener(v -> openWeb(WebActivity.DOC_PRIVACY));

        findViewById(R.id.btn_withdraw).setOnClickListener(v ->
                Ui.showConfirm(this, getString(R.string.j_withdraw_title),
                        getString(R.string.j_withdraw_message), getString(R.string.j_withdraw), this::withdraw));
    }

    /**
     * 회원 탈퇴: ① 저장한 조합(users/{uid}/saved) · 내 평가 사본(myRatings) 삭제 → ② users/{uid} 문서 삭제 → ③ Firebase 계정 삭제
     *          → ④ 이 휴대폰의 SQLite 사본 삭제 → 홈
     * (Firestore 를 먼저 지우는 이유: 계정을 먼저 지우면 로그인이 풀려서 보안 규칙상 문서를 지울 수 없음.
     *  하위 컬렉션 saved 는 users 문서를 지워도 자동으로 지워지지 않아서 하나씩 지움)
     * 로그인한 지 오래됐으면 Firebase 가 계정 삭제를 거절하므로 다시 로그인하도록 안내
     */
    private void withdraw() {
        FirebaseUser user = AppState.user();
        if (user == null) {
            finish();
            return;
        }
        String uid = user.getUid();
        Photos.deleteByUrl(AppState.photoUrl());   // 프로필 사진 파일도 지움 (실패해도 탈퇴는 진행)
        Db.fetchSaved(uid)
                .continueWithTask(task -> {
                    List<Task<Void>> deletes = new ArrayList<>();
                    if (task.isSuccessful()) {
                        for (SavedCombo combo : task.getResult()) {
                            deletes.add(Db.deleteSaved(uid, combo.comboId));
                        }
                    }
                    return Tasks.whenAll(deletes);
                })
                // 내 평가 사본(users/{uid}/myRatings)도 하나씩 지움 (조합에 남긴 평가 원본은 다른 사람이 보는 내용이라 그대로 둠)
                .continueWithTask(task -> Db.myRatings(uid))
                .continueWithTask(task -> {
                    List<Task<Void>> deletes = new ArrayList<>();
                    if (task.isSuccessful()) {
                        for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                            deletes.add(doc.getReference().delete());
                        }
                    }
                    return Tasks.whenAll(deletes);
                })
                .continueWithTask(task -> Db.user(uid).delete())
                .continueWithTask(task -> user.delete())
                .addOnSuccessListener(unused -> {
                    LocalDb.get(this).clearSavedCombos(uid);
                    Ui.toast(this, "탈퇴했어요. 그동안 고마웠어요");
                    startActivity(MainActivity.goHomeIntent(this));
                    finish();
                })
                .addOnFailureListener(e -> {
                    Ui.toast(this, AppState.errorMessage(e));
                    if (e instanceof FirebaseAuthRecentLoginRequiredException) {
                        AppState.logout(this);
                        startActivity(new Intent(this, LoginActivity.class));
                        finish();
                    }
                });
    }

    /** 이용약관 / 개인정보처리방침 (WebActivity.DOC_TERMS / DOC_PRIVACY) */
    private void openWeb(String doc) {
        Intent intent = new Intent(this, WebActivity.class);
        intent.putExtra(WebActivity.EXTRA_DOC, doc);
        startActivity(intent);
    }

    /** 지금 앱 화면 언어가 일본어인지 */
    private boolean isJapanese() {
        return "ja".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    /** ⑩ 닉네임 변경: 비었거나 그대로면 '변경' 버튼을 누를 수 없음 (수업 4장 enabled 속성) */
    private void showNicknameDialog() {
        View view = Ui.inflate(this, R.layout.dialog_nickname);
        AlertDialog dialog = Ui.centerDialog(this, view);

        EditText input = view.findViewById(R.id.et_new_nickname);
        TextView counter = view.findViewById(R.id.tv_nickname_count);
        View change = view.findViewById(R.id.btn_nickname_change);
        input.setText(AppState.nickname());
        input.setSelection(input.length());

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String text = s.toString().trim();
                counter.setText(s.length() + " / " + NICKNAME_MAX);
                change.setEnabled(text.length() >= 2 && !text.equals(AppState.nickname()));
            }
        };
        input.addTextChangedListener(watcher);
        watcher.afterTextChanged(input.getText());

        view.findViewById(R.id.btn_nickname_cancel).setOnClickListener(v -> dialog.dismiss());
        // 변경 → 계정(displayName) + users/{uid} + 내가 올린 조합 · 남긴 평가에 적힌 닉네임까지 같이 바꿈
        change.setOnClickListener(v -> {
            FirebaseUser user = AppState.user();
            if (user == null) {
                dialog.dismiss();
                return;
            }
            String nickname = input.getText().toString().trim();
            change.setEnabled(false);
            Db.updateNickname(user.getUid(), nickname);   // 조합 · 평가의 닉네임도 (결과는 기다리지 않음)
            user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(nickname).build())
                    .addOnSuccessListener(unused -> {
                        tvNickname.setText(nickname);
                        dialog.dismiss();
                        Ui.toast(this, "닉네임을 바꿨어요");
                    })
                    .addOnFailureListener(e -> {
                        change.setEnabled(true);
                        Ui.toast(this, AppState.errorMessage(e));
                    });
        });
        dialog.show();
    }

    /** ⑪ 언어 선택 (한국어 / 日本語) + 게시글 실시간 번역 스위치 */
    private void showLanguageDialog() {
        View view = Ui.inflate(this, R.layout.dialog_language);
        AlertDialog dialog = Ui.centerDialog(this, view);

        RadioButton korean = view.findViewById(R.id.rb_lang_ko);
        RadioButton japanese = view.findViewById(R.id.rb_lang_ja);
        boolean isJapanese = isJapanese();
        korean.setChecked(!isJapanese);
        japanese.setChecked(isJapanese);

        view.findViewById(R.id.btn_lang_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_lang_ok).setOnClickListener(v -> {
            String lang = japanese.isChecked() ? "ja" : "ko";
            // users/{uid} 의 language 에 저장 (ko / ja)
            FirebaseUser user = AppState.user();
            if (user != null) {
                Db.user(user.getUid()).update("language", lang);
            }
            dialog.dismiss();
            if (japanese.isChecked() != isJapanese) {
                // 앱 화면 언어 바꾸기: values / values-ja 중 어느 글자를 쓸지 정함
                // → 열려 있는 화면이 모두 다시 그려지고, 앱을 껐다 켜도 고른 언어가 유지됨 (안드로이드 앱별 언어 설정)
                androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                        androidx.core.os.LocaleListCompat.forLanguageTags(lang));
            }
        });
        dialog.show();
    }

    /** ⑫ 알림 받을 항목 (여러 개 고르기) → 고른 개수를 설정 줄에 표시 */
    private void showNotificationDialog() {
        View view = Ui.inflate(this, R.layout.dialog_notification);
        AlertDialog dialog = Ui.centerDialog(this, view);
        int[] ids = {R.id.cb_noti_review, R.id.cb_noti_saved, R.id.cb_noti_report};

        view.findViewById(R.id.btn_noti_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_noti_ok).setOnClickListener(v -> {
            int count = 0;
            for (int id : ids) {
                if (((CheckBox) view.findViewById(id)).isChecked()) {
                    count++;
                }
            }
            tvNotification.setText(getString(R.string.j_count_items, count));
            dialog.dismiss();
        });
        dialog.show();
    }
}
