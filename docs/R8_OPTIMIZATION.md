# R8 최적화 설정과 라이브러리 확인

앱의 `release` 빌드에서 `isMinifyEnabled = true`, `isShrinkResources = true`를 사용한다. AGP 9.3.1에서 계속 지원하는 기존 DSL과 `proguard-android-optimize.txt`를 유지한다. `gradle.properties`의 `android.r8.strictFullModeForKeepRules=false`, `android.r8.optimizedResourceShrinking=false`를 제거해 AGP의 기본 최적화 동작을 사용한다.

`data`, `domain`은 앱과 함께 최종 단계에서 최적화하므로 각 라이브러리 모듈의 `isMinifyEnabled = false`를 유지한다. 라이브러리가 제공하는 consumer rules와 KSP가 생성하는 규칙은 최종 앱 R8 입력으로 전달된다.

- [R8 활성화와 AGP 버전별 동작](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization)
- [라이브러리 최적화와 consumer rules](https://developer.android.com/topic/performance/app-optimization/library-optimization)
- [AGP 9의 엄격한 keep 규칙과 생성자 지정](https://developer.android.com/topic/performance/app-optimization/add-keep-rules)

## 라이브러리별 판단

2026-12-19 기준 공식 문서, `releaseRuntimeClasspath` 및 실제 사용 버전의 AAR/JAR에 포함된 규칙을 확인했다. SDK가 이미 제공하는 규칙은 앱에서 복제하지 않는다.

| 라이브러리 | 확인한 규칙과 현재 사용 방식 | 앱에서 추가할 설정 |
| --- | --- | --- |
| Room 2.8.4 | `room-runtime-android`의 `proguard.txt`가 `RoomDatabase` 구현과 기본 생성자를 보존한다. Entity와 DAO는 생성된 코드로 접근한다. | 별도 규칙 없음. DB 이름·스키마는 변경하지 않는다. |
| Hilt 2.60.1 / KSP | Hilt AAR의 EntryPoint 규칙과 KSP의 `META-INF/proguard/*LazyClassKeys.pro`가 ViewModel 등 생성 코드의 요구를 처리한다. | 별도 규칙 없음. 모든 ViewModel이나 DI 패키지를 보존하지 않는다. |
| Navigation 2.9.8 / Kotlin Serialization 1.11.0 | Navigation과 Serialization의 consumer rules를 사용한다. 현재 `Route`는 `@Serializable`이며 이름 있는 companion object를 사용하지 않는다. | 별도 규칙 없음. 이름 있는 companion을 추가하면 Serialization의 공식 예외 규칙을 재검토한다. |
| Compose / Lifecycle / Activity / Core / Material | Compose 런타임 최적화와 ViewModel 생성자 등 AndroidX의 consumer rules를 사용한다. 현재 앱은 리플렉션으로 UI 클래스를 생성하지 않는다. | 별도 규칙 없음. AndroidX 전체를 보존하지 않는다. |
| DataStore Preferences 1.2.1 | Preferences Core의 `proguard.txt`가 내부 protobuf 메시지 필드를 보존한다. 앱은 문자열로 지정한 Preferences 키를 사용한다. | 별도 규칙 없음. |
| Coroutines 1.11.0 | Core와 Android JAR에 R8 전용 규칙이 포함되어 Main dispatcher, volatile 필드와 런타임 최적화를 처리한다. | 별도 규칙 없음. |
| AdMob 25.4.0 | `play-services-ads` AAR에 WebKit 경계·내부 protobuf 등을 위한 `proguard.txt`가 포함되어 있다. 별도 mediation adapter는 사용하지 않는다. | 별도 규칙 없음. `com.google.android.gms.**` 전체를 보존하지 않는다. 어댑터를 추가하면 해당 공급자의 가이드를 확인한다. |
| Firestore 26.5.0 (Firebase BOM 34.17.0) | SDK consumer rules를 사용한다. `DocumentSnapshot.get()`/`getString()`으로 필드를 읽고 `LotteryDraw`를 직접 구성하며 `toObject()` 같은 모델 리플렉션을 사용하지 않는다. | 모델 보존 규칙 없음. 향후 객체 매핑을 도입하면 해당 모델에 한정해 재검토한다. |
| Crashlytics 20.1.0 / Gradle plugin 3.0.7 | 플러그인이 R8 매핑을 자동으로 업로드한다. | 앱 규칙에 `SourceFile,LineNumberTable` 메타데이터를 보존한다. 배포 시 매핑 업로드를 끄지 않는다. |
| Android WebView | JavaScript는 사용하지만 `addJavascriptInterface()`로 앱 객체를 노출하지 않는다. Android 기본 규칙도 `@JavascriptInterface` 메서드를 처리한다. | 별도 규칙 없음. |

테스트 전용 JUnit, Mockito, Espresso, Compose UI Test 및 빌드 플러그인은 배포 런타임 코드의 보존 대상이 아니다.

참고한 공급자 문서:

- [Room 릴리스와 내장 ProGuard 규칙](https://developer.android.com/jetpack/androidx/releases/room)
- [Hilt 빌드 설정](https://dagger.dev/hilt/gradle-setup.html)
- [Kotlin Serialization의 기본 규칙과 named companion 예외](https://kotlinlang.org/docs/serialization-get-started.html#configure-r8-for-kotlin-serialization-in-android-projects)
- [Coroutines Android 최적화](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-android/)
- [Google Mobile Ads 설정](https://developers.google.com/admob/android/quick-start)
- [Firebase Android SDK의 consumer rules 정책](https://github.com/firebase/firebase-android-sdk#proguarding)
- [Crashlytics 난독화 보고서와 매핑 업로드](https://firebase.google.com/docs/crashlytics/android/get-deobfuscated-reports)

## 검증과 배포

로컬 검증에서는 실제 배포가 아닌 빌드의 Crashlytics 매핑 업로드를 제외한다. 이 명령은 Play에 게시하지 않는다.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug \
  :app:bundleRelease -x :app:uploadCrashlyticsMappingFileRelease --no-daemon
```

CI에서도 테스트용 Firebase/AdMob 설정으로 최적화된 릴리스 번들을 만들고 매핑 업로드를 제외한다. CI와 CD는 `app/build/outputs/mapping/release/`의 매핑·설정·축소 보고서를 아티팩트로 보관한다. 실제 CD의 `bundleRelease`는 기존 Crashlytics 매핑 자동 업로드를 사용한다.

빌드 후 `app/build/outputs/mapping/release/configuration.txt`에서 라이브러리와 생성 코드의 규칙이 병합되었는지 확인한다. 누락 클래스가 발생하면 해당 의존성과 SDK의 공식 안내를 확인하고, `-ignorewarnings`, `-dontwarn **` 또는 패키지 전체 보존으로 숨기지 않는다.

기기 또는 Play 내부 테스트에서 다음을 확인한다. 일반 JVM 단위 테스트와 debug 빌드만으로는 R8가 변경한 코드의 실행을 검증할 수 없다.

1. 앱 시작과 번호 생성, 홈·기록·설정 화면 이동, WebView 경로 인자 전달.
2. 기존 생성 기록 조회, 새 기록 저장·삭제, 앱 재실행 후 Room/Preferences 데이터 읽기.
3. Firestore 최신 회차·과거 회차 조회, 캐시 사용 및 오프라인 재시도.
4. 배너·앱 오픈 광고의 테스트 광고 표시, 알림 예약·수신, 이미지 저장·공유.
5. 테스트 릴리스의 Crashlytics 보고서에서 파일명·행 번호가 복원되는지 확인.

Play Console의 앱 번들 탐색기에서 최종 업로드한 AAB의 압축 전 DEX 크기와 최적화·축소·난독화 지표를 확인한다. 로컬 DEX 크기의 감소율은 Play의 세 지표와 같은 값이 아니다. [DEX 코드 최적화 측정 안내](https://developer.android.com/google/play/vitals/code-optimization)

## 적용 후 로컬 검증 결과 (2026-12-19)

동일한 소스에서 R8 적용 전후 `:app:bundleRelease`를 빌드해 비교했다. 아래 크기는 압축 전 DEX 합계이며 MB는 1,000,000바이트로 계산했다.

| 항목 | 적용 전 | 적용 후 |
| --- | --- | --- |
| 압축 전 DEX | 63,743,748바이트 (63.74MB) | 7,694,876바이트 (7.69MB), 87.9% 감소 |
| DEX 파일 수 | 5개 | 1개 |
| AAB 파일 크기 | 19.77MB | 10.48MB |

AAB에 포함된 `BUNDLE-METADATA/com.android.tools/r8.json`은 R8 9.3.16, 코드 최적화·축소·난독화 활성화, ProGuard 호환 모드 비활성화, 통합 리소스 축소 활성화를 기록한다. `100 - noOptimizationPercentage`는 94.96%, `100 - noShrinkingPercentage`는 95.47%, `100 - noObfuscationPercentage`는 95.50%다. 이 값은 DEX 바이트 감소율과 구분한다.

단위 테스트 25개, debug lint, debug APK 및 최적화 release AAB 빌드가 통과했다. 최종 `configuration.txt`에서 SDK와 생성 코드의 보존 규칙 병합을 확인했으며, AAB에 `proguard.map`이 포함되어 있다. `app/build/outputs/mapping/release/configanalyzer.html`에서도 규칙의 영향을 확인할 수 있다. [R8 Configuration Analyzer 안내](https://developer.android.com/topic/performance/app-optimization/r8-configuration-analyzer)

기기 기능 테스트, Crashlytics 서버의 매핑 복원 및 Play Console의 최종 수치는 아직 확인하지 않았다. 배포 전 위의 내부 테스트 절차를 수행한다.
