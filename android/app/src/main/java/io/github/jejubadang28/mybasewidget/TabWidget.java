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
    static final String A_SDAY = PKG + ".TW_SDAY"; // 일정 탭 ‹ › 하루씩
    static final String A_TICK = PKG + ".TW_TICK"; // 1분마다 지금 · 다음 남은 시간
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
        scheduleTick(c);   // 위젯이 없으니 1분 고침도 멈춰요
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor ed = Data.prefs(c).edit();
        for (int id : ids) ed.remove("tw_tab_" + id).remove("tw_month_" + id).remove("tw_sel_" + id).remove("tw_selOn_" + id).remove("tw_scr_" + id);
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
            p.edit().putInt("tw_tab_" + id, in.getIntExtra(X_TAB, 0)).remove("tw_scr_" + id).apply();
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
                p.edit().putInt("tw_tab_" + id, 1).remove("tw_scr_" + id).apply();   // 날짜를 누르면 일정 탭에서 그날 하루 보기
            } catch (RuntimeException ignored) {
            }
            update(c, id);
        } else if (A_SDAY.equals(a)) {
            setSelected(p, id, selected(p, id).plusDays(in.getIntExtra(X_DELTA, 0)));
            p.edit().remove("tw_scr_" + id).apply();
            update(c, id);
        } else if (A_TICK.equals(a)) {
            // 일정 탭을 보고 있는 위젯만 다시 그려요(지금 · 다음 남은 시간, 지금 줄)
            for (int w : ids(c)) if (p.getInt("tw_tab_" + w, 0) == 1) update(c, w);
            scheduleTick(c);
        }
    }

    // ---------- 상태(위젯마다): 탭, 보는 달, 고른 날 ----------

    static LocalDate selected(SharedPreferences p, int id) {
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
        scheduleTick(c);
        for (int id : ids) update(c, id);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            m.notifyAppWidgetViewDataChanged(ids, R.id.tw_memo_list);
            m.notifyAppWidgetViewDataChanged(ids, R.id.tw_day_list);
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
        // 일정 탭은 두 칸(시간 칸 · 지금 · 다음)이 자리를 써서 버튼을 위쪽 줄 아이콘으로 올려요
        boolean launchRow = mode == FULL && (tab == 0 || (tab == 2 && calRowDp(c, id, p) >= 34));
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
            sched(c, v, col, id, p, store, today, mode);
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

    // ---------- 일정 탭: 하루 보기 (왼쪽 위아래로 미는 시간 칸, 오른쪽 지금 · 다음 · D-DAY) ----------

    static final int ROW_DP = 22;          // 30분 한 줄 높이
    private static final int DAY_BASE = 0xFFFFFFFF, NIGHT_BASE = 0xFF352D2B;   // 칸 바탕(w_soft 낮 · 밤)
    private static final int[] DD = {R.id.tw_dd0, R.id.tw_dd1, R.id.tw_dd2, R.id.tw_dd3},
            DDT = {R.id.tw_dd0t, R.id.tw_dd1t, R.id.tw_dd2t, R.id.tw_dd3t}, DDN = {R.id.tw_dd0n, R.id.tw_dd1n, R.id.tw_dd2n, R.id.tw_dd3n};
    private static final int[] ALL = {R.id.tw_all0, R.id.tw_all1}, ALLBG = {R.id.tw_allbg0, R.id.tw_allbg1},
            ALLAC = {R.id.tw_allac0, R.id.tw_allac1}, ALLT = {R.id.tw_allt0, R.id.tw_allt1};
    private static final int[] L = {R.id.tw_l0, R.id.tw_l1}, LBG = {R.id.tw_l0bg, R.id.tw_l1bg},
            LAC = {R.id.tw_l0ac, R.id.tw_l1ac}, LT = {R.id.tw_l0t, R.id.tw_l1t};
    private static final int[] SEG = {R.drawable.tw_seg_one, R.drawable.tw_seg_top, R.drawable.tw_seg_mid, R.drawable.tw_seg_bot};
    private static final int[] ACC = {R.drawable.tw_acc_one, R.drawable.tw_acc_top, R.drawable.tw_acc_mid, R.drawable.tw_acc_bot};

    /** 사이트 일정 색(style.css .cl-*): {낮 선, 낮 글, 낮 바탕, 밤 선, 밤 글, 밤 바탕} */
    static int[] evColor(String name) {
        switch (name == null ? "" : name) {
            case "teal": return new int[]{0xFF0F7B5F, 0xFF0B6A52, 0xFFE2F3EE, 0xFF5BB974, 0xFF81C995, 0xFF3A4A3A};
            case "amber": return new int[]{0xFFB26A00, 0xFF8A5200, 0xFFFCF0DC, 0xFFFCAD52, 0xFFFDC77E, 0xFF5A452F};
            case "red": return new int[]{0xFFC5221F, 0xFFA8201C, 0xFFFCE8E6, 0xFFF28B82, 0xFFF6AEA9, 0xFF573B39};
            case "violet": return new int[]{0xFF7B4FD6, 0xFF6638C2, 0xFFEFE9FB, 0xFFC58AF9, 0xFFD7AEFB, 0xFF4B3D54};
            case "pink": return new int[]{0xFFC2307A, 0xFFA62468, 0xFFFBE7F1, 0xFFFF8BCB, 0xFFFDB4DC, 0xFF5A3C4C};
            default: return new int[]{0xFF1A66C4, 0xFF1559B0, 0xFFE8F0FC, 0xFF8AB4F8, 0xFFAECBFA, 0xFF3D4656};
        }
    }

    /** 지난 일정은 바탕 쪽으로 반쯤 섞어 흐리게 */
    private static int mix(int a, int b) {
        int r = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2, g = (((a >> 8) & 0xFF) + ((b >> 8) & 0xFF)) / 2, bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int[] faded(int[] k) {
        return new int[]{mix(k[0], DAY_BASE), mix(k[1], DAY_BASE), mix(k[2], DAY_BASE), mix(k[3], NIGHT_BASE), mix(k[4], NIGHT_BASE), mix(k[5], NIGHT_BASE)};
    }

    static int minOf(String hm) {
        try {
            String[] x = hm.split(":");
            return Integer.parseInt(x[0].trim()) * 60 + Integer.parseInt(x[1].trim().substring(0, 2));
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static int dp(Context c, float x) {
        return Math.round(x * c.getResources().getDisplayMetrics().density);
    }

    private static String hm(int m) {
        return String.format(java.util.Locale.KOREA, "%02d:%02d", m / 60, m % 60);
    }

    /** "25분", "1시간 5분", "12시간 20분" */
    private static String span(int mins) {
        if (mins < 60) return Math.max(1, mins) + "분";
        return mins / 60 + "시간" + (mins % 60 == 0 ? "" : " " + mins % 60 + "분");
    }

    /** 그날 시간 일정: {시작, 끝(분), 원래 순서} 시작 순서로 */
    static final class Ev {
        final JSONObject e;
        final int s, en;
        int lane, lanes;

        Ev(JSONObject e) {
            this.e = e;
            s = Math.max(0, minOf(e.optString("start")));
            int x = minOf(e.optString("end"));
            en = x > s ? Math.min(x, 24 * 60) : Math.min(s + 60, 24 * 60);
        }
    }

    static List<Ev> timedOn(JSONArray evs, LocalDate d) {
        List<Ev> out = new ArrayList<>();
        if (evs == null) return out;
        for (JSONObject e : Rows.eventsOn(evs, d)) if (!Rows.allDay(e) && minOf(e.optString("start")) >= 0) out.add(new Ev(e));
        java.util.Collections.sort(out, (a, b) -> a.s != b.s ? a.s - b.s : b.en - a.en);
        // 겹치는 일정끼리 묶어 나란히(한 줄에 두 칸까지 그려요)
        List<Ev> group = new ArrayList<>();
        int gEnd = -1;
        for (int q = 0; q <= out.size(); q++) {
            Ev x = q < out.size() ? out.get(q) : null;
            if (x == null || (!group.isEmpty() && x.s >= gEnd)) {
                List<Integer> ends = new ArrayList<>();
                for (Ev g : group) {
                    int k = 0;
                    while (k < ends.size() && ends.get(k) > g.s) k++;
                    if (k == ends.size()) ends.add(g.en);
                    else ends.set(k, g.en);
                    g.lane = k;
                }
                for (Ev g : group) g.lanes = ends.size();
                group.clear();
                gEnd = -1;
            }
            if (x != null) {
                group.add(x);
                gEnd = Math.max(gEnd, x.en);
            }
        }
        return out;
    }

    /** 시간 칸 줄들(30분 한 줄). scroll[0] 에 처음 보여 줄 줄 번호를 넣어요. */
    static List<RemoteViews> dayRows(Context c, Colors col, JSONObject store, LocalDate day, LocalDate today, int[] scroll) {
        List<RemoteViews> rows = new ArrayList<>();
        List<Ev> evs = timedOn(store.optJSONArray("events"), day);
        if (evs.isEmpty()) return rows;
        int first = 24 * 60, last = 0;
        for (Ev x : evs) {
            first = Math.min(first, x.s);
            last = Math.max(last, x.en);
        }
        int s0 = Math.min(14, first / 30), s1 = Math.max(48, (last + 29) / 30);   // 7시 ~ 24시, 일정이 더 이르면 거기부터
        s0 -= s0 % 2;
        boolean isToday = day.equals(today);
        java.time.LocalTime lt = java.time.LocalTime.now();
        int now = lt.getHour() * 60 + lt.getMinute();
        if (scroll != null) scroll[0] = Math.max(0, (isToday ? now / 30 - 2 : first / 30 - 1) - s0);
        for (int sl = s0; sl < s1; sl++) {
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.tw_day_row);
            boolean full = sl % 2 == 0;
            r.setTextViewText(R.id.tw_dr_h, full ? (sl / 2) + "시" : "");
            r.setInt(R.id.tw_dr_body, "setBackgroundResource", full ? R.drawable.tw_row_full : R.drawable.tw_row_half);
            int a = sl * 30, b = a + 30;
            int lanes = 1;
            Ev[] in = new Ev[2];
            for (Ev x : evs) {
                if (x.s < b && x.en > a) {
                    lanes = Math.max(lanes, Math.min(2, x.lanes));
                    if (x.lane < 2 && in[x.lane] == null) in[x.lane] = x;
                }
            }
            for (int k = 0; k < 2; k++) {
                Ev x = in[k];
                r.setViewVisibility(L[k], k == 1 && lanes == 1 ? View.GONE : x == null ? View.INVISIBLE : View.VISIBLE);
                if (x == null) continue;
                int st = x.s / 30, en = Math.max(st + 1, (x.en + 29) / 30);
                int type = en - st == 1 ? 0 : sl == st ? 1 : sl == en - 1 ? 3 : 2;
                r.setImageViewResource(LBG[k], SEG[type]);
                r.setImageViewResource(LAC[k], ACC[type]);
                int[] kc = evColor(x.e.optString("color"));
                if (isToday && x.en <= now) kc = faded(kc);
                col.pair(r, LBG[k], "setColorFilter", kc[2], kc[5]);
                col.pair(r, LAC[k], "setColorFilter", kc[0], kc[3]);
                col.pair(r, LT[k], "setTextColor", kc[1], kc[4]);
                CharSequence tx = "";
                if (sl == st) {
                    String t = x.e.optString("title");
                    SpannableString sp = new SpannableString(t + "  " + x.e.optString("start"));
                    sp.setSpan(new StyleSpan(Typeface.BOLD), 0, t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sp.setSpan(new android.text.style.RelativeSizeSpan(0.85f), t.length(), sp.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    tx = sp;
                } else if (sl == st + 1) {
                    SpannableString sp = new SpannableString(hm(x.s) + "–" + hm(x.en));
                    sp.setSpan(new android.text.style.RelativeSizeSpan(0.85f), 0, sp.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    tx = sp;
                }
                r.setTextViewText(LT[k], tx);
                r.setContentDescription(L[k], x.e.optString("title") + ", " + hm(x.s) + "부터 " + hm(x.en) + "까지");
            }
            boolean nowHere = isToday && now >= a && now < b;
            r.setViewVisibility(R.id.tw_dr_now, nowHere ? View.VISIBLE : View.GONE);
            if (nowHere && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                r.setViewLayoutMargin(R.id.tw_dr_now, RemoteViews.MARGIN_TOP, (now - a) / 30f * ROW_DP - 5f, TypedValue.COMPLEX_UNIT_DIP);
            r.setOnClickFillInIntent(R.id.tw_dr, new Intent().putExtra(ClickActivity.EXTRA_HASH, "#calendar-" + day));
            rows.add(r);
        }
        return rows;
    }

    private static void sched(Context c, RemoteViews v, Colors col, int id, SharedPreferences p, JSONObject store, LocalDate today, int mode) {
        LocalDate day = selected(p, id);
        boolean isToday = day.equals(today), compact = mode == COMPACT;
        JSONArray evs = store.optJSONArray("events");
        if (evs == null) evs = new JSONArray();
        v.setViewVisibility(R.id.tw_sc_left, compact ? View.GONE : View.VISIBLE);

        // 왼쪽: 날짜 · 종일 · 시간 칸
        if (!compact) {
            String wd = WD[day.getDayOfWeek().getValue() % 7];
            v.setTextViewText(R.id.tw_sc_t, (isToday ? "오늘 · " : day.getMonthValue() + "월 ") + day.getDayOfMonth() + "일 " + wd);
            v.setOnClickPendingIntent(R.id.tw_sc_prev, broadcast(c, A_SDAY, id, "sday/-1", i -> i.putExtra(X_DELTA, -1)));
            v.setOnClickPendingIntent(R.id.tw_sc_next, broadcast(c, A_SDAY, id, "sday/1", i -> i.putExtra(X_DELTA, 1)));
            v.setOnClickPendingIntent(R.id.tw_sc_t, activity(c, MainActivity.open(c, "#calendar-" + day)));
            List<JSONObject> alls = new ArrayList<>();
            for (JSONObject e : Rows.eventsOn(evs, day)) if (Rows.allDay(e)) alls.add(e);
            v.setViewVisibility(R.id.tw_sc_all, alls.isEmpty() ? View.GONE : View.VISIBLE);
            for (int i = 0; i < 2; i++) {
                boolean show = i < alls.size();
                v.setViewVisibility(ALL[i], show ? View.VISIBLE : View.GONE);
                if (!show) continue;
                JSONObject e = alls.get(i);
                int[] k = evColor(e.optString("color"));
                String t = e.optString("title") + (i == 1 && alls.size() > 2 ? " 외 " + (alls.size() - 2) : "");
                v.setTextViewText(ALLT[i], t);
                col.pair(v, ALLT[i], "setTextColor", k[1], k[4]);
                col.pair(v, ALLBG[i], "setColorFilter", k[2], k[5]);
                col.pair(v, ALLAC[i], "setColorFilter", k[0], k[3]);
                v.setContentDescription(ALL[i], e.optString("title") + ", 종일");
            }
            v.setEmptyView(R.id.tw_day_list, R.id.tw_day_empty);
            int[] scroll = {0};
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder()
                        .setHasStableIds(true).setViewTypeCount(1);
                List<RemoteViews> rows = dayRows(c, col, store, day, today, scroll);
                for (int i = 0; i < rows.size(); i++) b.addItem(i, rows.get(i));
                v.setRemoteAdapter(R.id.tw_day_list, b.build());
            } else {
                dayRows(c, col, store, day, today, scroll);
                v.setRemoteAdapter(R.id.tw_day_list, service(c, id, "day"));
            }
            v.setPendingIntentTemplate(R.id.tw_day_list, PendingIntent.getActivity(c, 0,
                    new Intent(c, ClickActivity.class).setData(Uri.parse("pawddy-tw://day/" + id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            // 날짜나 탭이 바뀌었을 때만 지금(또는 첫 일정) 근처로 옮겨요. 1분마다 다시 그릴 때는 밀어 둔 자리를 그대로 둬요
            String key = day + "|" + today;
            if (!key.equals(p.getString("tw_scr_" + id, ""))) {
                // setScrollPosition 은 그 줄이 '보이게'만 밀어요(맨 위로 올리지 않아요). 그래서 보이는 줄 수만큼 더 아래 줄을 골라
                // 지금 한 시간 전 줄이 맨 위에 오게 해요
                int listDp = Render.heightDp(c, id) - 18 - 44 - 52 - 8 - 12 - 32 - (alls.isEmpty() ? 0 : 32);
                int visible = Math.max(3, listDp / ROW_DP);
                v.setScrollPosition(R.id.tw_day_list, scroll[0] + visible - 1);
                p.edit().putString("tw_scr_" + id, key).apply();
            }
        }

        // 오른쪽: 지금 · 다음
        java.time.LocalTime lt = java.time.LocalTime.now();
        int now = lt.getHour() * 60 + lt.getMinute();
        List<Ev> dayEvs = timedOn(evs, day);
        Ev cur = null, next = null;
        LocalDate nextDay = day;
        if (isToday) {
            for (Ev x : dayEvs) {
                if (x.s <= now && now < x.en && (cur == null || x.en < cur.en)) cur = x;
                if (x.s > now && next == null) next = x;
            }
            if (next == null) {
                for (int n = 1; n <= 30 && next == null; n++) {
                    List<Ev> l = timedOn(evs, today.plusDays(n));
                    if (!l.isEmpty()) {
                        next = l.get(0);
                        nextDay = today.plusDays(n);
                    }
                }
            }
        } else if (!dayEvs.isEmpty()) {
            next = dayEvs.get(0);
        }
        boolean endedToday = isToday && cur == null && !dayEvs.isEmpty() && nextDay != day;
        // 지금 카드
        v.setViewVisibility(R.id.tw_now, cur != null || endedToday ? View.VISIBLE : View.GONE);
        if (cur != null) {
            int[] k = evColor(cur.e.optString("color"));
            col.pair(v, R.id.tw_now_bg, "setColorFilter", k[2], k[5]);
            col.pair(v, R.id.tw_now_ac, "setColorFilter", k[0], k[3]);
            col.pair(v, R.id.tw_now_t, "setTextColor", k[1], k[4]);
            col.pair(v, R.id.tw_now_big, "setTextColor", k[1], k[4]);
            col.text(v, R.id.tw_now_lbl, R.color.tw_now);
            int left = cur.en - now;
            v.setTextViewText(R.id.tw_now_lbl, compact ? "지금 · " + span(left) + " 남음" : "지금");
            v.setTextViewText(R.id.tw_now_t, cur.e.optString("title"));
            v.setTextViewText(R.id.tw_now_when, hm(cur.s) + " – " + hm(cur.en));
            v.setTextViewText(R.id.tw_now_big, span(left) + " 남음");
            v.setProgressBar(R.id.tw_now_prog, 100, (int) (100L * (now - cur.s) / Math.max(1, cur.en - cur.s)), false);
            v.setViewVisibility(R.id.tw_now_when, compact ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.tw_now_big, compact ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.tw_now_prog, compact ? View.GONE : View.VISIBLE);
            v.setContentDescription(R.id.tw_now, "지금 " + cur.e.optString("title") + ", " + span(left) + " 남음");
            v.setOnClickPendingIntent(R.id.tw_now, activity(c, MainActivity.open(c, "#calendar-" + day)));
        } else if (endedToday) {
            col.pair(v, R.id.tw_now_bg, "setColorFilter", 0xFFFBF5EE, 0xFF2C2524);
            col.pair(v, R.id.tw_now_ac, "setColorFilter", 0xFFFBF5EE, 0xFF2C2524);
            col.text(v, R.id.tw_now_t, R.color.w_ink);
            col.text(v, R.id.tw_now_lbl, R.color.w_muted);
            v.setTextViewText(R.id.tw_now_lbl, "지금");
            v.setTextViewText(R.id.tw_now_t, "오늘 일정은 끝났어요");
            v.setViewVisibility(R.id.tw_now_when, View.GONE);
            v.setViewVisibility(R.id.tw_now_big, View.GONE);
            v.setViewVisibility(R.id.tw_now_prog, View.GONE);
            v.setContentDescription(R.id.tw_now, "오늘 일정은 끝났어요");
        }
        // 다음 카드
        v.setViewVisibility(R.id.tw_nx, next != null ? View.VISIBLE : View.GONE);
        if (next != null) {
            int[] k = evColor(next.e.optString("color"));
            col.pair(v, R.id.tw_nx_bg, "setColorFilter", 0xFFFBF5EE, 0xFF2C2524);
            col.pair(v, R.id.tw_nx_ac, "setColorFilter", 0xFFFBF5EE, 0xFF2C2524);
            String lbl, when, big;
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, nextDay);
            if (!isToday) {
                lbl = "이날 첫 일정";
                when = next.e.optString("start");
                long d = java.time.temporal.ChronoUnit.DAYS.between(today, day);
                big = d > 0 ? d + "일 뒤" : -d + "일 전";
            } else if (days == 0) {
                lbl = "다음";
                when = hm(next.s);
                big = span(next.s - now) + " 뒤";
            } else {
                lbl = days == 1 ? "내일 첫 일정" : nextDay.getMonthValue() + "월 " + nextDay.getDayOfMonth() + "일 첫 일정";
                when = nextDay.getDayOfMonth() + "일 " + WD[nextDay.getDayOfWeek().getValue() % 7] + " " + hm(next.s);
                int mins = (int) (days * 1440 - now + next.s);
                big = days <= 1 ? span(mins) + " 뒤" : days + "일 뒤";
            }
            String t = next.e.optString("title");
            SpannableString ts = new SpannableString("● " + t);
            ts.setSpan(new android.text.style.ForegroundColorSpan(k[0]), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ts.setSpan(new android.text.style.RelativeSizeSpan(0.7f), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(R.id.tw_nx_lbl, compact ? lbl + " · " + big : lbl);
            v.setTextViewText(R.id.tw_nx_t, compact ? when.substring(Math.max(0, when.length() - 5)) + " " + t : ts);
            v.setTextViewText(R.id.tw_nx_when, when);
            v.setTextViewText(R.id.tw_nx_big, big);
            v.setViewVisibility(R.id.tw_nx_when, compact ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.tw_nx_big, compact ? View.GONE : View.VISIBLE);
            v.setContentDescription(R.id.tw_nx, lbl + " " + t + ", " + when + ", " + big);
            v.setOnClickPendingIntent(R.id.tw_nx, activity(c, MainActivity.open(c, "#calendar-" + (isToday ? nextDay : day))));
        }

        // D-DAY: 가까운 것부터, 남는 높이만큼(최대 4개)
        List<long[]> dd = new ArrayList<>();
        for (int i = 0; i < evs.length(); i++) {
            JSONObject e = evs.optJSONObject(i);
            if (e == null || !e.optBoolean("dday")) continue;
            for (int n = 0; n <= 366; n++) {
                if (Rows.occursOn(e, today.plusDays(n))) {
                    dd.add(new long[]{n, i});
                    break;
                }
            }
        }
        java.util.Collections.sort(dd, (x, y) -> Long.compare(x[0], y[0]));
        int panel = Render.heightDp(c, id) - 18 - (compact ? 44 : 44 + 52) - 8 - 12;
        int used = (cur != null ? (compact ? 54 : 118) : endedToday ? (compact ? 54 : 62) : 0) + (next != null ? (compact ? 54 : 100) : 0);
        int fit = Math.max(0, Math.min(4, (panel - used - 20) / 28));
        int count = Math.min(fit, dd.size());
        v.setViewVisibility(R.id.tw_dd_h, count > 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            boolean show = i < count;
            v.setViewVisibility(DD[i], show ? View.VISIBLE : View.GONE);
            if (!show) continue;
            long n = dd.get(i)[0];
            JSONObject e = evs.optJSONObject((int) dd.get(i)[1]);
            v.setTextViewText(DDT[i], e.optString("title"));
            v.setTextViewText(DDN[i], n == 0 ? "D-DAY" : "D-" + n);
            col.text(v, DDN[i], n == 0 ? R.color.tw_accent : R.color.w_ink);
            v.setContentDescription(DD[i], e.optString("title") + (n == 0 ? " 오늘" : " " + n + "일 남음"));
        }
    }

    /** 1분마다(화면이 켜져 있을 때만, 폰을 깨우지 않아요) 일정 탭의 남은 시간을 고쳐요. */
    static void scheduleTick(Context c) {
        android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(c, 77, new Intent(c, TabWidget.class).setAction(A_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (ids(c).length == 0) {
            am.cancel(pi);
            return;
        }
        long now = System.currentTimeMillis(), next = (now / 60000L + 1) * 60000L + 1000L;
        am.setWindow(android.app.AlarmManager.RTC, next, 15000L, pi);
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
