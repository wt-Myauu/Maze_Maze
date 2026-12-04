package com.example.maze_maze;

/**
 * [앱 상태 - 1차 임시]
 * 아직 Firebase 로그인을 붙이지 않았으므로, '로그인했는지'를 이 변수 하나로 흉내 냅니다.
 *
 * - 로그인 / 회원가입 버튼을 누르면 loggedIn = true
 * - 로그아웃 / 회원 탈퇴를 하면 loggedIn = false
 * - 앱을 완전히 껐다 켜면 다시 false (저장하지 않음)
 *
 * 2차(백엔드)에서 바꿀 곳:
 *   loggedIn  →  FirebaseAuth.getInstance().getCurrentUser() != null
 *   nickname  →  Firestore users 문서의 nickname
 */
public class AppState {

    /** 로그인 상태 (true = 로그인함) */
    public static boolean loggedIn = false;

    /** 마이 · 설정 화면에 보여 줄 닉네임과 이메일 (예시 값) */
    public static String nickname = "오사카먹방러";
    public static String email = "example@email.com";
}
