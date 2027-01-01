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
        for (int id : ids) ed.remove("tw_tab_" + id).remove("tw_month_" + id).remove("tw_sel_" + id).remove("tw_selOn_" + id);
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
            p.edit().putInt("tw_tab_" + id, in.getIntExtra(X_TAB, 0)).apply();
            update(c, id);
        } else if (A_CAL.equals(a)) {
            int delta = in.getIntExtra(X_DELTA, 0);
            LocalDate sel = selected(p, id);
            if (mode(c, id) == COMPACT) {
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
            } catch (RuntimeException ignored) {
            }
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
        boolean launchRow = mode == FULL && !(tab == 2 && calRowDp(c, id, p) < 34);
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
        v.setViewVisibility(R.id.tw_cal, on && tab == 2 ? View.VISIBLE : View.GONE);
        if (!on) {
            v.setTextViewText(R.id.tw_msg, "눌러서 위젯을 Pawddy 계정에 연결해 주세요");
            v.setOnClickPendingIntent(R.id.tw_msg, activity(c, new Intent(c, ExtrasActivity.class)));
        } else if (tab == 0) {
            memo(c, v, col, id, store);
        } else if (tab == 1) {
            sched(c, v, id, store, today);
        } else {
            calendar(c, v, col, id, p, store, today, mode == COMPACT);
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
        } else rs = "아직 안 올라왔어요";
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
