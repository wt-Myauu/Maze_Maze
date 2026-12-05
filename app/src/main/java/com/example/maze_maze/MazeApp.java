package com.example.maze_maze;

import android.app.Application;
import android.content.Context;

/**
 * 앱 전체에 하나뿐인 Application (AndroidManifest.xml 의 android:name=".MazeApp")
 * - 화면(Activity)이 없는 곳에서도 글자 리소스를 꺼낼 수 있게 앱 Context 를 보관
 *   예: Db.buyInfo 의 '재료 3개 · 편의점에서 모두 구매' 를 지금 언어로 만들 때
 */
public class MazeApp extends Application {

    private static MazeApp instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    public static Context get() {
        return instance;
    }
}
