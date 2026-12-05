package com.example.maze_maze;

import android.content.Intent;
import android.os.Bundle;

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
        if (tabId == R.id.tab_home) {
            showFragment(new HomeFragment());
        } else if (tabId == R.id.tab_search) {
            showFragment(new SearchFragment());
        } else if (tabId == R.id.tab_my) {
            showFragment(MyFragment.newInstance(pendingMyTab));
            pendingMyTab = MyFragment.TAB_UPLOADED;
        }
        return true;
    }

    /** 가운데 칸(container)의 프래그먼트를 바꿔 끼움. 쌓여 있던 '뒤로 가기 기록'은 지움 */
    private void showFragment(Fragment fragment) {
        FragmentManager fm = getSupportFragmentManager();
        fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        fm.beginTransaction()
                .replace(R.id.container, fragment)
                .commit();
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
