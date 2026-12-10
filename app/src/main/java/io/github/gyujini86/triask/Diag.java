package io.github.gyujini86.triask;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 무엇을 찾고 눌렀는지 남기는 기록. 앱에서 복사해 원인을 볼 때 쓴다. */
final class Diag {
    private static final StringBuilder SB = new StringBuilder();

    private Diag() {}

    static synchronized void log(String s) {
        if (SB.length() > 20000) SB.delete(0, 6000);
        SB.append(new SimpleDateFormat("HH:mm:ss.SSS", Locale.KOREA).format(new Date())).append(' ').append(s).append('\n');
    }

    static synchronized String dump() {
        return SB.toString();
    }
}
