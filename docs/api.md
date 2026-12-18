# API 목록 (회색갈기SW)

이미 만든 API와 앞으로 만들 API를 기능별로 모은 문서입니다. 코드가 바뀌면 이 문서도 같이 고칩니다.

- 기준: `main` (2026-12-16, PR 23 머지 후)
- 요청·응답의 정확한 필드는 Swagger UI(`/swagger-ui.html`, JSON은 `/v3/api-docs`)가 기준입니다. 이 문서는 "무엇이 있고 누가 쓰는가"를 한눈에 보는 용도입니다.
- 테이블 구조는 [erd.md](erd.md)를 봅니다.

## 공통

- **상태 표시**: ✅ 구현됨 · 📝 예정(기획 확정, 구현 전) · 💡 기획 전(후보만 있음)
- **본문 형식**: JSON. 날짜는 `2027-01-31`, 시각은 `09:00`, 월은 `2027-01`.
- **오류**: 400 입력 오류, 403 권한 없음, 404 없는 id, 409 규칙 위반(중복, 사용 중, 이미 처리됨 등). 사용자 API는 오류 본문을 problem details로 돌려줍니다(`UserApiExceptionHandler`).
- **경고**: 저장은 되지만 확인이 필요한 경우(투입률 100% 초과, 계약 기간 문제 등) 응답에 `warnings` 배열이 붙습니다.
- **권한**: 아직 로그인이 없습니다. 화면에서 고른 "현재 사용자"의 id를 `viewerId`·`actorId`·`approverId`로 보내고, 서버는 그 값으로만 판단합니다. 관리자가 한 명도 없으면 누구나 관리자처럼 쓸 수 있습니다. 진짜 보호는 로그인 기능(아래 💡)에서 합니다.
- **역할**: 관리자 = `users.admin`, 팀장 = 부서의 `leaderId`, PM = 배정의 `role: PM`(현재 PM = 예정·진행 중 프로젝트에서 아직 끝나지 않은 PM 배정).

## ✅ 사용자 (직원) — `com.example.app.user`

| 메서드 | 경로 | 파라미터·본문 | 용도 |
| --- | --- | --- | --- |
| GET | `/users` | | 전체 목록(오래된 순) |
| GET | `/users/grades` | | 직급 선택지 `[{code, label, rank}]` (사원~대표) |
| GET | `/users/{id}` | | 한 명 |
| POST | `/users` | `name`*, `email`*, `phone`, `grade`, `jobTitle`, `departmentId`, `admin` | 등록 |
| PATCH | `/users/{id}` | 위 필드 중 바꿀 것만 (`""`은 phone·grade·jobTitle 지움, `departmentId: 0`은 부서 해제) | 수정 |
| DELETE | `/users/{id}` | | 삭제 |

- 409: 이메일 중복. 400: 없는 직급 코드.
- 화면: `users.html` (부서 필터는 화면에서만 거름).

## ✅ 부서 — `com.example.app.department`

| 메서드 | 경로 | 파라미터·본문 | 용도 |
| --- | --- | --- | --- |
| GET | `/departments` | | 전체 목록 |
| GET | `/departments/{id}` | | 한 부서 |
| POST | `/departments` | `name`*, `parentId`, `leaderId`(팀장) | 등록 |
| PATCH | `/departments/{id}` | 바꿀 것만 (`0`은 parentId·leaderId 해제) | 수정 |
| DELETE | `/departments/{id}` | | 삭제 (409: 소속 직원이나 하위 부서가 있음) |

- 화면: `departments.html`

## ✅ 프로젝트·배정 — `com.example.app.project`

| 메서드 | 경로 | 파라미터·본문 | 용도 |
| --- | --- | --- | --- |
| GET | `/projects` | | 전체 목록 |
| GET | `/projects/{id}` | | 한 프로젝트 |
| POST | `/projects` | `name`*, `type`*(`SI`·`SM`), `status`, `startDate`*, `endDate`*, `description`, `createdBy`, `customerId`, `internal`, `contract`(첫 계약), `color`(`#rrggbb`) | 등록. 고객사와 첫 계약이 필요하고, 사내(`internal: true`)면 고객사 없이 0원 체결 계약이 자동으로 생김. `color`를 안 주면 유형 계열(SI 진한 파랑, SM 연한 빨강) 중 가장 덜 쓰인 색이 정해짐. 응답의 `displayColor`는 색이 없는 예전 프로젝트에도 유형 계열 색을 줌 |
| PATCH | `/projects/{id}` | `name`, `type`, `status`, `startDate`, `endDate`, `description`, `customerId`, `clearCustomer`, `color`, `autoColor` | 수정 (종료일은 지울 수 없음). 색은 완료된 프로젝트도 바꿀 수 있고, `autoColor: true`면 유형 계열 색으로 다시 정함. 자동 색인 프로젝트는 유형을 바꾸면 색도 새 유형 계열로 바뀜 |
| DELETE | `/projects/{id}` | | 삭제 (409: 배정이 있음). 협의 중 계약은 같이 지워짐 |
| GET | `/projects/{id}/assignments` | | 프로젝트의 배정 |
| POST | `/projects/{id}/assignments` | `userId`*, `role`(`PM`·`MEMBER`), `onSite`, `allocation`*(투입률 %), `startDate`*, `endDate` | 배정 |
| GET | `/assignments` | `userId` (없으면 전체) | 사람별 배정 |
| PATCH | `/assignments/{id}` | `role`, `onSite`, `allocation`, `startDate`, `endDate`, `clearEndDate` | 배정 수정 |
| DELETE | `/assignments/{id}` | | 배정 삭제 |

- 상태: `PLANNED`(예정), `IN_PROGRESS`(진행 중), `ON_HOLD`(보류), `COMPLETED`(완료, 읽기 전용).
- 규칙(`ProjectService`): 상주 SI는 기간이 겹치는 다른 배정을 막음, 프로젝트당 PM 1명, 배정은 프로젝트 기간 안, 날짜는 양 끝 포함, 배정 후 유형 변경 불가, 투입률 합 100% 초과는 `warnings`.
- 프로젝트 번호 `code`는 자동(예: `2027-SM-001`)이고 바뀌지 않습니다.
- 권한(화면): 등록은 관리자·팀장, 팀장은 자기가 만든 프로젝트만 수정.
- 화면: `projects.html`

## ✅ 고객사·계약 — `com.example.app.customer`

| 메서드 | 경로 | 파라미터·본문 | 용도 |
| --- | --- | --- | --- |
| GET | `/customers` | | 전체 목록(이름순) |
| GET | `/customers/{id}` | | 한 고객사 |
| POST | `/customers` | `name`*, `businessNumber`, `contactName`, `contactPhone`, `contactEmail`, `memo` | 등록 |
| PATCH | `/customers/{id}` | 바꿀 것만 (`""`은 선택 항목 지움) | 수정 |
| DELETE | `/customers/{id}` | | 삭제 (409: 연결된 프로젝트가 있음) |
| GET | `/projects/{id}/contracts` | | 프로젝트의 계약 |
| POST | `/projects/{id}/contracts` | `name`*, `kind`(`INITIAL`·`CHANGE`·`WARRANTY`), `status`(`NEGOTIATING`·`SIGNED`·`TERMINATED`), `signedDate`, `startDate`, `endDate`, `amount`, `memo`, `parentContractId`, `terminatedDate` | 계약 추가 |
| GET | `/contracts` | `customerId`, `expiringWithinDays` | 전체·고객사별·곧 끝나는 체결 계약 |
| GET | `/contracts/{id}` | | 한 계약 |
| PATCH | `/contracts/{id}` | 바꿀 것만, `clearAmount`·`clearSignedDate` | 수정 |
| DELETE | `/contracts/{id}` | | 삭제 (협의 중 계약만, 프로젝트의 마지막 계약은 불가) |

- 규칙(`ContractService`): 고객사가 있는 프로젝트에만 계약, 변경 계약은 변경 후 총액을 갖고 원계약을 가리킴(최근 체결 변경이 합계를 대신하고 이전 것은 `superseded`), 체결 계약은 삭제 대신 해지일과 함께 해지, 완료 프로젝트는 하자보수와 해지만, 기간 문제는 `warnings`. SM 재계약은 새 프로젝트로 만듭니다.
- 화면: `customers.html`, 계약은 `projects.html` 안.

## ✅ 근태·공휴일 — `com.example.app.attendance`

| 메서드 | 경로 | 파라미터·본문 | 용도 | 권한 |
| --- | --- | --- | --- | --- |
| POST | `/attendance/check-in` | `userId`* | 지금 시각으로 출근 | 본인 |
| POST | `/attendance/check-out` | `userId`* | 지금 시각으로 퇴근 | 본인 |
| GET | `/attendance/today` | `userId`* | 오늘 근태 | |
| GET | `/attendance` | `userId`*, `month`* | 한 사람의 한 달 | |
| GET | `/attendance/board` | `month`*, `departmentId` | 사람 × 날짜 근태 현황 | 화면: 팀장·관리자 |
| PUT | `/attendance/vacation` | `actorId`*, `userId`*, `workDate`*, `vacation`* | 날짜를 휴가로 표시·해제 | 관리자 |
| POST | `/attendance/corrections` | `userId`*, `workDate`*, `newCheckIn`, `newCheckOut`, `reason`* | 출퇴근 시각 정정 신청 | 본인 |
| GET | `/attendance/corrections` | `status`(`REQUESTED`·`APPROVED`·`REJECTED`), `requesterId`, `departmentId` | 정정 신청 목록 | |
| POST | `/attendance/corrections/{id}/approve` | `approverId`* | 승인 | 신청자의 팀장 또는 관리자 (403) |
| POST | `/attendance/corrections/{id}/reject` | `approverId`*, `reason` | 반려 | 위와 같음 |
| GET | `/holidays` | `year` | 공휴일 목록 | |
| POST | `/holidays` | `date`*, `name`* | 공휴일 등록 (그날 근태를 다시 판정) | 화면: 관리자(근태 현황) |
| DELETE | `/holidays/{date}` | | 공휴일 삭제 | 화면: 관리자 |

- 근무 시간 09:00–18:00(Asia/Seoul). 상태는 읽을 때 계산: 정상, 지각, 조퇴, 지각·조퇴, 휴일근무, 근무 중, 퇴근 기록 없음, 결근, 휴가.
- 관리자 본인의 정정은 다른 관리자가, 관리자가 한 명뿐이면 본인이 결재합니다.
- 화면: `attendance.html`(내 근태), `attendance-board.html`(근태 현황)

## ✅ 투입 현황 대시보드 — `com.example.app.dashboard` (읽기 전용)

| 메서드 | 경로 | 파라미터 | 용도 |
| --- | --- | --- | --- |
| GET | `/dashboard/summary` | `viewerId` | 진행 중 프로젝트 수(SI·SM·사내), 평균 투입률, 배정 없는 인원, 곧 끝나는 배정(다음 배정 없음 포함), 100% 초과 인원 |
| GET | `/dashboard/allocations` | `viewerId`, `from`(월, 기본 지난달), `months`(기본 6), `departmentId` | 사람 × 월 투입률(평균·최고) |
| GET | `/dashboard/ending-assignments` | `viewerId`, `withinDays` | 곧 끝나는 배정 |
| GET | `/dashboard/availability` | `viewerId`, `start`, `end`, `allocation`, `onSite`, `departmentId`, `grade` | 투입 가능한 사람 찾기 |
| GET | `/dashboard/projects` | `viewerId` | 프로젝트별 진행률·인원·PM·예정 공수(M/M), PM 없음·배정 없음·곧 종료 표시 |
| GET | `/dashboard/timeline` | `viewerId`, `from`(월, 기본 이번 달 5개월 전부터 12개월), `projectId`(없으면 전체) | 연간 프로젝트 보기: 보이는 12개월에 배정이 있는 사람만, 배정마다 투입일~철수일 막대(`allocation`, `role`, 12개월 밖으로 이어지면 `continuesBefore`/`continuesAfter`). `months`는 보이는 12개월, `projects`는 그 기간 배정이 있는 프로젝트와 막대 색 `color`(`#rrggbb`, 프로젝트에 정한 색). 사람마다 `kind`(지금은 `EMPLOYEE`, 외주는 나중에) |
| GET | `/dashboard/my-schedule` | `userId`, `from`, `months` | 본인의 월별 투입 일정 (누구나) |

- 권한: `my-schedule` 말고는 관리자·팀장·현재 PM만 (403).
- 일 투입률 = 그날 배정 투입률의 합, 월 투입률 = 영업일(평일 − 공휴일) 평균.
- 화면: `dashboard.html`, 내 홈의 "내 투입 일정"

## ✅ 내 홈 — `com.example.app.home` (읽기 전용)

| 메서드 | 경로 | 파라미터 | 용도 |
| --- | --- | --- | --- |
| GET | `/home` | `viewerId`* | 첫 화면 한 번에: 내 정보, 오늘 근태와 지난 근무일 퇴근 누락, 현재·예정 배정, 결재 대기(대기 영업일, 3일째부터 지연), 이번 달 근태 요약, 역할별 알림(팀장: 오늘 부서 출근, PM: 끝나는 배정·PM 공백, 관리자: 계약 배지) |

- 승인·반려 버튼은 근태 정정 API를 그대로 씁니다.
- 화면: `index.html` + `home.js`

## ✅ 기타

| 메서드 | 경로 | 용도 |
| --- | --- | --- |
| GET·POST / GET·PATCH·DELETE | `/todos` / `/todos/{id}` | 처음 연습용 할 일 API (`title`, `done`) |
| GET | `/hello?name=` | 서버 동작 확인 |
| GET | `/swagger-ui.html`, `/v3/api-docs` | API 문서 |
| GET | `/h2-console` | H2 DB 콘솔(개발용) |

## 📝 휴가 관리 (예정) — 기획 확정, 구현 대기

기획: [Notion · 휴가 관리 기획](https://app.notion.com/p/4386f00e8a8a816780aaf749c282d7c0) (2026-12-16 확정). 아래는 기획의 API 초안이라 구현하면서 이름·필드가 바뀔 수 있습니다.

| 메서드 | 경로 | 파라미터·본문(안) | 용도 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/leave/balance` | `userId` | 이번 연차 기간의 부여·조정·사용·예정·남음 | 본인, 팀장(부서), 관리자 |
| GET | `/leave/requests` | `userId`, `status`, `departmentId` | 휴가 신청 목록 | |
| POST | `/leave/requests` | `userId`, `kind`(`ANNUAL`·`HALF_AM`·`HALF_PM`·`OFFICIAL`), `startDate`, `endDate`, `reason` | 휴가 신청 (관리자 대신 등록 포함, 공가는 관리자만) | 본인, 관리자 |
| POST | `/leave/requests/{id}/approve` | 결재자 id | 승인 | 신청자의 팀장 또는 관리자 |
| POST | `/leave/requests/{id}/reject` | 결재자 id, 사유 | 반려 | 위와 같음 |
| POST | `/leave/requests/{id}/cancel` | 처리자 id, 사유 | 취소 (시작일 전날까지 본인, 그 뒤는 관리자가 남은 날만) | 본인, 관리자 |
| GET | `/leave/board` | `month`, `departmentId` | 팀 휴가 달력 | 팀장(부서), 관리자 |
| POST | `/leave/adjustments` | `userId`, `days`(+/−), `reason` | 연차 조정 | 관리자 |
| PUT | `/attendance/vacation` | | ✅ 기존 API가 "관리자가 대신 등록하는 승인된 휴가"로 바뀜 | 관리자 |

- 함께 바뀌는 것: 사용자 API에 입사일 `hireDate`(관리자만 입력), 내 홈의 결재 대기에 휴가 신청·남은 연차·취소 알림.
- 연차는 입사일 기준 법정 연차(1년 미만 월 1일 최대 11일, 1년부터 15일 + 2년마다 1일, 최대 25일)를 읽을 때 계산합니다.

## 💡 기획 전 (후보만 있음)

[Notion · 앞으로 할 관리 기능 후보](https://app.notion.com/p/4386f00e8a8a81adba96d6c474dfb8a2)에 있는 남은 후보입니다. API는 기획할 때 정합니다.

| 후보 | 내용 |
| --- | --- |
| 로그인과 서버 권한 | 화면의 "현재 사용자" 선택을 로그인으로 바꾸고, 서버에서 권한을 막음 (Spring Security). 위 API의 `viewerId`·`actorId`·`approverId`가 로그인 사용자로 바뀜 |
| 기술·경력 관리 | 직원별 보유 기술과 프로젝트 참여 이력, 새 프로젝트에 맞는 사람 찾기 |
| 주간 업무 보고 / 공수(M/M) 기록 | 프로젝트별 실제 투입 시간을 남겨 정산·보고에 사용 |
| 외주 개발자 관리 | 협력사·프리랜서 개발자 등록과 프로젝트 배정 |
