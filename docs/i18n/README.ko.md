<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>Apple 리마인더와 같은 UI로 Android에서 편집하고, Apple 기기에서 모든 내용을 즉시 확인하세요.</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.es.md">Español</a> · <strong>한국어</strong> · <a href="README.it.md">Italiano</a> · <a href="README.fr.md">Français</a> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="Android용 다운로드 (APK)"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="Wear OS용 다운로드 (APK)"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="홈 스크롤 및 태그"><br><sub>홈 및 태그</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="목록 드래그 재정렬"><br><sub>목록 재정렬</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="카드 드래그 재정렬"><br><sub>카드 재정렬</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="섹션 간 드래그"><br><sub>섹션 간 이동</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="들여쓰기 및 스와이프"><br><sub>들여쓰기 및 스와이프</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="컨텍스트 메뉴"><br><sub>컨텍스트 메뉴</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="인라인 빠른 편집"><br><sub>빠른 편집 카드</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="세부 정보 및 선택기"><br><sub>세부 정보 및 선택기</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="스마트 정렬"><br><sub>스마트 정렬</sub></td>
  </tr>
</table>

## Android에서 무엇을 할 수 있나요?

### 리마인더 추가 및 관리

| 유형 | 기능 | 지원 여부 |
| --- | --- | :---: |
| 리마인더 | 리마인더 생성, 편집, 완료, 다시 열기 및 삭제 | ✅ |
| 세부 정보 | 제목과 메모 편집, URL 추가 | ✅ |
| 깃발 및 우선순위 | 항목에 깃발 표시/해제, 높음·중간·낮음 우선순위 설정 | ✅ |
| 사진 | 사진 촬영, 갤러리에서 사진 첨부 및 제거 | ✅ |
| 문서 | 문서를 바로 스캔하여 리마인더에 첨부 | ❌ |
| 하위 작업 | 하위 작업 추가, 편집, 펼치기 및 접기 | ✅ |
| 하위 작업 | 드래그로 순서 변경, 상위 항목 아래로 들여쓰기 또는 최상위로 이동 | ✅ |
| 일괄 편집 | 여러 리마인더의 날짜, 시간, 태그, 깃발 및 우선순위를 한 번에 설정 | ✅ |
| 일괄 작업 | 선택한 리마인더를 다른 목록이나 섹션으로 이동, 완료 표시 또는 삭제 | ✅ |
| 완료됨 | 완료된 리마인더 보기, 숨기기 및 지우기 | ✅ |
| 최근 삭제된 항목 | 최근 30일간 삭제된 항목을 확인하고 개별 또는 일괄 복구 및 영구 삭제 | ✅ |
| 홈 화면 위젯 | 목록을 선택해 홈 화면에서 리마인더를 확인하고 체크 | ✅ |
| 인쇄 | 목록과 포함된 리마인더 인쇄 | ✅ |

### 시간, 반복 및 위치

| 유형 | 기능 | 지원 여부 |
| --- | --- | :---: |
| 날짜 및 시간 | 마감일, 특정 시간 또는 하루 종일 리마인더 설정 | ✅ |
| 시간대 | 리마인더 설정 시 시간대 선택 | ✅ |
| 사전 알림 | 마감 몇 분, 몇 시간 또는 며칠 전에 알림 받기 | ✅ |
| 긴급 리마인더 | 마감 시간에 알람이 울리며 다시 알림, 완료 또는 해제 선택 | ✅ |
| 반복 | 매시간, 매일, 매주, 매월, 매년, 평일 또는 주말 반복 | ✅ |
| 사용자 지정 반복 | 간격 설정, 요일 선택 및 종료일 지정 | ✅ |
| 사용자 지정 반복 | 매월 특정 날짜, 매년 특정 월 또는 '매월 마지막 평일' 같은 규칙 선택 | ✅ |
| 위치 | 장소를 검색하고 도착, 출발, 승차 또는 하차 조건 설정 | ✅ |
| 위치 | 도착, 출발 또는 승하차 시 Android에서 알림 트리거 | ❌ |
| 메시지 보낼 때 | 연락처를 선택해 메시지를 보낼 때 알림 받기 | ❌ |

긴급 알림에는 Android 알람 및 알림 권한이 필요합니다. Reminders는 위치 조건을 iCloud로 전송할 수 있습니다. 도착 또는 출발 알림을 사용한다면 Apple 기기에서 위치 접근 권한과 리마인더 설정을 확인하세요.

### 목록, 섹션 및 템플릿

| 유형 | 기능 | 지원 여부 |
| --- | --- | :---: |
| 내 목록 | 목록 생성, 이름 변경 및 삭제, 색상과 아이콘 선택 | ✅ |
| 외관 | 빠른 이모지 선택 또는 키보드에서 원하는 이모지를 목록 아이콘으로 입력 | ✅ |
| 내 목록 | 드래그로 목록 순서 변경, 고정 및 고정 해제 | ✅ |
| 그룹 | 그룹 생성, 이름 변경 및 삭제, 또는 한 목록을 다른 목록 위로 드래그해 그룹화 | ✅ |
| 섹션 | 섹션 생성, 이름 변경, 순서 변경, 삭제, 펼치기 및 접기 | ✅ |
| 보기 | 목록 보기와 열 보기 전환 | ✅ |
| 정렬 | 드래그로 수동 정렬 또는 마감일, 생성일, 우선순위, 제목별 오름차순/내림차순 정렬 | ✅ |
| 장보기 | 장보기 목록 생성 또는 일반 목록을 장보기 목록으로 변환 | ✅ |
| 장보기 카테고리 | 식료품을 자동으로 분류하고 수동 수정 내용 기억 | ✅ |
| 템플릿 | 완료된 항목 포함 여부를 선택해 목록을 템플릿으로 저장 | ✅ |
| 템플릿 | 템플릿으로 목록 생성, 템플릿 편집 및 삭제 | ✅ |

### 검색, 태그 및 스마트 목록

| 유형 | 기능 | 지원 여부 |
| --- | --- | :---: |
| 검색 | 모든 목록 또는 특정 목록 내에서 제목, 메모, 태그 및 URL 검색 | ✅ |
| 검색 | 검색 결과에 완료된 리마인더 포함 또는 숨기기 | ✅ |
| 태그 | 여러 태그 추가, 이름 변경, 항목에서 제거 또는 태그 삭제 | ✅ |
| 태그 브라우저 | 태그가 지정된 모든 리마인더 탐색 또는 선택한 태그로 필터링 | ✅ |
| 기본 스마트 목록 | 오늘, 예정, 전체, 깃발 표시, 긴급 및 완료됨 | ✅ |
| 기본 스마트 목록 | 모든 장보기 목록의 항목을 하나의 장보기 스마트 목록에서 확인 | ❌ |
| 오늘 및 예정 | '오늘'에서 당일 마감 및 기한 초과 항목 확인, '예정'에서 날짜별 일정 탐색 | ✅ |
| 홈 | 균일한 2열 그리드에서 기본 스마트 목록과 고정된 목록 표시, 숨기기 및 순서 변경 | ✅ |
| 사용자 지정 스마트 목록 | 태그, 날짜, 시간대, 위치, 깃발, 우선순위 및 목록으로 필터링 | ✅ |
| 복합 필터 | 조건 중 하나 또는 모두 일치, 특정 태그와 목록 포함 또는 제외 | ✅ |
| 날짜 필터 | 특정 날짜, 기간, 상대 기간 또는 날짜가 없는 리마인더 선택 | ✅ |
| 목록 변환 | 기본·공유 목록이 아닌 목록을 스마트 목록으로 변환하며 리마인더 이동 및 자동 태그 지정 | ✅ |

## 어떤 변경 사항이 iCloud에 반영되나요?

이 표는 **Android → iCloud** 방향을 다룹니다. 예를 들어 휴대폰에서 열 보기로 전환하거나 템플릿을 저장할 수 있지만, 이 설정은 기기에만 남고 Mac으로 전달되지 않습니다. ✅는 업로드 지원이 구현됨을, ❌는 누락되었거나 불안정함을 뜻합니다. 코드 기준으로 작성되었으며 일부 항목은 실제 iCloud 계정으로 추가 테스트가 필요합니다.

| 유형 | 기능 | 지원 여부 |
| --- | --- | :---: |
| 리마인더 | 생성, 편집, 완료, 다시 열기, 삭제 및 iCloud 목록 간 이동 | ✅ |
| 세부 정보 | 제목, 메모, 태그, 깃발, 우선순위 및 긴급 상태 | ✅ |
| 첨부 파일 | URL 1개 추가·편집·제거 및 이미지 추가·제거 | ✅ |
| 날짜 및 반복 | 마감일, 시간, 하루 종일 여부, 반복 규칙 및 종료일 | ✅ |
| 시간대 | 시간이 지정된 리마인더의 시간대 설정, 변경 또는 지우기 및 iCloud 동기화 | ✅ |
| 사전 알림 | 기존 알림에서 계정 식별자를 읽은 뒤 사전 알림 설정 또는 해제 | ✅ |
| 위치 | 도착·출발 조건 또는 차량 트리거와 함께 위치 저장 | ✅ |
| 하위 작업 | 하위 작업 생성·편집, 상위 항목 변경 또는 최상위로 이동 | ✅ |
| 목록 | 생성, 이름 변경, 삭제, 고정·고정 해제 및 고정 순서 변경, 일반/장보기 목록 전환 | ✅ |
| 외관 | 기본 색상, 지원 기호 및 이모지 아이콘(매핑되지 않은 로컬 아이콘은 클라우드 아이콘 유지) | ✅ |
| 그룹 | 그룹 생성, 이름 변경 및 삭제, 그룹 간 일반 목록 이동 | ✅ |
| 섹션 | 섹션 생성, 이름 변경, 삭제 및 순서 변경, 섹션 간 항목 이동 | ✅ |
| 스마트 목록 | 사용자 지정 스마트 목록 생성·편집·삭제, 일반/장보기 목록 변환, 필터 및 정렬 순서 업데이트 | ✅ |
| 정렬 | 기존 목록 순서 변경, 정렬 모드 변경, 미완료 리마인더·하위 작업·새 항목의 수동 순서 동기화 | ✅ |
| 정렬 | 새로 만든 목록의 정확한 사이드바 위치 유지 | ❌ |
| 최근 삭제된 항목 | 리마인더 복구 및 영구 삭제 | ✅ |
| 템플릿 | iCloud를 통한 템플릿 동기화 및 공유 | ❌ |
| 협업 | iCloud 공유 목록 배지는 표시되지만 공동 작업자 초대, 리마인더 할당, '나에게 할당됨' 보기는 불가 | ❌ |

열 보기, 접힌 섹션 및 기본 스마트 목록 표시 여부는 휴대폰에만 저장되며, 고정된 목록과 그 순서는 iCloud에 동기화됩니다. 템플릿으로 만든 목록은 iCloud에 동기화되지만, 템플릿 자체는 동기화되지 않습니다.

## iCloud는 어떻게 연결하나요?

1. 앱을 처음 열 때 안내되는 설정 절차를 따르세요.
2. 나중에 **설정 → iCloud 리마인더**에서 Apple 계정으로 로그인해 설정할 수도 있습니다. 로그인은 SRP를 통해 Apple 서버에 직접 연결되며(비밀번호가 평문으로 전송되지 않음), 세션 자격 증명은 제3자 서버를 거치지 않고 기기에 암호화되어 저장됩니다. 인증이 완료되면 곧 iCloud 목록과 리마인더가 표시됩니다.
3. **양방향**, **다운로드만**, **업로드만** 중 하나를 선택하세요.

로그인 전에 중요한 로컬 목록이 이미 있다면 **설정 → 기기 간 동기화 → 백업 및 복원**에서 백업을 내보낸 뒤 **로컬 리마인더와 병합**을 선택하세요(기존 로컬 목록은 자동으로 업로드되지 않으며 동기화 페이지에서 언제든 마이그레이션할 수 있습니다).

오프라인에서 수행한 편집은 기기에 보관되었다가 다시 연결되면 재시도됩니다. 동기화가 꺼져 있거나 **다운로드만** 모드일 때 만든 변경 사항과 새 목록도 계정의 로컬 대기열에 저장되며, 동기화를 다시 켜거나 **양방향** 또는 **업로드만**으로 전환하면 자동으로 업로드됩니다. 대기 중이거나 실패한 작업은 **대기 중 및 실패한 변경 사항**에서 확인할 수 있습니다.

**참고:** iCloud 리마인더를 로컬 전용 목록으로 이동하면 iCloud에서 원본이 삭제될 수 있습니다. 로컬 사본을 유지하려면 원본은 그대로 두고 로컬 목록에 새 리마인더를 만드세요.

[알려진 동기화 문제 및 수정 계획 (中文)](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>Apple 공식 기능 가이드</summary>

- [리마인더 세부 정보](https://support.apple.com/ko-kr/guide/iphone/iphec7a1de82/ios) · [날짜 및 반복](https://support.apple.com/ko-kr/guide/reminders/remnd4b206fb/mac) · [위치 및 차량 알림](https://support.apple.com/ko-kr/guide/reminders/remndc729e28/mac) · [완료 및 위젯](https://support.apple.com/ko-kr/guide/iphone/iph3fb74d597/ios) · [최근 삭제된 항목](https://support.apple.com/ko-kr/guide/iphone/iph51b488c05/ios)
- [목록 및 그룹](https://support.apple.com/ko-kr/guide/iphone/iph2c6cf708e/ios) · [일괄 편집, 섹션 및 정렬](https://support.apple.com/ko-kr/guide/iphone/iph82596cb20/ios) · [장보기 목록](https://support.apple.com/ko-kr/guide/iphone/iph80ba26e1f/ios) · [템플릿](https://support.apple.com/ko-kr/guide/iphone/iph3735c6147/ios) · [인쇄](https://support.apple.com/ko-kr/guide/iphone/iph46445b490/ios)
- [검색](https://support.apple.com/ko-kr/guide/iphone/iphd82e33605/ios) · [태그 및 아이콘](https://support.apple.com/ko-kr/119953) · [스마트 목록](https://support.apple.com/ko-kr/guide/iphone/iphe882772ed/ios) · [공유 및 할당](https://support.apple.com/ko-kr/guide/iphone/iph2a8f9121e/ios)

</details>

## 소스에서 빌드하기

Reminders는 ARM64 및 x86_64 기기의 Android 10 이상에서 실행됩니다. JDK 21, Android SDK 37, NDK 27.1.12297006, CMake 3.22.1 및 안정 버전 Rust를 설치한 뒤 `ANDROID_HOME`을 설정하고 저장소 루트에서 다음 명령을 실행하세요.

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## 크레딧

[Android 앱](../../todo/)은 Kotlin, Jetpack Compose 및 [Glasmio](../glasmio.md)를 사용합니다. [iCloud 동기화 엔진](../../rust/crates/quince-mobile/README.md)은 [Skykeep](https://github.com/YashwanthKamireddi/Skykeep)을 기반으로 합니다. Reminders는 [Apple의 비공개 웹 엔드포인트](../../rust/crates/quince-icloud/README.md)를 통해 iCloud에 연결하는 독립 서드파티 앱이며, 해당 엔드포인트가 변경되면 동기화에 영향을 줄 수 있습니다.

[저장소 라이선스 (GPL-3.0)](../../LICENSE) · [Glasmio 라이선스 (Apache-2.0)](../../licenses/Apache-2.0.txt) · [서드파티 고지](../../THIRD_PARTY_NOTICES.md)
