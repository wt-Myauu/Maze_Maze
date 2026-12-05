package com.example.maze_maze;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [제품 추가] activity_add_product.xml  (와이어프레임: 제품 추가 · 새 제품 직접 입력 / 다른 사용자가 올린 제품에서 찾기)
 *
 * - 검색칸에 글자를 쓰면        → Firestore products 에서 이름이 그 글자로 시작하는 제품을 찾아 목록으로 보여 줌
 * - 검색칸을 비우면 · '새 제품으로 직접 입력' → 새 제품 입력칸
 * - 검색 결과 한 줄 누르기       → 그 제품을 고름 (라디오 표시)
 *                               + 그 제품이 팔렸던 매장들을 칩으로 보여 줌 (제보 많은 순) → 산 곳을 누르면 그 매장으로
 * - 사진 칸                    → 카메라 촬영 / 갤러리 선택 → 미리보기
 * - 어디서 샀나요? (새 제품 · 고른 제품 공통, 꼭 골라야 함)
 *                             → '어디서 샀나요?' 시트 (StorePicker, 이전 제보 지점 추천 칩) → 고른 매장이 버튼에 표시됨
 * - 추가하기
 *     · 검색에서 고른 제품 → 그 제품 정보 + 내가 고른 매장을 조합 등록 화면에 돌려줌
 *                         (발견 매장 기록은 조합을 올릴 때 조합 등록 화면에서 함)
 *     · 새 제품          → 사진을 Storage 에 올리고 Firestore products 와 발견 매장(foundStores)에 저장한 뒤 돌려줌
 *                         → 다음부터 다른 사용자가 검색해서 고를 수 있음
 */
public class AddProductActivity extends AppCompatActivity {

    // ----- 조합 등록 화면에 돌려줄 때 쓰는 이름표 -----
    public static final String EXTRA_PRODUCT_ID = "product_id";
    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_NAME_JP = "name_jp";
    public static final String EXTRA_PHOTO_URL = "photo_url";
    public static final String EXTRA_STORE_TYPE = "store_type";
    public static final String EXTRA_STORE_NAME = "store_name";
    /** 이 화면에서 새로 만든 제품이면 true (만들 때 발견 매장도 이미 기록됨) */
    public static final String EXTRA_NEW_PRODUCT = "new_product";
    /** 구매한 날 (밀리초) */
    public static final String EXTRA_BOUGHT_AT = "bought_at";

    private EditText search;
    private ViewGroup results;
    private Button btnSubmit;

    /** '어디서 샀나요?' 시트에서 고른 매장 (안 골랐으면 null) */
    private String storeType;
    private String storeName;
    /** 구매한 날 (밀리초, 0 이면 아직 안 고름) */
    private long boughtAt;
    /** 검색 목록에서 고른 제품 (없으면 null) */
    private Map<String, Object> picked;
    /** 새 제품 사진 (줄인 JPEG, 없으면 null) */
    private byte[] photo;
    private Uri cameraUri;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickGallery =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    onPhotoPicked(uri);
                }
            });

    /** 휴대폰 갤러리 앱에서 사진 고르기 (먼저 이것으로 열고, 갤러리 앱이 없으면 사진 선택기) → Photos.openGallery */
    private final ActivityResultLauncher<String> pickGalleryFallback =
            registerForActivityResult(new Photos.PickFromGallery(), uri -> {
                if (uri != null) {
                    onPhotoPicked(uri);
                }
            });

    private final ActivityResultLauncher<Uri> takePicture =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), saved -> {
                if (saved && cameraUri != null) {
                    onPhotoPicked(cameraUri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_add_product);
        // 아래 버튼만 떠 있고, 내용은 버튼 뒤로 스크롤되어 지나감
        Ui.floatBottomBar(this, findViewById(R.id.bar_add_product), findViewById(R.id.scroll_add_product), 0);

        results = findViewById(R.id.list_product_results);
        results.removeAllViews();   // 미리보기용 예시 3개 지우기
        btnSubmit = findViewById(R.id.btn_add_product_submit);

        findViewById(R.id.btn_add_product_back).setOnClickListener(v -> finish());

        // ----- 검색 ↔ 새 제품 입력 바꾸기 -----
        search = findViewById(R.id.et_product_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String keyword = s.toString().trim();
                showSearchResult(!keyword.isEmpty());
                findViewById(R.id.btn_product_search_clear).setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                if (!keyword.isEmpty()) {
                    searchProducts(keyword);   // 한 글자 칠 때마다 (받아 둔 제품 목록 안에서 거름)
                }
            }
        });
        findViewById(R.id.btn_product_search_clear).setOnClickListener(v -> search.setText(""));
        // '새 제품으로 직접 입력': 검색하던 글자를 새 제품 이름 칸에 옮겨 줌
        findViewById(R.id.btn_go_new_product).setOnClickListener(v -> {
            ((EditText) findViewById(R.id.et_new_product_name)).setText(search.getText().toString().trim());
            search.setText("");
        });
        showSearchResult(false);
        loadProductCandidates();

        // ----- 새 제품 직접 입력 -----
        findViewById(R.id.btn_new_product_photo).setOnClickListener(v -> Ui.showPhotoAdd(this, () -> {
            try {
                cameraUri = Photos.newCameraUri(this);
                takePicture.launch(cameraUri);
            } catch (IOException | android.content.ActivityNotFoundException e) {
                Ui.toast(this, "카메라를 열 수 없어요");
            }
        }, () -> Photos.openGallery(this, pickGallery, pickGalleryFallback)));
        findViewById(R.id.btn_select_store).setOnClickListener(v -> showWhereBought());
        setStore(null, null, 0);

        btnSubmit.setOnClickListener(v -> submit());
    }

    /** true: 검색 결과 보이기 / false: 새 제품 입력칸 보이기 */
    private void showSearchResult(boolean show) {
        findViewById(R.id.layout_product_search_result).setVisibility(show ? View.VISIBLE : View.GONE);
        findViewById(R.id.layout_new_product).setVisibility(show ? View.GONE : View.VISIBLE);
        if (picked != null) {
            // 고른 제품이 바뀌거나 새 제품 입력으로 넘어가면, 그 제품 기준으로 채워 둔 매장은 지움
            picked = null;
            setStore(null, null, 0);
            showKnownStores(null);
        }
    }

    // =====================================================================
    // 다른 사용자가 올린 제품에서 찾기
    // =====================================================================

    /** 검색 후보 제품 (화면에 들어올 때 한 번 받아 둠). null 이면 아직 받는 중 */
    private List<DocumentSnapshot> productCandidates;

    private void loadProductCandidates() {
        Db.allProducts().addOnSuccessListener(snapshot -> {
            productCandidates = snapshot.getDocuments();
            String keyword = search.getText().toString().trim();
            if (!keyword.isEmpty()) {
                searchProducts(keyword);   // 받기 전에 쳐 둔 글자가 있으면 지금 거름
            }
        });
    }

    /**
     * 다른 사용자가 올린 제품에서 찾기 — 검색 화면과 같은 방식 (SearchMatch)
     * - 한국어 이름 · 일본어 이름 어디에든 검색어가 들어 있으면 나옴 ("소바" → 페양구 야끼소바)
     * - 띄어쓰기 · 대소문자 무시, 초성 검색("ㅍㅇㄱ"), 조합 중인 끝 자모는 빼고 찾음
     * - 이름이 검색어로 시작하는 제품을 위로, 최대 30개
     */
    private void searchProducts(String keyword) {
        if (productCandidates == null) {
            return;   // 아직 받는 중 → 다 받으면 loadProductCandidates 가 다시 부름
        }
        String key = SearchMatch.normalize(keyword);
        List<DocumentSnapshot> found = new ArrayList<>();
        for (DocumentSnapshot doc : productCandidates) {
            if (SearchMatch.matchesAny(keyword, doc.getString("name"), doc.getString("nameJp"))) {
                found.add(doc);
            }
        }
        found.sort((a, b) -> {
            boolean aStart = SearchMatch.normalize(a.getString("name")).startsWith(key);
            boolean bStart = SearchMatch.normalize(b.getString("name")).startsWith(key);
            if (aStart != bStart) {
                return aStart ? -1 : 1;
            }
            return String.valueOf(a.getString("name")).compareTo(String.valueOf(b.getString("name")));
        });
        if (found.size() > 30) {
            found = found.subList(0, 30);
        }
        results.removeAllViews();
        for (DocumentSnapshot doc : found) {
            View row = getLayoutInflater().inflate(R.layout.item_product_select, results, false);
            Map<String, Object> product = Db.productOf(doc);
            row.setTag(product);
            ((TextView) row.findViewById(R.id.tv_select_product_name)).setText(String.valueOf(product.get("name")));
            ((TextView) row.findViewById(R.id.tv_select_product_name_jp)).setText(text(product, "nameJp"));
            ((TextView) row.findViewById(R.id.tv_select_product_used)).setText(storeText(text(product, "storeType"), text(product, "storeName")));
            Ui.loadPhoto(row.findViewById(R.id.iv_select_product_photo), text(product, "photoUrl"));
            RadioButton radio = row.findViewById(R.id.rb_select_product);
            row.setOnClickListener(v -> pick(radio, product));
            radio.setOnClickListener(v -> pick(radio, product));
            results.addView(row);
        }
        ((TextView) findViewById(R.id.tv_product_result_count)).setText(getString(R.string.j_count_items, found.size()));
        results.setVisibility(found.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /**
     * 검색 목록에서 제품 고르기
     * - 같은 제품도 여러 매장에 퍼져 있으므로 매장을 하나로 정해 두지 않음
     * - 대신 그 제품이 팔렸던 매장들을 칩으로 보여 주고, 사용자가 산 곳을 누르게 함
     */
    private void pick(RadioButton radio, Map<String, Object> product) {
        selectOnly(radio);
        if (picked == product) {
            return;
        }
        picked = product;
        setStore(null, null, 0);
        showKnownStores(null);
        String productId = text(product, "productId");
        if (productId.isEmpty()) {
            return;
        }
        Db.foundStoreHistory(productId).addOnSuccessListener(snapshot -> {
            if (picked == product) {   // 그사이 다른 제품을 고르지 않았을 때만
                showKnownStores(StorePicker.suggestionsOf(snapshot.getDocuments()));
            }
        });
    }

    /** '이 제품을 판 곳' 칩 (제보 많은 순 최대 6곳). null · 빈 목록이면 숨김 */
    private void showKnownStores(java.util.List<StorePicker.Suggestion> stores) {
        ViewGroup box = findViewById(R.id.box_known_stores);
        box.removeAllViews();
        if (stores != null) {
            for (StorePicker.Suggestion store : stores) {
                if (box.getChildCount() >= 6) {
                    break;
                }
                TextView chip = (TextView) getLayoutInflater().inflate(R.layout.item_branch_chip, box, false);
                chip.setText(store.count > 1 ? store.branch + " (" + store.count + ")" : store.branch);
                chip.setOnClickListener(v -> setStore(store.type, store.branch, System.currentTimeMillis()));
                box.addView(chip);
            }
        }
        boolean any = box.getChildCount() > 0;
        findViewById(R.id.scroll_known_stores).setVisibility(any ? View.VISIBLE : View.GONE);
        if (storeType == null) {
            ((TextView) findViewById(R.id.tv_store_hint)).setText(any
                    ? getString(R.string.j_store_hint_known)
                    : getString(R.string.add_product_16));
        }
    }

    /** 검색 결과의 라디오 버튼은 줄마다 따로 있으므로, 고른 것만 켜고 나머지는 끔 */
    private void selectOnly(RadioButton picked) {
        for (int i = 0; i < results.getChildCount(); i++) {
            RadioButton radio = results.getChildAt(i).findViewById(R.id.rb_select_product);
            if (radio != null) {
                radio.setChecked(radio == picked);
            }
        }
    }

    // =====================================================================
    // 새 제품 사진 · 매장
    // =====================================================================

    private void onPhotoPicked(Uri uri) {
        try {
            photo = Photos.toJpeg(this, uri);
        } catch (IOException e) {
            Ui.toast(this, "사진을 불러오지 못했어요");
            return;
        }
        ImageView preview = findViewById(R.id.iv_new_product_photo);
        new Photos.Item(photo, null).showIn(preview);
        preview.setVisibility(View.VISIBLE);
        findViewById(R.id.iv_new_product_camera).setVisibility(View.GONE);
    }

    /** '어디서 샀나요?' 바텀 시트 (StorePicker) → 고른 매장을 버튼에 표시 */
    private void showWhereBought() {
        boolean searching = findViewById(R.id.layout_product_search_result).getVisibility() == View.VISIBLE;
        if (searching && picked == null) {
            Ui.toast(this, "먼저 목록에서 제품을 골라 주세요");
            return;
        }
        String name = searching
                ? text(picked, "name")
                : ((EditText) findViewById(R.id.et_new_product_name)).getText().toString().trim();
        String productId = searching ? text(picked, "productId") : null;
        StorePicker.showWhereBought(this, name, productId, storeType == null ? "편의점" : storeType,
                storeName, boughtAt, this::setStore);
    }

    /** 고른 매장 · 구매한 날을 '어디서 샀나요?' 칸에 표시 (type 이 null 이면 '매장 선택'으로 되돌림) */
    private void setStore(String type, String branch, long day) {
        TextView selected = findViewById(R.id.tv_selected_store);
        if (type == null || type.isEmpty()) {
            storeType = null;
            storeName = null;
            boughtAt = 0;
            selected.setText(getString(R.string.add_product_15));
            selected.setTextColor(getColor(R.color.text_hint));
            ((TextView) findViewById(R.id.tv_store_hint)).setText(getString(R.string.add_product_16));
            return;
        }
        storeType = type;
        storeName = branch == null ? "" : branch;
        boughtAt = day > 0 ? day : System.currentTimeMillis();
        selected.setText(storeText(storeType, storeName) + " · " + StorePicker.dayText(boughtAt));
        selected.setTextColor(getColor(R.color.text_main));
        ((TextView) findViewById(R.id.tv_store_hint)).setText(getString(R.string.j_store_hint_date));
    }

    // =====================================================================
    // 추가하기
    // =====================================================================

    private void submit() {
        if (findViewById(R.id.layout_product_search_result).getVisibility() == View.VISIBLE) {
            // ① 검색 결과에서 고른 제품
            for (int i = 0; i < results.getChildCount(); i++) {
                View row = results.getChildAt(i);
                RadioButton radio = row.findViewById(R.id.rb_select_product);
                if (radio != null && radio.isChecked()) {
                    if (storeType == null) {
                        Ui.toast(this, "어디서 샀는지 매장을 골라 주세요");
                        showWhereBought();
                        return;
                    }
                    @SuppressWarnings("unchecked")
                    Map<String, Object> product = new HashMap<>((Map<String, Object>) row.getTag());
                    // 내 조합에는 '내가 산 매장'을 넣음 (처음 등록한 사람의 매장이 아니라)
                    product.put("storeType", storeType);
                    product.put("storeName", storeName);
                    product.put("boughtAt", boughtAt);
                    finishWith(product, false);
                    return;
                }
            }
            Ui.toast(this, "목록에서 제품을 골라 주세요");
            return;
        }

        // ② 새 제품 직접 입력
        if (!AppState.isLoggedIn()) {
            Ui.toast(this, "제품 등록은 로그인 후 이용할 수 있어요");
            return;
        }
        EditText nameView = findViewById(R.id.et_new_product_name);
        String name = nameView.getText().toString().trim();
        String nameJp = ((EditText) findViewById(R.id.et_new_product_name_jp)).getText().toString().trim();
        if (name.isEmpty()) {
            nameView.setError(getString(R.string.j_err_product_name));
            nameView.requestFocus();
            return;
        }
        if (storeType == null) {
            Ui.toast(this, "어디서 샀는지 매장을 골라 주세요");
            showWhereBought();
            return;
        }

        setLoading(true);
        DocumentReference doc = Db.store().collection(Db.PRODUCTS).document();
        String productId = doc.getId();
        // 사진이 있으면 Storage products/{id}.jpg 에 올리고, 받은 주소로 제품 문서 저장
        Task<String> upload = photo == null
                ? Tasks.forResult("")
                : Photos.upload("products/" + productId + ".jpg", photo);
        upload.continueWithTask(task -> Db.createProduct(doc, name, nameJp, task.getResult(), storeType, storeName, boughtAt))
                .addOnSuccessListener(product -> finishWith(product, true))
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Ui.toast(this, "제품을 등록하지 못했어요. 인터넷 연결을 확인해 주세요");
                });
    }

    /** 고른 · 만든 제품을 조합 등록 화면에 돌려주고 닫기 */
    private void finishWith(Map<String, Object> product, boolean isNew) {
        Intent result = new Intent();
        result.putExtra(EXTRA_PRODUCT_ID, text(product, "productId"));
        result.putExtra(EXTRA_NAME, text(product, "name"));
        result.putExtra(EXTRA_NAME_JP, text(product, "nameJp"));
        result.putExtra(EXTRA_PHOTO_URL, text(product, "photoUrl"));
        result.putExtra(EXTRA_STORE_TYPE, text(product, "storeType"));
        result.putExtra(EXTRA_STORE_NAME, text(product, "storeName"));
        result.putExtra(EXTRA_NEW_PRODUCT, isNew);
        result.putExtra(EXTRA_BOUGHT_AT, boughtAt);
        setResult(RESULT_OK, result);
        finish();
    }

    /** 돌려받은 Intent → combos.products 배열의 원소 모양 (조합 등록 화면에서 사용) */
    public static Map<String, Object> productOf(Intent data) {
        Map<String, Object> p = new HashMap<>();
        p.put("productId", data.getStringExtra(EXTRA_PRODUCT_ID));
        p.put("name", data.getStringExtra(EXTRA_NAME));
        p.put("nameJp", data.getStringExtra(EXTRA_NAME_JP));
        p.put("photoUrl", data.getStringExtra(EXTRA_PHOTO_URL));
        p.put("storeType", data.getStringExtra(EXTRA_STORE_TYPE));
        p.put("storeName", data.getStringExtra(EXTRA_STORE_NAME));
        long boughtAt = data.getLongExtra(EXTRA_BOUGHT_AT, 0);
        if (boughtAt > 0) {
            p.put("boughtAt", boughtAt);   // 구매한 날 (combos.products[] 에도 저장됨)
        }
        return p;
    }

    private void setLoading(boolean loading) {
        btnSubmit.setEnabled(!loading);
        btnSubmit.setText(loading ? getString(R.string.j_registering) : getString(R.string.btn_add));
    }

    /** "편의점 · 난바역점" */
    private static String storeText(String type, String name) {
        return StorePicker.storeText(type, name);   // 매장 종류는 지금 언어 글자로
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }
}
