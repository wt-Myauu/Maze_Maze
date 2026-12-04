package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [비밀번호 찾기] activity_find_password.xml  (와이어프레임: 비밀번호 찾기 → 메일 발송 완료)
 *
 * 한 화면 안에 두 단계가 있고, visibility 로 바꿔 보여 줍니다. (수업 4장 visibility 속성)
 * - 1단계(입력) '재설정 메일 보내기' → 2단계(발송 완료)
 * - 2단계 '로그인으로 돌아가기'      → 이 화면 닫기
 * - 2단계 '다시 보내기'             → 토스트
 * 설정의 '비밀번호 변경'에서도 이 화면을 그대로 씁니다.
 */
public class FindPasswordActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_find_password);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_find_back).setOnClickListener(v -> finish());

        // 재설정 메일 보내기 → 2차에서 FirebaseAuth.sendPasswordResetEmail(이메일) 로 바꿀 부분
        findViewById(R.id.btn_send_reset_mail).setOnClickListener(v -> {
            EditText email = findViewById(R.id.et_find_email);
            TextView sentEmail = findViewById(R.id.tv_sent_email);
            if (email.length() > 0) {
                sentEmail.setText(email.getText().toString().trim());
            }
            findViewById(R.id.layout_step_input).setVisibility(View.GONE);
            findViewById(R.id.layout_step_sent).setVisibility(View.VISIBLE);
        });

        findViewById(R.id.btn_back_to_login).setOnClickListener(v -> finish());
        findViewById(R.id.btn_resend_mail).setOnClickListener(v -> Ui.toast(this, "메일을 다시 보냈어요"));
    }
}
