package io.github.jejubadang28.mybasewidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 앱처럼 쓰는 위젯. 위쪽 탭(메모·일정·캘린더)을 누르면 가운데 칸만 바뀌고,
 * 아래 두 버튼(아침 읽기·일기 쓰기)은 Pawddy 앱의 그 화면을 열어요.
 * 위젯에서는 누르기와 위아래로 밀기만 돼서(옆으로 밀기는 홈 화면 넘기기) 탭은 눌러서 바꿔요.
 * 크기마다 배치가 달라요: 큰 것(4×4) 전부, 낮은 것(4×2) 탭과 버튼이 위쪽 줄로, 좁은 것(2×2) 메모만.
 * 메모 줄을 누르면 체크만 되고(다시 누르면 풀림), 연필을 누르면 고치기·지우기 창(MemoActivity)이 떠요.
 */
public class TabWidget extends AppWidgetProvider {
    private static final String PKG = "io.github.jejubadang28.mybasewidget";
    static final String A_TAB = PKG + ".TW_TAB";
    static final String A_CAL = PKG + ".TW_CAL";
    static final String A_DAY = PKG + ".TW_DAY";
    static final String A_DV = PKG + ".TW_DV";     // 하루 보기 → 달력으로
    static final String X_ID = "tw_id";
    static final String X_TAB = "tw_tab";
    static final String X_DELTA = "tw_delta";
    static final String X_DAY = "tw_day";

    static final int FULL = 0, COMPACT = 1, SMALL = 2;

    private static final int[] TABS = {R.id.tw_tab0, R.id.tw_tab1, R.id.tw_tab2};
    private static final int[] HTABS = {R.id.tw_htab0, R.id.tw_htab1, R.id.tw_htab2};
    private static final String[] TAB_NAMES = {"메모", "일정", "캘린더"};
    private static final int[] WEEKS = {R.id.tw_w0, R.id.tw_w1, R.id.tw_w2, R.id.tw_w3, R.id.tw_w4, R.id.tw_w5};
    private static final int[] CELL = new int[42], NUM = new int[42], DOT = new int[42];
    private static final String[] WD = {"일", "월", "화", "수", "목", "금", "토"};

    static {
        for (int i = 0; i < 42; i++) {
            CELL[i] = id("tw_c" + i);
            NUM[i] = id("tw_n" + i);
            DOT[i] = id("tw_d" + i);
        }
    }

    /** R.id.tw_c0 … 를 이름으로 찾아요(42칸을 하나하나 적지 않으려고). */
    private static int id(String name) {
        try {
            return R.id.class.getField(name).getInt(null);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    // ---------- 홈 화면이 부르는 곳 ----------

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        updateAll(c);
        RefreshJob.schedulePeriodic(c);
        if (Data.connected(c)) RefreshJob.now(this, c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) {
        update(c, id);
    }

    @Override
    public void onEnabled(Context c) {
        RefreshJob.schedulePeriodic(c);
    }

    @Override
    public void onDisabled(Context c) {
        // 예전 위젯이 남아 있으면 새로 고침은 그대로 둬요
        if (Render.ids(c).length == 0) RefreshJob.cancelAll(c);
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor ed = Data.prefs(c).edit();
        for (int id : ids) ed.remove("tw_tab_" + id).remove("tw_month_" + id).remove("tw_sel_" + id).remove("tw_selOn_" + id).remove("tw_dv_" + id);
        ed.apply();
    }

    @Override
    public void onReceive(Context c, Intent in) {
        super.onReceive(c, in);
        String a = in == null ? null : in.getAction();
        if (a == null) return;
        int id = in.getIntExtra(X_ID, 0);
        SharedPreferences p = Data.prefs(c);
        if (A_TAB.equals(a)) {
            p.edit().putInt("tw_tab_" + id, in.getIntExtra(X_TAB, 0)).putBoolean("tw_dv_" + id, false).apply();
            update(c, id);
        } else if (A_CAL.equals(a)) {
            int delta = in.getIntExtra(X_DELTA, 0);
            LocalDate sel = selected(p, id);
            if (p.getBoolean("tw_dv_" + id, false)) {
                sel = sel.plusDays(delta);   // 하루 보기에서는 하루씩
            } else if (mode(c, id) == COMPACT) {
                // 낮은 위젯은 한 주만 보여서 한 주씩 넘겨요
                sel = sel.plusDays(7L * delta);
            } else {
                LocalDate m = month(p, id).plusMonths(delta);
                LocalDate today = LocalDate.now();
                sel = m.getYear() == today.getYear() && m.getMonth() == today.getMonth() ? today : m;
            }
            setSelected(p, id, sel);
            update(c, id);
        } else if (A_DAY.equals(a)) {
            String d = in.getStringExtra(X_DAY);
            try {
                setSelected(p, id, LocalDate.parse(d));
                p.edit().putBoolean("tw_dv_" + id, true).apply();   // 날짜를 누르면 그날 하루 보기
            } catch (RuntimeException ignored) {
            }
            update(c, id);
        } else if (A_DV.equals(a)) {
            p.edit().putBoolean("tw_dv_" + id, false).apply();
            update(c, id);
        }
    }

    // ---------- 상태(위젯마다): 탭, 보는 달, 고른 날 ----------

    private static LocalDate selected(SharedPreferences p, int id) {
        String today = LocalDate.now().toString();
        // 고른 날은 그날 하루만 기억해요(다음 날이 되면 다시 오늘)
        if (!today.equals(p.getString("tw_selOn_" + id, ""))) return LocalDate.now();
        try {
            return LocalDate.parse(p.getString("tw_sel_" + id, today));
        } catch (RuntimeException e) {
            return LocalDate.now();
        }
    }

    private static LocalDate month(SharedPreferences p, int id) {
        return selected(p, id).withDayOfMonth(1);
    }

    private static void setSelected(SharedPreferences p, int id, LocalDate d) {
        p.edit().putString("tw_sel_" + id, d.toString()).putString("tw_selOn_" + id, LocalDate.now().toString()).apply();
    }

    /** 큰 위젯에서 아래 버튼을 둔 채 캘린더를 그리면 한 주 줄이 몇 dp 쯤 되는지(어림). */
    private static int calRowDp(Context c, int id, SharedPreferences p) {
        int h = Render.heightDp(c, id);
        LocalDate first = selected(p, id).withDayOfMonth(1);
        int weeks = (first.getDayOfWeek().getValue() % 7 + first.lengthOfMonth() + 6) / 7;
        // 여백 18 + 위쪽 줄 44 + 탭 52 + 칸 여백 8 + 아래 버튼 74 + 캘린더 안(여백 8, 달 38, 요일 22, 그날 줄 48)
        int grid = h - 18 - 44 - 52 - 8 - 74 - 8 - 38 - 22 - 48;
        return grid / weeks;
    }

    static int mode(Context c, int id) {
        int w = Render.widthDp(c, id), h = Render.heightDp(c, id);
        if (w < 200) return SMALL;
        if (h < 280) return COMPACT;
        return FULL;
    }

    // ---------- 그리기 ----------

    static int[] ids(Context c) {
        int[] ids = AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, TabWidget.class));
        return ids == null ? new int[0] : ids;
    }

    static void updateAll(Context c) {
        int[] ids = ids(c);
        if (ids.length == 0) return;
        for (int id : ids) update(c, id);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            m.notifyAppWidgetViewDataChanged(ids, R.id.tw_memo_list);
            m.notifyAppWidgetViewDataChanged(ids, R.id.tw_sched_list);
        }
    }

    static void update(Context c, int id) {
        try {
            AppWidgetManager.getInstance(c).updateAppWidget(id, build(c, id));
        } catch (RuntimeException ignored) {
            // 한 위젯이 실패해도 다른 위젯은 그려요
        }
    }

    static RemoteViews build(Context c, int id) {
        Colors col = new Colors(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.tab_widget);
        SharedPreferences p = Data.prefs(c);
        boolean on = Data.connected(c);
        int mode = mode(c, id);
        int tab = mode == SMALL ? 0 : Math.max(0, Math.min(2, p.getInt("tw_tab_" + id, 0)));
        boolean calOk = Rows.allowed(p, "sched");
        if (!calOk && tab != 0) tab = 0;
        JSONObject store = Data.parse(p.getString("store", "{}"));
        LocalDate today = LocalDate.now();

        // 위쪽 줄
        boolean headTabs = mode == COMPACT && calOk;
        v.setViewVisibility(R.id.tw_face, headTabs ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tw_date, headTabs ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tw_htabs, headTabs ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_tabs, mode == FULL && calOk ? View.VISIBLE : View.GONE);
        // 아래 두 버튼은 큰 위젯에서. 캘린더가 너무 납작해지면(한 주 줄 34dp 아래) 버튼을 위쪽 줄 아이콘으로 올려요.
        boolean launchRow = mode == FULL && !(tab == 2 && (p.getBoolean("tw_dv_" + id, false) || calRowDp(c, id, p) < 34));
        boolean canRead = Data.may(p, "reading"), canDiary = Data.may(p, "diary");
        if (!canRead && !canDiary) launchRow = false;
        boolean icons = !launchRow && mode != SMALL && on;
        v.setViewVisibility(R.id.tw_launch, launchRow && on ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_read, canRead ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_diary, canDiary ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_read_s, icons && canRead ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_diary_s, icons && canDiary ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_brand, mode == FULL && !icons ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_wdays, mode == COMPACT ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tw_day_t, mode == COMPACT ? View.GONE : View.VISIBLE);   // 낮은 위젯은 그날 일정 한 줄만
        v.setViewVisibility(R.id.tw_add_s, mode != FULL && tab == 0 && on ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_refresh, mode == SMALL ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tw_memo_head, mode == FULL ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.tw_date, mode == SMALL && on && !p.getBoolean("busy", false) && p.getString("err", null) == null
                ? today.getDayOfMonth() + "일 (" + WD[today.getDayOfWeek().getValue() % 7] + ")" : status(p, on, today));

        for (int k = 0; k < 3; k++) {
            tabStyle(v, col, TABS[k], k, k == tab);
            tabStyle(v, col, HTABS[k], k, k == tab);
            final int kk = k;
            PendingIntent pi = broadcast(c, A_TAB, id, "tab/" + k, i -> i.putExtra(X_TAB, kk));
            v.setOnClickPendingIntent(TABS[k], pi);
            v.setOnClickPendingIntent(HTABS[k], pi);
        }

        // 가운데 칸
        v.setViewVisibility(R.id.tw_msg, on ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tw_memo, on && tab == 0 ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_sched, on && tab == 1 ? View.VISIBLE : View.GONE);
        boolean dv = tab == 2 && p.getBoolean("tw_dv_" + id, false) && mode != SMALL;
        v.setViewVisibility(R.id.tw_cal, on && tab == 2 && !dv ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_dayv, on && dv ? View.VISIBLE : View.GONE);
        if (!on) {
            v.setTextViewText(R.id.tw_msg, "눌러서 위젯을 Pawddy 계정에 연결해 주세요");
            v.setOnClickPendingIntent(R.id.tw_msg, activity(c, new Intent(c, ExtrasActivity.class)));
        } else if (tab == 0) {
            memo(c, v, col, id, store);
        } else if (tab == 1) {
            sched(c, v, id, store, today);
        } else {
            if (dv) dayView(c, v, col, id, p, store, today);
            else calendar(c, v, col, id, p, store, today, mode == COMPACT);
        }

        // 아침 읽기 · 일기 쓰기 (누르면 앱 그 화면)
        launch(c, v, col, p, store, today);

        // 위쪽 줄 누르기
        PendingIntent home = activity(c, MainActivity.open(c, ""));
        v.setOnClickPendingIntent(R.id.tw_face, home);
        v.setOnClickPendingIntent(R.id.tw_brand, home);
        v.setOnClickPendingIntent(R.id.tw_date, home);
        Intent rf = new Intent(c, WidgetProvider.class).setAction(WidgetProvider.ACTION_REFRESH)
                .setData(Uri.parse("pawddy-tw://refresh/" + id));
        v.setOnClickPendingIntent(R.id.tw_refresh, on
                ? PendingIntent.getBroadcast(c, 0, rf, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)
                : activity(c, new Intent(c, ExtrasActivity.class)));
        PendingIntent add = activity(c, new Intent(c, MemoActivity.class).putExtra(X_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK).setData(Uri.parse("pawddy-tw://memo/new/" + id)));
        v.setOnClickPendingIntent(R.id.tw_memo_add, add);
        v.setOnClickPendingIntent(R.id.tw_add_s, add);
        return v;
    }

    private static String status(SharedPreferences p, boolean on, LocalDate today) {
        if (!on) return "아직 연결 안 됨";
        if (p.getBoolean("busy", false)) return "새로 고치는 중…";
        String err = p.getString("err", null);
        if (err != null) return err;
        return today.getMonthValue() + "월 " + today.getDayOfMonth() + "일 (" + WD[today.getDayOfWeek().getValue() % 7] + ")";
    }

    private static void tabStyle(RemoteViews v, Colors col, int tv, int k, boolean on) {
        SpannableString s = new SpannableString(TAB_NAMES[k]);
        if (on) s.setSpan(new StyleSpan(Typeface.BOLD), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setTextViewText(tv, s);
        v.setInt(tv, "setBackgroundResource", on ? R.drawable.tw_tab_on : 0);
        col.text(v, tv, on ? R.color.tw_accent : R.color.w_muted);
        v.setContentDescription(tv, TAB_NAMES[k] + (on ? ", 보는 중" : " 보기"));
    }

    // ---------- 메모 ----------

    private static void memo(Context c, RemoteViews v, Colors col, int id, JSONObject store) {
        JSONArray all = Data.todos(store);
        int open = 0;
        for (int i = 0; i < all.length(); i++) if (!all.optJSONObject(i).optBoolean("done")) open++;
        v.setTextViewText(R.id.tw_memo_t, open > 0 ? "메모 " + open + "개" : "메모");
        v.setEmptyView(R.id.tw_memo_list, R.id.tw_memo_empty);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true).setViewTypeCount(1);
            for (int i = 0; i < all.length(); i++) {
                JSONObject t = all.optJSONObject(i);
                b.addItem(t.optLong("at") != 0 ? t.optLong("at") : -1 - i, memoRow(c, col, id, t));
            }
            v.setRemoteAdapter(R.id.tw_memo_list, b.build());
        } else {
            v.setRemoteAdapter(R.id.tw_memo_list, service(c, id, "memo"));
        }
        v.setPendingIntentTemplate(R.id.tw_memo_list, PendingIntent.getActivity(c, 0,
                new Intent(c, ClickActivity.class).setData(Uri.parse("pawddy-tw://memo/" + id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
    }

    static RemoteViews memoRow(Context c, Colors col, int id, JSONObject t) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.tw_memo_row);
        boolean done = t.optBoolean("done");
        String text = t.optString("text");
        SpannableString s = new SpannableString(text);
        if (done) s.setSpan(new StrikethroughSpan(), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        r.setTextViewText(R.id.tw_mtext, s);
        col.text(r, R.id.tw_mtext, done ? R.color.w_muted : R.color.w_ink);
        r.setImageViewResource(R.id.tw_mcheck, done ? R.drawable.w_check_paw : R.drawable.w_check_open);
        r.setContentDescription(R.id.tw_mrow, text + (done ? ", 체크함. 누르면 풀어요" : ", 누르면 체크"));
        r.setContentDescription(R.id.tw_medit, text + " 고치기");
        Intent check = new Intent().putExtra(ClickActivity.EXTRA_MEMO, "check").putExtra(X_ID, id)
                .putExtra(ClickActivity.EXTRA_AT, t.optLong("at")).putExtra(ClickActivity.EXTRA_DONE, done);
        Intent edit = new Intent().putExtra(ClickActivity.EXTRA_MEMO, "edit").putExtra(X_ID, id)
                .putExtra(ClickActivity.EXTRA_AT, t.optLong("at")).putExtra(ClickActivity.EXTRA_DONE, done)
                .putExtra(ClickActivity.EXTRA_TEXT, text);
        r.setOnClickFillInIntent(R.id.tw_mrow, check);
        r.setOnClickFillInIntent(R.id.tw_medit, edit);
        return r;
    }

    // ---------- 일정 ----------

    static List<Object[]> schedRows(JSONObject store, LocalDate today) {
        List<Object[]> out = new ArrayList<>();
        JSONArray evs = store.optJSONArray("events");
        if (evs == null || evs.length() == 0) return out;   // 일정이 하나도 없으면 '다가오는 일정이 없어요'
        for (int n = 0; n <= 45 && out.size() < 12; n++) {
            LocalDate d = today.plusDays(n);
            List<JSONObject> list = Rows.eventsOn(evs, d);
            if (list.isEmpty() && n > 0) continue;
            String title = (n == 0 ? "오늘 · " : n == 1 ? "내일 · " : "") + Rows.md(d);
            out.add(new Object[]{title, Rows.dayBody(list)});
        }
        return out;
    }

    static RemoteViews schedRow(Context c, Object[] row) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.tw_sched_row);
        r.setTextViewText(R.id.tw_stitle, (String) row[0]);
        r.setTextViewText(R.id.tw_sbody, (CharSequence) row[1]);
        r.setOnClickFillInIntent(R.id.tw_srow, new Intent().putExtra(ClickActivity.EXTRA_HASH, "#calendar"));
        return r;
    }

    private static void sched(Context c, RemoteViews v, int id, JSONObject store, LocalDate today) {
        v.setEmptyView(R.id.tw_sched_list, R.id.tw_sched_empty);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(false).setViewTypeCount(1);
            List<Object[]> rows = schedRows(store, today);
            for (int i = 0; i < rows.size(); i++) b.addItem(i, schedRow(c, rows.get(i)));
            v.setRemoteAdapter(R.id.tw_sched_list, b.build());
        } else {
            v.setRemoteAdapter(R.id.tw_sched_list, service(c, id, "sched"));
        }
        v.setPendingIntentTemplate(R.id.tw_sched_list, PendingIntent.getActivity(c, 0,
                new Intent(c, ClickActivity.class).setData(Uri.parse("pawddy-tw://sched/" + id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
    }

    // ---------- 하루 보기 (캘린더에서 날짜를 누르면, 1/2) ----------

    private static final int[] HR = new int[24], BLK = new int[8], BLKBG = new int[8], BLKAC = new int[8], BLKT = new int[8];
    private static final int[] ALL = {R.id.tw_all0, R.id.tw_all1}, ALLBG = {R.id.tw_allbg0, R.id.tw_allbg1},
            ALLAC = {R.id.tw_allac0, R.id.tw_allac1}, ALLT = {R.id.tw_allt0, R.id.tw_allt1};

    static {
        for (int i = 0; i < 24; i++) HR[i] = id("tw_hr" + i);
        for (int i = 0; i < 8; i++) {
            BLK[i] = id("tw_blk" + i);
            BLKBG[i] = id("tw_blkbg" + i);
            BLKAC[i] = id("tw_blkac" + i);
            BLKT[i] = id("tw_blkt" + i);
        }
    }

    /** 사이트 일정 색(style.css .cl-*): {낮 선, 낮 글, 낮 바탕, 밤 선, 밤 글, 밤 바탕} */
    private static int[] evColor(String name) {
        switch (name == null ? "" : name) {
            case "teal": return new int[]{0xFF0F7B5F, 0xFF0B6A52, 0xFFE2F3EE, 0xFF5BB974, 0xFF81C995, 0xFF3A4A3A};
            case "amber": return new int[]{0xFFB26A00, 0xFF8A5200, 0xFFFCF0DC, 0xFFFCAD52, 0xFFFDC77E, 0xFF5A452F};
            case "red": return new int[]{0xFFC5221F, 0xFFA8201C, 0xFFFCE8E6, 0xFFF28B82, 0xFFF6AEA9, 0xFF573B39};
            case "violet": return new int[]{0xFF7B4FD6, 0xFF6638C2, 0xFFEFE9FB, 0xFFC58AF9, 0xFFD7AEFB, 0xFF4B3D54};
            case "pink": return new int[]{0xFFC2307A, 0xFFA62468, 0xFFFBE7F1, 0xFFFF8BCB, 0xFFFDB4DC, 0xFF5A3C4C};
            default: return new int[]{0xFF1A66C4, 0xFF1559B0, 0xFFE8F0FC, 0xFF8AB4F8, 0xFFAECBFA, 0xFF3D4656};
        }
    }

    private static int minOf(String hm) {
        try {
            String[] x = hm.split(":");
            return Integer.parseInt(x[0].trim()) * 60 + Integer.parseInt(x[1].trim().substring(0, 2));
        } catch (RuntimeException e) {
            return -1;
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.S)   // 칸 크기 바꾸기(setViewLayout*)는 안에서 SDK 31 이상일 때만 불러요
    private static void dayView(Context c, RemoteViews v, Colors col, int id, SharedPreferences p, JSONObject store, LocalDate today) {
        LocalDate sel = selected(p, id);
        JSONArray evs = store.optJSONArray("events");
        if (evs == null) evs = new JSONArray();
        List<JSONObject> list = Rows.eventsOn(evs, sel), alls = new ArrayList<>(), timed = new ArrayList<>();
        for (JSONObject e : list) (Rows.allDay(e) ? alls : timed).add(e);
        String wd = WD[sel.getDayOfWeek().getValue() % 7];
        v.setTextViewText(R.id.tw_dv_t, sel.getMonthValue() + "월 " + sel.getDayOfMonth() + "일 " + wd + (sel.equals(today) ? " · 오늘" : ""));
        v.setOnClickPendingIntent(R.id.tw_dv_back, broadcast(c, A_DV, id, "dv/back", i -> { }));
        v.setOnClickPendingIntent(R.id.tw_dv_prev, broadcast(c, A_CAL, id, "dv/-1", i -> i.putExtra(X_DELTA, -1)));
        v.setOnClickPendingIntent(R.id.tw_dv_next, broadcast(c, A_CAL, id, "dv/1", i -> i.putExtra(X_DELTA, 1)));
        PendingIntent openDay = activity(c, MainActivity.open(c, "#calendar-" + sel));

        // 종일: 띠 두 개까지, 더 있으면 '종일 +N개'
        for (int i = 0; i < 2; i++) {
            boolean show = i < alls.size();
            v.setViewVisibility(ALL[i], show ? View.VISIBLE : View.GONE);
            if (!show) continue;
            JSONObject e = alls.get(i);
            int[] k = evColor(e.optString("color"));
            v.setTextViewText(ALLT[i], e.optString("title"));
            col.pair(v, ALLT[i], "setTextColor", k[1], k[4]);
            col.pair(v, ALLBG[i], "setColorFilter", k[2], k[5]);
            col.pair(v, ALLAC[i], "setColorFilter", k[0], k[3]);
            v.setContentDescription(ALL[i], e.optString("title") + ", 종일");
            v.setOnClickPendingIntent(ALL[i], openDay);
        }
        v.setViewVisibility(R.id.tw_dv_more, alls.size() > 2 ? View.VISIBLE : View.GONE);
        if (alls.size() > 2) v.setTextViewText(R.id.tw_dv_more, "종일 일정 " + (alls.size() - 2) + "개 더");

        boolean none = timed.isEmpty();
        v.setViewVisibility(R.id.tw_dv_empty, none && alls.isEmpty() ? View.VISIBLE : View.GONE);
        boolean grid = !none && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        v.setViewVisibility(R.id.tw_dv_hours, grid ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_dv_list, !none && !grid ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tw_dv_now, View.GONE);
        for (int i = 0; i < 8; i++) v.setViewVisibility(BLK[i], View.GONE);
        if (none) return;
        if (!grid) {
            // 안드로이드 11 이하: 위젯 칸 크기를 코드로 못 바꿔서 글 목록으로
            StringBuilder sb = new StringBuilder();
            for (JSONObject e : timed) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(e.optString("start")).append(e.optString("end").isEmpty() ? "" : "–" + e.optString("end")).append("  ").append(e.optString("title"));
            }
            v.setTextViewText(R.id.tw_dv_list, sb);
            v.setOnClickPendingIntent(R.id.tw_dv_list, openDay);
            return;
        }

        // 시간 범위: 첫 일정 시작 ~ 마지막 일정 끝(오늘이면 지금 포함), 적어도 4시간. 칸 높이에 맞춰 한 시간 높이를 정해요
        int n = timed.size();
        int[] st = new int[n], en = new int[n], lane = new int[n], lanes = new int[n];
        int first = 24 * 60, last = 0;
        for (int i = 0; i < n; i++) {
            st[i] = Math.max(0, minOf(timed.get(i).optString("start")));
            int e = minOf(timed.get(i).optString("end"));
            en[i] = e > st[i] ? e : Math.min(st[i] + 60, 24 * 60);
            first = Math.min(first, st[i]);
            last = Math.max(last, en[i]);
        }
        int nowMin = java.time.LocalTime.now().getHour() * 60 + java.time.LocalTime.now().getMinute();
        boolean isToday = sel.equals(today);
        int h0 = first / 60, h1 = (last + 59) / 60;
        if (isToday && nowMin >= h0 * 60 - 120 && nowMin <= h1 * 60 + 120) {
            h0 = Math.min(h0, nowMin / 60);
            h1 = Math.max(h1, nowMin / 60 + 1);
        }
        while (h1 - h0 < 4) {
            if (h1 < 24) h1++;
            else h0--;
        }
        int span = h1 - h0;
        float avail = Render.heightDp(c, id) - 18 - 44 - 52 - 8 - 8 - 40 - Math.min(2, alls.size()) * 31 - (alls.size() > 2 ? 20 : 0) - 4;
        float ph = Math.max(12f, Math.min(44f, avail / span));
        int every = ph >= 20 ? 1 : 2;
        for (int i = 0; i < 24; i++) {
            boolean show = i < span;
            v.setViewVisibility(HR[i], show ? View.VISIBLE : View.GONE);
            if (!show) continue;
            v.setViewLayoutHeight(HR[i], ph, TypedValue.COMPLEX_UNIT_DIP);
            v.setTextViewText(HR[i], i % every == 0 ? (h0 + i) + "시" : "");
        }
        // 겹치는 일정은 나란히 (시작 순서)
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> st[a] != st[b] ? st[a] - st[b] : en[b] - en[a]);
        List<Integer> group = new ArrayList<>();
        int gEnd = -1;
        for (int q = 0; q <= n; q++) {
            int i = q < n ? order[q] : -1;
            if (q == n || (!group.isEmpty() && st[i] >= gEnd)) {
                List<Integer> ends = new ArrayList<>();
                for (int g : group) {
                    int k = 0;
                    while (k < ends.size() && ends.get(k) > st[g]) k++;
                    if (k == ends.size()) ends.add(en[g]);
                    else ends.set(k, en[g]);
                    lane[g] = k;
                }
                for (int g : group) lanes[g] = ends.size();
                group.clear();
                gEnd = -1;
            }
            if (q < n) {
                group.add(i);
                gEnd = Math.max(gEnd, en[i]);
            }
        }
        float left = 32f, usable = Math.max(120f, Render.widthDp(c, id) - 20 - 12 - left - 2);
        int shown = 0;
        for (int q = 0; q < n && shown < 8; q++) {
            int i = order[q], b = shown++;
            JSONObject e = timed.get(i);
            int[] k = evColor(e.optString("color"));
            float top = (st[i] - h0 * 60) / 60f * ph, h = Math.max(22f, (en[i] - st[i]) / 60f * ph - 2f);
            float w = usable / lanes[i];
            v.setViewVisibility(BLK[b], View.VISIBLE);
            v.setViewLayoutMargin(BLK[b], RemoteViews.MARGIN_TOP, top + 1f, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutMargin(BLK[b], RemoteViews.MARGIN_START, left + lane[i] * w, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutWidth(BLK[b], w - 3f, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutHeight(BLK[b], h, TypedValue.COMPLEX_UNIT_DIP);
            String title = e.optString("title"), time = e.optString("start") + (e.optString("end").isEmpty() ? "" : "–" + e.optString("end"));
            boolean tall = h >= 40f;
            SpannableString s = new SpannableString(title + (tall ? "\n" + time : "  " + e.optString("start")));
            s.setSpan(new StyleSpan(Typeface.BOLD), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new android.text.style.RelativeSizeSpan(0.86f), title.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(BLKT[b], s);
            v.setInt(BLKT[b], "setMaxLines", tall ? Math.max(2, (int) (h / 19f)) : 1);
            v.setViewPadding(BLKT[b], dp(c, 8), dp(c, tall ? 3 : Math.max(0, (int) ((h - 18f) / 2f))), dp(c, 4), 0);
            col.pair(v, BLKT[b], "setTextColor", k[1], k[4]);
            col.pair(v, BLKBG[b], "setColorFilter", k[2], k[5]);
            col.pair(v, BLKAC[b], "setColorFilter", k[0], k[3]);
            v.setContentDescription(BLK[b], title + ", " + time);
            v.setOnClickPendingIntent(BLK[b], openDay);
        }
        if (isToday && nowMin >= h0 * 60 && nowMin <= h1 * 60) {
            v.setViewVisibility(R.id.tw_dv_now, View.VISIBLE);
            v.setViewLayoutMargin(R.id.tw_dv_now, RemoteViews.MARGIN_TOP, (nowMin - h0 * 60) / 60f * ph - 5f, TypedValue.COMPLEX_UNIT_DIP);
        }
    }

    private static int dp(Context c, int x) {
        return Math.round(x * c.getResources().getDisplayMetrics().density);
    }

    // ---------- 캘린더 ----------

    private static void calendar(Context c, RemoteViews v, Colors col, int id, SharedPreferences p,
                                 JSONObject store, LocalDate today, boolean weekOnly) {
        JSONArray evs = store.optJSONArray("events");
        if (evs == null) evs = new JSONArray();
        LocalDate sel = selected(p, id), first = sel.withDayOfMonth(1);
        int lead = first.getDayOfWeek().getValue() % 7;              // 일요일 0
        LocalDate start = first.minusDays(lead);
        int weeks = (lead + first.lengthOfMonth() + 6) / 7;
        int selRow = (int) java.time.temporal.ChronoUnit.DAYS.between(start, sel) / 7;
        v.setTextViewText(R.id.tw_cal_t, first.getYear() + "년 " + first.getMonthValue() + "월");
        v.setContentDescription(R.id.tw_cal_prev, weekOnly ? "지난주" : "지난달");
        v.setContentDescription(R.id.tw_cal_next, weekOnly ? "다음 주" : "다음 달");
        v.setOnClickPendingIntent(R.id.tw_cal_prev, broadcast(c, A_CAL, id, "cal/-1", i -> i.putExtra(X_DELTA, -1)));
        v.setOnClickPendingIntent(R.id.tw_cal_next, broadcast(c, A_CAL, id, "cal/1", i -> i.putExtra(X_DELTA, 1)));
        for (int r = 0; r < 6; r++) {
            boolean show = weekOnly ? r == selRow : r < weeks;
            v.setViewVisibility(WEEKS[r], show ? View.VISIBLE : View.GONE);
        }
        for (int i = 0; i < 42; i++) {
            LocalDate d = start.plusDays(i);
            boolean in = d.getMonth() == first.getMonth(), isSel = d.equals(sel), isToday = d.equals(today);
            int dow = d.getDayOfWeek().getValue() % 7;
            SpannableString num = new SpannableString(String.valueOf(d.getDayOfMonth()));
            if (isToday || isSel) num.setSpan(new StyleSpan(Typeface.BOLD), 0, num.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(NUM[i], num);
            col.text(v, NUM[i], isSel ? R.color.tw_on_accent : !in ? R.color.tw_other
                    : dow == 0 ? R.color.tw_sun : dow == 6 ? R.color.tw_sat : R.color.w_ink);
            v.setInt(NUM[i], "setBackgroundResource", isSel ? R.drawable.tw_sel : isToday ? R.drawable.tw_today : 0);
            int n = in ? Rows.eventsOn(evs, d).size() : 0;
            v.setTextViewText(DOT[i], n == 0 ? "" : n == 1 ? "●" : n == 2 ? "● ●" : "● ● ●");
            v.setContentDescription(CELL[i], d.getMonthValue() + "월 " + d.getDayOfMonth() + "일" + (n > 0 ? ", 일정 " + n + "개" : ""));
            final String ds = d.toString();
            v.setOnClickPendingIntent(CELL[i], broadcast(c, A_DAY, id, "day/" + ds, x -> x.putExtra(X_DAY, ds)));
        }
        List<JSONObject> list = Rows.eventsOn(evs, sel);
        v.setTextViewText(R.id.tw_day_t, sel.getMonthValue() + "월 " + sel.getDayOfMonth() + "일 (" + WD[sel.getDayOfWeek().getValue() % 7] + ")"
                + (list.isEmpty() ? "" : " · 일정 " + list.size() + "개"));
        StringBuilder sb = new StringBuilder();
        for (JSONObject e : list) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(Rows.allDay(e) ? "종일" : e.optString("start")).append(" ").append(e.optString("title"));
        }
        v.setTextViewText(R.id.tw_day_x, list.isEmpty() ? "일정 없어요" : sb.toString());
        v.setOnClickPendingIntent(R.id.tw_day, activity(c, MainActivity.open(c, "#calendar")));
    }

    // ---------- 아침 읽기 · 일기 쓰기 ----------

    private static void launch(Context c, RemoteViews v, Colors col, SharedPreferences p, JSONObject store, LocalDate today) {
        String t = today.toString();
        JSONObject days = Data.parse(p.getString("days", "{}"));
        JSONObject day = days.optJSONObject(t);
        JSONObject marks = store.optJSONObject("marks");
        JSONObject mk = marks == null ? null : marks.optJSONObject(t);
        boolean read = mk != null && mk.optBoolean("done");
        String rs;
        if (read) rs = "다 읽었어요";
        else if (day != null) {
            int n = day.optInt("nArt"), m = day.optInt("mins");
            rs = n > 0 ? n + "편" + (m > 0 ? " · 약 " + m + "분" : "") : "오늘 글이 있어요";
        } else rs = "아직 없어요";
        v.setTextViewText(R.id.tw_read_sub, rs);
        col.text(v, R.id.tw_read_sub, read ? R.color.tw_ok : R.color.w_muted);

        String dd = AlarmReceiver.diaryDate();
        JSONObject diary = store.optJSONObject("diary");
        JSONObject e = diary == null ? null : diary.optJSONObject(dd);
        String mood = e == null ? "" : e.optString("mood");
        boolean wrote = e != null && (!e.optString("text").trim().isEmpty() || !mood.isEmpty());
        String label = "";
        for (String[] m : Moods.ALL) if (m[0].equals(mood)) label = m[2];
        v.setTextViewText(R.id.tw_diary_sub, wrote ? "썼어요" + (label.isEmpty() ? "" : " · " + label) : "오늘 아직");
        v.setImageViewResource(R.id.tw_diary_ic, wrote ? R.drawable.podi_face : R.drawable.tw_ic_pen);

        PendingIntent pr = activity(c, MainActivity.open(c, "#read-" + t));
        PendingIntent pd = activity(c, MainActivity.open(c, "#diary-" + dd));
        v.setOnClickPendingIntent(R.id.tw_read, pr);
        v.setOnClickPendingIntent(R.id.tw_read_s, pr);
        v.setOnClickPendingIntent(R.id.tw_diary, pd);
        v.setOnClickPendingIntent(R.id.tw_diary_s, pd);
        v.setContentDescription(R.id.tw_read, "아침 읽기, " + rs);
        v.setContentDescription(R.id.tw_diary, "일기 쓰기, " + (wrote ? "썼어요" : "오늘 아직"));
    }

    // ---------- 도움 ----------

    interface Extra {
        void put(Intent i);
    }

    /** 위젯 안에서만 바뀌는 누르기(탭, 달 넘기기, 날짜). 주소(data)가 달라야 서로 다른 누르기로 알아요. */
    private static PendingIntent broadcast(Context c, String action, int id, String key, Extra extra) {
        Intent i = new Intent(c, TabWidget.class).setAction(action).putExtra(X_ID, id)
                .setData(Uri.parse("pawddy-tw://" + id + "/" + key));
        extra.put(i);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent activity(Context c, Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Intent service(Context c, int id, String kind) {
        Intent s = new Intent(c, TabService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(TabService.EXTRA_KIND, kind);
        s.setData(Uri.parse(s.toUri(Intent.URI_INTENT_SCHEME)));
        return s;
    }

    /** 글자 색: 안드로이드 12 이상은 낮·밤 색을 둘 다 넘겨서, 밤 모드가 바뀌면 저절로 바뀌어요. */
    static final class Colors {
        private final Context day, night, now;
        private final Map<Integer, int[]> cache = new HashMap<>();

        Colors(Context c) {
            now = c;
            Configuration d = new Configuration(c.getResources().getConfiguration()), n = new Configuration(d);
            d.uiMode = (d.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
            n.uiMode = (n.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
            day = c.createConfigurationContext(d);
            night = c.createConfigurationContext(n);
        }

        /** 낮·밤 색 한 쌍을 메서드(setTextColor, setColorFilter 등)에 넘겨요. 안드로이드 11 이하는 지금 모드 색만. */
        void pair(RemoteViews v, int view, String method, int dayColor, int nightColor) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) v.setColorInt(view, method, dayColor, nightColor);
            else {
                boolean night = (now.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                v.setInt(view, method, night ? nightColor : dayColor);
            }
        }

        void text(RemoteViews v, int view, int res) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                int[] pr = cache.get(res);
                if (pr == null) {
                    pr = new int[]{day.getColor(res), night.getColor(res)};
                    cache.put(res, pr);
                }
                v.setColorInt(view, "setTextColor", pr[0], pr[1]);
            } else {
                v.setTextColor(view, now.getColor(res));
            }
        }
    }
}
