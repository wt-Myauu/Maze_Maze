package com.example.maze_maze;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [조합 등록 · 수정] activity_combo_register.xml  (와이어프레임: 조합 등록 흐름)
 *
 * - 로그인 안 한 상태로 들어오면   → '로그인이 필요해요' 대화상자 (나중에 → 닫기, 로그인 → 로그인 화면)
 * - 대표 사진 칸                 → 사진 추가 시트 → 카메라 촬영 / 갤러리 선택 (최대 5장, 첫 장이 대표)
 * - 순서의 사진 칸               → 같은 시트 → 그 순서의 사진 (1장)
 * - 제품 추가                    → 제품 추가 화면 → 결과를 받아 제품 줄 추가,  줄의 ✕ → 빼기
 * - 제품 줄 누르기               → '어디서 샀나요?' 시트 → 그 제품의 구매처만 바꿈
 * - 등록 · 수정이 끝나면          → 새로 넣은 제품 · 구매처를 바꾼 제품을 그 매장의 '발견 매장'으로도 기록
 *                                  (이 화면에서 새로 만든 제품은 만들 때 이미 기록됨)
 * - 순서 추가                    → 조리 순서 한 칸 더
 * - 맛 · 상황 태그                → 최대 3개
 * - 등록하기                     → 입력 확인 → 사진을 Storage 에 올림 → Firestore combos 에 저장 → 조합 상세
 * - 마이 > 올린 조합의 '수정하기'  → EXTRA_EDIT_ID 로 조합 id 를 받아 내용을 채워 두고, '수정하기'는 같은 문서를 고침
 */
public class ComboRegisterActivity extends AppCompatActivity {

    /** 수정할 조합 id (없으면 새로 등록) */
    public static final String EXTRA_EDIT_ID = "edit_id";

    private static final int MAX_PHOTOS = 5;
    private static final int MAX_TAGS = Tags.MAX_PER_COMBO;
    /** 고른 태그 (저장 값, 고른 순서대로) */
    private final java.util.LinkedHashSet<String> selectedTags = new java.util.LinkedHashSet<>();
    /** 태그별 조합 수 (인기 태그 고르기용, Db.tagCounts) */
    private final java.util.Map<String, Integer> tagCounts = new java.util.HashMap<>();
    /** 인기 태그로 보여 줄 개수 */
    private static final int POPULAR_COUNT = 6;

    private String editId;
    /** 조합을 올린 뒤 '발견 매장'으로 기록할 제품 줄 (새로 고른 제품 · 구매처를 바꾼 제품) */
    private final java.util.Set<View> foundToRecord = new java.util.HashSet<>();
    private EditText etName;
    private ViewGroup photoList;
    private ViewGroup products;
    private ViewGroup steps;
    private Button btnSubmit;
    private AlertDialog loginDialog;

    /** 대표 사진들 (순서대로, 첫 장이 대표) */
    private final List<Photos.Item> photos = new ArrayList<>();
    /** 지금 고르는 사진이 들어갈 곳: null = 대표 사진, 아니면 그 순서 칸 */
    private View photoTarget;
    /** 카메라가 사진을 저장할 임시 주소 */
    private Uri cameraUri;

    // ----- 다른 화면 · 앱에서 결과 받기 (수업의 startActivityForResult 를 요즘 방식으로) -----
    private final ActivityResultLauncher<PickVisualMediaRequest> pickGallery =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    onPhotoPicked(uri);
                }
            });

    /** 사진 선택기가 없는 기기용 예비 갤러리 (파일 앱에서 사진 고르기) → Photos.openGallery */
    private final ActivityResultLauncher<String> pickGalleryFallback =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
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

    private final ActivityResultLauncher<Intent> addProduct =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() == RESULT_OK && data != null) {
                    View row = addProductRow(AddProductActivity.productOf(data));
                    // 이 화면에서 새로 만든 제품은 만들 때 발견 매장이 이미 기록됨
                    if (!data.getBooleanExtra(AddProductActivity.EXTRA_NEW_PRODUCT, false)) {
                        foundToRecord.add(row);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_combo_register);
        // 아래 버튼만 떠 있고, 내용은 버튼 뒤로 스크롤되어 지나감
        Ui.floatBottomBar(this, findViewById(R.id.bar_register), findViewById(R.id.scroll_register), 0);

        etName = findViewById(R.id.et_combo_name);
        photoList = findViewById(R.id.list_main_photos);
        products = findViewById(R.id.list_register_products);
        steps = findViewById(R.id.list_register_steps);
        btnSubmit = findViewById(R.id.btn_register_submit);

        findViewById(R.id.btn_register_close).setOnClickListener(v -> finish());

        // ----- 대표 사진 -----
        findViewById(R.id.btn_add_main_photo).setOnClickListener(v -> {
            if (photos.size() >= MAX_PHOTOS) {
                Ui.toast(this, "대표 사진은 " + MAX_PHOTOS + "장까지 올릴 수 있어요");
                return;
            }
            askPhoto(null);
        });

        // ----- 필요한 제품 (미리보기 예시 줄은 지우고 시작) -----
        products.removeAllViews();
        findViewById(R.id.btn_add_product).setOnClickListener(v ->
                addProduct.launch(new Intent(this, AddProductActivity.class)));

        // ----- 조리 순서 (미리보기 예시 칸은 지우고 시작) -----
        steps.removeAllViews();
        findViewById(R.id.btn_add_step).setOnClickListener(v -> addStep("", null));

        // ----- 태그: 인기 태그 6개(+ 이미 고른 태그) 를 보여 주고, 나머지는 '모든 태그 보기' 시트에서 (합쳐서 최대 MAX_TAGS 개) -----
        renderTags();
        Db.tagCounts().addOnSuccessListener(counts -> {
            tagCounts.clear();
            tagCounts.putAll(counts);
            if (!isFinishing()) {
                renderTags();
            }
        });
        findViewById(R.id.btn_reg_all_tags).setOnClickListener(v -> showAllTags());

        btnSubmit.setOnClickListener(v -> submit());

        editId = getIntent().getStringExtra(EXTRA_EDIT_ID);
        if (editId != null) {
            ((TextView) findViewById(R.id.tv_register_title)).setText(getString(R.string.j_register_edit_title));
            btnSubmit.setText(getString(R.string.j_edit_submit));
            loadForEdit();
        } else {
            addStep("", null);
        }
        renderPhotos();
        updateCounts();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 로그인 안 했으면 등록할 수 없으므로 안내 (로그인 화면에서 그냥 돌아와도 다시 안내)
        if (!AppState.isLoggedIn() && (loginDialog == null || !loginDialog.isShowing())) {
            loginDialog = Ui.showLoginRequired(this, null, this::finish);
            loginDialog.setCancelable(false);
        }
    }

    // =====================================================================
    // 사진 고르기
    // =====================================================================

    /** 사진 추가 시트 → 카메라 / 갤러리. target: null = 대표 사진, 아니면 순서 칸 */
    private void askPhoto(View target) {
        photoTarget = target;
        Ui.showPhotoAdd(this, () -> {
            try {
                cameraUri = Photos.newCameraUri(this);
                takePicture.launch(cameraUri);
            } catch (IOException | android.content.ActivityNotFoundException e) {
                Ui.toast(this, "카메라를 열 수 없어요");
            }
        }, () -> Photos.openGallery(this, pickGallery, pickGalleryFallback));
    }

    /** 고른 사진을 줄여서 대표 사진 목록이나 순서 칸에 넣음 */
    private void onPhotoPicked(Uri uri) {
        Photos.Item item;
        try {
            item = new Photos.Item(Photos.toJpeg(this, uri), null);
        } catch (IOException e) {
            Ui.toast(this, "사진을 불러오지 못했어요");
            return;
        }
        if (photoTarget == null) {
            photos.add(item);
            renderPhotos();
        } else {
            setStepPhoto(photoTarget, item);
        }
    }

    /** 대표 사진 썸네일(item_register_photo.xml) 다시 그리기 */
    private void renderPhotos() {
        photoList.removeAllViews();
        for (Photos.Item item : photos) {
            View thumb = getLayoutInflater().inflate(R.layout.item_register_photo, photoList, false);
            item.showIn(thumb.findViewById(R.id.iv_reg_photo));
            thumb.findViewById(R.id.btn_reg_photo_remove).setOnClickListener(v -> {
                photos.remove(item);
                renderPhotos();
            });
            photoList.addView(thumb);
        }
        // 사진이 없을 때만 '대표 사진을 올려 주세요' 안내
        if (photos.isEmpty()) {
            TextView guide = new TextView(this, null, 0, R.style.MazeCaption);
            guide.setText(getString(R.string.combo_register_2));
            guide.setPadding(dp(8), 0, 0, 0);
            photoList.addView(guide);
        }
        updateCounts();
    }

    // =====================================================================
    // 필요한 제품
    // =====================================================================

    /** 제품 줄(item_register_product.xml) 하나 추가. 줄의 tag 에 제품 정보(Map)를 달아 둠 */
    private View addProductRow(Map<String, Object> product) {
        View row = getLayoutInflater().inflate(R.layout.item_register_product, products, false);
        row.setTag(product);
        ((TextView) row.findViewById(R.id.tv_reg_product_name)).setText(String.valueOf(product.get("name")));
        Object nameJp = product.get("nameJp");
        ((TextView) row.findViewById(R.id.tv_reg_product_name_jp)).setText(nameJp == null ? "" : nameJp.toString());
        ((TextView) row.findViewById(R.id.tv_reg_product_store)).setText(storeText(product));
        Object photoUrl = product.get("photoUrl");
        Ui.loadPhoto(row.findViewById(R.id.iv_reg_product_photo), photoUrl == null ? null : photoUrl.toString());
        row.findViewById(R.id.btn_reg_product_remove).setOnClickListener(v -> {
            products.removeView(row);
            foundToRecord.remove(row);
            updateCounts();
        });
        // 줄을 누르면 이 제품의 구매처만 다시 고름
        row.setOnClickListener(v -> changeStore(row));
        products.addView(row);
        updateCounts();
        return row;
    }

    /** 제품 줄의 구매처 바꾸기 ('어디서 샀나요?' 시트) */
    @SuppressWarnings("unchecked")
    private void changeStore(View row) {
        Map<String, Object> product = (Map<String, Object>) row.getTag();
        Object id = product.get("productId");
        StorePicker.showWhereBought(this, String.valueOf(product.get("name")), id == null ? null : id.toString(),
                text(product, "storeType"), text(product, "storeName"), boughtAtOf(product), (type, branch, day) -> {
                    product.put("storeType", type);
                    product.put("storeName", branch);
                    product.put("boughtAt", day);
                    ((TextView) row.findViewById(R.id.tv_reg_product_store)).setText(storeText(product));
                    foundToRecord.add(row);
                });
    }

    /** 제품의 구매한 날 (밀리초, 없으면 0) */
    private static long boughtAtOf(Map<String, Object> product) {
        Object value = product.get("boughtAt");
        return value instanceof Number ? ((Number) value).longValue() : 0;
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }

    /** "편의점 · 세븐일레븐 난바역점 · 12.05 구매" (구매한 날이 있으면 붙임) */
    private static String storeText(Map<String, Object> product) {
        String store = StorePicker.storeText(text(product, "storeType"), text(product, "storeName"));
        long day = boughtAtOf(product);
        return day > 0 ? store + " · " + MazeApp.get().getString(R.string.j_bought_on, StorePicker.dayText(day)) : store;
    }

    // =====================================================================
    // 조리 순서
    // =====================================================================

    /** 순서 칸(item_register_step.xml) 하나 추가 */
    private void addStep(String text, Photos.Item photo) {
        View step = getLayoutInflater().inflate(R.layout.item_register_step, steps, false);
        ((EditText) step.findViewById(R.id.et_reg_step)).setText(text);
        step.findViewById(R.id.btn_reg_step_photo).setOnClickListener(v -> {
            if (step.getTag() == null) {
                askPhoto(step);
            } else {
                // 이미 사진이 있으면: 바꾸기 / 빼기 (수업 7장 목록 대화상자)
                new AlertDialog.Builder(this)
                        .setItems(new String[]{getString(R.string.j_photo_replace), getString(R.string.j_photo_remove)}, (d, which) -> {
                            if (which == 0) {
                                askPhoto(step);
                            } else {
                                setStepPhoto(step, null);
                            }
                        })
                        .show();
            }
        });
        steps.addView(step);
        setStepPhoto(step, photo);
        renumberSteps();
    }

    /** 순서 칸의 사진 넣기 / 빼기 (사진은 칸의 tag 에 보관) */
    private void setStepPhoto(View step, Photos.Item photo) {
        step.setTag(photo);
        ImageView preview = step.findViewById(R.id.iv_reg_step_photo);
        step.findViewById(R.id.layout_reg_step_photo_empty).setVisibility(photo == null ? View.VISIBLE : View.GONE);
        preview.setVisibility(photo == null ? View.GONE : View.VISIBLE);
        if (photo != null) {
            photo.showIn(preview);
        }
    }

    private void renumberSteps() {
        for (int i = 0; i < steps.getChildCount(); i++) {
            ((TextView) steps.getChildAt(i).findViewById(R.id.tv_reg_step_number)).setText(String.valueOf(i + 1));
        }
    }

    // =====================================================================
    // 태그 · 개수 표시
    // =====================================================================

    private List<String> checkedTags() {
        return new ArrayList<>(selectedTags);   // 저장은 한국어 값 (화면 글자는 언어에 따라 다름)
    }

    /** 태그 칸: 고른 태그 먼저, 그다음 인기 태그 (합쳐서 최소 6개 보이게) */
    private void renderTags() {
        List<String> shown = new ArrayList<>(selectedTags);
        for (String tag : Tags.popular(tagCounts, POPULAR_COUNT)) {
            if (!shown.contains(tag)) {
                shown.add(tag);
            }
        }
        List<TextView> chips = Ui.fillTagChips(findViewById(R.id.group_reg_tags), shown, R.layout.item_tag_check);
        bindTagChecks(chips, null);
        updateCounts();
    }

    /**
     * 태그 체크 칩: 지금 고른 태그면 체크, 누르면 고르기 / 빼기 (최대 MAX_TAGS 개)
     * @param onChange 바뀔 때마다 할 일 (없으면 null)
     */
    private void bindTagChecks(List<TextView> chips, Runnable onChange) {
        for (TextView view : chips) {
            CheckBox chip = (CheckBox) view;
            String key = Labels.keyOf(chip);
            chip.setChecked(selectedTags.contains(key));
            chip.setOnCheckedChangeListener((button, isChecked) -> {
                if (isChecked && !selectedTags.contains(key) && selectedTags.size() >= MAX_TAGS) {
                    button.setChecked(false);
                    Ui.toast(this, "태그는 최대 " + MAX_TAGS + "개까지 고를 수 있어요");
                    return;
                }
                if (isChecked) {
                    selectedTags.add(key);
                } else {
                    selectedTags.remove(key);
                }
                updateCounts();
                if (onChange != null) {
                    onChange.run();
                }
            });
        }
    }

    /** '모든 태그 보기' 시트: 맛 · 상황 · 조리 방법 30개를 체크 칩으로, [선택 완료] 또는 닫으면 태그 칸 다시 그리기 */
    private void showAllTags() {
        com.google.android.material.bottomsheet.BottomSheetDialog dialog = Ui.bottomSheet(this, R.layout.dialog_tag_picker);
        List<TextView> chips = new ArrayList<>();
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_taste), Tags.TASTE, R.layout.item_tag_check));
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_situation), Tags.SITUATION, R.layout.item_tag_check));
        chips.addAll(Ui.fillTagChips(dialog.findViewById(R.id.group_tags_cooking), Tags.COOKING, R.layout.item_tag_check));
        bindTagChecks(chips, null);
        View done = dialog.findViewById(R.id.btn_tags_done);
        done.setVisibility(View.VISIBLE);
        done.setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_tags_close).setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> renderTags());
        // 시트가 화면보다 길어지지 않게 스크롤 높이를 화면의 55% 까지로
        View scroll = dialog.findViewById(R.id.scroll_tags);
        scroll.post(() -> {
            int max = (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
            if (scroll.getHeight() > max) {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = max;
                scroll.setLayoutParams(lp);
            }
        });
        dialog.show();
    }

    private void updateCounts() {
        ((TextView) findViewById(R.id.tv_photo_count)).setText(photos.size() + " / " + MAX_PHOTOS);
        ((TextView) findViewById(R.id.tv_register_product_count)).setText(getString(R.string.j_count_items, products.getChildCount()));
        ((TextView) findViewById(R.id.tv_tag_count)).setText(getString(R.string.j_tag_count, MAX_TAGS, checkedTags().size()));
    }

    // =====================================================================
    // 수정 모드: 기존 내용 채우기
    // =====================================================================

    @SuppressWarnings("unchecked")
    private void loadForEdit() {
        Db.combo(editId).get().addOnSuccessListener(doc -> {
            if (!doc.exists()) {
                Ui.toast(this, "조합을 찾을 수 없어요");
                finish();
                return;
            }
            etName.setText(doc.getString("title"));
            for (String url : Db.photoUrlsOf(doc)) {
                photos.add(new Photos.Item(null, url));
            }
            renderPhotos();

            List<Map<String, Object>> productList = (List<Map<String, Object>>) doc.get("products");
            if (productList != null) {
                for (Map<String, Object> p : productList) {
                    addProductRow(new HashMap<>(p));
                }
            }
            List<Map<String, Object>> stepList = (List<Map<String, Object>>) doc.get("steps");
            if (stepList != null) {
                for (Map<String, Object> s : stepList) {
                    Object photoUrl = s.get("photoUrl");
                    Photos.Item photo = photoUrl == null || photoUrl.toString().isEmpty()
                            ? null : new Photos.Item(null, photoUrl.toString());
                    addStep(String.valueOf(s.get("text")), photo);
                }
            }
            if (steps.getChildCount() == 0) {
                addStep("", null);
            }
            List<String> tags = (List<String>) doc.get("tags");
            selectedTags.clear();
            if (tags != null) {
                selectedTags.addAll(tags);
            }
            renderTags();
            updateCounts();
        }).addOnFailureListener(e -> Ui.toast(this, "조합을 불러오지 못했어요"));
    }

    // =====================================================================
    // 등록하기
    // =====================================================================

    @SuppressWarnings("unchecked")
    private void submit() {
        if (!AppState.isLoggedIn()) {
            return;
        }
        String title = etName.getText().toString().trim();
        if (title.isEmpty()) {
            etName.setError(getString(R.string.j_err_combo_name));
            etName.requestFocus();
            return;
        }
        if (products.getChildCount() == 0) {
            Ui.toast(this, "필요한 제품을 1개 이상 추가해 주세요");
            return;
        }
        // 글자를 적은 순서 칸만 저장 (빈 칸은 건너뜀)
        List<String> stepTexts = new ArrayList<>();
        List<Photos.Item> stepPhotos = new ArrayList<>();
        for (int i = 0; i < steps.getChildCount(); i++) {
            View step = steps.getChildAt(i);
            String text = ((EditText) step.findViewById(R.id.et_reg_step)).getText().toString().trim();
            if (!text.isEmpty()) {
                stepTexts.add(text);
                stepPhotos.add((Photos.Item) step.getTag());
            }
        }
        if (stepTexts.isEmpty()) {
            Ui.toast(this, "조리 순서를 1개 이상 적어 주세요");
            return;
        }
        List<Map<String, Object>> productMaps = new ArrayList<>();
        for (int i = 0; i < products.getChildCount(); i++) {
            productMaps.add((Map<String, Object>) products.getChildAt(i).getTag());
        }
        List<String> tags = checkedTags();
        int photoCount = photos.size();

        setLoading(true);
        DocumentReference doc = editId != null ? Db.combo(editId) : Db.store().collection(Db.COMBOS).document();
        String comboId = doc.getId();
        long stamp = System.currentTimeMillis();   // 같은 이름 파일을 덮어쓰지 않도록 파일 이름에 붙임

        // ① 사진 올리기: 대표 사진들 + 순서 사진들 (이미 올라가 있던 사진은 주소 그대로)
        List<Task<String>> uploads = new ArrayList<>();
        for (int i = 0; i < photoCount; i++) {
            uploads.add(uploadOrKeep(photos.get(i), "combos/" + comboId + "/main_" + stamp + "_" + i + ".jpg"));
        }
        for (int i = 0; i < stepPhotos.size(); i++) {
            uploads.add(uploadOrKeep(stepPhotos.get(i), "combos/" + comboId + "/steps/" + stamp + "_" + (i + 1) + ".jpg"));
        }

        // ② 모두 올라가면 받은 주소로 문서 쓰기 (whenAllSuccess 는 넣은 순서대로 결과를 돌려줌)
        Tasks.<String>whenAllSuccess(uploads).continueWithTask(task -> {
            List<String> urls = task.getResult();
            List<String> photoUrls = new ArrayList<>(urls.subList(0, photoCount));
            List<Map<String, Object>> stepMaps = new ArrayList<>();
            for (int i = 0; i < stepTexts.size(); i++) {
                Map<String, Object> s = new HashMap<>();
                s.put("order", i + 1);
                s.put("text", stepTexts.get(i));
                s.put("photoUrl", urls.get(photoCount + i));
                stepMaps.add(s);
            }

            Map<String, Object> data = new HashMap<>();
            data.put("title", title);
            data.put("mainPhotoUrl", photoUrls.isEmpty() ? "" : photoUrls.get(0));
            data.put("photoUrls", photoUrls);
            data.put("products", productMaps);
            data.put("steps", stepMaps);
            data.put("tags", tags);
            data.put("updatedAt", FieldValue.serverTimestamp());
            if (editId != null) {
                // 수정: 작성자 · 별점 · 저장 수 · 등록 시각은 그대로 두고 내용만 바꿈
                return doc.update(data);
            }
            data.put("authorUid", AppState.user().getUid());
            data.put("authorNickname", AppState.nickname());
            data.put("ratingAvg", 0);
            data.put("ratingCount", 0);
            data.put("saveCount", 0);
            data.put("createdAt", FieldValue.serverTimestamp());
            return doc.set(data);
        }).addOnSuccessListener(unused -> {
            recordFoundStores();
            Ui.toast(this, editId != null ? "조합을 수정했어요" : "조합을 등록했어요");
            Ui.openComboDetail(this, new SavedCombo(comboId, title));
            finish();
        }).addOnFailureListener(e -> {
            setLoading(false);
            Ui.toast(this, "올리지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요");
        });
    }

    /**
     * 새로 넣은 제품 · 구매처를 바꾼 제품을 그 매장의 '발견 매장'으로 기록 (그 매장에서 샀다는 뜻)
     * - 제품 정보 화면의 '최근 10일 발견 매장'이 조합을 올리기만 해도 채워지고, 품절 표시도 풀림
     * - 결과를 기다리지 않음 (실패해도 조합 등록은 그대로)
     */
    @SuppressWarnings("unchecked")
    private void recordFoundStores() {
        for (View row : foundToRecord) {
            if (row.getParent() == null) {
                continue;   // 뺀 제품
            }
            Map<String, Object> product = (Map<String, Object>) row.getTag();
            String productId = text(product, "productId");
            String type = text(product, "storeType");
            if (!productId.isEmpty() && !type.isEmpty()) {
                Db.reportFound(productId, type, text(product, "storeName"), boughtAtOf(product));
            }
        }
        foundToRecord.clear();
    }

    /** 새 사진이면 Storage 에 올리고, 원래 있던 사진이면 주소 그대로, 사진이 없으면 "" */
    private static Task<String> uploadOrKeep(Photos.Item item, String path) {
        if (item == null) {
            return Tasks.forResult("");
        }
        if (item.bytes == null) {
            return Tasks.forResult(item.url);
        }
        return Photos.upload(path, item.bytes);
    }

    private void setLoading(boolean loading) {
        btnSubmit.setEnabled(!loading);
        btnSubmit.setText(loading ? getString(R.string.j_uploading) : (editId != null ? getString(R.string.j_edit_submit) : getString(R.string.btn_register)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
