package io.github.jejubadang28.mybasewidget;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

/**
 * 위젯 목록의 칸을 누르면 잠깐 거쳐 가는 보이지 않는 화면이에요.
 * 사이트의 그 화면을 열거나(hash), 우리말 칸이면 다음 말로 넘겨요.
 */
public class ClickActivity extends Activity {
    static final String EXTRA_HASH = "hash";
    static final String EXTRA_KO = "ko";
    static final String EXTRA_MEMO = "memo";   // 새 위젯 메모 줄: "check" 누르면 체크, "edit" 연필
    static final String EXTRA_AT = "at";
    static final String EXTRA_DONE = "done";
    static final String EXTRA_TEXT = "text";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent in = getIntent();
        String memo = in == null ? null : in.getStringExtra(EXTRA_MEMO);
        if ("check".equals(memo)) {
            // 한 번 누르면 체크만(다시 누르면 풀림). 지우기는 연필 → 꾹 누르기에서만 해요.
            try {
                Data.todoOp(this, new org.json.JSONObject().put("op", "set").put("at", in.getLongExtra(EXTRA_AT, 0))
                        .put("done", !in.getBooleanExtra(EXTRA_DONE, false)));
            } catch (org.json.JSONException ignored) {
            }
            Render.updateAll(this);
            Data.flushTodosLater(this);
            finish();
            return;
        }
        if ("edit".equals(memo)) {
            startActivity(new Intent(this, MemoActivity.class).putExtras(in.getExtras())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            return;
        }
        if (in != null && in.getBooleanExtra(EXTRA_KO, false)) {
            SharedPreferences p = Data.prefs(this);
            p.edit().putInt("koIdx", p.getInt("koIdx", 0) + 1).apply();
            Render.updateAll(this);
        } else {
            String h = in == null ? null : in.getStringExtra(EXTRA_HASH);
            if (h != null && h.startsWith("app:")) {   // 위젯 앱의 알람·업데이트 내역 탭
                startActivity(new Intent(this, ExtrasActivity.class).putExtra(ExtrasActivity.EXTRA_TAB, "app:log".equals(h) ? 2 : 1)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
                return;
            }
            try {
                startActivity(Render.siteIntent(this, h == null ? "" : h));
            } catch (RuntimeException ignored) {
            }
        }
        finish();
    }
}
