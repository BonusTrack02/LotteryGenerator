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

## 서버 발송과 재시도

`sync --notify`는 새 최신 회차의 `draws/{round}`와 `drawNotifications/{round}` 발송 대기 문서를 같은 Firestore 트랜잭션에 추가합니다. 저장이 끝나면 FCM HTTP v1에 data 메시지를 보냅니다. 여러 회차를 한 번에 보충하더라도 가장 최신 회차만 발송 대상으로 등록합니다. 초기 적재(`seed`)와 일반 `sync`는 알림을 등록하거나 발송하지 않습니다. 기존 데이터에 소급해서 알림을 만들지 않습니다.

발송 대기는 `completedAt == null` 단일 필드 조회로 가져오므로 별도 복합 인덱스는 필요하지 않습니다. 문서에는 회차, 상태, 시도 횟수, 발송 응답 ID와 완료 시각을 기록합니다. `drawNotifications`는 기존 Firestore 기본 차단 규칙에 따라 클라이언트에서 읽거나 쓸 수 없습니다.

FCM 발송 실패 시 대기 상태로 돌리고 Actions 실행을 실패 처리합니다. 결과가 이미 등록되어 있어도 다음 `--notify` 실행에서 미완료 알림을 다시 처리합니다. 발송 중에는 5분 동안 다른 실행이 처리하지 못하도록 임대 정보를 저장하고, 실행이 중단되면 임대가 만료된 뒤 재시도할 수 있습니다. 매 실행에서 미완료 기록을 최대 100개 처리하며, 최신 결과보다 오래된 대기 기록은 `superseded`로 완료 처리합니다.

FCM이 발송을 수락한 직후 프로세스가 중단되거나 완료 기록 저장에 실패하면 재시도에서 같은 회차를 다시 보낼 수 있습니다. 앱의 회차별 중복 억제가 이 경우에도 적용됩니다.

## 운영 활성화

1. 이 기능이 포함된 앱을 먼저 배포합니다. 릴리스 앱은 `LOTTO_FIRESTORE_PROJECT`와 같은 Firebase 프로젝트 설정을 사용해야 합니다.
2. 해당 프로젝트에서 **Firebase Cloud Messaging API** (`fcm.googleapis.com`)를 활성화합니다.
3. 기존 `LOTTO_SYNC_SERVICE_ACCOUNT`에 `cloudmessaging.messages.create` 권한을 추가합니다. 이 권한을 포함한 사용자 지정 역할이나 `roles/firebasecloudmessaging.admin` 역할을 사용할 수 있습니다. 기존 Firestore 권한에는 발송 대기 문서의 생성·조회·갱신을 위한 `datastore.entities.create`, `datastore.entities.get`, `datastore.entities.list`, `datastore.entities.update` 및 트랜잭션 권한도 필요합니다. 서비스 계정 키를 새로 만들지 않고 기존 WIF 인증을 그대로 사용합니다.
4. GitHub 저장소의 Actions 변수 **`LOTTO_DRAW_NOTIFICATIONS_ENABLED=true`**를 지정합니다. 값이 없거나 `true`가 아니면 기존 결과 저장만 실행합니다. 비활성화 중 등록된 회차의 알림은 나중에 소급 생성하지 않습니다.

이후 주간 실행과 **Run workflow**가 `--notify`를 사용합니다. 수동 실행도 새 최신 회차가 있으면 실제 사용자에게 발송하므로 운영 확인에는 주의합니다. 발송을 중지하려면 Actions 변수를 `false`로 바꿉니다. 이미 FCM에 전송된 메시지는 취소되지 않습니다.

로컬에서 발송까지 실행하려면 명시적으로 `--notify`를 지정합니다. 이 명령은 릴리스 토픽으로 실제 발송합니다.

```sh
npm --prefix functions run sync -- --project lotterygenerator-55a23 --notify
```

참고: [FCM HTTP v1 인증](https://firebase.google.com/docs/cloud-messaging/send/v1-api), [FCM IAM 권한](https://docs.cloud.google.com/iam/docs/roles-permissions/firebasecloudmessaging).

## 검증

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
npm --prefix functions ci
npm --prefix functions test
```

실제 기기에서는 디버그 토픽으로 위 data 메시지를 보내 포그라운드·백그라운드 수신, 알림 클릭 후 기록 화면 진입, 설정을 끈 직후 도착한 메시지 억제, 권한·채널 차단, 동일 회차 재전송을 확인합니다. 실제 푸시 발송에는 해당 Firebase 프로젝트의 FCM API와 발송 권한이 필요합니다.

서버 테스트는 FCM과 Firestore 트랜잭션 대역을 사용합니다. 결과·대기 기록의 원자적 생성, 최신 회차만 등록, 발송 실패 후 다음 예약 실행에서 재시도, 중복 실행 임대, 중단된 실행 복구, 완료 저장 실패 시 재시도를 검증하며 운영 서버에 쓰거나 실제 메시지를 발송하지 않습니다. Android CI에서 이 Node.js 22 테스트도 실행합니다.

참고: [FCM 토픽](https://firebase.google.com/docs/cloud-messaging/topic-messaging), [Android 수신 처리](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [메시지 우선순위](https://firebase.google.com/docs/cloud-messaging/android/message-priority).
