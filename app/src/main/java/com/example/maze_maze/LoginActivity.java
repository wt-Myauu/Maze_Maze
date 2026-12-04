package com.example.maze_maze;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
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
 * - 로그인                       → (1차) 로그인한 것으로 표시하고 닫기
 * - 이메일로 가입하기              → 회원가입
 */
public class LoginActivity extends AppCompatActivity {

    private boolean passwordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_login_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_browse_without_login).setOnClickListener(v -> finish());

        EditText password = findViewById(R.id.et_login_password);
        findViewById(R.id.btn_login_show_password).setOnClickListener(v -> {
            passwordVisible = !passwordVisible;
            Typeface font = password.getTypeface(); // 입력 방식을 바꾸면 글꼴이 바뀌므로 기억해 두었다가 다시 넣음
            password.setInputType(InputType.TYPE_CLASS_TEXT | (passwordVisible
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            password.setTypeface(font);
            password.setSelection(password.length());
        });

        findViewById(R.id.btn_find_password).setOnClickListener(v ->
                startActivity(new Intent(this, FindPasswordActivity.class)));

        // 로그인 → 2차에서 FirebaseAuth.signInWithEmailAndPassword(이메일, 비밀번호) 로 바꿀 부분
        findViewById(R.id.btn_login).setOnClickListener(v -> {
            AppState.loggedIn = true;
            Ui.toast(this, "로그인했어요");
            finish();
        });

        findViewById(R.id.btn_go_signup).setOnClickListener(v ->
                startActivity(new Intent(this, SignupActivity.class)));
    }
}
