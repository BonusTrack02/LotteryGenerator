# 추첨 결과 푸시

설정 화면의 **추첨 결과 알림**은 기본 꺼짐입니다. 기존 매일 알림과 별도로 저장하며, 켤 때 Android 알림 권한을 확인합니다. 권한이나 채널이 차단되어 있으면 기기 알림 설정으로 이동할 수 있습니다.

앱은 설정에 따라 Firebase Cloud Messaging 토픽을 구독하거나 해제합니다. 앱 시작과 FCM 토큰 갱신 시 다시 반영하며, 오프라인 상태의 구독 변경은 FCM SDK가 저장하고 재시도합니다. 릴리스는 `lotto_draw_results_v1`, 디버그는 `lotto_draw_results_v1_debug`를 사용합니다.

## 서버 메시지 규약

FCM HTTP v1 또는 Admin SDK에서 **notification 필드 없이 data 메시지**를 보냅니다. 백그라운드에서도 앱이 수신 동의 여부를 확인하기 위해서입니다. FCM 콘솔의 일반 알림 메시지는 이 경로를 사용하지 않습니다.

```json
{
  "message": {
    "topic": "lotto_draw_results_v1",
    "data": {
      "type": "draw_result",
      "round": "1250"
    },
    "android": {
      "priority": "high",
      "ttl": "86400s",
      "collapse_key": "draw_result"
    }
  }
}
```

`round`는 양의 정수 문자열이어야 합니다. 앱은 잘못된 메시지, 알림 설정이 꺼진 경우, 권한 또는 채널이 차단된 경우에는 표시하지 않습니다. 마지막으로 처리한 회차를 기기에 저장해 같은 회차의 중복 전달과 늦게 도착한 과거 회차를 억제합니다. 알림을 누르면 기록 화면을 새로 열고 최신 결과를 조회해 비교합니다. 수신 시 서버 조회는 하지 않습니다.

FCM은 즉시 또는 정확히 한 번 전달을 보장하지 않습니다. 기기 오프라인, 강제 종료, 절전 정책 등에 따라 지연·누락될 수 있으며, 앱에서는 기록 화면에서도 결과를 확인할 수 있습니다.

## 검증

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

실제 기기에서는 디버그 토픽으로 위 data 메시지를 보내 포그라운드·백그라운드 수신, 알림 클릭 후 기록 화면 진입, 설정을 끈 직후 도착한 메시지 억제, 권한·채널 차단, 동일 회차 재전송을 확인합니다. 실제 푸시 발송에는 해당 Firebase 프로젝트의 FCM API와 발송 권한이 필요합니다.

참고: [FCM 토픽](https://firebase.google.com/docs/cloud-messaging/topic-messaging), [Android 수신 처리](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [메시지 우선순위](https://firebase.google.com/docs/cloud-messaging/android/message-priority).
