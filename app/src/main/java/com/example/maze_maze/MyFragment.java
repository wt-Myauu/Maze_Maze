package com.example.maze_maze;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.io.IOException;

/**
 * [마이 탭] fragment_my.xml  (와이어프레임: 마이페이지 흐름 ①, ⑦, ⑧, ⑭)
 *
 * - 로그인 전(⑭): 로그인 · 이메일로 가입하기
 * - 로그인 후(①): 상단 탭 3칸(올린 조합 / 저장한 조합 / 내 평가)을 ViewPager 로 좌우로 넘김 (수업 5장)
 * - ⋮ → 옵션 메뉴(⑦): 설정 → 설정 화면,  로그아웃 → 확인 대화상자(⑧) → 홈 탭
 */
public class MyFragment extends Fragment {

    public static final int TAB_UPLOADED = 0;
    public static final int TAB_SAVED = 1;
    public static final int TAB_REVIEWS = 2;
    private static final String ARG_TAB = "tab";

    private View root;
    private ViewPager pager;
    private TextView[] tabs;

    /** 처음 보여 줄 칸을 정해서 만들기 */
    public static MyFragment newInstance(int startTab) {
        MyFragment fragment = new MyFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_TAB, startTab);
        fragment.setArguments(args);
        return fragment;
    }

    // ----- 프로필 사진 바꾸기: 갤러리 / 카메라 → 줄여서 Storage 에 올림 -----
    private Uri cameraUri;
    private boolean uploadingPhoto;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickGallery =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    uploadProfilePhoto(uri);
                }
            });

    /** 휴대폰 갤러리 앱에서 사진 고르기 (먼저 이것으로 열고, 갤러리 앱이 없으면 사진 선택기) → Photos.openGallery */
    private final ActivityResultLauncher<String> pickGalleryFallback =
            registerForActivityResult(new Photos.PickFromGallery(), uri -> {
                if (uri != null) {
                    uploadProfilePhoto(uri);
                }
            });

    private final ActivityResultLauncher<Uri> takePicture =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), saved -> {
                if (saved && cameraUri != null) {
                    uploadProfilePhoto(cameraUri);
                }
            });

    public MyFragment() {
        super(R.layout.fragment_my);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        root = view;

        // ----- 로그인 전 -----
        view.findViewById(R.id.btn_my_login).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));
        view.findViewById(R.id.btn_my_signup).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SignupActivity.class)));

        // ----- 프로필 사진 누르기 → 카메라 / 갤러리 -----
        view.findViewById(R.id.btn_my_photo).setOnClickListener(v -> {
            if (uploadingPhoto) {
                return;
            }
            Ui.showPhotoAdd(requireContext(), () -> {
                try {
                    cameraUri = Photos.newCameraUri(requireContext());
                    takePicture.launch(cameraUri);
                } catch (IOException | android.content.ActivityNotFoundException e) {
                    Ui.toast(requireContext(), "카메라를 열 수 없어요");
                }
            }, () -> Photos.openGallery(requireContext(), pickGallery, pickGalleryFallback));
        });

        // ----- ⋮ 옵션 메뉴 (설정 / 로그아웃) -----
        view.findViewById(R.id.btn_my_more).setOnClickListener(this::showOptionMenu);

        // ----- 상단 탭 + ViewPager -----
        pager = view.findViewById(R.id.pager_my);
        pager.setAdapter(new FragmentPagerAdapter(getChildFragmentManager(),
                FragmentPagerAdapter.BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {
            @NonNull
            @Override
            public Fragment getItem(int position) {
                if (position == TAB_SAVED) {
                    return new MySavedFragment();
                } else if (position == TAB_REVIEWS) {
                    return new MyReviewsFragment();
                }
                return new MyUploadedFragment();
            }

            @Override
            public int getCount() {
                return 3;
            }
        });

        tabs = new TextView[]{
                view.findViewById(R.id.tab_my_uploaded),
                view.findViewById(R.id.tab_my_saved),
                view.findViewById(R.id.tab_my_reviews)
        };
        for (int i = 0; i < tabs.length; i++) {
            final int position = i;
            tabs[i].setOnClickListener(v -> pager.setCurrentItem(position));
        }
        // 손가락으로 밀어서 칸이 바뀌면 → 탭 밑줄도 따라 바뀜
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                updateTabs(position);
            }
        });

        int startTab = getArguments() != null ? getArguments().getInt(ARG_TAB, TAB_UPLOADED) : TAB_UPLOADED;
        pager.setCurrentItem(startTab, false);
        updateTabs(startTab);
    }

    @Override
    public void onResume() {
        super.onResume();
        // 로그인 화면에서 돌아왔을 때 로그인 전 / 후 모습을 다시 맞춤
        boolean loggedIn = AppState.isLoggedIn();
        root.findViewById(R.id.layout_my_logged_out).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.layout_my_logged_in).setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.btn_my_more).setVisibility(loggedIn ? View.VISIBLE : View.GONE);   // ⋮ 은 로그인 후에만
        if (loggedIn) {
            ((TextView) root.findViewById(R.id.tv_my_nickname)).setText(AppState.nickname());
            ((TextView) root.findViewById(R.id.tv_my_email)).setText(AppState.email());
            showCounts();
            String nickname = AppState.nickname();
            ((TextView) root.findViewById(R.id.tv_my_initial)).setText(nickname.isEmpty() ? "?" : nickname.substring(0, 1));
            showProfilePhoto();
        }
    }

    /** 프로필 사진이 있으면 동그란 사진, 없으면 첫 글자 동그라미 */
    private void showProfilePhoto() {
        Ui.loadProfilePhoto(root.findViewById(R.id.iv_my_photo), root.findViewById(R.id.tv_my_initial), AppState.photoUrl());
    }

    /**
     * 프로필 사진 바꾸기
     * 1. 사진을 긴 변 512px JPEG 로 줄임
     * 2. Storage profiles/{uid}/{시각}.jpg 에 올림 (매번 새 이름 → 예전 사진이 캐시에 남아 보이지 않음)
     * 3. Firebase Authentication 프로필(photoUri) + users/{uid} + 내가 남긴 평가들의 photoUrl 을 새 주소로
     * 4. 예전 사진 파일은 지움
     */
    private void uploadProfilePhoto(Uri uri) {
        FirebaseUser user = AppState.user();
        if (user == null || !isAdded()) {
            return;
        }
        byte[] bytes;
        try {
            bytes = Photos.toJpeg(requireContext(), uri, 512);
        } catch (Exception e) {
            // 읽을 수 없는 사진 형식 · 권한 문제 등: 앱이 꺼지지 않게 막고 Logcat 'MazeProfile' 에 까닭을 남김
            android.util.Log.e("MazeProfile", "사진 읽기 실패: " + uri, e);
            Ui.toast(requireContext(), "사진을 불러오지 못했어요");
            return;
        }
        uploadingPhoto = true;
        Ui.toast(requireContext(), "프로필 사진을 올리는 중이에요…");
        String uid = user.getUid();
        String oldUrl = AppState.photoUrl();
        android.content.Context app = requireContext().getApplicationContext();
        Photos.upload("profiles/" + uid + "/" + System.currentTimeMillis() + ".jpg", bytes)
                .continueWithTask(task -> {
                    String url = task.getResult();
                    return user.updateProfile(new UserProfileChangeRequest.Builder()
                                    .setPhotoUri(Uri.parse(url)).build())
                            .continueWithTask(t -> {
                                if (!t.isSuccessful()) {
                                    throw t.getException();
                                }
                                return Db.updateProfilePhoto(uid, url);
                            });
                })
                .addOnCompleteListener(task -> {
                    uploadingPhoto = false;
                    if (!task.isSuccessful()) {
                        android.util.Log.e("MazeProfile", "프로필 사진 올리기 실패", task.getException());
                        Ui.toast(app, "프로필 사진을 바꾸지 못했어요. 잠시 후 다시 시도해 주세요");
                        return;
                    }
                    Ui.toast(app, "프로필 사진을 바꿨어요");
                    Photos.deleteByUrl(oldUrl);   // 예전 사진 파일 정리 (실패해도 괜찮음)
                    if (isAdded() && getView() != null) {
                        showProfilePhoto();
                    }
                });
    }

    /** 프로필 아래 숫자: 올린 조합(Firestore) · 저장한 조합(SQLite 사본) · 내 평가(Firestore myRatings) */
    private void showCounts() {
        String uid = AppState.user().getUid();
        TextView uploaded = root.findViewById(R.id.tv_count_uploaded);
        TextView saved = root.findViewById(R.id.tv_count_saved);
        TextView reviews = root.findViewById(R.id.tv_count_reviews);

        saved.setText(String.valueOf(LocalDb.get(requireContext()).getSavedCombos(uid).size()));
        reviews.setText("-");
        Db.myRatings(uid).addOnSuccessListener(snapshot -> {
            if (isAdded() && getView() != null) {
                reviews.setText(String.valueOf(snapshot.size()));
            }
        });
        uploaded.setText("-");  // 불러오는 동안
        Db.myCombos(uid).addOnSuccessListener(snapshot -> {
            if (isAdded() && getView() != null) {
                uploaded.setText(String.valueOf(snapshot.size()));
            }
        });
    }

    /** 선택된 탭만 분홍 굵은 글씨 + 밑줄 */
    private void updateTabs(int selected) {
        for (int i = 0; i < tabs.length; i++) {
            boolean on = i == selected;
            tabs[i].setBackgroundResource(on ? R.drawable.bg_tab_selected : 0);
            tabs[i].setTextColor(ContextCompat.getColor(requireContext(), on ? R.color.primary : R.color.text_sub));
            tabs[i].setTypeface(Typeface.create(tabs[i].getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL));
        }
    }

    /** ⋮ 옵션 메뉴 (menu_my_option.xml) */
    private void showOptionMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenuInflater().inflate(R.menu.menu_my_option, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.menu_settings) {
                startActivity(new Intent(requireContext(), SettingsActivity.class));
                return true;
            }
            if (item.getItemId() == R.id.menu_logout) {
                Ui.showConfirm(requireContext(), getString(R.string.j_logout_title),
                        getString(R.string.j_logout_message), getString(R.string.j_logout), () -> {
                            AppState.logout(requireContext());
                            Ui.toast(requireContext(), "로그아웃했어요");
                            ((MainActivity) requireActivity()).selectTab(R.id.tab_home);
                        });
                return true;
            }
            return false;
        });
        popup.show();
    }
}
