package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * [첫 화면] 하단 탭(홈 · 검색 · 등록 · 마이)이 있는 화면 (activity_main.xml)
 *
 * - 가운데 칸(container)에 탭에 맞는 프래그먼트를 바꿔 끼웁니다. (수업 5장 프래그먼트)
 *     홈 → HomeFragment,  검색 → SearchFragment,  마이 → MyFragment
 * - '등록' 탭은 프래그먼트가 아니라 조합 등록 화면(ComboRegisterActivity)을 새로 엽니다.
 * - 화면을 옆으로 쓸어 넘겨도 옆 탭으로 이동 (홈 ↔ 검색 ↔ 마이, 등록은 건너뜀)
 *   탭을 바꿀 때는 하단 탭을 눌러도 쓸어 넘겨도 옆으로 미는 애니메이션 (res/anim/tab_*.xml)
 *
 * ※ 코드에 나오는  v -> { ... }  는 '람다식'입니다.
 *   수업에서 쓴  new View.OnClickListener() { public void onClick(View v) { ... } }  를 짧게 쓴 것과 같습니다.
 */
public class MainActivity extends AppCompatActivity {

    /** 다른 화면에서 MainActivity 로 돌아오며 '홈 탭을 보여 줘'라고 부탁할 때 쓰는 이름표 */
    public static final String EXTRA_GO_HOME = "go_home";
    /** 다른 화면(조합 상세 등)에서 태그를 눌렀을 때: 이 태그로 검색 결과 열기 */
    public static final String EXTRA_SEARCH_TAG = "search_tag";

    private BottomNavigationView bottomNav;

    /** 마이 탭을 열 때 처음 보여 줄 칸 (0: 올린 조합, 1: 저장한 조합, 2: 내 평가) */
    private int pendingMyTab = MyFragment.TAB_UPLOADED;

    /** 쓸어 넘기기로 오가는 탭 순서 (등록은 화면이 따로라 빠짐) */
    private static final int[] SWIPE_TABS = {R.id.tab_home, R.id.tab_search, R.id.tab_my};
    /** 지금 보이는 탭 (애니메이션 방향을 정할 때 씀) */
    private int shownTab = 0;

    /** 쓸어 넘기기 감지: 손가락을 댄 곳 · 시각 */
    private float downX, downY;
    private long downTime;
    /** 손가락을 댄 곳에 옆으로 스크롤되는 것(태그 줄, 마이의 칸 넘기기 등)이 있으면 그쪽에 양보 */
    private boolean downOnScroller;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        // 아래쪽 여백은 주지 않음: 하단 탭(BottomNavigationView)이 스스로 내비게이션 바만큼 올라감
        Ui.fitSystemBars(this, false);

        bottomNav = findViewById(R.id.bottom_navigation);

        // 탭을 누르면 → 그 탭의 화면으로 바꾸기
        bottomNav.setOnItemSelectedListener(item -> openTab(item.getItemId()));
        // 이미 선택된 탭을 한 번 더 누르면 → 그 탭의 첫 화면으로 (예: 검색 결과 → 검색)
        bottomNav.setOnItemReselectedListener(item -> openTab(item.getItemId()));

        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.tab_home);
            // 앱을 처음 켰으면 앱 소개(4장)를 홈 위에 띄움
            OnboardingActivity.showIfFirstRun(this);
            // 로그인된 채로 앱을 켰으면: 다른 휴대폰에서 저장 · 취소한 것까지 Firestore 원본에서 받아 SQLite 사본을 맞춤
            // → 다 받으면 지금 탭을 다시 그려서 새 목록을 보여 줌
            if (AppState.isLoggedIn()) {
                AppState.syncSavedCombos(this, () -> {
                    if (!isFinishing() && !isDestroyed()) {
                        openTab(bottomNav.getSelectedItemId());
                    }
                });
            }
        }
    }

    /**
     * 탭 id 에 맞는 화면 열기
     * @return true 면 그 탭이 선택된 모양이 됨, false 면 탭 선택은 그대로 (등록 탭)
     */
    private boolean openTab(int tabId) {
        if (tabId == R.id.tab_register) {
            startActivity(new Intent(this, ComboRegisterActivity.class));
            return false;
        }
        // 새 탭이 오른쪽에 있으면 오른쪽에서, 왼쪽에 있으면 왼쪽에서 밀려 들어옴 (같은 탭이면 애니메이션 없음)
        int index = indexOfTab(tabId);
        int direction = Integer.compare(index, shownTab);
        shownTab = index;
        if (tabId == R.id.tab_home) {
            showFragment(new HomeFragment(), direction);
        } else if (tabId == R.id.tab_search) {
            showFragment(new SearchFragment(), direction);
        } else if (tabId == R.id.tab_my) {
            showFragment(MyFragment.newInstance(pendingMyTab), direction);
            pendingMyTab = MyFragment.TAB_UPLOADED;
        }
        return true;
    }

    private static int indexOfTab(int tabId) {
        for (int i = 0; i < SWIPE_TABS.length; i++) {
            if (SWIPE_TABS[i] == tabId) {
                return i;
            }
        }
        return 0;
    }

    /**
     * 가운데 칸(container)의 프래그먼트를 바꿔 끼움. 쌓여 있던 '뒤로 가기 기록'은 지움
     * @param direction 1: 오른쪽 탭으로 (새 화면이 오른쪽에서), -1: 왼쪽 탭으로, 0: 애니메이션 없음
     */
    private void showFragment(Fragment fragment, int direction) {
        FragmentManager fm = getSupportFragmentManager();
        fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        androidx.fragment.app.FragmentTransaction tx = fm.beginTransaction().setReorderingAllowed(true);
        if (direction > 0) {
            tx.setCustomAnimations(R.anim.tab_in_right, R.anim.tab_out_left);
        } else if (direction < 0) {
            tx.setCustomAnimations(R.anim.tab_in_left, R.anim.tab_out_right);
        }
        tx.replace(R.id.container, fragment).commit();
    }

    // ===================== 옆으로 쓸어 넘겨서 탭 바꾸기 =====================

    /**
     * 모든 터치가 화면 속 뷰로 가기 전에 먼저 지나가는 곳.
     * 터치는 그대로 아래로 보내고(super), 손을 뗄 때 '빠르게 옆으로 쓸었는지'만 봐서 옆 탭으로 넘김.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getRawX();
            downY = event.getRawY();
            downTime = event.getEventTime();
            downOnScroller = false;
        } else if (action == MotionEvent.ACTION_UP) {
            float dx = event.getRawX() - downX;
            float dy = event.getRawY() - downY;
            long dt = event.getEventTime() - downTime;
            float minDistance = 80 * getResources().getDisplayMetrics().density;
            boolean horizontalSwipe = Math.abs(dx) > minDistance && Math.abs(dx) > Math.abs(dy) * 2 && dt < 450;
            if (horizontalSwipe) {
                int dir = dx < 0 ? 1 : -1;   // 왼쪽으로 쓸면 오른쪽 탭
                // 손가락을 댄 곳이 그 방향으로 더 스크롤될 수 있으면 (태그 줄, 마이의 칸 등) 탭은 그대로
                View container = findViewById(R.id.container);
                downOnScroller = canScrollAt(container, downX, downY, dir);
                int next = shownTab + dir;
                if (!downOnScroller && insideView(container, downX, downY) && next >= 0 && next < SWIPE_TABS.length) {
                    // 손을 뗀 것을 '취소'로 바꿔 보냄 → 쓸다가 지나간 카드 · 버튼이 눌리지 않게
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    bottomNav.setSelectedItemId(SWIPE_TABS[next]);
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(event);
    }

    /** (x, y) 아래에 있는 뷰 중 direction 쪽으로 옆 스크롤이 더 되는 것이 있는지 */
    private static boolean canScrollAt(View view, float x, float y, int direction) {
        if (view == null || !view.isShown() || !insideView(view, x, y)) {
            return false;
        }
        if (view.canScrollHorizontally(direction)) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                if (canScrollAt(group.getChildAt(i), x, y, direction)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean insideView(View view, float x, float y) {
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return x >= loc[0] && x < loc[0] + view.getWidth() && y >= loc[1] && y < loc[1] + view.getHeight();
    }

    // ===================== 프래그먼트에서 부르는 메소드 =====================

    /** 다른 탭으로 이동 (예: 홈의 검색창 → 검색 탭) */
    public void selectTab(int tabId) {
        bottomNav.setSelectedItemId(tabId);
    }

    /** 마이 탭의 특정 칸으로 이동 (예: 홈의 '전체보기' → 마이 > 저장한 조합) */
    public void openMyTab(int myTab) {
        pendingMyTab = myTab;
        if (bottomNav.getSelectedItemId() == R.id.tab_my) {
            openTab(R.id.tab_my);
        } else {
            bottomNav.setSelectedItemId(R.id.tab_my);
        }
    }

    /**
     * 검색 결과 화면 열기.
     * addToBackStack 으로 기록을 남겨 두어서, 뒤로 가기를 누르면 검색 화면으로 돌아옵니다.
     */
    public void openSearchResult(String keyword) {
        openSearchResult(keyword, new java.util.ArrayList<>());
    }

    /** 검색어 + 고른 맛 · 상황 태그로 검색 결과 열기 */
    public void openSearchResult(String keyword, java.util.ArrayList<String> tags) {
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                // 결과 화면은 오른쪽에서 들어오고, 뒤로 가면 오른쪽으로 빠짐
                .setCustomAnimations(R.anim.tab_in_right, R.anim.tab_out_left, R.anim.tab_in_left, R.anim.tab_out_right)
                .replace(R.id.container, SearchResultFragment.newInstance(keyword, tags))
                .addToBackStack(null)
                .commit();
    }

    /** 회원가입 완료 · 탈퇴 후 다른 화면에서 이 화면으로 돌아올 때 (EXTRA_GO_HOME → 홈 탭) */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(EXTRA_GO_HOME, false)) {
            bottomNav.setSelectedItemId(R.id.tab_home);
        }
        String tag = intent.getStringExtra(EXTRA_SEARCH_TAG);
        if (tag != null) {
            searchByTag(tag);
        }
    }

    /** 태그 하나로 검색 결과 열기 (검색 탭을 고른 뒤 그 위에 결과 화면) */
    public void searchByTag(String tag) {
        bottomNav.setSelectedItemId(R.id.tab_search);
        java.util.ArrayList<String> tags = new java.util.ArrayList<>();
        tags.add(tag);
        openSearchResult("", tags);
    }

    /** 다른 화면에서 'MainActivity 로 돌아가서 홈 탭 보여 주기' 를 할 때 쓰는 Intent */
    public static Intent goHomeIntent(android.content.Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_GO_HOME, true);
        return intent;
    }
}
