# 마제마제 데이터베이스 설계

마제마제는 데이터를 두 곳에 나눠 저장합니다.

| 저장소 | 위치 | 저장하는 데이터 | 나눈 기준 |
|---|---|---|---|
| **Firebase** (온라인) | Google 서버 | 회원, **저장한 조합(원본)**, 조합 게시글, 평가, 제품, 발견 매장 제보, 단종·품절 신고, 사진 | 다른 사용자도 봐야 하거나, 앱을 지워도 계정에 남아야 하는 데이터 |
| **SQLite** (로컬) | 휴대폰 안 `maze_local.db` | **저장한 조합(사본)**, 최근 검색어 | 인터넷 없이 바로 열어야 하거나, 이 휴대폰에서만 쓰는 데이터 |

- **Firebase**를 쓰는 이유: 별도 서버 없이 로그인, 데이터, 사진 저장을 모두 처리할 수 있어서 혼자 개발하기에 알맞습니다.
- **저장한 조합은 두 곳에 둡니다.**
  - 원본은 Firestore `users/{uid}/saved`에 있습니다. 앱을 지우거나 휴대폰을 바꿔도 같은 계정으로 로그인하면 그대로 남아 있습니다.
  - SQLite `saved_combos`는 그 사본입니다. 해외 여행지처럼 인터넷이 잘 안 되는 곳에서도 저장한 조합 목록을 바로 열 수 있게 하려고 둡니다.
- **최근 검색어는 SQLite에만 둡니다.** 다른 사람이 볼 필요도, 계정에 남길 필요도 없는 데이터입니다.

---

## 1. 전체 구조

```mermaid
flowchart LR
    App["마제마제 앱"]

    subgraph Online["Firebase (온라인)"]
        Auth["Authentication<br/>이메일 로그인"]
        Store["Cloud Firestore<br/>게시글 · 평가 · 제품"]
        SavedOrigin["users/uid/saved<br/>저장한 조합 원본"]
        Storage["Storage<br/>사진 파일"]
    end

    subgraph Local["SQLite (휴대폰)"]
        Saved["saved_combos<br/>저장한 조합 사본"]
        Recent["recent_searches<br/>최근 검색어"]
    end

    App --> Auth
    App --> Store
    App --> Storage
    App --> SavedOrigin
    App --> Saved
    App --> Recent
    SavedOrigin ==>|로그인 · 앱 시작 때 내려받기| Saved
```

- 두 저장소는 **id로 연결**됩니다.
  - `saved_combos.uid`는 Firebase Authentication의 사용자 id입니다.
  - `saved_combos.combo_id`는 Firestore `combos` 문서의 id입니다.
- 저장한 조합의 원본(Firestore)과 사본(SQLite)은 굵은 화살표 방향으로 맞춥니다. 자세한 방법은 [4. 주요 데이터 흐름](#4-주요-데이터-흐름)에 있습니다.

---

## 2. Firebase (온라인)

### 2-1. Authentication

| 항목 | 내용 |
|---|---|
| 로그인 방법 | 이메일 / 비밀번호 (소셜 로그인은 사용하지 않음) |
| 사용자 구분 키 | `uid`: Firebase가 만들어 주는 고유 id. Firestore `users` 문서 id로 그대로 사용 |
| 닉네임 | 계정의 `displayName`과 Firestore `users/{uid}.nickname`에 함께 저장. 설정에서 바꾸면 내가 올린 조합의 `authorNickname`과 내가 남긴 평가의 `nickname`(복사본)도 함께 고침 (`Db.updateNickname`) |
| 프로필 사진 | 마이 탭 동그라미를 눌러 카메라 / 갤러리로 바꿈. 긴 변 512px로 줄여 Storage `profiles/{uid}/{시각}.jpg`에 올리고, 계정의 `photoUri` · `users/{uid}.photoUrl` · 내가 남긴 평가들의 `photoUrl`을 새 주소로 바꾼 뒤 예전 파일은 지움 |
| 비밀번호 재설정 | `sendPasswordResetEmail`로 재설정 메일 발송 |

### 2-2. Firestore 컬렉션 구조

```text
users/{uid}                        회원 정보
  ├ saved/{comboId}                저장한 조합 원본 (SQLite saved_combos 가 사본)
  └ myRatings/{comboId}            내 평가 사본 (마이 > 내 평가 목록용)
combos/{comboId}                   조합 게시글
  └ ratings/{uid}                  평가 (한 사람이 한 조합에 하나)
products/{productId}               제품 (다른 사용자가 올린 제품을 다시 고를 수 있음)
  ├ foundStores/{자동 id}           발견 매장 제보
  └ reports/{uid}                  단종 · 품절 신고 (한 사람이 한 제품에 하나)
```

### 2-3. 관계도

```mermaid
erDiagram
    users ||--o{ combos : "작성"
    users ||--o{ saved : "저장"
    users ||--o{ myRatings : "내 평가 사본"
    combos ||--o{ saved : "저장됨"
    combos ||--o{ ratings : "평가 받음"
    users ||--o{ ratings : "평가"
    combos }o--o{ products : "재료로 사용"
    products ||--o{ foundStores : "발견 제보"
    products ||--o{ reports : "단종·품절 신고"
    users ||--o{ foundStores : "제보"
    users ||--o{ reports : "신고"

    users {
        string uid PK "Auth uid = 문서 id"
        string nickname "2~10자"
        string email
        string language "ko / ja"
        timestamp createdAt
    }
    saved {
        string comboId PK "문서 id = 조합 id"
        string title "목록용 복사본"
        string info
        string tags
        string photoUrl
        number ratingAvg
        number ratingCount
        number savedAt "밀리초"
    }
    myRatings {
        string comboId PK "문서 id = 조합 id"
        string comboTitle
        string comboPhotoUrl
        number score "1~5"
        string comment
        timestamp createdAt
    }
    combos {
        string comboId PK "자동 id"
        string authorUid FK
        string authorNickname
        string title
        string mainPhotoUrl "첫 번째 대표 사진"
        array photoUrls "대표 사진 최대 5장"
        array products "제품 목록"
        array steps "조리 순서"
        array tags "최대 3개"
        number ratingAvg
        number ratingCount
        number saveCount
        timestamp createdAt
    }
    ratings {
        string uid PK "평가한 사람 = 문서 id"
        number score "1~5"
        string comment
        string nickname
        timestamp createdAt
    }
    products {
        string productId PK "자동 id"
        string name "한국어 이름"
        string nameJp "일본어 이름"
        string photoUrl "Storage 주소"
        string storeType "판매처 종류"
        string createdBy FK
        number reportCount
        timestamp lastSeenAt
        timestamp createdAt
    }
    foundStores {
        string id PK "자동 id"
        string uid FK
        string storeType
        string branch "지점명"
        timestamp createdAt
    }
    reports {
        string uid PK "신고한 사람 = 문서 id"
        string type "discontinued / soldout"
        string memo "100자 이내"
        timestamp createdAt
    }
```

### 2-4. 컬렉션별 필드

#### `users/{uid}` 회원

| 필드 | 타입 | 설명 |
|---|---|---|
| `nickname` | string | 닉네임 (2~10자). 조합과 평가에 함께 표시 |
| `email` | string | 가입 이메일 |
| `language` | string | 설정 > 언어 (`ko` / `ja`) |
| `photoUrl` | string | 프로필 사진 주소 (없을 수 있음) |
| `createdAt` | timestamp | 가입 시각 (서버 시간) |

#### `users/{uid}/saved/{comboId}` 저장한 조합 (원본)

| 필드 | 타입 | 설명 |
|---|---|---|
| `comboId` | string | 저장한 조합의 id → `combos` (문서 id와 같음) |
| `title` | string | 조합 이름 |
| `info` | string | "재료 3개 · 편의점에서 모두 구매" (`Db.buyInfo`: 지점명 대신 매장 종류, '기타'는 "외 N곳"으로 셈) |
| `tags` | string | 맛·상황 태그, 쉼표로 구분 |
| `photoUrl` | string | 대표 사진 주소 |
| `ratingAvg` | number | 저장할 때의 평균 별점 |
| `ratingCount` | number | 저장할 때의 평가 수 |
| `savedAt` | number | 저장한 시각 (밀리초, SQLite `saved_at`과 같은 값) |

- 카드를 그리는 데 필요한 글자를 같이 저장합니다. 다른 휴대폰에서 로그인해도 `combos`를 일일이 다시 읽지 않고 바로 SQLite 사본을 만들 수 있습니다.
- 문서 id가 조합 id라서 같은 조합을 두 번 저장할 수 없습니다.
- `users/{uid}` 문서를 지워도 하위 컬렉션 `saved`는 자동으로 지워지지 않습니다. 그래서 회원 탈퇴 때 하나씩 지웁니다.
- **회원 탈퇴 (`Db.deleteAllMyData`):** 계정을 지우기 전에 ① 내가 남긴 평가 원본 · 사본을 지우고 그 조합들의 평균 별점을 다시 계산, ② 내가 올린 조합과 사진(대표 사진 · 조리 순서 사진) 삭제, ③ 저장한 조합 원본 삭제, ④ `users/{uid}` 삭제, ⑤ 프로필 사진 삭제 후 계정을 지웁니다. 제품 정보와 매장 제보는 다른 사용자와 함께 쓰는 정보라 남깁니다.
- Firebase는 로그인한 지 오래된 계정의 삭제를 거절하므로, 로그인한 지 5분이 지났으면 아무것도 지우기 전에 다시 로그인하도록 안내합니다(데이터만 지워지고 계정이 남는 일을 막음).

#### `combos/{comboId}` 조합 게시글

| 필드 | 타입 | 설명 |
|---|---|---|
| `authorUid` | string | 작성자 uid → `users` |
| `authorNickname` | string | 작성자 닉네임 (목록에서 바로 보여 주려고 복사해 둠) |
| `title` | string | 조합 이름 |
| `mainPhotoUrl` | string | 첫 번째 대표 사진 (카드 · 저장 목록에 사용) |
| `photoUrls` | array\<string\> | 대표 사진 최대 5장 (상세 화면에서 넘겨 보기) |
| `products` | array | 필요한 제품 목록. 원소: `{ productId, name, nameJp, photoUrl, storeType, storeName, boughtAt }` (`storeName`은 화면에 보이는 매장 이름, 예: 세븐일레븐 난바역점) |
| `steps` | array | 조리 순서. 원소: `{ order, text, photoUrl }` (`photoUrl`은 없을 수 있음) |
| `tags` | array\<string\> | 맛·상황 태그, 최대 3개 (예: `매콤`, `한국맛 그리울 때`) |
| `ratingAvg` | number | 평균 별점 |
| `ratingCount` | number | 평가 수 |
| `saveCount` | number | 저장 수 (홈 인기순 정렬에 사용) |
| `createdAt` | timestamp | 등록 시각 (최신순 정렬) |
| `updatedAt` | timestamp | 마지막 수정 시각 |

- `products`, `steps`, `tags`는 조합을 열 때 항상 함께 필요한 정보입니다. 그래서 하위 컬렉션으로 나누지 않고 배열로 문서 안에 넣었습니다. 문서 하나만 읽으면 상세 화면을 그릴 수 있습니다.
- `ratingAvg`, `ratingCount`, `saveCount`는 평가와 저장을 할 때마다 갱신합니다. 목록 화면에서 평가 문서를 일일이 세지 않으려고 미리 계산해 둔 값입니다.

#### `combos/{comboId}/ratings/{uid}` 평가

| 필드 | 타입 | 설명 |
|---|---|---|
| `uid` | string | 평가한 사람 (문서 id와 같음) |
| `score` | number | 별점 1~5 |
| `comment` | string | 한 줄 평 (선택, 50자 이내) |
| `nickname` | string | 평가한 사람 닉네임 (복사본) |
| `photoUrl` | string | 평가한 사람 프로필 사진 (복사본). `users`는 로그인해야 읽을 수 있어서, 로그인 안 한 사람도 평가 목록에서 사진을 볼 수 있게 평가에 함께 적음. 사진을 바꾸면 내 평가들도 함께 고침 |
| `createdAt` | timestamp | 평가 시각 |

- 문서 id를 평가한 사람의 uid로 정했습니다. 같은 사람이 같은 조합에 다시 평가하면 새 문서가 생기지 않고 기존 평가가 고쳐집니다(계정당 하나).
- 내가 올린 조합에는 평가할 수 없습니다(앱에서 막음).
- 평가를 저장할 때는 **트랜잭션** 하나로 아래 세 가지를 함께 처리합니다. 중간에 실패하면 셋 다 저장되지 않습니다.
  1. `ratings/{uid}` 쓰기
  2. `combos/{comboId}`의 `ratingAvg`(소수 첫째 자리), `ratingCount` 다시 계산. 다시 평가한 경우 예전 점수를 빼고 새 점수를 넣음
  3. `users/{uid}/myRatings/{comboId}` 사본 쓰기

#### `users/{uid}/myRatings/{comboId}` 내 평가 (사본)

| 필드 | 타입 | 설명 |
|---|---|---|
| `comboId` | string | 평가한 조합 id |
| `comboTitle`, `comboPhotoUrl` | string | 목록에 보여 줄 조합 이름 · 사진 (평가할 때의 값) |
| `score`, `comment` | number, string | 내가 준 점수와 한 줄 평 |
| `createdAt` | timestamp | 평가 시각 |

마이 > 내 평가는 여러 조합에 흩어진 `ratings`를 모으는 대신 이 사본을 읽습니다. 컬렉션 그룹 쿼리를 쓰면 Firestore 색인을 따로 만들어야 해서 사본을 두었습니다.

#### `products/{productId}` 제품

| 필드 | 타입 | 설명 |
|---|---|---|
| `name` | string | 제품 이름 (한국어) |
| `nameJp` | string | 제품 이름 (일본어, 매장에서 찾을 때 사용) |
| `photoUrl` | string | 제품 사진 (Storage 주소) |
| `storeType` | string | 판매처 종류: 편의점 · 돈키호테 · 슈퍼 · 백화점 · 기타 |
| `storeName` | string | 처음 올린 사람이 산 매장 지점명 (선택) |
| `createdBy` | string | 처음 올린 사람 uid |
| `reportCount` | number | 단종·품절 신고 수. 3 이상이면 '품절 많음' 표시 |
| `lastSeenAt` | timestamp | 마지막으로 매장에서 발견된 시각 |
| `createdAt` | timestamp | 등록 시각 |

정해진 일본 식품 전체 목록은 구할 수 없어서, 사용자가 직접 제품을 올립니다. 대신 다른 사용자가 이미 올린 제품을 검색해서 다시 고를 수 있게 했습니다(제품 추가 화면).

- **새 제품 등록:** 사진을 Storage `products/{productId}.jpg`에 올린 뒤, `products/{productId}` 문서와 첫 발견 매장 `foundStores` 문서를 **WriteBatch** 하나로 함께 저장합니다(둘 다 되거나 둘 다 안 됨).
- **검색:** 이름이 검색어로 시작하는 제품을 찾습니다. `name >= 검색어` 이고 `name <= 검색어 + '\uf8ff'`인 범위로 조회하며, 최대 20개입니다.
- 조합에는 제품 문서를 따로 읽지 않아도 되도록 `combos.products` 배열에 `productId`와 이름 · 사진 · 매장을 복사해 둡니다.

#### `products/{productId}/foundStores/{자동 id}` 발견 매장 제보

| 필드 | 타입 | 설명 |
|---|---|---|
| `uid` | string | 제보한 사람 |
| `storeType` | string | 매장 종류 |
| `branch` | string | 지점명 (선택) |
| `createdAt` | timestamp | 제보 시각 |

제보가 들어오면 제품의 `reportCount`를 0으로, `lastSeenAt`을 지금 시각으로 바꿉니다. 그러면 품절·단종 표시가 사라집니다.

- **저장:** 제보는 개수 제한 없이 모두 남깁니다(문서가 작고, 남의 제보는 규칙상 지울 수 없음).
- **보여 주기:** 제품 정보 화면에서 최근 10일 제보를 최신순으로 최대 50개 읽고, 같은 매장(종류 · 지점명)은 한 줄로 묶어 최대 **5곳**만 보여 줍니다. 날짜는 그 매장의 가장 최근 제보이고, 2건 이상이면 '제보 N건'을 붙입니다.
- **지점명 통일:** 지점명은 자유 입력이라 같은 매장도 사람마다 다르게 적을 수 있습니다. 그래서 '여기서 봤어요' 창에 이 제품에 제보된 지점명을 칩으로 추천하고, 누르면 매장 종류와 지점명이 그대로 채워집니다. 목록에 없을 때만 직접 입력합니다.
  - 이 제품의 제보 최근 300개를 읽어 같은 매장 종류 + 지점명(띄어쓰기 무시)을 묶고, **제보가 많은 곳부터**(같으면 최근순) 보여 줍니다. 2건 이상이면 이름 뒤에 `(3)`처럼 제보 수를 붙입니다.
  - **고른 매장 종류의 지점만** 보여 줍니다(편의점을 고르면 편의점 지점만).
  - 지점명 칸에 **글자를 치면 그 글자가 들어간 지점만** 남깁니다(자동 완성처럼). 한 번에 최대 6개입니다.
  - 지점이 많을 때를 위해, 제보된 지점이 있으면 **지점명 칸을 누르면 같은 시트 안에서 '지점 고르기' 화면**으로 바뀝니다(`part_branch_picker`). 검색칸, 고른 매장 종류의 전체 지점 목록(제보 수 · 마지막 제보 날짜), 목록에 없을 때 '새 지점으로 입력'이 있고, ‹나 뒤로 가기로 앞 화면에 돌아갑니다. 시트를 겹쳐 띄우지 않아 뒤로 가기 동작이 헷갈리지 않습니다.
- **조합에 넣는 제품의 구매처:** 제품 추가 화면에서 새 제품이든 검색해서 고른 제품이든 '어디서 샀나요?'를 꼭 고릅니다. 같은 제품도 여러 매장에 퍼져 있으므로 매장을 하나로 미리 정하지 않습니다. 검색에서 고르면 그 제품이 팔렸던 매장들을 칩으로 보여 주고(제보 많은 순 최대 6곳), 산 곳을 누르거나 없으면 직접 고릅니다. 구매한 날(오늘 / 달력에서 최근 30일 안)도 고르며, `products[].boughtAt`(밀리초)에 저장되고 조합 등록 화면 제품 줄에 '12.05 구매'로 보입니다. 조합의 `products[].storeType` · `storeName`에는 **그 조합 작성자가 산 매장**이 들어갑니다. 조합 등록 화면에서 제품 줄을 누르면 구매처만 다시 고를 수 있습니다.
- **조합을 올리면 발견 매장에도 기록:** 새로 넣은 제품과 구매처를 바꾼 제품은 조합을 올린 뒤 그 매장으로 `foundStores` 제보를 남깁니다(`Db.reportFound`). 제보 시각은 구매한 날이고, 하루 안에 산 것일 때만 품절 신고 수를 0으로 되돌립니다(며칠 전 구매는 지금도 있는지 모르므로). 제품 추가 화면에서 새로 만든 제품은 만들 때 이미 기록되므로 다시 남기지 않고, 수정할 때 그대로 둔 제품도 남기지 않습니다.
- **남은 한계:** 칩을 쓰지 않고 직접 입력하면 이름이 갈릴 수 있고, 추천은 제품별 제보만 봅니다. 향후 지도 API의 매장 ID로 연결하면 "이 매장에서 파는 제품 전체 보기"로 확장할 수 있습니다.

#### `products/{productId}/reports/{uid}` 단종·품절 신고

| 필드 | 타입 | 설명 |
|---|---|---|
| `type` | string | `discontinued`(단종된 것 같아요) / `soldout`(품절 같아요) |
| `memo` | string | 덧붙일 설명 (선택, 100자 이내) |
| `storeType`, `branch` | string | 없었던 매장 (선택, 고르지 않으면 없음) |
| `createdAt` | timestamp | 신고 시각 |

문서 id가 신고한 사람의 uid라서 계정당 한 번만 신고할 수 있습니다.
- 신고할 때 **어느 매장에 없었는지** 고를 수 있습니다(선택). 이 제품에 지금까지 제보된 매장을 같은 매장끼리 묶어 제보 많은 순으로 스크롤 목록에 보여 주고, 고르면 `reports/{uid}`에 `storeType` · `branch`가 함께 저장됩니다.
- 이미 신고한 제품에서 '매장에 없어요'를 누르면 신고 창을 열지 않고 "이미 신고한 제품이에요" 토스트를 띄웁니다(`Db.hasReported`). 신고 트랜잭션 안에서도 한 번 더 확인합니다.
- 신고한 뒤에 누군가 '여기서 봤어요'를 제보하면(`lastSeenAt`이 신고 시각보다 뒤) 신고 수가 0으로 돌아가므로, 그때는 같은 계정도 다시 신고할 수 있습니다.

### 2-5. Storage (사진 파일)

| 경로 | 내용 |
|---|---|
| `combos/{comboId}/main.jpg` | 예시 조합 대표 사진 |
| `combos/{comboId}/main_{시각}_{번호}.jpg` | 앱에서 등록한 대표 사진 (최대 5장) |
| `combos/{comboId}/steps/{시각}_{순서}.jpg` | 조리 순서 사진 |
| `products/{productId}.jpg` | 제품 사진 |

- Firestore에는 사진 파일 대신 이 경로의 다운로드 주소(`...Url`)만 저장합니다. 앱은 Glide 라이브러리로 그 주소의 사진을 불러와 보여 줍니다.
- 올리기 전에 긴 변을 1280픽셀로 줄이고 JPEG(품질 85)로 다시 저장합니다(`Photos.java`). 파일 이름에 올린 시각을 붙여, 수정할 때 같은 이름 파일을 덮어쓰지 않게 했습니다.
- Storage를 쓰려면 Firebase 프로젝트가 Blaze(종량제) 요금제여야 합니다. 무료 사용량 안에서 쓰도록 버킷 위치는 US 지역으로 정했습니다.
- 보안 규칙은 프로젝트 맨 위의 [`storage.rules`](../storage.rules)에 있습니다. 누구나 볼 수 있고, 로그인한 사용자만 5MB 이하 이미지 파일을 올릴 수 있습니다.

### 2-6. 보안 규칙 요약

전체 규칙은 프로젝트 맨 위의 [`firestore.rules`](../firestore.rules)에 있습니다. Firebase 콘솔 > Firestore Database > 규칙 탭에 붙여 넣어 사용합니다.

| 경로 | 읽기 | 쓰기 |
|---|---|---|
| `users/{uid}` | 로그인한 사용자 | 본인만 |
| `users/{uid}/saved` | 본인만 | 본인만 |
| `users/{uid}/myRatings` | 본인만 | 본인만 |
| `combos/{comboId}` | 누구나 (로그인 없이 둘러보기) | 작성자만 수정·삭제. 다른 사용자는 `ratingAvg`, `ratingCount`, `saveCount` 숫자만 변경 가능 |
| `combos/.../ratings/{uid}` | 누구나 | 본인 평가만 |
| `products/{productId}` | 누구나 | 로그인하면 추가. 수정은 `reportCount`, `lastSeenAt`만 |
| `products/.../foundStores` | 누구나 | 로그인하면 추가 |
| `products/.../reports/{uid}` | 로그인한 사용자 | 본인 신고만 |

---

## 3. SQLite (로컬)

### 3-1. 관계도

```mermaid
erDiagram
    saved_combos }o..|| combos_Firestore : "combo_id로 참조"
    saved_combos }o..|| users_Auth : "uid로 구분"

    saved_combos {
        INTEGER _id PK "자동 증가"
        TEXT uid "저장한 사람"
        TEXT combo_id "UNIQUE(uid, combo_id)"
        TEXT title "목록용 복사본"
        TEXT info "재료 수 · 어디서 사는지"
        TEXT tags "쉼표로 구분"
        TEXT photo_url
        REAL rating_avg
        INTEGER rating_count
        INTEGER saved_at "밀리초"
    }
    recent_searches {
        INTEGER _id PK "자동 증가"
        TEXT keyword "UNIQUE"
        INTEGER searched_at "밀리초"
    }
    combos_Firestore {
        string comboId PK
    }
    users_Auth {
        string uid PK
    }
```

점선은 SQLite 밖(Firebase)에 있는 데이터를 id로 가리킨다는 뜻입니다. SQLite가 외래 키로 검사하지는 않습니다.

`saved_combos`는 Firestore `users/{uid}/saved`와 같은 내용을 담는 **사본**입니다. 원본과 사본의 칸 이름은 아래처럼 대응합니다.

| Firestore `saved` | SQLite `saved_combos` |
|---|---|
| (경로의 `{uid}`) | `uid` |
| `comboId` | `combo_id` |
| `title`, `info`, `tags` | `title`, `info`, `tags` |
| `photoUrl` | `photo_url` |
| `ratingAvg`, `ratingCount` | `rating_avg`, `rating_count` |
| `savedAt` | `saved_at` |

### 3-2. 테이블 만들기 (SQL)

`LocalDb.onCreate()`에서 앱을 처음 실행할 때 한 번 만듭니다. 데이터베이스 파일 이름은 `maze_local.db`, 버전은 1입니다.

```sql
CREATE TABLE saved_combos (
    _id          INTEGER PRIMARY KEY AUTOINCREMENT,
    uid          TEXT NOT NULL,        -- 저장한 사람 (Firebase Auth uid)
    combo_id     TEXT NOT NULL,        -- Firestore combos 문서 id
    title        TEXT NOT NULL,
    info         TEXT,                 -- "재료 3개 · 편의점에서 모두 구매"
    tags         TEXT,                 -- "매콤,한국맛 그리울 때"
    photo_url    TEXT,
    rating_avg   REAL DEFAULT 0,
    rating_count INTEGER DEFAULT 0,
    saved_at     INTEGER NOT NULL,     -- System.currentTimeMillis()
    UNIQUE (uid, combo_id)             -- 같은 사람이 같은 조합을 두 번 저장할 수 없음
);

CREATE TABLE recent_searches (
    _id          INTEGER PRIMARY KEY AUTOINCREMENT,
    keyword      TEXT NOT NULL UNIQUE, -- 같은 검색어는 한 줄만
    searched_at  INTEGER NOT NULL
);
```

### 3-3. 테이블 설명

#### `saved_combos` 저장한 조합 (사본)

| 칸 | 설명 |
|---|---|
| `uid` | 누구의 사본인지 구분 (한 휴대폰에서 여러 계정이 로그인할 수 있음) |
| `combo_id` | 조합 상세를 열 때 Firestore에서 조합을 찾는 열쇠 |
| `title` ~ `rating_count` | 카드에 보이는 글자. 인터넷 없이도 목록을 바로 그림 |
| `saved_at` | 최근에 저장한 순서로 정렬 |

- 화면(홈의 저장한 조합 칸, 마이 > 저장한 조합, 책갈피 모양)은 모두 이 사본을 읽습니다.
- 사본을 바꾸는 때는 네 가지입니다.

| 때 | SQLite에서 하는 일 |
|---|---|
| 저장 · 취소 | `INSERT ... ON CONFLICT REPLACE` / `DELETE` (Firestore 원본도 같이 바꿈) |
| 로그인 · 앱 시작 | 이 `uid`의 줄을 모두 지우고 Firestore 원본으로 다시 채움 (트랜잭션 하나로 처리) |
| 로그아웃 | 이 `uid`의 줄을 모두 지움 (같은 휴대폰을 쓰는 다른 사람에게 남지 않도록) |
| 회원 탈퇴 | 원본과 함께 이 `uid`의 줄을 모두 지움 |

#### `recent_searches` 최근 검색어

| 칸 | 설명 |
|---|---|
| `keyword` | 검색어. 같은 단어를 다시 검색하면 새 줄 대신 `searched_at`만 새로 바뀜 |
| `searched_at` | 최근 검색 순서로 정렬 |

검색어를 넣을 때마다 최근 10개만 남기고 나머지는 지웁니다.

```sql
DELETE FROM recent_searches
WHERE _id NOT IN (SELECT _id FROM recent_searches ORDER BY searched_at DESC LIMIT 10);
```

최근 검색어는 로그인하지 않아도 쓸 수 있어서 `uid` 칸이 없습니다(휴대폰 단위).

### 3-4. 원본과 사본을 나눈 이유와 한계

- **앱을 지워도 남는 데이터:** 저장한 조합은 원본이 계정(Firestore)에 있어서, 다시 설치하거나 다른 휴대폰에서 로그인하면 사본이 다시 만들어집니다.
- **앱을 지우면 사라지는 데이터:** 최근 검색어는 SQLite에만 있어서 사라집니다. 다시 검색하면 쌓이는 정보라 계정에 남기지 않았습니다.
- **인터넷이 끊긴 채 저장한 경우:** SQLite 사본은 바로 바뀝니다. Firestore 원본은 Firestore가 기기에 모아 두었다가 연결되면 올립니다.
- **조합 글자가 옛것일 수 있음:** 조합 작성자가 제목을 바꾸거나 평가가 늘어도, 저장해 둔 글자(제목, 별점)는 저장할 때 그대로입니다. 상세 화면을 열 때 Firestore `combos` 원본으로 다시 확인해야 합니다.

---

## 4. 주요 데이터 흐름

### 회원가입
1. 입력 확인: 닉네임 2~10자, 이메일 형식, 비밀번호는 영문과 숫자를 포함해 8자 이상, 비밀번호 확인 일치
2. Authentication `createUserWithEmailAndPassword` → 계정 생성과 동시에 로그인
3. Firestore `users/{uid}`에 `nickname`, `email`, `language`, `createdAt` 저장
4. 계정 `displayName`에 닉네임 저장 → 홈으로 이동

### 로그인 · 로그아웃
- **로그인:**
  1. `signInWithEmailAndPassword`로 로그인합니다. 로그인 상태는 Firebase가 기억하므로 앱을 다시 켜도 유지됩니다.
  2. 이어서 Firestore `users/{uid}/saved`를 읽어 SQLite `saved_combos`를 새로 채운 뒤 화면을 닫습니다.
- **앱 시작 (이미 로그인된 상태):** 같은 방법으로 사본을 다시 맞춥니다. 다른 휴대폰에서 저장·취소한 것도 반영됩니다. 다 받으면 지금 탭을 다시 그립니다.
- **로그아웃:** 이 계정의 SQLite 사본을 지운 뒤 `signOut`을 실행합니다. 원본은 Firestore에 그대로 있습니다.

### 조합 저장
```mermaid
sequenceDiagram
    participant U as 사용자
    participant A as 앱
    participant L as SQLite saved_combos (사본)
    participant S as Firestore users/uid/saved (원본)
    participant F as Firestore combos
    U->>A: 책갈피 누르기
    A->>A: 로그인 확인 (안 했으면 로그인 안내)
    A->>L: 저장 여부 확인 (uid, combo_id)
    alt 저장 안 된 조합
        A->>L: INSERT (카드 글자 복사본)
        A->>S: 문서 쓰기 (같은 내용)
        A->>F: saveCount + 1
    else 이미 저장한 조합
        A->>L: DELETE
        A->>S: 문서 삭제
        A->>F: saveCount - 1
    end
    A->>U: 책갈피 모양 변경 + 토스트
```

### 검색 (태그 칩 + 조합 이름)
1. '맛 · 상황으로 찾기'에서 태그를 누르면 검색창 안에 태그 칩이 붙음 (최대 3개, 다시 누르거나 칩을 누르면 빠짐)
2. 검색 키를 누르면 → 검색어가 있으면 `recent_searches`에 추가 (10개 유지), 태그 칩과 검색어를 같이 검색 결과 화면으로 넘김. 검색어 없이 태그만으로도 검색 가능
3. 검색 결과 화면 (`Db.searchCombos`)
   - Firestore: 태그가 있으면 `combos`에서 `tags array-contains 첫 태그`, 없으면 전체 (최대 100개)
   - 앱: 나머지 태그가 모두 들어 있는지 + 조합 이름(또는 들어간 제품의 한국어 · 일본어 이름)에 검색어가 들어 있는지 확인. 띄어쓰기 · 대소문자는 무시
   - Firestore는 '글자가 들어간' 검색과 '배열에 여러 값이 모두 있는' 검색을 지원하지 않아서 이렇게 나눴습니다. `orderBy`를 같이 쓰면 복합 색인이 필요해서 인기순 · 최신순 정렬도 앱에서 합니다
   - 결과 화면 검색창에도 태그 칩이 보이고, 칩을 누르면 그 태그를 빼고 다시 검색
4. 검색 화면에 다시 들어오면 → `recent_searches`를 읽어 칩으로 표시. 칩의 ×는 한 개 삭제, '전체 삭제'는 모두 삭제

### 필터 (홈 '조합 둘러보기' · 검색 결과)
- `ComboFilter`가 이미 받아 온 `combos` 문서를 앱에서 거릅니다(추가 조회 없음).
- 맛 · 상황: `tags`에 그 태그가 있는지. 구매처: `products[].storeType`(편의점 · 돈키호테 · 슈퍼마켓 · 백화점 · 기타) 중 하나라도 맞는지
- 같은 줄(맛 / 상황 / 구매처) 안에서는 하나라도 맞으면, 줄끼리는 모두 맞아야 통과합니다.
- 칩을 누를 때마다 '조합 N개 보기'의 N을 바로 다시 셉니다. 홈에서는 적용된 조건이 칩 줄로 보이고, 칩을 누르면 그 조건만 해제됩니다.

### 별점 다시 맞추기
- `combos`의 `ratingAvg` · `ratingCount`는 평가할 때마다 바꿔 두는 요약이고, 실제 평가는 `combos/{id}/ratings`에 있습니다.
- 홈에 들어올 때마다(앱을 켤 때 포함) · 검색 결과 · 조합 상세에서 `ratings`를 읽어 실제 평균과 개수를 계산하고(`Db.ratingStats`), 요약과 다르면 화면을 실제 값으로 바꿉니다.
- 로그인한 상태면 요약도 고쳐 둡니다(`Db.repairRating`, 규칙상 이 두 칸만 변경 가능).
- 예시 조합을 다시 등록할 때도 별점 · 저장 수는 덮어쓰지 않습니다(`SetOptions.merge`).
- 저장한 조합 사본(SQLite · Firestore `saved`)은 저장할 때의 이름 · 구매처 문구 · 별점을 적어 둔 것이라, 홈에 들어올 때와 마이 > 저장한 조합을 열 때 조합 원본과 비교해서 달라졌으면 함께 고칩니다(`AppState.refreshSavedCombos`, 저장한 시각은 그대로).

---

### [beta] 현재 위치로 근처 매장 찾기 (`NearbyStores`, 브랜치 `feature/nearby-stores`)
- '어디서 샀나요?'(제품 추가 · 조합 등록) 시트와 '여기서 봤어요'(제품 정보) 시트의 '현재 위치로 매장 찾기'를 누르면 위치 권한을 확인하고 현재 위치를 한 번 받습니다. 길게 누르면 시연용 위치(시부야역) 주변에서 찾습니다. (`StorePicker.bindNearby`)
- OpenStreetMap의 무료 검색 서버(Overpass API)에서 반경 600m 안의 편의점 · 슈퍼 · 백화점 · 잡화 · 할인점을 찾아 가까운 순으로 최대 20곳을 보여 줍니다. API 키와 결제가 필요 없습니다.
- 한 곳을 누르면 매장 종류(`shop` 분류, 이름 · 브랜드에 돈키호테가 있으면 돈키호테)와 지점명(`name:ko` → `name:ja` → `name`)이 채워집니다.
- **지점명 한국어로 (한국어 화면일 때만, `StoreNameTranslator`):** 체인 이름은 정해 둔 표로 정확하게 바꾸고(セブン-イレブン → 세븐일레븐), 나머지(동네 · 역 이름)는 Google ML Kit로 휴대폰 안에서 일본어 → 한국어 번역합니다. 처음 한 번 번역 모델(약 30MB)을 내려받고, 실패하면 표로 바꾼 결과만 씁니다. 목록에는 번역한 이름 아래에 일본어 원문을 작게 보여 주고, 고르면 번역한 이름이 지점명 칸에 들어갑니다.
- 우리 데이터베이스에는 저장하지 않고, 고른 결과만 지금까지처럼 `foundStores` · 조합 `products[]`에 들어갑니다.
- 먼저 OpenStreetMap 공식 장소 검색(Nominatim)으로 현재 위치 주변 네모 칸 안에서 분류 이름(convenience store, supermarket)과 일본 주요 체인 이름(セブン-イレブン, ローソン, ファミリーマート, ドン・キホーテ)을 1초 간격으로 검색해 반경 안의 결과만 남깁니다. 결과가 없거나 실패하면 공개 Overpass 서버 4곳(overpass-api.de, kumi.systems, private.coffee, mail.ru)을 차례로 시도합니다.
- 한계: 공개 서버라 가끔 느리거나 응답이 없고, OpenStreetMap에 등록되지 않은 매장은 나오지 않습니다. 화면에 OpenStreetMap 출처를 표시합니다.

### 태그 (맛 · 상황 · 조리 방법)
- 태그 목록은 `Tags.java` 한곳에서 관리합니다. 맛 10개, 상황 10개, 조리 방법 10개(그냥 섞기 · 뜨거운 물 · 전자레인지 등, 호텔 방에서 만들 수 있는지)이고, 한 조합에 최대 5개를 붙입니다.
- 조합 등록 · 필터 · 검색 화면의 태그 칩은 이 목록으로 코드에서 만들어집니다(`Ui.fillTagChips`, 칸이 넘치면 자동 줄바꿈 `ChipGroup`).
- **태그를 누르면 그 태그로 검색**됩니다(조합 카드 · 상세, `Ui.searchByTag`). 조합 카드에는 2개 + `+N`, 상세에는 전부 보입니다.
- 검색 화면에는 조합이 많이 붙은 **인기 태그 6개**만 보이고, **모든 태그 보기 ›**를 누르면 30개가 있는 시트가 열립니다. 태그를 누르면 바로 그 태그로 검색 결과가 열립니다(검색창에 글자가 있으면 같이 검색). 태그 옆 숫자는 그 태그가 붙은 조합 수(조합 최대 300개를 읽어 셈)이고, 0개인 태그는 흐리게 보입니다.
- 조합 상세 아래 **비슷한 조합**: 이 조합의 태그를 **모두** 가진 다른 조합만 저장 많은 순으로 최대 3개 보여 줍니다(태그가 하나라도 겹치는 조합을 `whereArrayContainsAny`로 받아 앱에서 거름). 없으면 "태그가 모두 같은 조합이 아직 없어요"를 보여 줍니다.
- 필터에도 조리 방법 줄이 생겼고(`ComboFilter.cooking`), 같은 줄 안에서는 하나라도, 줄끼리는 모두 맞아야 통과합니다.

### 언어 (한국어 / 일본어)
- 화면 글자는 `res/values/strings.xml`(한국어)과 `res/values-ja/strings.xml`(일본어)에 같은 이름으로 있고, 설정 > 언어에서 고르면 `AppCompatDelegate.setApplicationLocales`로 앱 언어를 바꿉니다. 고른 언어는 `users/{uid}.language`에도 저장합니다.
- **맛 · 상황 태그와 매장 종류는 언제나 한국어 값으로 저장 · 비교합니다**(`tags`, `storeType`). 필터와 검색이 이 값으로 동작하기 때문입니다. 레이아웃의 칩 · 라디오에는 `android:tag`에 한국어 값을 적어 두고(`Labels.keyOf`), 화면에 보일 때만 `Labels.of`로 지금 언어의 글자로 바꿉니다.
- 카드의 구매처 문구(`Db.buyInfo`)는 지금 언어로 만들어집니다. 저장한 조합 사본은 홈 · 마이를 열 때 원본과 비교해 다시 맞춥니다.
- 토스트 알림 일부와 로그인 오류 문구는 한국어로 남아 있습니다.
- 이용약관 · 개인정보처리방침은 `assets/terms_ko.html` 등 4개 파일을 `WebActivity`의 WebView로 보여 주며, 지금 언어에 맞는 파일을 엽니다.

## 5. 코드 위치

| 파일 | 역할 |
|---|---|
| `AppState.java` | Firebase Authentication 현재 사용자 (로그인 여부, 닉네임, 이메일), 로그아웃, 저장한 조합 동기화(`syncSavedCombos`), 오류 메시지 |
| `Db.java` | Firestore 컬렉션 이름, `users` 문서 만들기, 저장한 조합 원본 읽기·쓰기·삭제, `saveCount` 변경 |
| `LocalDb.java` | SQLite (`SQLiteOpenHelper`): 두 테이블 만들기, 저장한 조합 사본·최근 검색어 읽기/쓰기, 사본 전체 교체 |
| `SavedCombo.java` | `saved_combos` 한 줄을 담는 클래스 |
| `firestore.rules`, `storage.rules` | Firestore · Storage 보안 규칙 |
| `HomeFragment`, `ComboDetailActivity` | 조합 목록(인기순·최신순)과 조합 상세 · 평가하기 |
| `ComboRegisterActivity`, `AddProductActivity`, `Photos.java` | 조합 등록 · 수정, 제품 추가, 사진 촬영 · 선택 · 줄이기 · 올리기 |
| `MyUploadedFragment`, `MyReviewsFragment` | 마이 > 올린 조합(수정 · 삭제), 내 평가 |
| `SeedData.java` | 시연용 예시 조합 5개 등록 (임시) |
| `SignupActivity`, `LoginActivity`, `FindPasswordActivity`, `SettingsActivity` | 회원가입, 로그인(+동기화), 비밀번호 재설정, 닉네임·언어 변경, 탈퇴 |
| `MainActivity` | 앱 시작 때 저장한 조합 동기화 |
| `Ui.java` (`toggleSave`), `ComboDetailActivity`, `MySavedFragment`, `HomeFragment` | 조합 저장·취소, 저장한 조합 목록, 홈의 최근 저장 1장 |
| `SearchFragment`, `SearchResultFragment`, `Db.searchCombos` | 최근 검색어, 태그 칩 + 조합 이름 검색 |

---

## 6. 구현 현황

| 데이터 | 상태 |
|---|---|
| Authentication (가입 · 로그인 · 로그아웃 · 비밀번호 재설정 · 탈퇴) | 구현 |
| `users` (가입 시 저장, 닉네임 · 언어 변경) | 구현 |
| `users/{uid}/saved` 원본 + SQLite `saved_combos` 사본 (저장 · 취소 · 동기화 · 마이 > 저장한 조합 · 홈의 저장한 조합 칸) | 구현 |
| SQLite `recent_searches` (추가 · 한 개 삭제 · 전체 삭제) | 구현 |
| `combos` 검색 (태그 칩 + 조합 이름 · 제품 이름, 인기순 · 최신순) | 구현 |
| `combos` 읽기 (홈 '조합 둘러보기' 인기순·최신순, 조합 상세의 이름·작성자·사진·태그·제품·조리 순서, 마이 > 올린 조합) | 구현 |
| `combos` 삭제 (마이 > 올린 조합의 삭제하기, Storage 대표 사진 포함) | 구현 |
| Storage 대표 사진 (예시 조합 5개) | 구현 |
| `combos` 쓰기 (조합 등록 · 수정: 대표 사진 5장, 순서 사진, 제품, 태그) | 구현 |
| `ratings` + `myRatings` (평가하기 · 다시 평가, 상세 평가 목록 · 모두 보기, 마이 > 내 평가) | 구현 |
| `products` + `foundStores` (제품 추가 화면: 새 제품 등록 · 사진, 다른 사용자가 올린 제품 검색) | 구현 |
| 제품 정보 화면 (사진 · 판매처 · 품절 많음 표시 · 최근 10일 발견 매장, '여기서 봤어요' 제보, '매장에 없어요' 신고) | 구현 |

**예시 조합 5개 (시연용, 임시 기능)**

- 홈의 '마제마제' 로고를 길게 누르면 `SeedData.java`가 예시 제품 12개와 조합 5개를 등록합니다. 로그인이 필요하고, 작성자는 지금 로그인한 계정입니다.
- **제품:** 앱 안 사진(`res/drawable-nodpi/seed_product_*.jpg`)을 Storage `products/seed-p01 ~ seed-p12.jpg`에 올리고 `products/seed-pNN`과 첫 발견 매장을 저장합니다. 이미 있는 제품은 그대로 둡니다(제보 · 신고 기록 유지).
- **조합:** 사진(`seed_combo_*.jpg`)을 Storage `combos/seed-1 ~ seed-5/main.jpg`에 올리고 `combos/seed-1 ~ seed-5`를 저장합니다. 필요한 제품 줄에는 위 제품의 id · 사진 · 구매처가 들어갑니다.
- 문서 id가 고정이라 여러 번 눌러도 늘어나지 않습니다. 다시 등록하면 내용은 덮어쓰지만 저장 수와 별점은 그대로 둡니다.
- 구매처: 세븐일레븐 전용 상품이 있는 조합은 **세븐일레븐 시부야점**, 푸칭 푸딩은 **로손 신주쿠점**, 밀크쉐이크는 **맥도날드 시부야점**으로 통일했습니다. '세븐카페 얼음컵'은 사진이 없습니다.
- 제출 전에 `SeedData.java`와 `HomeFragment`의 로고 길게 누르기 연결을 지우면 됩니다.

| 문서 id | 조합 | 제품 | 태그 |
|---|---|---|---|
| `seed-1` | 동파육 몽고탄멘 | 몽고탄멘 나카모토 컵라면, 부타노 가쿠니 | 매운맛, 든든한 한 끼 |
| `seed-2` | 무쿠미 곤약 에이드 | 키레토 레몬 무쿠미, 곤약바타케 포도맛, 세븐카페 얼음컵 | 달달한 맛, 가벼운 간식 |
| `seed-3` | 야끼 갈비 소바 | 페양구 야키소바, 숯불 규카루비야키, 온센타마고 | 짭짤한 맛, 든든한 한 끼 |
| `seed-4` | 에그 치킨 샌드 | 타마고 산도, 나나치키 | 고소한 맛, 든든한 한 끼 |
| `seed-5` | 푸칭 밀크쉐이크 | 푸칭 푸딩, 맥쉐이크 바닐라 | 달달한 맛, 가벼운 간식 |

레이아웃에 적어 둔 예시 카드(`demo:조합 이름`)를 저장할 때는 Firestore `saveCount`를 바꾸지 않습니다.
