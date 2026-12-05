package com.example.maze_maze;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.widget.Button;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [로그인] activity_login.xml  (와이어프레임: 로그인 화면 흐름 > 로그인(메인))
 *
 * 버튼 → 이동
 * - ‹ 뒤로, 로그인 없이 둘러보기   → 이 화면 닫기 (들어오기 전 화면으로)
 * - 눈 모양                      → 비밀번호 보이기 / 숨기기
 * - 비밀번호를 잊으셨나요?          → 비밀번호 찾기
 * - 로그인                       → FirebaseAuth 이메일 로그인 → 저장한 조합 내려받기 → 닫기
 * - 이메일로 가입하기              → 회원가입
 */
public class LoginActivity extends AppCompatActivity {

    private boolean passwordVisible = false;
    private EditText etEmail;
    private EditText etPassword;
    private Button btnLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        Ui.fitSystemBars(this, true);

        etEmail = findViewById(R.id.et_login_email);
        etPassword = findViewById(R.id.et_login_password);
        btnLogin = findViewById(R.id.btn_login);

        findViewById(R.id.btn_login_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_browse_without_login).setOnClickListener(v -> finish());

        findViewById(R.id.btn_login_show_password).setOnClickListener(v -> {
            passwordVisible = !passwordVisible;
            Typeface font = etPassword.getTypeface(); // 입력 방식을 바꾸면 글꼴이 바뀌므로 기억해 두었다가 다시 넣음
            etPassword.setInputType(InputType.TYPE_CLASS_TEXT | (passwordVisible
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            etPassword.setTypeface(font);
            etPassword.setSelection(etPassword.length());
        });

        findViewById(R.id.btn_find_password).setOnClickListener(v -> {
            Intent intent = new Intent(this, FindPasswordActivity.class);
            intent.putExtra(FindPasswordActivity.EXTRA_EMAIL, etEmail.getText().toString().trim());
            startActivity(intent);
        });

        btnLogin.setOnClickListener(v -> login());

        findViewById(R.id.btn_go_signup).setOnClickListener(v ->
                startActivity(new Intent(this, SignupActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 회원가입 화면에서 가입을 마치고 돌아온 경우 → 이미 로그인됐으므로 바로 닫기
        if (AppState.isLoggedIn()) {
            finish();
        }
    }

    /** 입력 확인 → Firebase 로그인 */
    private void login() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError(getString(R.string.j_err_email));
            etEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            etPassword.setError(getString(R.string.j_err_password));
            etPassword.requestFocus();
            return;
        }

        setLoading(true);
        AppState.auth().signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result ->
                        // 계정에 저장해 둔 조합(Firestore)을 이 휴대폰 SQLite 로 내려받은 뒤 닫기
                        AppState.syncSavedCombos(this, () -> {
                            Ui.toast(this, AppState.nickname() + "님, 반가워요!");
                            finish();
                        }))
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Ui.toast(this, AppState.errorMessage(e));
                });
    }

    /** 로그인하는 동안 버튼을 막아 두 번 눌리지 않게 함 (수업 4장 enabled 속성) */
    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? getString(R.string.j_logging_in) : getString(R.string.btn_login));
    }
}
