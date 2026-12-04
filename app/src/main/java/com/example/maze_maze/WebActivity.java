package com.example.maze_maze;

import android.os.Bundle;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [이용약관 · 개인정보처리방침] activity_web.xml  (와이어프레임 ⑬, 수업 실습 6-2 WebView)
 *
 * - 어떤 문서인지 제목을 Intent 로 받아서(EXTRA_TITLE) 위쪽 제목에 표시
 * - 1차에서는 앱 안에 적은 임시 글을 보여 줌.
 *   실제 약관 페이지가 생기면 webView.loadUrl("https://...") 으로 바꾸면 됩니다. (인터넷 권한은 이미 있음)
 */
public class WebActivity extends AppCompatActivity {

    public static final String EXTRA_TITLE = "title";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_web);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_web_back).setOnClickListener(v -> finish());

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null) {
            title = "이용약관";
        }
        ((TextView) findViewById(R.id.tv_web_title)).setText(title);

        WebView webView = findViewById(R.id.webview_terms);
        String html = "<html><body style='font-family:sans-serif;padding:16px;color:#2E2A2B'>"
                + "<h3>" + title + "</h3>"
                + "<p>마제마제 " + title + " 내용이 들어갈 자리입니다.</p>"
                + "</body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }
}
