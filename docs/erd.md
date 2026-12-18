# ERD

The schema as Flyway builds it (`src/main/resources/db/migration`, V1–V9). Planning notes live in Notion;
this file follows the code, so update it with every migration.

```mermaid
erDiagram
  departments ||--o{ users : "소속 (department_id)"
  users |o--o{ departments : "팀장 (leader_id)"
  departments |o--o{ departments : "상위 부서 (parent_id)"
  projects ||--o{ project_assignments : "배정"
  users ||--o{ project_assignments : "배정"
  users |o--o{ projects : "만든 사람 (created_by)"
  customers |o--o{ projects : "고객사 (customer_id)"
  projects ||--o{ contracts : "계약"
  contracts |o--o{ contracts : "변경 계약 (parent_contract_id)"
  users ||--o{ attendance_records : "하루 1행"
  attendance_records ||--o{ attendance_corrections : "정정 요청"
  users ||--o{ attendance_corrections : "요청자 / 처리자"

  users {
    bigint id PK
    varchar name
    varchar email UK
    varchar phone
    varchar grade "직급 코드 (JobGrade)"
    varchar job_title "담당업무"
    bigint department_id FK
    boolean is_admin
    timestamp created_at
  }
  departments {
    bigint id PK
    varchar name UK
    bigint parent_id FK
    bigint leader_id FK "팀장"
    timestamp created_at
  }
  customers {
    bigint id PK
    varchar name UK
    varchar business_number "사업자등록번호"
    varchar contact_name
    varchar contact_phone
    varchar contact_email
    varchar memo
    timestamp created_at
  }
  contracts {
    bigint id PK
    bigint project_id FK
    varchar name
    varchar kind "INITIAL | CHANGE | WARRANTY"
    varchar status "NEGOTIATING | SIGNED | TERMINATED"
    date signed_date
    date start_date
    date end_date
    bigint amount "원, 부가세 별도; CHANGE는 변경 후 총액"
    bigint parent_contract_id FK "CHANGE만: 바꾸는 계약"
    date terminated_date "TERMINATED만"
    varchar memo
    timestamp created_at
  }
  projects {
    bigint id PK
    varchar code UK "프로젝트 번호 2027-SM-001"
    varchar name UK
    varchar type "SI | SM"
    varchar status "PLANNED | IN_PROGRESS | ON_HOLD | COMPLETED"
    date start_date
    date end_date "필수 (V9)"
    varchar description
    bigint created_by FK "만든 사람 (팀장은 자기 것만 수정)"
    bigint customer_id FK "고객사 (사내면 없음)"
    boolean internal "사내 프로젝트, 계약 0원 (V9)"
    string color "막대 색 #rrggbb (V10, 기존 프로젝트도 유형 계열로 채움)"
    timestamp created_at
  }
  project_assignments {
    bigint id PK
    bigint project_id FK
    bigint user_id FK
    varchar role "PM | MEMBER"
    boolean on_site "상주, SI만"
    int allocation "투입률 %"
    date start_date
    date end_date "필수 (V9), 비우면 프로젝트 종료일"
    timestamp created_at
  }
  attendance_records {
    bigint id PK
    bigint user_id FK "UK with work_date"
    date work_date
    time check_in
    time check_out
    varchar status "last computed status"
    boolean vacation
    varchar work_type "OFFICE"
    timestamp created_at
  }
  attendance_corrections {
    bigint id PK
    bigint attendance_id FK
    bigint requester_id FK
    time new_check_in
    time new_check_out
    varchar reason
    varchar status "REQUESTED | APPROVED | REJECTED"
    bigint approver_id FK
    varchar reject_reason
    timestamp decided_at
    timestamp created_at
  }
  holidays {
    date holiday_date PK
    varchar name
  }
  todo {
    bigint id PK
    varchar title
    boolean done
    timestamp created_at
  }
```

Business rules that the schema doesn't enforce are in `ProjectService`, `ContractService` and `AttendanceService`.
