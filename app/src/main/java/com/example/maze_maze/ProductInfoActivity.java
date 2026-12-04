package com.example.maze_maze;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * [제품 정보 · 발견 매장] activity_product_info.xml  (와이어프레임: 조합 상세 흐름 > 제품 정보)
 *
 * 버튼 → 이동 (둘 다 로그인 필요)
 * - 여기서 봤어요   → 발견 매장 제보 바텀 시트 (dialog_found_store.xml)
 * - 매장에 없어요   → 단종 · 품절 신고 대화상자 (dialog_report_missing.xml)
 */
public class ProductInfoActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_product_info);
        Ui.fitSystemBars(this, true);

        findViewById(R.id.btn_product_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_found_here).setOnClickListener(v -> Ui.requireLogin(this, this::showFoundStoreSheet));
        findViewById(R.id.btn_not_in_store).setOnClickListener(v -> Ui.requireLogin(this, this::showReportDialog));
    }

    /** 여기서 봤어요 → 발견 매장 제보 */
    private void showFoundStoreSheet() {
        BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_found_store);
        dialog.findViewById(R.id.btn_found_close).setOnClickListener(v -> dialog.dismiss());
        // 제보하기 → 2차에서 Firestore 에 발견 매장 저장 + 품절 · 단종 표시 해제
        dialog.findViewById(R.id.btn_found_submit).setOnClickListener(v -> {
            dialog.dismiss();
            Ui.toast(this, "제보해 주셔서 고마워요");
        });
        dialog.show();
    }

    /** 매장에 없어요 → 단종 · 품절 신고 (가운데 대화상자, 수업 실습 7-3 방식) */
    private void showReportDialog() {
        View view = Ui.inflate(this, R.layout.dialog_report_missing);
        AlertDialog dialog = Ui.centerDialog(this, view);
        view.findViewById(R.id.btn_report_cancel).setOnClickListener(v -> dialog.dismiss());
        // 신고하기 → 2차에서 Firestore 에 신고 저장 (3회 쌓이면 '품절 많음' 표시)
        view.findViewById(R.id.btn_report_submit).setOnClickListener(v -> {
            dialog.dismiss();
            Ui.toast(this, "신고가 접수됐어요");
        });
        dialog.show();
    }
}
