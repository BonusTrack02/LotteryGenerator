# LotteryGenerator

## You can download on...
[Google Play link](https://play.google.com/store/apps/details?id=com.bonustrack02.lotterygenerator)

릴리스 빌드는 R8 코드 최적화·난독화와 리소스 축소를 사용합니다. 라이브러리별 보존 규칙과 검증 방법은 [R8 최적화 안내](docs/R8_OPTIMIZATION.md)를 참고하세요.

## 앱에서 회차별 비교

기록 화면은 서버에 저장된 최신 추첨 결과를 기본 비교 회차로 선택합니다. 상단에서 회차를 검색하고 선택하면 아래의 모든 생성 기록에 같은 회차의 본번호 일치 개수, 보너스 일치 여부, 등수 조건이 표시됩니다. 생성일·실제 구매 여부와 관계없이 번호를 비교하는 기능이며, 생성 기록의 Room 스키마와 Unix 초 타임스탬프는 그대로 사용합니다.

최신 회차 조회는 `round` 내림차순으로 문서 한 개를 서버 우선으로 확인합니다. 선택한 회차는 먼저 `Source.CACHE`로 기기의 Firestore 캐시만 확인하고, 저장된 문서가 없을 때만 서버에 요청합니다. 과거 회차를 선택한 채 새로고침해도 해당 회차가 캐시에 있으면 다시 서버에서 읽지 않습니다. Android Firestore 캐시에 저장된 결과는 앱 재실행 후와 오프라인에서도 비교할 수 있으며, 저장된 결과라는 안내를 표시합니다. 캐시가 정리되거나 앱 데이터가 삭제되면 다음 조회 시 서버에서 다시 가져옵니다. 결과 조회가 실패하면 미당첨으로 판정하지 않고 재시도 안내를 표시합니다.

기록 화면의 최신 회차 새로고침은 조회가 끝난 시점부터 성공 시 60초, 실패 시 5초 동안 재요청을 제한합니다. 서버에 연결하지 못해 캐시만 반환된 경우에도 5초 후 다시 확인할 수 있습니다. 버튼 아래에 남은 초를 표시하며, 오류 화면의 다시 시도 버튼에도 같은 제한을 적용합니다. 대기 중에도 다른 회차를 선택하고 비교할 수 있습니다. 남은 시간은 기기의 경과 시간을 기준으로 계산합니다. 이 대기 상태는 기록 화면의 ViewModel에서 관리하며 앱 프로세스를 완전히 재시작하면 초기화됩니다.

```sh
./gradlew :app:assembleDebug :domain:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

## 추첨 결과 저장

Firestore의 `draws/{회차}` 문서에 `round`, `drawDate` (`YYYY-MM-DD`), `numbers` (본번호 6개), `bonusNumber`, `sourceUrl`, `importedAt`을 저장합니다. 초기 적재와 주간 갱신은 동행복권의 JSON 조회를 사용합니다. [동행복권 회차별 당첨번호](https://www.dhlottery.co.kr/lt645/winNumber)

GitHub Actions의 **Sync lotto draws**가 매주 토요일 21:10 KST에 새 회차를 확인합니다. 결과가 아직 저장되지 않았으면 21:40과 23:00 KST에 다시 시도합니다. Actions 탭의 **Run workflow**로 최신 발표 결과를 수동으로 확인할 수도 있습니다. 공개 저장소에 60일간 활동이 없으면 GitHub가 예약 실행을 비활성화할 수 있습니다. [GitHub Actions 예약 실행](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)

워크플로는 Workload Identity Federation으로 인증합니다. 저장소의 Actions 변수에 `LOTTO_FIRESTORE_PROJECT`, `LOTTO_WIF_PROVIDER`, `LOTTO_SYNC_SERVICE_ACCOUNT`를 지정합니다. 서비스 계정에는 Firestore의 조회, 트랜잭션 시작·종료, 새 문서 생성 권한이 필요합니다. 인증 제공자는 이 저장소의 기본 브랜치에서 실행되는 `sync-lotto-draws.yml`에 연결합니다. [Google Cloud GitHub 인증 설정](https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines)

추첨 결과 푸시는 앱 설정에서 **추첨 결과 알림**을 켠 사용자에게 발송합니다. 앱 알림 기능을 배포한 뒤 FCM API·서비스 계정 권한을 준비하고 Actions 변수 `LOTTO_DRAW_NOTIFICATIONS_ENABLED`를 `true`로 지정하면, 새 결과 저장 후 FCM 발송을 실행합니다. 발송 실패는 다음 실행에서 재시도합니다. [알림 설정·발송 규약·운영 활성화](docs/DRAW_NOTIFICATIONS.md)

로컬 작업에는 Node.js 22와 대상 Firestore 프로젝트 권한이 있는 Application Default Credentials를 사용합니다. [로컬 ADC 설정](https://docs.cloud.google.com/docs/authentication/provide-credentials-adc)

```sh
npm --prefix functions ci
npm --prefix functions test
npm --prefix functions run seed -- --dry-run
gcloud auth application-default login --project lotterygenerator-55a23
npm --prefix functions run seed -- --project lotterygenerator-55a23
npm --prefix functions run sync -- --project lotterygenerator-55a23
```

초기 적재는 1회부터 최신 회차까지 모두 검증한 뒤, 비어 있는 문서를 회차 순으로 추가합니다. 같은 내용이 이미 저장된 회차는 건너뛰고, 기록과 원본이 다른 회차를 발견하면 해당 전송을 중단합니다. 중간에 중단되면 같은 명령으로 다시 실행할 수 있습니다.

예약 실행이 실패하면 해당 실행 로그를 확인하고 **Run workflow**로 다시 시도합니다. 동행복권 결과를 수동으로 확인한 경우 다음 회차를 아래 형식으로 등록할 수 있습니다.

```json
{
  "round": 1250,
  "drawDate": "2026-11-14",
  "numbers": [1, 5, 18, 23, 27, 28],
  "bonusNumber": 8
}
```

```sh
npm --prefix functions run seed -- --project lotterygenerator-55a23 --draw-file /path/to/draw.json
```
