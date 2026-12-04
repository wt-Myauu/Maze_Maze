package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [회원가입] activity_signup.xml  (와이어프레임: 로그인 화면 흐름 > 회원가입)
 *
 * 버튼 → 이동
 * - ‹ 뒤로                  → 이 화면 닫기
 * - 가입하기                 → (1차) 로그인한 것으로 표시하고 '로그인 후 홈'으로
 * - 이미 계정이 있으신가요? 로그인 → 로그인 화면
 */
public class SignupActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_signup_back).setOnClickListener(v -> finish());

        // 가입하기 → 2차에서 FirebaseAuth.createUserWithEmailAndPassword + users 문서 저장으로 바꿀 부분
        findViewById(R.id.btn_signup).setOnClickListener(v -> {
            EditText nickname = findViewById(R.id.et_signup_nickname);
            EditText email = findViewById(R.id.et_signup_email);
            if (nickname.length() > 0) {
                AppState.nickname = nickname.getText().toString().trim();
            }
            if (email.length() > 0) {
                AppState.email = email.getText().toString().trim();
            }
            AppState.loggedIn = true;
            Ui.toast(this, "가입을 환영해요!");
            // 로그인 · 회원가입 화면을 모두 닫고 홈 탭으로
            startActivity(MainActivity.goHomeIntent(this));
            finish();
        });

        // 로그인 화면이 이미 뒤에 있으면 그 화면으로 돌아가고, 없으면 새로 엶 (CLEAR_TOP | SINGLE_TOP)
        findViewById(R.id.btn_signup_go_login).setOnClickListener(v -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }
}
