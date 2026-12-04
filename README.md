# Maze_Maze (마제마제 · まぜまぜ)

일본 현지 식품과 한국 식품을 섞어 먹는 조합을 사용자끼리 공유하는 안드로이드 앱입니다.

## 문서

- [데이터베이스 설계](docs/database.md): Firebase(온라인)와 SQLite(로컬)로 나눈 데이터 구조, 필드, 보안 규칙, 데이터 흐름

## 실행 전 준비

1. Firebase 콘솔에서 Android 앱(패키지 `com.example.maze_maze`)을 추가하고 `google-services.json`을 `app/` 폴더에 넣습니다.
2. Authentication에서 **이메일/비밀번호** 로그인을 사용 설정합니다.
3. Firestore Database를 만들고, 규칙 탭에 [`firestore.rules`](firestore.rules) 내용을 붙여 넣습니다.
