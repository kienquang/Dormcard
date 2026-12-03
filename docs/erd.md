# ERD backend thẻ ký túc xá

Nguồn chuẩn là `backend/src/main/resources/db/migration/V1__init.sql`; sơ đồ này chỉ thể hiện khóa và quan hệ.

```mermaid
erDiagram
    building ||--o{ room : "co"
    room ||--o{ student : "o"
    room ||--o{ meter_reading : "chi so"
    student ||--o| app_user : "dang nhap"
    student ||--o{ card : "so huu"
    student ||--o{ invoice : "khoan thu"
    app_user ||--o{ refresh_token : "phien"
    card ||--o{ wallet_transaction : "giao dich"
    card ||--o{ access_log : "ra vao"
    card ||--o{ blacklist : "bi chan"
    card ||--o{ security_alert : "canh bao"
    terminal ||--o{ wallet_transaction : "thu phi"
    terminal ||--o{ access_log : "cong"
    wallet_transaction |o--o| invoice : "thanh toan"

    building { bigint id PK
        varchar code UK }
    room { bigint id PK
        bigint building_id FK
        varchar code }
    student { bigint id PK
        varchar student_code UK
        date contract_end }
    app_user { bigint id PK
        varchar username UK
        varchar role }
    card { binary card_id PK
        tinyint state
        bigint balance
        bigint last_counter }
    terminal { bigint terminal_id PK
        tinyint type }
    wallet_transaction { bigint id PK
        binary card_id FK
        bigint counter
        bigint amount }
    access_log { bigint id PK
        binary card_id FK
        bit violation }
    meter_reading { bigint id PK
        bigint room_id FK
        char period }
    tariff { varchar kind PK
        char valid_from PK }
    invoice { bigint id PK
        bigint student_id FK
        bigint paid_transaction_id FK }
    blacklist { bigint id PK
        binary card_id FK }
    security_alert { bigint id PK
        varchar kind }
    audit_log { bigint id PK
        binary prev_hash
        binary hash }
    refresh_token { bigint id PK
        bigint user_id FK }
```
