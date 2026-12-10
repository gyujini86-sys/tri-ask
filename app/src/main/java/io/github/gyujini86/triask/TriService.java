package io.github.gyujini86.triask;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 화면 위에 작은 버튼을 띄워 두고, 누르면 입력창이 열린다.
 * 보내기를 누르면 지금 화면에 떠 있는 Claude·ChatGPT·Gemini 창마다 같은 글을 넣고 전송 버튼을 누른다.
 */
public class TriService extends AccessibilityService {
    static TriService instance;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private Context ui;
    private View bubble;
    private WindowManager.LayoutParams bubbleLp;
    private View panel;
    private EditText input;
    private boolean busy;
    private final String[] results = new String[Apps.NAMES.length];

    /** 화면에서 찾은 대상 앱 창 하나. */
    private static final class Target {
        int app;
        int windowId;
        int displayId;
        String note = "";
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("triask", Context.MODE_PRIVATE);
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        ui = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault);
        applyBubble();
        Diag.log("서비스 연결됨");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        removeView(bubble);
        removeView(panel);
        bubble = null;
        panel = null;
        return super.onUnbind(intent);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void removeView(View v) {
        if (v == null) return;
        try {
            wm.removeView(v);
        } catch (Throwable ignored) {
        }
    }

    // ---------- 떠 있는 버튼 ----------

    /** 앱 설정에 맞춰 버튼을 보이거나 숨긴다. */
    void applyBubble() {
        boolean want = prefs(this).getBoolean("bubble", true);
        if (!want) {
            removeView(bubble);
            bubble = null;
            return;
        }
        if (bubble != null) return;
        TextView b = new TextView(ui);
        b.setText("AI");
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(R.drawable.bubble);
        b.setContentDescription("AI 동시 질문 열기");

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = dp(52);
        bubbleLp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = prefs(this).getInt("bx", dm.widthPixels - size - dp(16));
        bubbleLp.y = prefs(this).getInt("by", dm.heightPixels - size - dp(120));
        clampBubble();

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        b.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = bubbleLp.x;
                        startY = bubbleLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!moved && Math.hypot(dx, dy) > slop) moved = true;
                        if (moved) {
                            bubbleLp.x = startX + (int) dx;
                            bubbleLp.y = startY + (int) dy;
                            clampBubble();
                            try {
                                wm.updateViewLayout(v, bubbleLp);
                            } catch (Throwable ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            prefs(TriService.this).edit().putInt("bx", bubbleLp.x).putInt("by", bubbleLp.y).apply();
                        } else {
                            togglePanel();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wm.addView(b, bubbleLp);
            bubble = b;
        } catch (Throwable t) {
            Diag.log("버튼 띄우기 실패: " + t);
        }
    }

    private void clampBubble() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = dp(52);
        bubbleLp.x = Math.max(0, Math.min(bubbleLp.x, dm.widthPixels - size));
        bubbleLp.y = Math.max(0, Math.min(bubbleLp.y, dm.heightPixels - size));
    }

    // ---------- 입력창 ----------

    void togglePanel() {
        if (panel != null) hidePanel();
        else showPanel();
    }

    private void hidePanel() {
        if (panel == null) return;
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && input != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        if (input != null) prefs(this).edit().putString("draft", input.getText().toString()).apply();
        removeView(panel);
        panel = null;
        input = null;
    }

    private void showPanel() {
        if (panel != null) return;
        final SharedPreferences p = prefs(this);

        LinearLayout root = new LinearLayout(ui) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                int k = e.getKeyCode();
                if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                    if (e.getAction() == KeyEvent.ACTION_UP) hidePanel();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.panel);
        int pad = dp(14);
        root.setPadding(pad, pad, pad, dp(10));

        final EditText et = new EditText(ui);
        et.setHint("세 AI에 보낼 질문 (Enter 보내기, Shift+Enter 줄바꿈)");
        et.setHintTextColor(0xFF8A93A3);
        et.setTextColor(0xFFFFFFFF);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        et.setBackgroundResource(R.drawable.field);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setMinLines(2);
        et.setMaxLines(6);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setText(p.getString("draft", ""));
        et.setSelection(et.getText().length());
        root.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(ui);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);

        final CheckBox[] boxes = new CheckBox[Apps.NAMES.length];
        for (int i = 0; i < Apps.NAMES.length; i++) {
            final int idx = i;
            CheckBox cb = new CheckBox(ui);
            cb.setText(Apps.NAMES[i]);
            cb.setTextColor(0xFFFFFFFF);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            cb.setChecked(p.getBoolean("app" + i, true));
            cb.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("app" + idx, on).apply());
            boxes[i] = cb;
            row.addView(cb);
        }
        View gap = new View(ui);
        row.addView(gap, new LinearLayout.LayoutParams(0, 1, 1));

        final Switch fresh = new Switch(ui);
        fresh.setText("새 채팅 ");
        fresh.setTextColor(0xFFFFFFFF);
        fresh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        fresh.setChecked(p.getBoolean("fresh", false));
        fresh.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean("fresh", on).apply());
        row.addView(fresh);

        Button close = new Button(ui);
        close.setText("닫기");
        close.setAllCaps(false);
        close.setOnClickListener(v -> hidePanel());
        row.addView(close);

        Button send = new Button(ui);
        send.setText("보내기");
        send.setAllCaps(false);
        row.addView(send);
        root.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable doSend = () -> {
            String text = et.getText().toString().trim();
            if (text.isEmpty()) {
                toast("질문을 적어 주세요");
                return;
            }
            boolean[] sel = new boolean[boxes.length];
            boolean any = false;
            for (int i = 0; i < boxes.length; i++) {
                sel[i] = boxes[i].isChecked();
                any |= sel[i];
            }
            if (!any) {
                toast("보낼 AI를 하나 이상 골라 주세요");
                return;
            }
            sendAll(text, fresh.isChecked(), sel);
        };
        send.setOnClickListener(v -> doSend.run());
        et.setOnKeyListener((v, code, e) -> {
            if ((code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) && !e.isShiftPressed()) {
                if (e.getAction() == KeyEvent.ACTION_UP) doSend.run();
                return true;
            }
            return false;
        });

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.min(dp(640), dm.widthPixels - dp(24));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(28);
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE;
        try {
            wm.addView(root, lp);
            panel = root;
            input = et;
            et.requestFocus();
        } catch (Throwable t) {
            Diag.log("입력창 띄우기 실패: " + t);
            toast("입력창을 띄우지 못했습니다");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    // ---------- 창 찾기 ----------

    private List<AccessibilityWindowInfo> allWindows() {
        List<AccessibilityWindowInfo> ws = new ArrayList<>();
        try {
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            for (int i = 0; i < all.size(); i++) ws.addAll(all.valueAt(i));
        } catch (Throwable t) {
            Diag.log("창 목록 실패: " + t);
        }
        return ws;
    }

    private static String str(CharSequence c) {
        return c == null ? "" : c.toString().trim();
    }

    /** 고른 앱마다 화면에서 가장 큰 창 하나를 고른다. */
    private List<Target> findTargets(boolean[] sel) {
        Target[] best = new Target[Apps.NAMES.length];
        long[] area = new long[Apps.NAMES.length];
        Rect b = new Rect();
        for (AccessibilityWindowInfo w : allWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null) continue;
            int app = Apps.indexOf(str(r.getPackageName()));
            w.getBoundsInScreen(b);
            Diag.log("  창: " + str(r.getPackageName()) + " " + b.toShortString() + (app >= 0 ? " → " + Apps.NAMES[app] : ""));
            if (app < 0 || !sel[app]) continue;
            long a = (long) b.width() * b.height();
            if (best[app] == null || a > area[app]) {
                Target t = new Target();
                t.app = app;
                t.windowId = w.getId();
                t.displayId = w.getDisplayId();
                best[app] = t;
                area[app] = a;
            }
        }
        List<Target> out = new ArrayList<>();
        for (Target t : best) if (t != null) out.add(t);
        return out;
    }

    private AccessibilityNodeInfo rootOf(Target t) {
        for (AccessibilityWindowInfo w : allWindows()) if (w.getId() == t.windowId) return w.getRoot();
        return null;
    }

    private static List<AccessibilityNodeInfo> collect(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        if (root == null) return out;
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty() && out.size() < 5000) {
            AccessibilityNodeInfo n = q.poll();
            out.add(n);
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return out;
    }

    private static String nodeSummary(AccessibilityNodeInfo n) {
        String cls = str(n.getClassName());
        int dot = cls.lastIndexOf('.');
        String t = str(n.getText()), d = str(n.getContentDescription());
        if (t.length() > 30) t = t.substring(0, 30) + "…";
        return (dot >= 0 ? cls.substring(dot + 1) : cls) + (t.isEmpty() ? "" : " 글자='" + t + "'")
                + (d.isEmpty() ? "" : " 설명='" + d + "'") + (n.isClickable() ? " 클릭가능" : "");
    }

    // ---------- 버튼 누르기 ----------

    private static boolean matches(AccessibilityNodeInfo n, String key, boolean exact) {
        String text = str(n.getText()), desc = str(n.getContentDescription());
        if (exact) return text.equalsIgnoreCase(key) || desc.equalsIgnoreCase(key);
        String k = key.toLowerCase(Locale.ROOT);
        // 대화 본문에 걸리지 않도록 짧은 이름만 부분 일치 허용
        return (!text.isEmpty() && text.length() <= 40 && text.toLowerCase(Locale.ROOT).contains(k))
                || (!desc.isEmpty() && desc.length() <= 40 && desc.toLowerCase(Locale.ROOT).contains(k));
    }

    private static boolean clickableSelfOrAncestor(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo c = n; c != null; c = c.getParent()) if (c.isClickable()) return true;
        return false;
    }

    private boolean clickLabel(Target t, String spec, boolean logMisses) {
        List<AccessibilityNodeInfo> all = collect(rootOf(t));
        String[] keys = spec.split("\\|");
        for (int pass = 0; pass < 2; pass++) {
            for (String raw : keys) {
                String k = raw.trim();
                if (k.isEmpty()) continue;
                for (AccessibilityNodeInfo n : all) {
                    if (!n.isVisibleToUser() || !n.isEnabled()) continue;
                    if (!matches(n, k, pass == 0)) continue;
                    if (!clickableSelfOrAncestor(n)) continue;
                    Diag.log("  [" + Apps.NAMES[t.app] + "] 버튼 찾음 '" + k + "' → " + nodeSummary(n));
                    return click(t, n);
                }
            }
        }
        Diag.log("  [" + Apps.NAMES[t.app] + "] 버튼 못 찾음: 요소 " + all.size() + "개 중 [" + spec + "] 없음");
        if (logMisses) {
            int c = 0;
            for (AccessibilityNodeInfo x : all) {
                if (!x.isVisibleToUser()) continue;
                if (!x.isClickable() && str(x.getContentDescription()).isEmpty()) continue;
                if (str(x.getText()).length() > 60) continue;
                Diag.log("    · " + nodeSummary(x));
                if (++c >= 60) break;
            }
        }
        return false;
    }

    private boolean click(Target t, AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo c = n; c != null; c = c.getParent()) {
            if (c.isClickable()) {
                boolean r = c.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Diag.log("  클릭 명령 → " + (r ? "성공" : "거부됨"));
                if (r) return true;
                break;
            }
        }
        Rect b = new Rect();
        n.getBoundsInScreen(b);
        Diag.log("  버튼 위치 직접 터치: " + b.centerX() + "," + b.centerY());
        return tap(t, b.exactCenterX(), b.exactCenterY());
    }

    private boolean tap(Target t, float x, float y) {
        try {
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.Builder gb = new GestureDescription.Builder();
            gb.setDisplayId(t.displayId);
            gb.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
            return dispatchGesture(gb.build(), null, null);
        } catch (Throwable e) {
            Diag.log("  터치 실패: " + e);
            return false;
        }
    }

    // ---------- 글자 넣기 ----------

    /** 창 안의 입력칸. 여러 개면 가장 아래쪽(대화 입력창) 것을 고른다. */
    private AccessibilityNodeInfo findInput(Target t) {
        AccessibilityNodeInfo best = null;
        int bottom = -1;
        Rect b = new Rect();
        for (AccessibilityNodeInfo n : collect(rootOf(t))) {
            if (!n.isEditable() || !n.isVisibleToUser()) continue;
            n.getBoundsInScreen(b);
            if (b.bottom > bottom) {
                bottom = b.bottom;
                best = n;
            }
        }
        return best;
    }

    private boolean setText(AccessibilityNodeInfo in, String text) {
        in.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return in.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    // ---------- 세 곳에 보내기 ----------

    private void sendAll(final String text, final boolean fresh, final boolean[] sel) {
        if (busy) {
            toast("이전 질문을 보내는 중입니다");
            return;
        }
        busy = true;
        Diag.log("보내기 시작: " + text.length() + "자, 새 채팅=" + fresh);
        hidePanel();
        // 입력창을 닫은 뒤 화면이 정리될 시간을 준다
        h.postDelayed(() -> {
            try {
                List<Target> ts = findTargets(sel);
                for (int i = 0; i < results.length; i++) results[i] = sel[i] ? "화면에 없음" : null;
                if (ts.isEmpty()) {
                    busy = false;
                    toast("화면에 AI 앱 창이 없습니다. Claude·ChatGPT·Gemini를 화면 분할로 띄워 주세요.");
                    return;
                }
                runTarget(ts, 0, text, fresh);
            } catch (Throwable t) {
                busy = false;
                Diag.log("보내기 오류: " + t);
                toast("보내는 중 오류가 났습니다");
            }
        }, 350);
    }

    private void runTarget(final List<Target> ts, final int i, final String text, final boolean fresh) {
        if (i >= ts.size()) {
            report(text);
            return;
        }
        final Target t = ts.get(i);
        final Runnable next = () -> runTarget(ts, i + 1, text, fresh);
        try {
            if (fresh) {
                boolean ok = clickLabel(t, Apps.newChat(t.app), true);
                if (!ok) t.note = ", 새 채팅 버튼을 못 찾아 열린 대화에 보냄";
                h.postDelayed(() -> typeText(t, text, next, 0), ok ? 1200 : 100);
            } else {
                typeText(t, text, next, 0);
            }
        } catch (Throwable e) {
            Diag.log("  [" + Apps.NAMES[t.app] + "] 오류: " + e);
            results[t.app] = "오류";
            next.run();
        }
    }

    private void typeText(final Target t, final String text, final Runnable next, final int attempt) {
        try {
            AccessibilityNodeInfo in = findInput(t);
            if (in == null) {
                if (attempt < 3) {
                    h.postDelayed(() -> typeText(t, text, next, attempt + 1), 500);
                    return;
                }
                Diag.log("  [" + Apps.NAMES[t.app] + "] 입력창 못 찾음");
                results[t.app] = "입력창을 못 찾음";
                next.run();
                return;
            }
            boolean ok = setText(in, text);
            if (!ok) {
                // 한 번 눌러 입력 상태로 만든 뒤 다시 시도
                in.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                if (attempt < 3) {
                    h.postDelayed(() -> typeText(t, text, next, attempt + 1), 500);
                    return;
                }
                Diag.log("  [" + Apps.NAMES[t.app] + "] 글자 넣기 거부됨: " + nodeSummary(in));
                results[t.app] = "글자를 넣지 못함";
                next.run();
                return;
            }
            Diag.log("  [" + Apps.NAMES[t.app] + "] 글자 넣음");
            h.postDelayed(() -> pressSend(t, next, 0), 500);
        } catch (Throwable e) {
            Diag.log("  [" + Apps.NAMES[t.app] + "] 오류: " + e);
            results[t.app] = "오류";
            next.run();
        }
    }

    private void pressSend(final Target t, final Runnable next, final int attempt) {
        boolean ok = false;
        try {
            ok = clickLabel(t, Apps.send(t.app), attempt >= 2);
        } catch (Throwable e) {
            Diag.log("  [" + Apps.NAMES[t.app] + "] 오류: " + e);
        }
        if (!ok && attempt < 2) {
            h.postDelayed(() -> pressSend(t, next, attempt + 1), 500);
            return;
        }
        results[t.app] = ok ? "보냄" + t.note : "글자는 넣었지만 전송 버튼을 못 찾음";
        h.postDelayed(next, 350);
    }

    private void report(String text) {
        busy = false;
        StringBuilder sb = new StringBuilder();
        boolean allOk = true;
        for (int i = 0; i < results.length; i++) {
            if (results[i] == null) continue;
            if (sb.length() > 0) sb.append("\n");
            sb.append(Apps.NAMES[i]).append(": ").append(results[i]);
            if (!results[i].startsWith("보냄")) allOk = false;
        }
        Diag.log("결과 → " + sb.toString().replace('\n', ' '));
        // 한 곳이라도 실패했으면 질문을 남겨 두어 다시 보낼 수 있게 한다
        prefs(this).edit().putString("draft", allOk ? "" : text).apply();
        toast(sb.toString());
    }
}
