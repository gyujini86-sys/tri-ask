# AI 동시 질문

갤럭시탭에서 Claude · ChatGPT · Gemini 앱을 화면 분할로 띄워 놓고, 질문을 한 번 적으면 세 앱에 한꺼번에 보내는 안드로이드 앱입니다.

> 비공식 개인 프로젝트입니다. Anthropic, OpenAI, Google과 관련이 없습니다. 인터넷 권한이 없고 화면 내용을 밖으로 보내지 않습니다.

## 쓰는 법

1. [Releases](../../releases)에서 `TriAsk.apk`를 받아 설치합니다.
2. 앱 → **접근성 설정 열기** → 설치된 앱 → **AI 동시 질문** 켜기 (막혀 있으면 앱 정보 → ⋮ → 제한된 설정 허용)
3. 세 AI 앱을 화면 분할로 띄우고, 화면 구석의 **AI** 버튼을 눌러 질문을 적은 뒤 Enter.

## 동작 원리

접근성 서비스로 화면의 앱 창을 훑어 대상 앱마다 입력칸에 글을 넣고(`ACTION_SET_TEXT`), 전송 버튼을 이름으로 찾아 누릅니다. 버튼 이름은 [Apps.java](app/src/main/java/io/github/gyujini86/triask/Apps.java)에 있고, 앱 업데이트로 이름이 바뀌면 여기를 고칩니다.
