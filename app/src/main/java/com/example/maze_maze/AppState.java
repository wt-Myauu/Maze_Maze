package com.example.maze_maze;

import android.content.Context;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;

/**
 * [로그인 상태] Firebase Authentication 이 기억하는 '지금 로그인한 사용자'를 여러 화면에서 쉽게 꺼내 쓰는 도우미
 *
 * - 로그인 여부   : FirebaseAuth.getCurrentUser() 가 null 이 아니면 로그인한 상태
 *                  (앱을 껐다 켜도 Firebase 가 로그인을 기억해 줌)
 * - 닉네임       : 가입할 때 FirebaseUser 의 displayName 과 Firestore users/{uid} 문서에 같이 저장
 * - 이메일       : FirebaseUser.getEmail()
 */
public final class AppState {

    private AppState() {
    }

    public static FirebaseAuth auth() {
        return FirebaseAuth.getInstance();
    }

    /** 지금 로그인한 사용자 (로그인 안 했으면 null) */
    public static FirebaseUser user() {
        return auth().getCurrentUser();
    }

    public static boolean isLoggedIn() {
        return user() != null;
    }

    public static String nickname() {
        FirebaseUser user = user();
        if (user == null) {
            return "";
        }
        if (user.getDisplayName() != null && !user.getDisplayName().isEmpty()) {
            return user.getDisplayName();
        }
        // 닉네임 저장 전이면 이메일 앞부분으로 대신 표시
        String email = user.getEmail() == null ? "" : user.getEmail();
        return email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
    }

    /** 프로필 사진 주소 (Firebase Authentication 프로필에 저장, 없으면 "") */
    public static String photoUrl() {
        FirebaseUser user = user();
        return user == null || user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString();
    }

    public static String email() {
        FirebaseUser user = user();
        return user == null || user.getEmail() == null ? "" : user.getEmail();
    }

    /** 로그아웃: 이 휴대폰에 남은 저장한 조합 사본도 지움 (원본은 Firestore 에 그대로 있음) */
    public static void logout(Context context) {
        FirebaseUser user = user();
        if (user != null) {
            LocalDb.get(context).clearSavedCombos(user.getUid());
        }
        auth().signOut();
    }

    /**
     * 저장한 조합 사본을 조합 원본(combos)의 최신 내용으로 고쳐 둠 → 마이 > 저장한 조합
     * - 저장할 때 적어 둔 이름 · 구매처 문구 · 별점이 그 뒤에 바뀌었을 수 있음
     * - 바뀐 조합만 SQLite 사본과 Firestore saved 원본을 함께 고치고(저장한 시각은 그대로) onChanged 실행
     */
    public static void refreshSavedCombos(Context context, List<SavedCombo> saved, Runnable onChanged) {
        if (!isLoggedIn()) {
            return;
        }
        String uid = user().getUid();
        Context app = context.getApplicationContext();
        for (SavedCombo old : saved) {
            if (old.isDemo()) {
                continue;
            }
            Db.combo(old.comboId).get().addOnSuccessListener(doc -> {
                if (!doc.exists() || !isLoggedIn() || !uid.equals(user().getUid())) {
                    return;
                }
                SavedCombo fresh = Db.cardOf(doc);
                fresh.savedAt = old.savedAt;
                boolean same = java.util.Objects.equals(fresh.title, old.title)
                        && java.util.Objects.equals(fresh.info, old.info)
                        && java.util.Objects.equals(fresh.tags, old.tags)
                        && java.util.Objects.equals(fresh.photoUrl, old.photoUrl)
                        && fresh.ratingAvg == old.ratingAvg && fresh.ratingCount == old.ratingCount;
                if (same) {
                    return;
                }
                LocalDb.get(app).saveCombo(uid, fresh);
                Db.putSaved(uid, fresh);
                onChanged.run();
            });
        }
    }

    /**
     * 저장한 조합 동기화: Firestore users/{uid}/saved (원본) → SQLite saved_combos (사본)
     * 로그인했을 때와 앱을 켰을 때 실행. 인터넷이 안 돼서 실패하면 기존 사본을 그대로 둠.
     */
    public static void syncSavedCombos(Context context, Runnable onDone) {
        FirebaseUser user = user();
        if (user == null) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        String uid = user.getUid();
        Context appContext = context.getApplicationContext();
        Db.fetchSaved(uid).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                LocalDb.get(appContext).replaceSavedCombos(uid, task.getResult());
            }
            if (onDone != null) {
                onDone.run();
            }
        });
    }

    /**
     * Firebase 가 돌려준 오류를 사용자에게 보여 줄 한국어 문장으로 바꿈
     * (자식 클래스를 먼저 검사해야 함: WeakPassword 는 InvalidCredentials 의, RecentLoginRequired 는 InvalidUser 의 한 종류)
     */
    public static String errorMessage(Exception e) {
        if (e instanceof FirebaseAuthWeakPasswordException) {
            return "비밀번호가 너무 쉬워요. 영문, 숫자를 포함해 8자 이상으로 해 주세요";
        }
        if (e instanceof FirebaseAuthUserCollisionException) {
            return "이미 가입된 이메일이에요";
        }
        if (e instanceof FirebaseAuthRecentLoginRequiredException) {
            return "보안을 위해 다시 로그인한 뒤 시도해 주세요";
        }
        if (e instanceof FirebaseAuthInvalidUserException) {
            return "가입되지 않았거나 사용할 수 없는 계정이에요";
        }
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return "이메일 또는 비밀번호가 맞지 않아요";
        }
        if (e instanceof FirebaseNetworkException) {
            return "인터넷 연결을 확인해 주세요";
        }
        if (e instanceof FirebaseTooManyRequestsException) {
            return "시도가 너무 많아요. 잠시 후 다시 해 주세요";
        }
        return "문제가 생겼어요. 잠시 후 다시 시도해 주세요";
    }
}
