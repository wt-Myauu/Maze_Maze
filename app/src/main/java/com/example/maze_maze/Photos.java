package com.example.maze_maze;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;

import androidx.core.content.FileProvider;

import com.google.android.gms.tasks.Task;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/**
 * [사진 도우미] 카메라 · 갤러리에서 고른 사진을 줄여서 Firebase Storage 에 올리기까지
 *
 * - 휴대폰 사진은 한 장에 몇 MB 라서 그대로 올리면 느리고 저장 공간을 많이 씀
 *   → 긴 변을 MAX_SIZE 픽셀로 줄이고 JPEG(품질 85)로 다시 저장해서 올림
 * - ImageDecoder 는 사진의 회전 정보(EXIF)도 알아서 반영해 줌
 */
public final class Photos {

    private Photos() {
    }

    /** 올릴 사진의 긴 변 최대 크기 (픽셀) */
    private static final int MAX_SIZE = 1280;

    /** 고른 사진 한 장: 새로 고른 사진은 bytes, 이미 올라가 있던 사진(수정 모드)은 url */
    public static final class Item {
        public final byte[] bytes;
        public final String url;

        public Item(byte[] bytes, String url) {
            this.bytes = bytes;
            this.url = url;
        }

        /** 미리보기 표시: 새 사진은 바이트에서, 올라가 있던 사진은 주소에서 */
        public void showIn(android.widget.ImageView view) {
            if (bytes != null) {
                view.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
            } else {
                Ui.loadPhoto(view, url);
            }
        }
    }

    /** 카메라 · 갤러리 사진(uri) → 줄인 JPEG 바이트 (긴 변 MAX_SIZE) */
    public static byte[] toJpeg(Context context, Uri uri) throws IOException {
        return toJpeg(context, uri, MAX_SIZE);
    }

    /** 카메라 · 갤러리 사진(uri) → 긴 변이 maxSize 이하가 되게 줄인 JPEG 바이트 (프로필 사진은 512) */
    public static byte[] toJpeg(Context context, Uri uri, int maxSize) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(), uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            int w = info.getSize().getWidth();
            int h = info.getSize().getHeight();
            int longSide = Math.max(w, h);
            if (longSide > maxSize) {
                float scale = (float) maxSize / longSide;
                decoder.setTargetSize(Math.round(w * scale), Math.round(h * scale));
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
        return out.toByteArray();
    }

    /** 카메라 앱이 찍은 사진을 저장할 임시 파일 주소 (res/xml/file_paths.xml 의 camera/ 폴더) */
    public static Uri newCameraUri(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), "camera");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("camera 폴더를 만들 수 없어요");
        }
        File file = File.createTempFile("photo_", ".jpg", dir);
        return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
    }

    /** Storage 의 path 에 사진을 올리고 다운로드 주소(문자열)를 돌려줌 */
    public static Task<String> upload(String path, byte[] bytes) {
        StorageReference ref = FirebaseStorage.getInstance().getReference(path);
        StorageMetadata metadata = new StorageMetadata.Builder().setContentType("image/jpeg").build();
        return ref.putBytes(bytes, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        throw task.getException();
                    }
                    return ref.getDownloadUrl();
                })
                .continueWith(task -> task.getResult().toString());
    }

    /** Storage 사진 주소로 그 파일 지우기 (주소가 없거나 지우지 못해도 그냥 넘어감) */
    public static void deleteByUrl(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        try {
            com.google.firebase.storage.FirebaseStorage.getInstance().getReferenceFromUrl(url).delete();
        } catch (IllegalArgumentException ignored) {
            // Storage 주소가 아님
        }
    }

    /**
     * 갤러리 열기
     * - 먼저 휴대폰의 갤러리 앱(삼성 갤러리 · 구글 포토 등)을 엶 (ACTION_PICK, PickFromGallery)
     * - 갤러리 앱이 없는 기기 · 에뮬레이터면 안드로이드 사진 선택기(Photo Picker)로
     * - 둘 다 없으면 토스트만
     */
    public static void openGallery(Context context,
                                   androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> picker,
                                   androidx.activity.result.ActivityResultLauncher<String> gallery) {
        try {
            gallery.launch("image/*");
        } catch (android.content.ActivityNotFoundException e) {
            try {
                picker.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                        .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build());
            } catch (android.content.ActivityNotFoundException e2) {
                Ui.toast(context, "사진을 고를 수 있는 앱이 없어요");
            }
        }
    }

    /**
     * 갤러리 앱에서 사진 한 장 고르기 (ActivityResultContract 직접 만들기)
     * - ACTION_PICK + 사진 저장소 주소 → 휴대폰 기본 갤러리 앱이 열림 (파일 앱 · 문서 화면이 아니라)
     * - 고른 사진 주소(Uri)를 돌려줌, 취소하면 null
     * - 갤러리 앱이 준 주소는 그 사진만 읽을 수 있게 허락된 것이라 따로 저장소 권한이 필요 없음
     */
    public static class PickFromGallery
            extends androidx.activity.result.contract.ActivityResultContract<String, android.net.Uri> {
        @androidx.annotation.NonNull
        @Override
        public android.content.Intent createIntent(@androidx.annotation.NonNull Context context, String mimeType) {
            return new android.content.Intent(android.content.Intent.ACTION_PICK)
                    .setDataAndType(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            mimeType == null ? "image/*" : mimeType);
        }

        @Override
        public android.net.Uri parseResult(int resultCode, android.content.Intent intent) {
            return resultCode == android.app.Activity.RESULT_OK && intent != null ? intent.getData() : null;
        }
    }
}
