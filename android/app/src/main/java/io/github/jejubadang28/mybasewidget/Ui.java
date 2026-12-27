package io.github.jejubadang28.mybasewidget;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 부가 기능·알람·업데이트 내역 화면을 코드로 그릴 때 쓰는 작은 도구들 (Pawddy 사이트와 같은 색). */
final class Ui {
    private Ui() {}

    // Pawddy 색 (style.css 의 낮 색과 같아요). NAVY 는 예전 이름 그대로 '진한 단추 색'으로 써요
    static final int NAVY = 0xFF3C2F2F;
    static final int INK = 0xFF3C2F2F;
    static final int GREY = 0xFF6E5B55;
    static final int LIGHT = 0xFFFBF5EE;
    static final int SURFACE = 0xFFFFFCF8;
    static final int LINE = 0xFFEADCD2;
    static final int SOFT = 0xFFFCE6E2;
    static final int SAND = 0xFFF4EBE2;
    static final int LINK = 0xFFA94841;
    static final int NIGHT = 0xFF1D1817;
    static final int SUB = 0xFFCDBDB6;
    static final int YELLOW = 0xFFFCC5C0;
    static final int GREEN = 0xFF2F6B3C;
    static final int GREEN_BG = 0xFFE3F0E4;
    static final int AMBER_BG = 0xFFFFF1DC;
    static final int AMBER = 0xFF7A5200;
    static final int RED = 0xFFA94841;

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(Context c, int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, r));
        return g;
    }

    static GradientDrawable outline(Context c, int fill, int stroke, float width, float r) {
        GradientDrawable g = round(c, fill, r);
        g.setStroke(dp(c, width), stroke);
        return g;
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s instanceof String ? words((String) s) : s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.25f);
        keepWords(t);
        return t;
    }

    /** 한글 글자 사이에 '붙여 쓰기' 표시(보이지 않는 U+2060)를 넣어, 줄이 낱말 중간에서 끊기지 않게 해요 (사이트의 word-break: keep-all) */
    static String words(String s) {
        return s == null ? null : s.replaceAll("(?<=[가-힣])(?=[가-힣])", "\u2060");
    }

    /** 우리말을 낱말(어절) 단위로 줄바꿈해요 (안드로이드 13 이상, 사이트의 word-break: keep-all 과 같아요) */
    static void keepWords(TextView t) {
        if (android.os.Build.VERSION.SDK_INT >= 33) t.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
    }

    static Button button(Context c, String s, int bg, int fg, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(c, bg, 16));
        b.setMinHeight(dp(c, 52));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    static Button ghost(Context c, String s, int fg, int stroke, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setBackground(outline(c, 0x00000000, stroke, 1, 16));
        b.setMinHeight(dp(c, 48));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    /** 고르는 단추(켜면 남색) */
    static TextView chip(Context c, String s, boolean on, View.OnClickListener l) {
        TextView t = text(c, s, 14, on ? 0xFFFFFFFF : INK, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        t.setMinHeight(dp(c, 40));
        t.setBackground(on ? round(c, NAVY, 14) : round(c, SAND, 14));
        if (l != null) {
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(l);
        }
        return t;
    }

    /** 작은 꼬리표(보기만) */
    static TextView tag(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 12, fg, false);
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        t.setBackground(round(c, bg, 10));
        return t;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** 카드 (흰색을 주면 Pawddy 카드 색, 살짝 그림자) */
    static LinearLayout card(Context c, int bg) {
        LinearLayout l = col(c);
        l.setBackground(round(c, bg == 0xFFFFFFFF ? SURFACE : bg, 22));
        if (bg == 0xFFFFFFFF) l.setElevation(dp(c, 1.5f));
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return l;
    }

    /** 화면 바탕: 크림, 위·아래 막대에 글이 가리지 않게 */
    static LinearLayout screen(Context c) {
        LinearLayout l = col(c);
        l.setFitsSystemWindows(true);
        l.setBackgroundColor(LIGHT);
        return l;
    }

    /** 위쪽 줄: ← 와 제목 */
    static LinearLayout bar(final android.app.Activity a, String title) {
        LinearLayout r = row(a);
        r.setPadding(dp(a, 4), dp(a, 4), dp(a, 12), dp(a, 4));
        r.setMinimumHeight(dp(a, 56));
        android.widget.ImageButton back = new android.widget.ImageButton(a);
        back.setImageResource(R.drawable.ic_back);
        back.setBackground(null);
        back.setContentDescription("뒤로");
        back.setOnClickListener(v -> a.finish());
        r.addView(back, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
        TextView t = text(a, title, 19, INK, true);
        r.addView(t, weight(a, 1, 4));
        return r;
    }

    /** 포디 그림 */
    static android.widget.ImageView podi(Context c, int res, int sizeDp, String label) {
        android.widget.ImageView v = new android.widget.ImageView(c);
        v.setImageResource(res);
        v.setContentDescription(label);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    static LinearLayout.LayoutParams full(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    static LinearLayout.LayoutParams weight(Context c, float w, int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        lp.leftMargin = dp(c, leftDp);
        return lp;
    }

    static LinearLayout.LayoutParams wrap(Context c, int leftDp, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(c, leftDp);
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    static View space(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpH)));
        return v;
    }

    /** 칩을 여러 줄로 감싸 놓는 간단한 줄바꿈 상자 */
    static LinearLayout wrapRows(Context c, View[] items, int perRow) {
        LinearLayout box = col(c);
        LinearLayout line = null;
        for (int i = 0; i < items.length; i++) {
            if (i % perRow == 0) {
                line = row(c);
                box.addView(line, full(c, i == 0 ? 0 : 6));
            }
            line.addView(items[i], weight(c, 1, i % perRow == 0 ? 0 : 6));
        }
        if (line != null) {
            int rest = (perRow - items.length % perRow) % perRow;
            for (int k = 0; k < rest; k++) {
                View v = new View(c);
                line.addView(v, weight(c, 1, 6));
            }
        }
        return box;
    }
}
