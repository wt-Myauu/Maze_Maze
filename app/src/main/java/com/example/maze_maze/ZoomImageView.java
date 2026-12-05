package com.example.maze_maze;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * 손가락으로 확대 · 이동할 수 있는 사진 칸 (사진 크게 보기 화면에서 사용, Ui.showPhotoViewer)
 *
 * - 두 손가락으로 벌리기 / 오므리기: 확대 · 축소 (1배 ~ 4배)
 * - 확대한 상태에서 한 손가락으로 끌기: 사진 옮기기
 * - 두 번 톡톡: 2.5배 확대 ↔ 원래 크기
 * - 처음에는 사진 전체가 화면 가운데에 들어오게 맞춤 (fitCenter 와 같음)
 * - 원리: ImageView 의 scaleType 을 MATRIX 로 두고, 확대 · 이동을 Matrix(변환 행렬)로 직접 계산
 */
public class ZoomImageView extends AppCompatImageView {

    private static final float MAX_ZOOM = 4f;
    private static final float DOUBLE_TAP_ZOOM = 2.5f;

    private final Matrix matrix = new Matrix();
    private float baseScale = 1f;      // 사진 전체가 들어오는 배율 (= 1배)
    private float zoom = 1f;           // 지금 몇 배인지 (baseScale 기준)
    private ScaleGestureDetector scaleDetector;
    /** 확대하지 않은 상태에서 좌우로 밀었을 때 (+1: 다음 사진, -1: 이전 사진) */
    private java.util.function.IntConsumer onSwipe;

    public void setOnSwipeListener(java.util.function.IntConsumer listener) {
        onSwipe = listener;
    }
    private GestureDetector gestureDetector;

    public ZoomImageView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public ZoomImageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                zoomBy(detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onScroll(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float dx, float dy) {
                if (zoom > 1f) {
                    matrix.postTranslate(-dx, -dy);
                    keepInside();
                }
                return true;
            }

            @Override
            public boolean onFling(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float vx, float vy) {
                // 확대 안 한 상태에서 옆으로 빠르게 밀면 앞 · 뒤 사진
                if (zoom <= 1.01f && onSwipe != null && Math.abs(vx) > Math.abs(vy) && Math.abs(vx) > 800) {
                    onSwipe.accept(vx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                float target = zoom > 1.01f ? 1f : DOUBLE_TAP_ZOOM;
                zoomBy(target / zoom, e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                return performClick();   // 한 번 톡: 밖에서 정한 동작 (닫기)
            }
        });
    }

    @Override
    public void setImageDrawable(@Nullable Drawable drawable) {
        super.setImageDrawable(drawable);
        fit();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fit();
    }

    /** 사진 전체가 화면 가운데에 들어오게 (1배) */
    private void fit() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || getHeight() == 0 || d.getIntrinsicWidth() <= 0) {
            return;
        }
        float dw = d.getIntrinsicWidth();
        float dh = d.getIntrinsicHeight();
        baseScale = Math.min(getWidth() / dw, getHeight() / dh);
        zoom = 1f;
        matrix.reset();
        matrix.postScale(baseScale, baseScale);
        matrix.postTranslate((getWidth() - dw * baseScale) / 2f, (getHeight() - dh * baseScale) / 2f);
        setImageMatrix(matrix);
    }

    /** factor 배만큼 (fx, fy) 를 중심으로 확대 · 축소 (전체 1 ~ MAX_ZOOM 배 사이로) */
    private void zoomBy(float factor, float fx, float fy) {
        float next = Math.max(1f, Math.min(MAX_ZOOM, zoom * factor));
        factor = next / zoom;
        zoom = next;
        matrix.postScale(factor, factor, fx, fy);
        keepInside();
    }

    /** 사진이 화면 밖으로 밀려나 빈 곳이 생기지 않게 위치를 바로잡음 */
    private void keepInside() {
        Drawable d = getDrawable();
        if (d == null) {
            return;
        }
        RectF r = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        matrix.mapRect(r);
        float dx = 0;
        float dy = 0;
        if (r.width() <= getWidth()) {
            dx = (getWidth() - r.width()) / 2f - r.left;   // 화면보다 작으면 가운데
        } else if (r.left > 0) {
            dx = -r.left;
        } else if (r.right < getWidth()) {
            dx = getWidth() - r.right;
        }
        if (r.height() <= getHeight()) {
            dy = (getHeight() - r.height()) / 2f - r.top;
        } else if (r.top > 0) {
            dy = -r.top;
        } else if (r.bottom < getHeight()) {
            dy = getHeight() - r.bottom;
        }
        matrix.postTranslate(dx, dy);
        setImageMatrix(matrix);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
