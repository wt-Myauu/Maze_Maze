package com.example.maze_maze;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

/**
 * [앱 소개] activity_onboarding.xml  — 앱을 처음 켰을 때 한 번만 보여 주는 4장짜리 안내
 *
 * - 옆으로 넘기는 장: ViewPager + PagerAdapter (한 장 모양은 item_onboarding_page.xml, 수업 5장 뷰페이저)
 * - 아래 점: 지금 몇 번째 장인지
 * - [다음] → 다음 장,  마지막 장에서는 [시작하기] → 닫고 앱 시작
 * - 건너뛰기 · 뒤로 가기 → 바로 앱 시작
 * - 한 번 보면 SharedPreferences 에 기록해서 다시 뜨지 않음 (설정 > 앱 소개 다시 보기 로 다시 볼 수 있음)
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final String PREFS = "maze_prefs";
    private static final String KEY_SEEN = "onboarding_seen";

    /** 장마다: 아이콘, 아이콘 뒤 동그라미, 제목, 설명 */
    private static final int[] ICONS = {R.drawable.ic_logo, R.drawable.ic_search, R.drawable.ic_add_box, R.drawable.ic_star};
    private static final int[] CIRCLES = {R.drawable.bg_circle_pink, R.drawable.bg_circle_green_light,
            R.drawable.bg_circle_pink, R.drawable.bg_circle_green_light};
    private static final int[] TITLES = {R.string.onboarding_title_1, R.string.onboarding_title_2,
            R.string.onboarding_title_3, R.string.onboarding_title_4};
    private static final int[] BODIES = {R.string.onboarding_body_1, R.string.onboarding_body_2,
            R.string.onboarding_body_3, R.string.onboarding_body_4};

    private ViewPager pager;
    private TextView next;
    private LinearLayout dots;

    /** 아직 앱 소개를 안 봤으면 띄움 (MainActivity 가 처음 켜질 때 부름) */
    public static void showIfFirstRun(Context context) {
        if (!context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)) {
            context.startActivity(new Intent(context, OnboardingActivity.class));
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_onboarding);
        Ui.fitSystemBars(this, true);

        pager = findViewById(R.id.pager_onboarding);
        next = findViewById(R.id.btn_onboarding_next);
        dots = findViewById(R.id.box_onboarding_dots);

        pager.setAdapter(new PageAdapter());
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                showPosition(position);
            }
        });
        makeDots();
        showPosition(0);

        findViewById(R.id.btn_onboarding_skip).setOnClickListener(v -> finishOnboarding());
        next.setOnClickListener(v -> {
            int position = pager.getCurrentItem();
            if (position < TITLES.length - 1) {
                pager.setCurrentItem(position + 1, true);
            } else {
                finishOnboarding();
            }
        });
        // 뒤로 가기도 건너뛰기와 같음
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishOnboarding();
            }
        });
    }

    /** 다 봤다고 기록하고 닫기 → 아래 깔린 MainActivity(홈)가 보임 */
    private void finishOnboarding() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply();
        finish();
    }

    /** 장 수만큼 점 만들기 */
    private void makeDots() {
        int size = (int) (8 * getResources().getDisplayMetrics().density);
        int gap = (int) (5 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < TITLES.length; i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginStart(gap);
            lp.setMarginEnd(gap);
            dots.addView(dot, lp);
        }
    }

    /** 지금 장에 맞게 점 색과 버튼 글자 바꾸기 */
    private void showPosition(int position) {
        for (int i = 0; i < dots.getChildCount(); i++) {
            dots.getChildAt(i).setBackgroundResource(i == position ? R.drawable.bg_dot_active : R.drawable.bg_circle_gray);
        }
        boolean last = position == TITLES.length - 1;
        next.setText(last ? R.string.onboarding_start : R.string.onboarding_next);
        findViewById(R.id.btn_onboarding_skip).setVisibility(last ? View.INVISIBLE : View.VISIBLE);
    }

    /** 뷰페이저에 넣을 장들 (프래그먼트 없이 레이아웃만 끼움) */
    private class PageAdapter extends PagerAdapter {
        @Override
        public int getCount() {
            return TITLES.length;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup container, int position) {
            View page = LayoutInflater.from(container.getContext()).inflate(R.layout.item_onboarding_page, container, false);
            page.findViewById(R.id.box_onboarding_icon).setBackgroundResource(CIRCLES[position]);
            ImageView icon = page.findViewById(R.id.iv_onboarding_icon);
            icon.setImageResource(ICONS[position]);
            if (position > 0) {
                // 로고는 원래 색, 나머지 아이콘은 장미색 · 초록색
                icon.setColorFilter(getColor(position % 2 == 1 ? R.color.green : R.color.primary));
            }
            ((TextView) page.findViewById(R.id.tv_onboarding_title)).setText(TITLES[position]);
            ((TextView) page.findViewById(R.id.tv_onboarding_body)).setText(BODIES[position]);
            container.addView(page);
            return page;
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
            container.removeView((View) object);
        }
    }
}
