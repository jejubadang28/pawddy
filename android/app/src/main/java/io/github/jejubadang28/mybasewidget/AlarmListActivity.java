package io.github.jejubadang28.mybasewidget;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 알람 목록: 다음 기상 알람, 알람마다 켜기·끄기, 학습 계획 알람 한 번에 넣기, 새 알람. */
public class AlarmListActivity extends Activity {
    private LinearLayout box;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = Ui.screen(this);
        LinearLayout bar = Ui.bar(this, "알람");
        ImageButton add = new ImageButton(this);
        add.setImageResource(R.drawable.ic_plus);
        add.setBackground(Ui.round(this, Ui.NAVY, 14));
        add.setContentDescription("새 알람 만들기");
        add.setOnClickListener(v -> startActivity(new Intent(this, AlarmEditActivity.class)));
        bar.addView(add, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        root.addView(bar);
        ScrollView sv = new ScrollView(this);
        box = Ui.col(this);
        box.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 28));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void show() {
        box.removeAllViews();
        Alarms.schedule(this);

        // 다음 기상 알람: 크게, 상자 포디와 함께
        LinearLayout hero = Ui.card(this, 0xFFFFFFFF);
        LinearLayout hr = Ui.row(this);
        LinearLayout ht = Ui.col(this);
        String nx = Alarms.nextLine(this);
        List<Alarms.Alarm> list0 = Alarms.load(this);
        ht.addView(Ui.text(this, "다음 알람", 13, Ui.GREY, false));
        TextView big = Ui.text(this, nx.isEmpty() ? "없어요" : nx, nx.length() > 12 ? 22 : 30, Ui.INK, true);
        ht.addView(big, Ui.full(this, 2));
        if (nx.isEmpty()) ht.addView(Ui.text(this, list0.isEmpty() ? "아직 알람이 없어요. ＋ 로 만들어요." : "켜 둔 알람이 없어요.", 13, Ui.GREY, false), Ui.full(this, 2));
        String q = Alarms.queueLine(this);
        if (q.contains("·")) {
            // 시각마다 따로 예약돼요: 하루 안에 울릴 기상 시각을 다 보여 줘요
            ht.addView(Ui.text(this, "하루 안에 울릴 시각", 12, Ui.GREY, false), Ui.full(this, 8));
            ht.addView(Ui.text(this, q, 14, Ui.INK, false), Ui.full(this, 2));
        }
        hr.addView(ht, Ui.weight(this, 1, 0));
        hr.addView(Ui.podi(this, R.drawable.podi_box, 96, "상자 속 포디"));
        hero.addView(hr);
        box.addView(hero, Ui.full(this, 4));

        // 권한 (정확한 시각 · 잠금 화면 위 전체 화면 · 알림)
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 31 && am != null && !am.canScheduleExactAlarms()) {
            warn("알람이 정확한 시각에 울리려면 '알람 및 리마인더' 허용이 필요해요", "허용하러 가기",
                    new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 34 && nm != null && !nm.canUseFullScreenIntent()) {
            warn("잠금 화면 위에 알람 화면을 띄우려면 '전체 화면 알림' 허용이 필요해요", "허용하러 가기",
                    new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            warn("알람 알림을 보이려면 알림 허용이 필요해요", "알림 켜기",
                    new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }

        List<Alarms.Alarm> list = Alarms.load(this);
        for (final Alarms.Alarm a : list) box.addView(card(a), Ui.full(this, 12));

        LinearLayout info = Ui.card(this, Ui.SAND);
        info.addView(Ui.text(this, "오늘의 문제는 알람 대신 위젯 '오늘 할 때' 칸에 시간이 떠요. Pawddy 캘린더를 보고 그날 빈 시간을 골라요.", 13, Ui.GREY, false));
        box.addView(info, Ui.full(this, 14));

        if (Data.connected(this) && Data.may(Data.prefs(this), "reading")) {
            LinearLayout pre = Ui.card(this, Ui.SOFT);
            pre.addView(Ui.text(this, "학습 계획 알람 한 번에 넣기", 14, Ui.INK, true));
            pre.addView(Ui.text(this, "평일 기상 묶음(05:30 · 06:00 단어 미션 · 06:30 · 07:00 · 07:30 · 07:55 · 08:00 · 08:10), 다이어리 23:30(진동 · 바로 쓰기), 주말 기상 06:00을 만들어요."
                    + (Alarms.hasStudyPreset(this) ? " 이미 넣은 학습 계획 알람은 새로 바꿔요." : ""), 13, Ui.GREY, false), Ui.full(this, 4));
            pre.addView(Ui.button(this, Alarms.hasStudyPreset(this) ? "다시 넣기" : "넣기", Ui.NAVY, Ui.LIGHT, v -> {
                Alarms.addStudyPreset(this);
                Render.updateAll(this);
                show();
                Toast.makeText(this, "학습 계획 알람을 넣었어요", Toast.LENGTH_LONG).show();
            }), Ui.full(this, 8));
            box.addView(pre, Ui.full(this, 14));
        }
        box.addView(Ui.button(this, "＋ 새 알람", Ui.NAVY, Ui.LIGHT, v -> startActivity(new Intent(this, AlarmEditActivity.class))), Ui.full(this, 12));
        box.addView(Ui.text(this, "폰 시계 앱에 맞춰 둔 알람이 있으면 꺼 주세요. 같은 시각에 두 번 울려요.", 12, Ui.GREY, false), Ui.full(this, 10));
    }

    private void warn(String msg, String btn, final Intent go) {
        LinearLayout c = Ui.card(this, Ui.AMBER_BG);
        c.addView(Ui.text(this, msg, 13, Ui.AMBER, false));
        c.addView(Ui.button(this, btn, Ui.NAVY, Ui.LIGHT, v -> {
            try { startActivity(go); } catch (RuntimeException e) { Toast.makeText(this, "설정을 열지 못했어요", Toast.LENGTH_LONG).show(); }
        }), Ui.full(this, 8));
        box.addView(c, Ui.full(this, 10));
    }

    private View card(final Alarms.Alarm a) {
        LinearLayout c = Ui.card(this, 0xFFFFFFFF);
        LinearLayout top = Ui.row(this);
        String when = a.times.length == 1 ? Alarms.hm(a.times[0]) : a.title();
        int dim = 0xFFB3A29B;
        TextView big = Ui.text(this, when, a.times.length == 1 ? 34 : 18, a.on ? Ui.INK : dim, true);
        top.addView(big, Ui.weight(this, 1, 0));
        Switch sw = new Switch(this);
        sw.setChecked(a.on);
        sw.setContentDescription(a.title() + " 켜기");
        sw.setOnCheckedChangeListener((b, on) -> {
            a.on = on;
            Alarms.put(this, a);
            Render.updateAll(this);
            show();
        });
        top.addView(sw);
        c.addView(top);
        if (a.times.length > 1) {
            StringBuilder sb = new StringBuilder();
            for (int m : a.times) sb.append(sb.length() == 0 ? "" : "  ").append(Alarms.hm(m)).append(!"none".equals(a.mission) && m == Plan.missionTime(a) ? "★" : "");
            c.addView(Ui.text(this, sb.toString(), 16, a.on ? Ui.INK : dim, true), Ui.full(this, 6));
        }
        c.addView(Ui.text(this, (a.times.length == 1 ? a.title() + " · " : "") + Alarms.daysText(a.days) + (a.times.length > 1 ? " · " + a.times.length + "개" : ""), 14, Ui.GREY, false), Ui.full(this, 2));
        List<String> ts = new ArrayList<>();
        if (!"none".equals(a.mission)) ts.add((a.times.length > 1 ? "★ " : "") + "미션: " + Alarms.missionName(a.mission));
        if (!"none".equals(a.after)) ts.add("diary".equals(a.after) ? "울리면 바로 쓰기" : "끄면 → " + Alarms.afterName(a.after));
        if (!a.sound && a.vibrate) ts.add("진동만");
        if (a.stopRest) ts.add("일어나면 남은 알람 끄기");
        if (a.wake) ts.add("다시 잠들기 막기");
        if (!"none".equals(a.skip)) ts.add("diary".equals(a.skip) ? "썼으면 안 울려요" : "했으면 안 울려요");
        LinearLayout tagBox = Ui.col(this);
        LinearLayout line = null;
        for (int i = 0; i < ts.size(); i++) {
            if (i % 2 == 0) { line = Ui.row(this); tagBox.addView(line, Ui.full(this, 4)); }
            TextView tg = Ui.tag(this, ts.get(i), Ui.SOFT, 0xFF8A3A34);
            tg.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(tg, Ui.wrap(this, i % 2 == 0 ? 0 : 6, 0));
        }
        c.addView(tagBox, Ui.full(this, 4));
        c.setClickable(true);
        c.setFocusable(true);
        c.setOnClickListener(v -> startActivity(new Intent(this, AlarmEditActivity.class).putExtra("id", a.id)));
        return c;
    }
}
