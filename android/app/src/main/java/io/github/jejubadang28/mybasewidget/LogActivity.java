package io.github.jejubadang28.mybasewidget;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 업데이트 내역: 날짜별로 묶어서, 맨 위가 지금 버전이에요. */
public class LogActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = Ui.screen(this);
        root.addView(Ui.bar(this, "업데이트 내역"));
        ScrollView sv = new ScrollView(this);
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 28));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        String ver = version();
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, "지금 버전 " + ver, 13, Ui.GREY, false), Ui.weight(this, 1, 0));
        TextView chk = Ui.text(this, "새 버전 찾기", 14, Ui.LINK, true);
        chk.setMinHeight(Ui.dp(this, 44));
        chk.setGravity(Gravity.CENTER_VERTICAL);
        chk.setClickable(true);
        chk.setFocusable(true);
        chk.setOnClickListener(v -> startActivity(new Intent(this, ExtrasActivity.class).putExtra(ExtrasActivity.EXTRA_UPDATE, true)));
        r.addView(chk);
        box.addView(r, Ui.full(this, 0));
        for (int i = 0; i < Changes.LOG.length; i++) {
            String[] e = Changes.LOG[i];
            LinearLayout c = Ui.card(this, 0xFFFFFFFF);
            if (i == 0) c.setBackground(Ui.outline(this, Ui.SURFACE, Ui.LINK, 2, 22));
            LinearLayout h = Ui.row(this);
            h.addView(Ui.text(this, i == 0 ? ver : e[0], 16, Ui.INK, true));
            if (i == 0) h.addView(Ui.tag(this, "지금", Ui.LINK, 0xFFFFFFFF), Ui.wrap(this, 8, 0));
            View sp = new View(this);
            h.addView(sp, Ui.weight(this, 1, 0));
            if (i == 0) h.addView(Ui.text(this, e[0], 12, Ui.GREY, false));
            c.addView(h);
            for (int k = 1; k < e.length; k++) c.addView(Ui.text(this, (i == 0 ? "✦ " : "· ") + e[k], i == 0 ? 14 : 13, i == 0 ? Ui.INK : Ui.GREY, false), Ui.full(this, 4));
            box.addView(c, Ui.full(this, 12));
        }
        box.addView(Ui.text(this, "날짜별로 묶어요. 같은 날 여러 번 바뀌면 한 칸에 모아요.", 12, 0xFF8A7770, false), Ui.full(this, 10));
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
