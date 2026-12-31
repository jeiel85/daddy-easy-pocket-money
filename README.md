# 아빠 용돈

![아빠 용돈](docs/assets/feature-graphic.png)

카드를 쓰면 알림을 읽어 저절로 적고, 다음 용돈까지 오늘 얼마를 쓸 수 있는지 보여 주는 안드로이드 용돈 장부입니다. 기록은 휴대폰 안에만 저장되고, 앱에는 인터넷 권한이 없습니다.

## 기능

- **오늘 쓸 수 있는 돈**: 남은 용돈에서 아직 나가지 않은 고정비를 떼고 다음 용돈 날까지 남은 날로 나눕니다. 용돈 받는 날은 달력의 1일이 아니어도 됩니다
- **저절로 적기**: 카드사 문자와 카드·은행·페이 앱의 결제 알림을 읽어 금액, 가게, 카드, 할부를 적습니다. 문자와 앱 알림이 함께 와도 한 건으로 묶고, 승인이 취소되면 셈에서 뺍니다. 카드값이 통장에서 나간 알림은 적지 않습니다
- **용돈 아님**: 같은 카드로 쓴 생활비나 회사 돈은 적어 두기만 하고 용돈에서 빼지 않습니다. 카드마다 기본값을 정합니다
- **카드값**: 결제일만 적으면 이용 기간을 잡아 다음 결제일에 나갈 돈을 셉니다. 할부는 달마다 나눕니다. 명세서와 다르면 마감일을 하루씩 옮깁니다
- **매달 나가는 돈**: 휴대폰 요금이나 구독료를 정한 날에 적고, 같은 금액의 카드 알림이 오면 한 건으로 묶습니다
- 문자 여러 건 붙여 넣기, 찾기, 분류별 통계, 자동 백업과 되살리기, CSV, 결제일·하루 정리 알림, 앱 잠금, 위젯, 어두운 화면

## 구조

MVVM 한 모듈입니다. 화면은 상태를 받아 그리고, 바꾸는 일은 `PocketActions`로만 부탁합니다.

| 패키지 | 맡은 일 |
| --- | --- |
| `domain` | 화면과 저장소를 모르는 규칙. 하루치(`Pocket`), 카드 이용 기간(`Bills`), 결제 알림 읽기(`ReceiptParser`), 백업·CSV 형식, 1.0 장부 바꾸기(`OldPocket`) |
| `data` | Room 표와 마이그레이션, `PocketRepository`(겹친 알림 묶기·취소·고정비 적기는 모두 트랜잭션), 설정, 파일 읽고 쓰기 |
| `notification` | 결제 알림을 받는 `CardListener`, 적었다고 알리는 조용한 알림, 결제일·하루 정리 알람 |
| `widget` | 홈 화면 위젯 |
| `viewmodel` | 장부를 화면용 상태로 정리, 저장·되돌리기·백업 흐름 |
| `ui` | `theme`(색·글꼴), `components`(입력칸·기록 줄·아이콘), `screens`(화면) |

지킬 것

- 결제 알림이 아닌 알림은 읽자마자 버리고, 알림 원문은 어디에도 저장하거나 로그로 남기지 않습니다. 인터넷 권한을 넣지 않습니다.
- 새 카드사의 문구를 다룰 때는 `ReceiptParserTest`에 그 문구를 먼저 넣습니다. 광고와 카드값 출금을 지출로 적지 않는 시험을 함께 지킵니다.
- 데이터베이스를 바꾸면 버전을 올리고 마이그레이션과 `MigrationTest`를 함께 고칩니다. 장부를 비우고 새로 만드는 방식(`fallbackToDestructiveMigration`)은 쓰지 않습니다.
- 노랑은 '오늘 쓸 수 있는 돈'에만 씁니다.

## 빌드와 확인

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

JDK 21이 필요합니다. 시험은 모든 화면을 `app/build/screens/`에 그림으로 남기며, CI에서는 `screens` 산출물로 받습니다. 디버그판은 패키지 이름이 달라(`.debug`) 릴리스판과 나란히 설치됩니다.

- Application ID: `com.jeiel85.daddypocket`
- 버전: 2.0.0 (`versionCode` 3), minSdk 24, targetSdk 36
- 릴리스 서명 파일은 `.keystore/`에만 두고 Git에 넣지 않습니다. 서명 값은 `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` 환경 변수나 `.keystore/release-signing.properties`(`keystorePath`, `storePassword`, `keyPassword`)에서 읽습니다.
- `./gradlew :app:exportReleaseToDesktop`은 Play용 AAB와 릴리스 노트를 바탕화면 Build 폴더로 내보냅니다.

## 글꼴과 그림

- Pretendard: SIL Open Font License 1.1. 필요한 글자만 추려 이름을 바꿔 넣었고, 전문은 `app/src/main/assets/licenses/`에 있습니다.
- 아이콘 원본: `art/icon-1024.png`

## 라이선스

모든 권리를 보유합니다. 저장소는 공개돼 있지만 오픈소스가 아닙니다. 자세한 조건은 [LICENSE](LICENSE)에 있습니다.
