package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.Patterns;
import android.widget.Button;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

/**
 * [회원가입] activity_signup.xml  (와이어프레임: 로그인 화면 흐름 > 회원가입)
 *
 * 버튼 → 이동
 * - ‹ 뒤로                  → 이 화면 닫기
 * - 가입하기                 → 입력 확인 → Firebase 계정 만들기 → Firestore users/{uid} 저장 → 로그인 후 홈
 *                             (네 칸을 모두 채워야 버튼이 눌림: 수업 4장 enabled 속성)
 * - 이미 계정이 있으신가요? 로그인 → 로그인 화면
 */
public class SignupActivity extends AppCompatActivity {

    private static final String TAG = "SignupActivity";

    private EditText etNickname;
    private EditText etEmail;
    private EditText etPassword;
    private EditText etPasswordCheck;
    private Button btnSignup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup);
        Ui.fitSystemBars(this, true);

        etNickname = findViewById(R.id.et_signup_nickname);
        etEmail = findViewById(R.id.et_signup_email);
        etPassword = findViewById(R.id.et_signup_password);
        etPasswordCheck = findViewById(R.id.et_signup_password_check);
        btnSignup = findViewById(R.id.btn_signup);

        findViewById(R.id.btn_signup_back).setOnClickListener(v -> finish());

        // 네 칸이 모두 채워졌을 때만 '가입하기' 버튼을 누를 수 있게
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateSignupButton();
            }
        };
        etNickname.addTextChangedListener(watcher);
        etEmail.addTextChangedListener(watcher);
        etPassword.addTextChangedListener(watcher);
        etPasswordCheck.addTextChangedListener(watcher);
        updateSignupButton();

        btnSignup.setOnClickListener(v -> signup());

        // 로그인 화면이 이미 뒤에 있으면 그 화면으로 돌아가고, 없으면 새로 엶 (CLEAR_TOP | SINGLE_TOP)
        findViewById(R.id.btn_signup_go_login).setOnClickListener(v -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void updateSignupButton() {
        btnSignup.setEnabled(etNickname.length() > 0 && etEmail.length() > 0
                && etPassword.length() > 0 && etPasswordCheck.length() > 0);
    }

    /** 입력 규칙 확인 → 맞지 않는 칸에 빨간 안내(setError)를 띄우고 false */
    private boolean validate(String nickname, String email, String password, String passwordCheck) {
        if (nickname.length() < 2 || nickname.length() > 10) {
            etNickname.setError(getString(R.string.j_err_nickname));
            etNickname.requestFocus();
            return false;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError(getString(R.string.j_err_email));
            etEmail.requestFocus();
            return false;
        }
        // 영문과 숫자를 각각 하나 이상 포함해 8자 이상
        if (password.length() < 8 || !password.matches(".*[A-Za-z].*") || !password.matches(".*[0-9].*")) {
            etPassword.setError(getString(R.string.j_err_password_rule));
            etPassword.requestFocus();
            return false;
        }
        if (!password.equals(passwordCheck)) {
            etPasswordCheck.setError(getString(R.string.j_err_password_match));
            etPasswordCheck.requestFocus();
            return false;
        }
        return true;
    }

    private void signup() {
        String nickname = etNickname.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();
        String passwordCheck = etPasswordCheck.getText().toString();
        if (!validate(nickname, email, password, passwordCheck)) {
            return;
        }

        setLoading(true);
        // ① Firebase Authentication 에 계정 만들기 (성공하면 자동으로 로그인 상태가 됨)
        AppState.auth().createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> saveProfile(result.getUser(), nickname, email))
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Ui.toast(this, AppState.errorMessage(e));
                });
    }

    /** ② 닉네임을 계정(displayName)과 Firestore users/{uid} 문서에 저장 → ③ 홈으로 */
    private void saveProfile(FirebaseUser user, String nickname, String email) {
        // Firestore 저장은 기다리지 않음: 인터넷이 잠깐 끊겨도 기기에 먼저 저장해 두었다가 연결되면 올라감
        Db.user(user.getUid()).set(Db.newUser(nickname, email))
                .addOnFailureListener(e -> Log.w(TAG, "users 문서 저장 실패", e));

        UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                .setDisplayName(nickname)
                .build();
        user.updateProfile(profile).addOnCompleteListener(task -> {
            Ui.toast(this, nickname + "님, 가입을 환영해요!");
            // 로그인 · 회원가입 화면을 모두 닫고 홈 탭으로
            startActivity(MainActivity.goHomeIntent(this));
            finish();
        });
    }

    private void setLoading(boolean loading) {
        btnSignup.setEnabled(!loading);
        btnSignup.setText(loading ? getString(R.string.j_signing_up) : getString(R.string.j_signup));
        if (!loading) {
            updateSignupButton();
        }
    }
}
