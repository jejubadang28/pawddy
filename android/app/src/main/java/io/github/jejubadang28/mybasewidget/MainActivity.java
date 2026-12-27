package io.github.jejubadang28.mybasewidget;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.google.androidbrowserhelper.trusted.LauncherActivity;

/**
 * 앱 아이콘: Pawddy 사이트를 크롬 엔진으로 꽉 찬 화면에 띄워요(Trusted Web Activity).
 * 사이트가 앱 안에서 열린 걸 알도록 주소에 src=twa 를 붙여요(사이트 메뉴에 '부가 기능'이 생겨요).
 * 예전 위젯 앱 첫 화면은 ExtrasActivity(부가 기능)로 옮겼어요.
 */
public class MainActivity extends LauncherActivity {
    static final String SITE = "https://jejubadang28.github.io/pawddy/";

    @Override
    protected Uri getLaunchingUrl() {
        Uri u = super.getLaunchingUrl();
        if (u == null || u.getQueryParameter("src") != null) return u;
        return u.buildUpon().appendQueryParameter("src", "twa").build();
    }

    /** Pawddy 의 그 화면(index.html#hash, 배포된 index.html 이 앱 화면이에요)을 앱으로 열어요. */
    static Intent open(Context c, String hash) {
        String h = hash == null ? "" : hash;
        Intent i = new Intent(c, MainActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(SITE + "index.html?src=twa" + (h.startsWith("#") ? h : "")))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }
}
