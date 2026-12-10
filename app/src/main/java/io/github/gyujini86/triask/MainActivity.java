package io.github.gyujini86.triask;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private LinearLayout box;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, pad);
        sv.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.setFitsSystemWindows(true);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        draw();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setLineSpacing(dp(3), 1f);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(t);
    }

    private void space(int h) {
        box.addView(new View(this), new LinearLayout.LayoutParams(1, dp(h)));
    }

    private void button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        box.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void draw() {
        box.removeAllViews();
        boolean on = TriService.instance != null;
        text("AI 동시 질문", 24, true);
        text("질문을 한 번 적으면 화면에 떠 있는 Claude, ChatGPT, Gemini에 한꺼번에 보냅니다.", 14, false);
        space(16);

        text(on ? "접근성 서비스: 켜짐" : "접근성 서비스: 꺼짐", 17, true);
        if (!on) {
            text("설정 > 접근성 > 설치된 앱에서 「AI 동시 질문」을 켜 주세요. 회색으로 막혀 있으면 앱 정보 > 오른쪽 위 점 세 개 > 「제한된 설정 허용」을 먼저 누릅니다.", 14, false);
        }
        space(6);
        button("접근성 설정 열기", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("앱 정보 열기 (제한된 설정 허용)", v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:" + getPackageName()))));
        space(16);

        text("쓰는 법", 17, true);
        text("1. Claude, ChatGPT, Gemini를 화면 분할로 나란히 띄웁니다.\n"
                + "2. 화면 구석의 「AI」 버튼을 누릅니다. 버튼은 끌어서 옮길 수 있습니다.\n"
                + "3. 질문을 적고 Enter 또는 「보내기」를 누릅니다.\n"
                + "4. 「새 채팅」을 켜면 각 앱에서 새 대화를 열고 보냅니다.\n"
                + "화면에 없는 앱은 건너뛰고, 결과를 아래쪽 알림 글로 알려 줍니다.", 14, false);
        space(12);

        Switch sw = new Switch(this);
        sw.setText("화면에 「AI」 버튼 띄우기");
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        sw.setPadding(0, dp(10), 0, dp(10));
        sw.setChecked(TriService.prefs(this).getBoolean("bubble", true));
        sw.setOnCheckedChangeListener((v, c) -> {
            TriService.prefs(this).edit().putBoolean("bubble", c).apply();
            if (TriService.instance != null) TriService.instance.applyBubble();
        });
        box.addView(sw);

        button("지금 입력창 열기", v -> {
            if (TriService.instance == null) {
                Toast.makeText(this, "접근성 서비스를 먼저 켜 주세요", Toast.LENGTH_LONG).show();
            } else {
                moveTaskToBack(true);
                box.postDelayed(() -> {
                    if (TriService.instance != null) TriService.instance.togglePanel();
                }, 400);
            }
        });

        space(16);
        text("한 곳이라도 안 보내지면 아래 버튼으로 기록을 복사해 Claude에 붙여넣어 주세요. 어떤 버튼을 못 찾았는지 적혀 있습니다.", 13, false);
        button("진단 기록 복사", v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            String head = "AI 동시 질문 진단 / " + android.os.Build.MODEL + " / Android " + android.os.Build.VERSION.RELEASE + "\n";
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("진단", head + Diag.dump()));
            Toast.makeText(this, "복사했습니다", Toast.LENGTH_SHORT).show();
        });
    }
}
