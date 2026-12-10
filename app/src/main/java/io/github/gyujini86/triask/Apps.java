package io.github.gyujini86.triask;

/** 대상 앱과 앱별 버튼 이름. VibeKey 매퍼에서 갤럭시 탭(한국어)으로 확인한 이름이 맨 앞. */
final class Apps {
    static final String[] NAMES = {"Claude", "ChatGPT", "Gemini"};
    private static final String[][] PKGS = {
            {"com.anthropic.claude"},
            {"com.openai.chatgpt"},
            {"com.google.android.apps.bard", "com.google.android.googlequicksearchbox"},
    };
    private static final String[] SEND = {
            "보내기|Send message|Send Message|Send|메시지 보내기|전송",
            "프롬프트 보내기|Send prompt|보내기|Send message|Send|메시지 보내기|전송",
            "보내기|메시지 보내기|Send message|Send|전송",
    };
    private static final String[] NEW_CHAT = {
            "새 채팅|새 세션|New chat|New session|Start new chat|새 대화",
            "새 채팅|New chat|새 대화|Start new chat",
            "새 채팅|New chat|새 대화|Start new chat",
    };

    private Apps() {}

    /** 패키지가 대상 앱이면 0~2, 아니면 -1. */
    static int indexOf(String pkg) {
        if (pkg == null) return -1;
        for (int i = 0; i < PKGS.length; i++) for (String p : PKGS[i]) if (p.equals(pkg)) return i;
        return -1;
    }

    static String send(int i) {
        return SEND[i];
    }

    static String newChat(int i) {
        return NEW_CHAT[i];
    }
}
