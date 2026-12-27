package io.github.jejubadang28.mybasewidget;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 위젯에서 메모를 쓰거나 고치는 작은 창(아래에서 올라오는 판).
 * 위젯 안에는 글자 칸을 넣을 수 없어서(안드로이드 위젯 제한) 이 창을 잠깐 띄워요.
 * 고칠 때: '다 했어요'로 체크, '꾹 눌러 지우기'는 0.7초 누르고 있어야 지워져요(실수로 안 지워지게).
 * 바깥을 누르면 닫히는데, 고친 글이 있으면 저장하고 닫아요.
 */
public class MemoActivity extends Activity {
    static final long HOLD_MS = 700;

    private long at;
    private boolean adding, done, done0;
    private String text0 = "";
    private EditText input;
    private Button save;
    private TextView doneBtn, hint;
    private boolean finished;
    private LinearLayout sheetView;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent in = getIntent();
        at = in.getLongExtra(ClickActivity.EXTRA_AT, 0);
        adding = !"edit".equals(in.getStringExtra(ClickActivity.EXTRA_MEMO));
        if (!adding) {
            // 위젯이 그린 뒤에 바뀌었을 수 있어서 저장된 메모에서 다시 읽어요
            JSONObject t = find(this, at);
            if (t == null) {
                Toast.makeText(this, "이미 지운 메모예요", Toast.LENGTH_SHORT).show();
                Render.updateAll(this);
                finish();
                return;
            }
            text0 = t.optString("text");
            done = done0 = t.optBoolean("done");
        }
        setContentView(build());
        if (adding) input.requestFocus();
        else {
            // 고칠 때는 글자 칸을 바로 잡지 않아요(커서·자판 없이 '다 했어요'·'지우기'가 먼저 보이게). 글을 누르면 고칠 수 있어요.
            sheetView.setFocusableInTouchMode(true);
            sheetView.requestFocus();
        }
        if (adding) getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    static JSONObject find(Context c, long at) {
        JSONArray all = Data.todos(Data.parse(Data.prefs(c).getString("store", "{}")));
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.optJSONObject(i);
            if (t != null && t.optLong("at") == at) return t;
        }
        return null;
    }

    private View build() {
        final Context c = this;
        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> close());
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.ime() | WindowInsets.Type.systemBars());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = ins.getSystemWindowInsetTop();
                bottom = ins.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : ins.consumeSystemWindowInsets();
        });

        LinearLayout sheet = Ui.col(c);
        sheetView = sheet;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.SURFACE);
        float r = Ui.dp(c, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(Ui.dp(c, 20), Ui.dp(c, 10), Ui.dp(c, 20), Ui.dp(c, 18));
        sheet.setClickable(true);   // 판 안을 눌러도 닫히지 않게
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(sheet, slp);

        View handle = new View(c);
        handle.setBackground(Ui.round(c, Ui.LINE, 2));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(handle, hlp);

        LinearLayout head = Ui.row(c);
        head.addView(Ui.podi(c, R.drawable.podi_face, 28, ""));
        head.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView title = Ui.text(c, adding ? "새 메모" : "메모 고치기", 19, Ui.INK, true);
        title.setAccessibilityHeading(true);
        head.addView(title, Ui.weight(c, 1, 10));
        sheet.addView(head, Ui.full(c, 12));

        input = new EditText(c);
        input.setText(text0);
        input.setSelection(input.getText().length());
        input.setTextSize(18);
        input.setTextColor(Ui.INK);
        input.setHintTextColor(Ui.GREY);
        input.setHint("무엇을 적을까요?");
        input.setLineSpacing(0, 1.25f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_ENTER_ACTION);
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackground(Ui.outline(c, 0xFFFFFFFF, Ui.LINE, 1, 16));
        input.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                syncSave();
            }
        });
        sheet.addView(input, Ui.full(c, 12));

        if (!adding) {
            LinearLayout two = Ui.row(c);
            doneBtn = Ui.text(c, "", 15, Ui.INK, true);
            doneBtn.setGravity(Gravity.CENTER);
            doneBtn.setMinHeight(Ui.dp(c, 52));
            doneBtn.setClickable(true);
            doneBtn.setFocusable(true);
            doneBtn.setOnClickListener(v -> {
                done = !done;
                syncDone();
                syncSave();
            });
            syncDone();
            two.addView(doneBtn, new LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1));
            View del = holdButton(c);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1);
            dlp.leftMargin = Ui.dp(c, 10);
            two.addView(del, dlp);
            sheet.addView(two, Ui.full(c, 12));
            hint = Ui.text(c, "누르고 있으면 지워져요", 13, Ui.GREY, false);
            hint.setGravity(Gravity.END);
            hint.setVisibility(View.GONE);
            sheet.addView(hint, Ui.full(c, 6));
        }

        save = Ui.button(c, "저장", Ui.LINK, 0xFFFFFFFF, v -> commit(true));
        sheet.addView(save, Ui.full(c, 12));
        syncSave();
        return root;
    }

    private void syncDone() {
        doneBtn.setText(done ? "✓ 체크했어요" : "다 했어요");
        doneBtn.setTextColor(done ? 0xFFFFFFFF : Ui.INK);
        doneBtn.setBackground(done ? Ui.round(this, Ui.GREEN, 16) : Ui.round(this, Ui.SAND, 16));
        doneBtn.setContentDescription(done ? "체크했어요. 누르면 체크를 풀어요" : "다 했어요. 누르면 체크해요");
    }

    private boolean changed() {
        String t = input.getText().toString().trim();
        if (adding) return !t.isEmpty();
        return (!t.isEmpty() && !t.equals(text0.trim())) || done != done0;
    }

    private void syncSave() {
        boolean empty = input.getText().toString().trim().isEmpty();
        boolean ok = adding ? !empty : !empty || done != done0;
        save.setEnabled(ok);
        save.setAlpha(ok ? 1f : 0.45f);
    }

    /** 꾹 누르고 있으면 왼쪽부터 빨갛게 차오르고, 다 차면 지워요. 손을 떼면 되돌아가요. */
    private View holdButton(Context c) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(Ui.outline(c, 0x00000000, Ui.RED, 1.5f, 16));
        box.setClipToOutline(true);
        final View fill = new View(c);
        fill.setBackground(Ui.round(c, Ui.SOFT, 16));
        fill.setPivotX(0);
        fill.setScaleX(0);
        box.addView(fill, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        TextView label = Ui.text(c, "꾹 눌러 지우기", 15, Ui.RED, true);
        label.setGravity(Gravity.CENTER);
        box.addView(label, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription("메모 지우기. 꾹 누르고 있으면 지워요");
        final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(HOLD_MS);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> fill.setScaleX((float) a.getAnimatedValue()));
        final boolean[] fired = {false};
        final Runnable go = () -> {
            fired[0] = true;
            buzz();
            remove();
        };
        box.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fired[0] = false;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    anim.start();
                    v.postDelayed(go, HOLD_MS);
                    if (hint != null) hint.setVisibility(View.GONE);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.removeCallbacks(go);
                    if (!fired[0]) {
                        anim.cancel();
                        fill.animate().scaleX(0).setDuration(150).start();
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && hint != null) hint.setVisibility(View.VISIBLE);
                    }
                    return true;
                default:
                    return true;
            }
        });
        // 화면 읽기(TalkBack)를 쓰면 꾹 누르기가 어려워서 두 번 탭으로 지워요
        box.setOnClickListener(v -> {
            AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            if (am != null && am.isTouchExplorationEnabled()) remove();
        });
        return box;
    }

    private void buzz() {
        try {
            Vibrator vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vb == null) return;
            if (Build.VERSION.SDK_INT >= 29) vb.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK));
            else vb.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (RuntimeException ignored) {
        }
    }

    private void remove() {
        if (finished) return;
        apply(op("del"));
        Toast.makeText(this, "메모를 지웠어요", Toast.LENGTH_SHORT).show();
        done();
    }

    /** 저장. 바깥을 눌러 닫을 때도 고친 게 있으면 저장해요. */
    private void commit(boolean fromButton) {
        if (finished) return;
        String t = input.getText().toString().trim();
        if (!changed()) {
            if (fromButton && adding) return;
            done();
            return;
        }
        try {
            JSONObject o;
            if (adding) {
                o = op("add").put("text", t);
            } else {
                o = op("set");
                if (!t.isEmpty() && !t.equals(text0.trim())) o.put("text", t);
                if (done != done0) o.put("done", done);
            }
            apply(o);
            if (!fromButton) Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show();
        } catch (JSONException ignored) {
        }
        done();
    }

    private JSONObject op(String kind) {
        try {
            return new JSONObject().put("op", kind).put("at", adding ? System.currentTimeMillis() : at);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private void apply(JSONObject o) {
        Data.todoOp(this, o);
        Render.updateAll(this);   // 새 위젯과 예전 위젯 메모 칸 모두
        Data.flushTodosLater(this);
    }

    private void done() {
        finished = true;
        finish();
    }

    private void close() {
        commit(false);
    }

    @Override
    public void onBackPressed() {
        close();
    }
}
