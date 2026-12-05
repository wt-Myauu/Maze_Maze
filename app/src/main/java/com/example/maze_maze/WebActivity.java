package com.example.maze_maze;

import android.os.Bundle;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/**
 * [이용약관 · 개인정보처리방침] activity_web.xml  (와이어프레임 ⑬, 수업 실습 6-2 WebView)
 *
 * - 어떤 문서인지 Intent 로 받아서(EXTRA_DOC: DOC_TERMS / DOC_PRIVACY) 제목과 내용을 고름
 * - 내용은 앱 안 assets 폴더의 HTML 파일을 WebView 로 보여 줌 → 인터넷이 없어도 열림
 *     assets/terms_ko.html · terms_ja.html · privacy_ko.html · privacy_ja.html
 * - 지금 앱 언어가 일본어면 _ja, 아니면 _ko 파일
 * - 나중에 웹사이트에 올리면 webView.loadUrl("https://...") 으로 바꾸면 됩니다 (인터넷 권한은 이미 있음)
 */
public class WebActivity extends AppCompatActivity {

    public static final String EXTRA_DOC = "doc";
    public static final String DOC_TERMS = "terms";
    public static final String DOC_PRIVACY = "privacy";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_web);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_web_back).setOnClickListener(v -> finish());

        String doc = getIntent().getStringExtra(EXTRA_DOC);
        if (!DOC_PRIVACY.equals(doc)) {
            doc = DOC_TERMS;
        }
        ((TextView) findViewById(R.id.tv_web_title)).setText(
                getString(DOC_PRIVACY.equals(doc) ? R.string.settings_13 : R.string.settings_12));

        String lang = "ja".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()) ? "ja" : "ko";
        WebView webView = findViewById(R.id.webview_terms);
        webView.loadUrl("file:///android_asset/" + doc + "_" + lang + ".html");
    }
}
