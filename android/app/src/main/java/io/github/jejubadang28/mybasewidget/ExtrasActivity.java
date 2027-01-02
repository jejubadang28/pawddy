package io.github.jejubadang28.mybasewidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 부가 기능: 내 위젯(꾸미기·새 위젯 놓기), 알람, 위젯 연결, 새 버전, 업데이트 내역.
 * 사이트 메뉴의 '부가 기능', 앱 아이콘 바로가기(mybasewidget://extras/…), 사이트 '위젯 연결'(mybasewidget://setup)이 여기로 와요.
 */
public class ExtrasActivity extends Activity {
    static final String APK = "https://github.com/jejubadang28/pawddy/releases/download/widget/mybase-widget.apk";
    static final String EXTRA_UPDATE = "update";
    static final String EXTRA_TAB = "tab";   // 예전 알림·위젯이 보내던 값: 1 알람, 2 업데이트 내역

    private LinearLayout box;
    private boolean updBusy;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = Ui.screen(this);
        root.addView(Ui.bar(this, "부가 기능"));
        ScrollView sv = new ScrollView(this);
        box = Ui.col(this);
        box.setPadding(dp(16), 0, dp(16), dp(28));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.foreground = true;
        draw();
        news();
        if (System.currentTimeMillis() - Data.prefs(this).getLong("updCheckAt", 0) > 10 * 60000L) {
            new Thread(() -> {
                Updater.latest(getApplicationContext());
                runOnUiThread(this::draw);
            }).start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        Updater.foreground = false;
    }

    // ---------- 들어온 길 ----------

    private void handle(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(EXTRA_TAB)) {
            int k = intent.getIntExtra(EXTRA_TAB, 0);
            intent.removeExtra(EXTRA_TAB);
            if (k == 2) {
                Data.prefs(this).edit().putBoolean("bannerOff", true).apply();
                startActivity(new Intent(this, LogActivity.class));
            } else if (k == 1) startActivity(new Intent(this, AlarmListActivity.class));
            Render.updateAll(this);
            return;
        }
        if (intent.getBooleanExtra(EXTRA_UPDATE, false)) {
            intent.removeExtra(EXTRA_UPDATE);
            startUpdate(true);
            return;
        }
        Uri d = intent.getData();
        if (d == null || !"mybasewidget".equals(d.getScheme())) return;
        setIntent(new Intent(this, ExtrasActivity.class));   // 화면을 돌려도 다시 하지 않게
        if ("extras".equals(d.getHost())) {
            String what = d.getPath() == null ? "" : d.getPath().replace("/", "");
            if ("alarm".equals(what)) startActivity(new Intent(this, AlarmListActivity.class));
            else if ("pin".equals(what)) pinWidget();
            else if ("pin-tab".equals(what)) pinTab();
            else if ("shots-events".equals(what) && BuildConfig.SHOTS) shotsEvents();
            else if ("widgets".equals(what)) {
                int[] ids = Render.ids(this);
                if (ids.length == 1) edit(ids[0]);
            }
            return;
        }
        // 사이트 '위젯 연결': 드라이브 주소와 이 계정의 위젯 열쇠
        String u = d.getQueryParameter("u"), k = d.getQueryParameter("k"), t = d.getQueryParameter("t");
        boolean okToken = t != null && t.length() >= 32, okKey = k != null && k.length() >= 8;
        if (!Data.validUrl(u) || (!okToken && !okKey)) {
            toast("연결 정보가 올바르지 않아요");
            return;
        }
        // 바로 디스크에 써요(commit). 예전에는 저장되기 전에 앱이 멈춰서 연결이 사라졌어요.
        if (okToken) Data.connectSession(this, u, t);
        else Data.connectKey(this, u, k);
        RefreshJob.schedulePeriodic(this);
        toast("위젯을 연결했어요");
        refreshNow();
    }

    // ---------- 화면 ----------

    private void draw() {
        if (box == null) return;
        box.removeAllViews();
        SharedPreferences p = Data.prefs(this);
        boolean on = Data.connected(this);

        // 포디와 연결 상태
        LinearLayout hero = Ui.row(this);
        hero.addView(Ui.podi(this, R.drawable.podi_sit, 92, "꼬리를 흔드는 포디"));
        LinearLayout hc = Ui.col(this);
        hc.addView(Ui.text(this, "무엇을 해 볼까요?", 18, Ui.INK, true));
        String err = p.getString("err", null);
        String st;
        int stBg, stFg;
        if (!on) { st = "아직 위젯 연결 전이에요"; stBg = Ui.AMBER_BG; stFg = Ui.AMBER; }
        else if (p.getBoolean("busy", false)) { st = "새로 고치는 중…"; stBg = Ui.SAND; stFg = Ui.GREY; }
        else if (err != null) { st = err; stBg = Ui.AMBER_BG; stFg = Ui.AMBER; }
        else { st = "✓ 연결됨" + ago(p.getLong("at", 0)); stBg = Ui.GREEN_BG; stFg = Ui.GREEN; }
        TextView chip = Ui.tag(this, st, stBg, stFg);
        chip.setMaxLines(2);
        chip.setBackground(Ui.round(this, stBg, 14));
        LinearLayout.LayoutParams clp = Ui.wrap(this, 0, 6);
        hc.addView(chip, clp);
        hero.addView(hc, Ui.weight(this, 1, 10));
        box.addView(hero, Ui.full(this, 0));

        box.addView(widgetsCard(), Ui.full(this, 14));

        // 두 열: 알람 · 위젯 연결 / 새 버전 · 업데이트 내역
        String nx = Alarms.nextLine(this);
        View alarm = tile(R.drawable.ic_alarm, Ui.SOFT, "알람", nx.isEmpty() ? "켜 둔 알람이 없어요" : "다음 " + nx, null, null);
        alarm.setOnClickListener(v -> startActivity(new Intent(this, AlarmListActivity.class)));
        String who = p.getString("name", "");
        View link = tile(R.drawable.ic_link, Ui.GREEN_BG, "위젯 연결",
                on ? (who.isEmpty() ? "연결돼 있어요" : who + " 계정으로 연결됨") : "Pawddy 계정으로 위젯을 이어요",
                on ? "지금 새로 고침" : "연결하기", on ? (View.OnClickListener) v -> refreshNow() : v -> connect());
        box.addView(pair(alarm, link), Ui.full(this, 12));

        boolean newer = Updater.newer(this);
        View upd = tile(R.drawable.ic_download, Ui.SAND, "새 버전",
                updBusy ? "새 버전을 받는 중이에요…" : newer ? "새 버전 " + p.getString("updName", "") + "이 있어요" : "최신이에요 · " + version(),
                newer && !updBusy ? "설치" : null, v -> startUpdate(true));
        upd.setOnClickListener(v -> startUpdate(true));
        String[] last = Changes.LOG.length > 0 ? Changes.LOG[0] : new String[]{"", ""};
        View log = tile(R.drawable.ic_note, Ui.SAND, "업데이트 내역", last[0] + (last.length > 1 ? "\n" + last[1] : ""), null, null);
        log.setOnClickListener(v -> startActivity(new Intent(this, LogActivity.class)));
        box.addView(pair(upd, log), Ui.full(this, 12));

        LinearLayout help = Ui.card(this, Ui.SAND);
        help.setElevation(0);
        help.addView(Ui.text(this, "도움말", 14, Ui.INK, true));
        help.addView(Ui.text(this, "• 위젯 칸을 누르면 Pawddy의 그 화면이 열려요. 우리말 칸은 다음 말로 넘어가요.\n"
                + "• 위젯의 연필을 누르거나 위젯을 길게 눌러 설정을 고르면 그 위젯만 꾸며요.\n"
                + "• 앱 아이콘을 꾹 누르면 위젯 꾸미기·알람·새 위젯 놓기로 바로 와요.\n"
                + "• ↻ 를 누르면 바로 새로 고쳐요. 그냥 두면 한 시간쯤마다 새로 고쳐요.", 13, Ui.GREY, false), Ui.full(this, 4));
        box.addView(help, Ui.full(this, 14));

        Button open = Ui.ghost(this, "Pawddy 열기", Ui.INK, Ui.LINE, v -> {
            try { startActivity(MainActivity.open(this, "")); } catch (RuntimeException e) { toast("Pawddy를 열지 못했어요"); }
        });
        box.addView(open, Ui.full(this, 12));
    }

    private String ago(long at) {
        if (at <= 0) return "";
        long m = (System.currentTimeMillis() - at) / 60000L;
        if (m < 1) return " · 방금 새로 고침";
        if (m < 60) return " · " + m + "분 전 새로 고침";
        return " · " + new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREAN).format(new Date(at)) + " 새로 고침";
    }

    /** 내 위젯: 놓은 위젯마다 작은 미리보기 · 이름 · 꾸미기, 그리고 새 위젯 놓기 */
    private View widgetsCard() {
        LinearLayout c = Ui.card(this, 0xFFFFFFFF);
        int[] ids = Render.ids(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.text(this, "내 위젯", 17, Ui.INK, true), Ui.weight(this, 1, 0));
        h.addView(Ui.text(this, ids.length == 0 ? "" : "홈 화면에 " + ids.length + "개", 13, Ui.GREY, false));
        c.addView(h);
        if (ids.length == 0) {
            LinearLayout e = Ui.row(this);
            e.addView(Ui.podi(this, R.drawable.podi_box, 64, "상자 속 포디"));
            e.addView(Ui.text(this, "아직 홈 화면에 놓은 위젯이 없어요. 아래 단추로 놓아 보세요.", 14, Ui.GREY, false), Ui.weight(this, 1, 10));
            c.addView(e, Ui.full(this, 8));
        }
        for (final int id : ids) {
            Config cfg = Config.load(this, id);
            LinearLayout r = Ui.row(this);
            r.setMinimumHeight(dp(72));
            r.addView(mini(cfg), new LinearLayout.LayoutParams(dp(78), dp(64)));
            LinearLayout t = Ui.col(this);
            TextView name = Ui.text(this, cfg.title(), 15, Ui.INK, true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(name);
            List<String> on = new ArrayList<>();
            for (Config.Panel pn : cfg.panels) if (pn.on) on.add(Config.label(pn.s));
            TextView sub = Ui.text(this, (on.isEmpty() ? "칸 없음" : TextUtils.join(" · ", on)) + " · " + Config.TONE_NAMES[Config.clamp(cfg.tone, Config.TONE_NAMES.length)], 13, Ui.GREY, false);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(sub);
            r.addView(t, Ui.weight(this, 1, 12));
            TextView b = Ui.text(this, "꾸미기", 14, Ui.INK, true);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(44));
            b.setPadding(dp(14), 0, dp(14), 0);
            b.setBackground(Ui.round(this, Ui.SOFT, 14));
            b.setClickable(true);
            b.setFocusable(true);
            b.setOnClickListener(v -> edit(id));
            r.addView(b, Ui.wrap(this, 8, 0));
            r.setClickable(true);
            r.setOnClickListener(v -> edit(id));
            c.addView(r, Ui.full(this, 10));
        }
        // 앱처럼 쓰는 위젯: 메모·일정·캘린더를 위젯 안에서 골라 보고, 메모는 체크·쓰기·고치기
        Button tab = Ui.button(this, "＋  앱처럼 쓰는 위젯 놓기", Ui.NAVY, Ui.LIGHT, v -> pinTab());
        c.addView(tab, Ui.full(this, 12));
        TextView tabSub = Ui.text(this, "메모 · 일정 · 캘린더 탭, 아침 읽기 · 일기 바로 가기", 13, Ui.GREY, false);
        c.addView(tabSub, Ui.full(this, 6));
        Button pin = Ui.ghost(this, "＋  칸을 꾸미는 위젯 놓기", Ui.INK, Ui.LINE, v -> pinWidget());
        c.addView(pin, Ui.full(this, 10));
        return c;
    }

    /** 위젯 작은 미리보기: 바탕 색과 켠 칸들(두 열) */
    private View mini(Config cfg) {
        int[] tone = Config.toneColors(cfg.tone, Render.night(this));
        LinearLayout f = Ui.col(this);
        f.setPadding(dp(6), dp(6), dp(6), dp(6));
        f.setBackground(Ui.outline(this, tone[0], Ui.LINE, 1, 14));
        View head = new View(this);
        head.setBackground(Ui.round(this, tone[2], 3));
        f.addView(head, new LinearLayout.LayoutParams(dp(30), dp(5)));
        LinearLayout cols = Ui.row(this);
        cols.setGravity(Gravity.TOP);
        int[] n = new int[2];
        for (Config.Panel pn : cfg.panels) if (pn.on) n[Config.clamp(pn.col, 2)]++;
        for (int k = 0; k < 2; k++) {
            if (n[k] == 0) continue;
            LinearLayout col = Ui.col(this);
            for (int i = 0; i < Math.min(n[k], 3); i++) {
                View cell = new View(this);
                cell.setBackground(Ui.round(this, i == 0 && k == 0 ? Ui.SOFT : tone[1], 3));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
                if (i > 0) lp.topMargin = dp(3);
                col.addView(cell, lp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (k == 1 && n[0] > 0) lp.leftMargin = dp(3);
            cols.addView(col, lp);
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = dp(4);
        f.addView(cols, clp);
        f.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return f;
    }

    /** 두 열 카드 한 줄 */
    private View pair(View a, View b) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.TOP);
        r.setBaselineAligned(false);
        r.addView(a, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(12);
        r.addView(b, lp);
        return r;
    }

    /** 작은 카드: 아이콘 · 제목 · 설명 · (단추) */
    private View tile(int icon, int iconBg, String title, String sub, String btn, View.OnClickListener onBtn) {
        LinearLayout c = Ui.card(this, 0xFFFFFFFF);
        c.setMinimumHeight(dp(150));
        ImageView ic = new ImageView(this);
        ic.setImageResource(icon);
        ic.setScaleType(ImageView.ScaleType.CENTER);
        ic.setBackground(Ui.round(this, iconBg, 12));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        c.addView(ic, new LinearLayout.LayoutParams(dp(38), dp(38)));
        c.addView(Ui.text(this, title, 15, Ui.INK, true), Ui.full(this, 8));
        TextView s = Ui.text(this, sub, 13, Ui.GREY, false);
        s.setMaxLines(3);
        s.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(s, Ui.full(this, 2));
        if (btn != null) {
            TextView b = Ui.text(this, btn, 13, Ui.INK, true);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(40));
            b.setBackground(Ui.round(this, Ui.SAND, 12));
            b.setClickable(true);
            b.setFocusable(true);
            b.setOnClickListener(onBtn);
            c.addView(b, Ui.full(this, 8));
        }
        c.setClickable(true);
        c.setFocusable(true);
        return c;
    }

    // ---------- 하는 일 ----------

    private void edit(int id) {
        startActivity(new Intent(this, SettingsActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
    }

    /** 위젯 연결: Pawddy 를 앱으로 열어 '위젯 연결'을 바로 눌러요(로그인한 계정으로 열쇠를 받아 여기로 돌아와요). */
    private void connect() {
        try {
            Intent i = new Intent(this, MainActivity.class).setAction(Intent.ACTION_VIEW)
                    .setData(Uri.parse(MainActivity.SITE + "index.html?src=twa&connect=widget"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (RuntimeException e) {
            toast("Pawddy를 열지 못했어요");
        }
    }

    private void pinWidget() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (m != null && m.isRequestPinAppWidgetSupported()) {
            // 놓이면 그 위젯 번호를 실어 꾸미기 화면을 열어요
            Intent cb = new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent done = PendingIntent.getActivity(this, 50, cb,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            m.requestPinAppWidget(new ComponentName(this, WidgetProvider.class), null, done);
        } else {
            toast("홈 화면을 길게 눌러 위젯 → Pawddy 위젯을 골라 주세요");
        }
    }

    /** 시험 화면 찍기 전용(BuildConfig.SHOTS): 오늘 날짜로 보기 일정을 폰 자료에 넣어요. 진짜 릴리스에서는 불리지 않아요. */
    private void shotsEvents() {
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            String d = today.toString();
            java.time.LocalTime lt = java.time.LocalTime.now();
            int m = lt.getHour() * 60 + lt.getMinute();
            org.json.JSONArray evs = new org.json.JSONArray();
            // 지금 시각 둘레로 일정을 놓아요(지난 것 · 지금 겹친 두 개 · 다음 · 저녁)
            Object[][] rows = {{"신정 연휴", -1, -1, "red"}, {"겨울방학", -1, -1, "teal"}, {"영어 학원", m - 180, m - 90, "blue"},
                    {"할머니 댁 점심", m - 40, m + 20, "amber"}, {"도서관", m - 10, m + 50, "violet"}, {"병원", m + 85, m + 115, "red"}, {"가족 저녁", m + 240, m + 330, "pink"}};
            int n = 0;
            for (Object[] r : rows) {
                int a = (int) r[1], b = (int) r[2];
                org.json.JSONObject e = new org.json.JSONObject().put("id", "s" + n++).put("title", r[0]).put("date", d).put("color", r[3])
                        .put("repeat", new org.json.JSONObject().put("freq", "none"));
                if (a >= 0 || b >= 0) {
                    a = Math.max(0, Math.min(1438, a));
                    b = Math.max(a + 1, Math.min(1439, b));
                    e.put("start", String.format(java.util.Locale.KOREA, "%02d:%02d", a / 60, a % 60))
                            .put("end", String.format(java.util.Locale.KOREA, "%02d:%02d", b / 60, b % 60)).put("allDay", false);
                } else e.put("allDay", true);
                evs.put(e);
            }
            String[][] dds = {{"수능", "318"}, {"개학", "43"}, {"할머니 생신", "0"}};
            for (String[] x : dds) {
                evs.put(new org.json.JSONObject().put("id", "d" + n++).put("title", x[0]).put("date", today.plusDays(Integer.parseInt(x[1])).toString())
                        .put("color", "blue").put("allDay", true).put("dday", true).put("repeat", new org.json.JSONObject().put("freq", "none")));
            }
            android.content.SharedPreferences p = Data.prefs(this);
            org.json.JSONObject store = Data.parse(p.getString("store", "{}"));
            store.put("events", evs);
            p.edit().putString("store", store.toString()).commit();
            Render.updateAll(this);
        } catch (org.json.JSONException ignored) {
        }
    }

    private void pinTab() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (m != null && m.isRequestPinAppWidgetSupported()) {
            m.requestPinAppWidget(new ComponentName(this, TabWidget.class), null, null);
        } else {
            toast("홈 화면을 길게 눌러 위젯 → Pawddy → '앱처럼'을 골라 주세요");
        }
    }

    /** 지금 바로 드라이브에서 받아 위젯과 이 화면을 고쳐요. */
    private void refreshNow() {
        if (!Data.connected(this)) { connect(); return; }
        final Context app = getApplicationContext();
        Data.prefs(app).edit().putBoolean("busy", true).remove("err").apply();
        Render.updateAll(app);
        draw();
        new Thread(() -> {
            Data.refresh(app);
            Render.updateAll(app);
            runOnUiThread(() -> {
                draw();
                String err = Data.prefs(app).getString("err", null);
                toast(err == null ? "새로 고쳤어요" : err);
            });
        }).start();
    }

    /** 새 버전이 있으면 받아서 설치를 맡겨요(확인 화면은 Updater.UpdateReceiver 가 띄워요). */
    private void startUpdate(final boolean checkFirst) {
        if (updBusy) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls() && Updater.newer(this)) {
            toast("이 앱의 '이 출처 허용'을 켜고 돌아와 주세요");
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException ignored) {
            }
            return;
        }
        updBusy = true;
        draw();
        final Context app = getApplicationContext();
        new Thread(() -> {
            if (checkFirst) Updater.latest(app);
            String err = null;
            boolean go = Updater.newer(app);
            if (go) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.getPackageManager().canRequestPackageInstalls()) go = false;
                else err = Updater.install(app, Updater.canSilent(app));
            }
            final boolean went = go;
            final String e = err;
            runOnUiThread(() -> {
                updBusy = false;
                draw();
                if (e != null) toast("업데이트하지 못했어요: " + e);
                else if (!went && !Updater.newer(ExtrasActivity.this)) toast("최신 버전이에요 (" + version() + ")");
                else if (!went) startUpdate(false);   // 허용 설정으로 보내요
            });
        }).start();
    }

    String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** 업데이트한 뒤 처음 열면 한 번: 새 버전으로 바뀌었어요 */
    private void news() {
        SharedPreferences p = Data.prefs(this);
        long cur = Updater.current(this), seen = p.getLong("seenVer", 0);
        boolean show = p.getBoolean("showNews", false) || (seen > 0 && cur > seen);
        p.edit().putLong("seenVer", cur).putBoolean("showNews", false).apply();
        if (!show) return;
        StringBuilder sb = new StringBuilder();
        String[] e = Changes.LOG[0];
        for (int k = 1; k < e.length; k++) sb.append(sb.length() == 0 ? "" : "\n").append("✦ ").append(e[k]);
        new AlertDialog.Builder(this)
                .setTitle("새 버전으로 바뀌었어요 · " + version())
                .setMessage(sb.toString())
                .setPositiveButton("확인", null)
                .setNeutralButton("전체 내역", (d, w) -> startActivity(new Intent(this, LogActivity.class)))
                .show();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
