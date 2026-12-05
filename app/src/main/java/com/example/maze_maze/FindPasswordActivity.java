package com.example.maze_maze;

import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [비밀번호 찾기] activity_find_password.xml  (와이어프레임: 비밀번호 찾기 → 메일 발송 완료)
 *
 * 한 화면 안에 두 단계가 있고, visibility 로 바꿔 보여 줍니다. (수업 4장 visibility 속성)
 * - 1단계(입력) '재설정 메일 보내기' → Firebase 가 비밀번호 재설정 메일을 보냄 → 2단계(발송 완료)
 * - 2단계 '로그인으로 돌아가기'      → 이 화면 닫기
 * - 2단계 '다시 보내기'             → 같은 메일 한 번 더
 * 설정의 '비밀번호 변경'에서도 이 화면을 그대로 씁니다. (로그인한 이메일이 미리 채워짐)
 */
public class FindPasswordActivity extends AppCompatActivity {

    /** 로그인 화면에 적어 둔 이메일을 넘겨받을 때 쓰는 이름표 */
    public static final String EXTRA_EMAIL = "email";

    private EditText etEmail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_find_password);
        Ui.fitSystemBars(this, true);

        etEmail = findViewById(R.id.et_find_email);
        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (email == null || email.isEmpty()) {
            email = AppState.email();
        }
        etEmail.setText(email);

        findViewById(R.id.btn_find_back).setOnClickListener(v -> finish());

        View sendButton = findViewById(R.id.btn_send_reset_mail);
        sendButton.setOnClickListener(v -> {
            String target = etEmail.getText().toString().trim();
            if (!Patterns.EMAIL_ADDRESS.matcher(target).matches()) {
                etEmail.setError(getString(R.string.j_err_email));
                return;
            }
            sendButton.setEnabled(false);
            sendResetMail(target, () -> {
                ((TextView) findViewById(R.id.tv_sent_email)).setText(target);
                findViewById(R.id.layout_step_input).setVisibility(View.GONE);
                findViewById(R.id.layout_step_sent).setVisibility(View.VISIBLE);
            }, () -> sendButton.setEnabled(true));
        });

        findViewById(R.id.btn_back_to_login).setOnClickListener(v -> finish());
        findViewById(R.id.btn_resend_mail).setOnClickListener(v ->
                sendResetMail(etEmail.getText().toString().trim(),
                        () -> Ui.toast(this, "메일을 다시 보냈어요"), null));
    }

    /** Firebase 비밀번호 재설정 메일 보내기 */
    private void sendResetMail(String email, Runnable onSuccess, Runnable onFailure) {
        AppState.auth().sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> onSuccess.run())
                .addOnFailureListener(e -> {
                    Ui.toast(this, AppState.errorMessage(e));
                    if (onFailure != null) {
                        onFailure.run();
                    }
                });
    }
}
