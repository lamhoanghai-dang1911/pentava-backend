# PENTAVA — Microservices Backend Ecosystem

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2023.0.1-brightgreen.svg)](https://spring.io/projects/spring-cloud)
[![gRPC](https://img.shields.io/badge/gRPC-1.65.0-blue.svg)](https://grpc.io/)
[![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-3.7.0-black.svg)](https://kafka.apache.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Multi--Stage-2496ED.svg)](https://www.docker.com/)

Backend microservices platform powering **PENTAVA** ([pentava.online](https://pentava.online) & Google Play Store) — a 28-day habit-building and personal goal ecosystem featuring AI-assisted onboarding roadmaps, daily photo check-ins, automated FFmpeg timelapse video generation (**PENTA-CINEMA**), a real-time social community, avatar skin customization, and automated **SePay / VietQR** payments for Ruby top-ups and subscription plans.

---

## Table of Contents

- [Architecture Overview](#architecture-overview)
- [Microservices Catalog](#microservices-catalog)
- [Core System Flows (Sequence Diagrams)](#core-system-flows-sequence-diagrams)
  - [1. Payment & SePay VietQR Webhook Flow](#1-payment--sepay-vietqr-webhook-flow)
  - [2. Cross-Service Skin Purchase Flow (gRPC + Transaction)](#2-cross-service-skin-purchase-flow-grpc--transaction)
  - [3. Event-Driven Social Notifications (Kafka + SSE)](#3-event-driven-social-notifications-kafka--sse)
- [Database Design & ERD](#database-design--erd)
  - [Database-per-Service Layout](#database-per-service-layout)
  - [Shop, Payment & Subscription ERD (`shop` DB)](#shop-payment--subscription-erd-shop-db)
- [Clean Architecture Module Structure](#clean-architecture-module-structure)
- [Tech Stack](#tech-stack)
- [Getting Started (Local Development)](#getting-started-local-development)
- [API Documentation (Aggregated Swagger UI)](#api-documentation-aggregated-swagger-ui)
- [Testing & Benchmarking](#testing--benchmarking)
- [CI/CD Pipeline](#cicd-pipeline)

---

## Architecture Overview

PENTAVA follows **Clean Architecture** inside each service and **Database-per-Service** isolation across 8 logical PostgreSQL databases. All external traffic enters through a single **Spring Cloud Gateway** (`:8080`), while internal service-to-service communication uses **gRPC / Protobuf** (shared contracts in `common-starter`) for low-latency synchronous calls and **Apache Kafka (KRaft mode)** + **Server-Sent Events (SSE)** for asynchronous real-time updates.

```mermaid
flowchart TB
    subgraph Clients["Clients"]
        Web["Web App (pentava.online)"]
        Mobile["Mobile App (Google Play)"]
        Admin["Admin Dashboard (SSE Cashflow)"]
    end

    GW["API Gateway<br/>Spring Cloud Gateway :8080<br/>(Routing, CORS, Aggregated Swagger)"]

    Web --> GW
    Mobile --> GW
    Admin --> GW

    subgraph CoreServices["Domain Microservices (Java 21 + Spring Boot 3.2.5)"]
        Auth["auth-service<br/>HTTP :8082 | gRPC :9090"]
        Onb["onboarding-service<br/>HTTP :8083 | gRPC :9092"]
        Checkin["checkin-service<br/>HTTP :8084 | gRPC :9091"]
        Cinema["cinema-service<br/>HTTP :8085 | gRPC :9093<br/>(FFmpeg Video Engine)"]
        Social["social-service<br/>HTTP :8086<br/>(Kafka + SSE)"]
        Shop["shop-service<br/>HTTP :8087<br/>(SePay + SSE)"]
        Skin["skin-service<br/>HTTP :8088 | gRPC :9095"]
        Manage["manage-service<br/>HTTP :8089"]
    end

    GW -->|/api/auth/**| Auth
    GW -->|/api/onboarding/**| Onb
    GW -->|/api/checkin/**| Checkin
    GW -->|/api/cinema/**| Cinema
    GW -->|/api/social/**| Social
    GW -->|/api/shop/**| Shop
    GW -->|/api/skin/**| Skin
    GW -->|/api/manage/**| Manage

    %% Internal gRPC & REST interactions
    Auth -. "gRPC: OnboardingProfileService" .-> Onb
    Onb -. "gRPC: UserService" .-> Auth
    Checkin -. "gRPC: UserService" .-> Auth
    Cinema -. "gRPC: User / Checkin / Goal" .-> Auth
    Cinema -. "gRPC: CheckinService" .-> Checkin
    Cinema -. "gRPC: GoalService" .-> Onb
    Social -. "gRPC: UserService & CinemaGrpcService" .-> Cinema
    Shop -. "gRPC: SkinInternalService" .-> Skin
    Shop -. "gRPC: UserService" .-> Auth
    Manage -. "gRPC & HTTP Aggregation" .-> Shop

    subgraph Infra["Infrastructure & Messaging"]
        PG[("PostgreSQL 16<br/>8 Isolated Databases<br/>auth | onboarding | checkin | cinema<br/>social | shop | skin | manage")]
        Kafka[["Apache Kafka 3.7.0 (KRaft)<br/>Topic: social.events (3 partitions)"]]
    end

    Auth --> PG
    Onb --> PG
    Checkin --> PG
    Cinema --> PG
    Social --> PG
    Shop --> PG
    Skin --> PG
    Manage --> PG

    Social <-->|"Produce / Consume"| Kafka

    subgraph External["External Integrations"]
        SePay["SePay / VietQR<br/>QR Generation & Webhook"]
        Supabase["Supabase Storage<br/>Signed URLs (Skins & Thumbnails)"]
        Groq["Groq AI API<br/>Goal Roadmap Generation"]
        OAuth["Google OAuth2 & SMTP"]
    end

    SePay -->|"POST /api/shop/webhook/sepay"| GW
    Shop --> Supabase
    Skin --> Supabase
    Onb --> Groq
    Auth --> OAuth
```

---

## Microservices Catalog

The repository is structured as a multi-module Maven reactor (`com.nqt:PENTAVA`):

| Module | HTTP Port | gRPC Port | Database | Core Responsibilities |
| :--- | :---: | :---: | :---: | :--- |
| **`common-starter`** | — | — | — | Shared Protobuf/gRPC contracts (`user`, `onboarding`, `goal`, `checkin`, `cinema`, `skin`) compiled via `protoc`. |
| **`api-gateway`** | `8080` | — | — | Single public entry point, path routing (`/api/<service>/**`), global CORS, aggregated OpenAPI/Swagger UI. |
| **`auth-service`** | `8082` | `9090` | `auth` | Account registration/login, Google OAuth2, email OTP/verification, JWT issuance, `UserService` gRPC server. |
| **`onboarding-service`** | `8083` | `9092` | `onboarding` | User onboarding profiles, 28-day goal assessment with Groq AI, daily tasks, mood tracking, streaks & streak freeze. |
| **`checkin-service`** | `8084` | `9091` | `checkin` | Daily photo check-ins per task, storage usage calculation (`CheckinService` gRPC). |
| **`cinema-service`** | `8085` | `9093` | `cinema` | **PENTA-CINEMA**: aggregates check-in photos and goals via gRPC and renders weekly timelapse clips via **FFmpeg**. |
| **`social-service`** | `8086` | — | `social` | Posts, clip sharing, friendships, high-fives, comments, feed recommendations, Kafka event streaming & SSE notifications. |
| **`shop-service`** | `8087` | — | `shop` | Ruby wallet, SePay/VietQR top-ups, subscription plans (`BASIC`, `GOLD`, `PREMIUM`), entitlement APIs, skin purchases, cashflow ledger & Admin SSE stream. |
| **`skin-service`** | `8088` | `9095` | `skin` | Avatar skin catalog, user inventory, equip/layer rendering, Supabase signed URLs (`SkinInternalService` gRPC). |
| **`manage-service`** | `8089` | — | `manage` | Landing page contact inquiries and administrative cross-service aggregation endpoints. |

---

## Core System Flows (Sequence Diagrams)

### 1. Payment & SePay VietQR Webhook Flow

Handles both **Ruby Top-ups** (`POST /api/shop/topup/init`) and **Subscription Purchases** (`POST /api/shop/subscription/init`) through a unified SePay webhook receiver (`POST /api/shop/webhook/sepay`) with API key verification, transfer direction & amount validation, idempotency protection, and real-time Admin cashflow updates via SSE.

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Client as Web / Mobile Client
    participant Shop as shop-service
    participant DB as PostgreSQL (shop DB)
    participant SePay as SePay / Banking Network
    participant Admin as Admin Dashboard (SSE)

    User->>Client: Select Ruby package or Subscription plan
    Client->>Shop: POST /api/shop/topup/init (or /subscription/init)<br/>Authorization: Bearer JWT
    Shop->>Shop: Validate package/amount & generate unique txCode (PENTAVA######)
    Shop->>DB: INSERT topup_transactions / subscription_orders (status = PENDING)
    Shop->>DB: INSERT cashflow_records (status = PENDING)
    Shop-->>Client: Return txCode, bank info & dynamic VietQR URL (qr.sepay.vn)
    Client-->>User: Display VietQR code

    User->>SePay: Complete bank transfer with memo "PENTAVA######"
    SePay->>Shop: POST /api/shop/webhook/sepay<br/>Authorization: Apikey SEPAY_API_KEY

    Shop->>Shop: Constant-time verify Authorization header (MessageDigest.isEqual)
    alt Invalid API Key
        Shop-->>SePay: 4xx / Unauthorized (IllegalStateException)
    end

    Shop->>Shop: Validate transferType == "in" & extract code matching PENTAVA######
    Shop->>DB: SELECT ... FOR UPDATE (PESSIMISTIC_WRITE) by unique transaction_code

    alt Transaction already marked SUCCESS (Duplicate Webhook Retry)
        Shop-->>SePay: 200 OK { "success": true } (Idempotent no-op)
    else transferAmount < expected amountVnd
        Shop-->>SePay: 200 OK (Log warning & ignore underpayment)
    else Valid Payment (@Transactional)
        Shop->>DB: Update status = SUCCESS, completed_at, sepay_reference_code
        alt Ruby Top-up
            Shop->>DB: SELECT ... FOR UPDATE user_wallets & credit ruby_balance
        else Subscription Order
            Shop->>DB: Activate / Extend / Upgrade user_subscriptions<br/>+ Credit RUBY_BONUS (FOR UPDATE) if enabled on plan
        end
        Shop->>DB: Record SUCCESS entry in cashflow_records
        Shop--)Admin: Broadcast SSE event "CASHFLOW_UPDATE"
        Shop-->>SePay: 200 OK { "success": true }
    end
```

### 2. Cross-Service Skin Purchase Flow (gRPC + Transaction)

Demonstrates how `shop-service` coordinates wallet deduction locally while verifying ownership and granting inventory items in `skin-service` over **gRPC (`SkinInternalService`)**.

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Shop as shop-service
    participant ShopDB as PostgreSQL (shop)
    participant Skin as skin-service (gRPC :9095)
    participant SkinDB as PostgreSQL (skin)

    Client->>Shop: POST /api/shop/items/{skinItemId}/buy (JWT)
    Shop->>ShopDB: Fetch shop_items & verify is_for_sale = true
    Shop->>Skin: gRPC CheckSkinOwned(userId, skinItemId)
    Skin->>SkinDB: Check user_inventory
    Skin-->>Shop: CheckSkinOwnedResponse(owned = false)

    Shop->>ShopDB: Begin @Transactional: SELECT ... FOR UPDATE user_wallets (anti double-spend)
    Shop->>ShopDB: Verify ruby_balance >= price_ruby & deduct balance
    Shop->>ShopDB: INSERT purchase_transactions
    Shop->>Skin: gRPC GrantSkin(userId, skinItemId)
    Skin->>SkinDB: INSERT user_inventory
    Skin-->>Shop: GrantSkinResponse(success = true)

    alt GrantSkin fails
        Shop->>ShopDB: Throw IllegalStateException (Rollback wallet deduction)
    else GrantSkin succeeds
        Shop->>ShopDB: Record OUT cashflow & broadcast SSE to Admin
        Shop-->>Client: 200 OK BuyItemResponseDTO (remainingRuby)
    end
```

### 3. Event-Driven Social Notifications (Kafka + SSE)

Social interactions (high-fives, comments, friend requests/accepts) are decoupled from notification persistence and real-time push delivery using **Apache Kafka** (partitioned by `targetUserId` to preserve per-user event ordering).

```mermaid
sequenceDiagram
    autonumber
    participant Actor as User A (Actor)
    participant SocialAPI as social-service (Interactor)
    participant Kafka as Apache Kafka<br/>Topic: social.events (3 partitions)
    participant Consumer as SocialKafkaConsumer
    participant SocialDB as PostgreSQL (social)
    participant Target as User B (SSE Stream)

    Actor->>SocialAPI: High-five / Comment / Friend Request
    SocialAPI->>SocialDB: Persist domain action (post / comment / friendship)
    SocialAPI->>Kafka: Publish SocialEvent (key = targetUserId)
    SocialAPI-->>Actor: 200 OK (Immediate response)

    Kafka->>Consumer: Consume event (@KafkaListener)
    Consumer->>SocialDB: Save persistent record in notifications table
    Consumer--)Target: Push real-time notification via SseEmitter
```

---

## Database Design & ERD

### Database-per-Service Layout

A single PostgreSQL 16 container hosts **8 isolated logical databases** (initialized automatically via [`init-db.sql`](init-db.sql)) so each service owns its schema exclusively with zero cross-database SQL joins:

| Database | Key Tables |
| :--- | :--- |
| **`auth`** | `users` |
| **`onboarding`** | `user_profiles`, `user_goals`, `goal_assessments`, `tasks`, `user_task_daily`, `daily_mood_selection`, `user_streak`, `user_streak_freeze` |
| **`checkin`** | `checkins` |
| **`cinema`** | `clips`, `clip_photos` |
| **`social`** | `posts`, `comments`, `high_fives`, `friendships`, `notifications` |
| **`shop`** | `user_wallets`, `topup_transactions`, `subscription_plans`, `subscription_features`, `plan_feature_mappings`, `subscription_orders`, `user_subscriptions`, `shop_items`, `purchase_transactions`, `cashflow_records` |
| **`skin`** | `skin_items`, `user_inventory`, `user_equipped_skin` |
| **`manage`** | `landing_contact_inquiries` |

### Shop, Payment & Subscription ERD (`shop` DB)

```mermaid
erDiagram
    USER_WALLETS {
        bigint id PK
        bigint user_id UK
        bigint ruby_balance
        timestamp updated_at
    }

    TOPUP_TRANSACTIONS {
        bigint id PK
        bigint user_id
        varchar transaction_code UK
        bigint amount_vnd
        bigint ruby_amount
        varchar package_code
        varchar status "PENDING / SUCCESS / FAILED"
        varchar payment_method "SEPAY"
        varchar sepay_reference_code
        timestamp created_at
        timestamp completed_at
    }

    SUBSCRIPTION_PLANS {
        bigint id PK
        varchar code UK "BASIC / GOLD / PREMIUM"
        varchar name
        bigint price_vnd
        int duration_days
        boolean is_active
        int display_order
    }

    SUBSCRIPTION_FEATURES {
        bigint id PK
        varchar feature_code UK "STORAGE_EXPANSION / STREAK_PROTECTION / RUBY_BONUS"
        varchar name
        varchar default_value
        varchar unit
    }

    PLAN_FEATURE_MAPPINGS {
        bigint id PK
        bigint plan_id FK
        bigint feature_id FK
        boolean is_enabled
        varchar param_value
        varchar display_label
    }

    SUBSCRIPTION_ORDERS {
        bigint id PK
        bigint user_id
        bigint plan_id FK
        varchar transaction_code UK
        bigint amount_vnd
        varchar status "PENDING / SUCCESS / FAILED"
        varchar sepay_reference_code
        varchar qr_code_url
        timestamp created_at
        timestamp completed_at
    }

    USER_SUBSCRIPTIONS {
        bigint id PK
        bigint user_id
        bigint plan_id FK
        timestamp start_date
        timestamp end_date
        varchar status "ACTIVE / EXPIRED / CANCELLED / UPGRADED"
        varchar last_transaction_code
    }

    SHOP_ITEMS {
        bigint id PK
        bigint skin_item_id UK
        varchar code UK
        varchar name
        varchar slot
        int price_ruby
        boolean is_for_sale
    }

    PURCHASE_TRANSACTIONS {
        bigint id PK
        bigint user_id
        bigint skin_item_id
        int price_ruby
        timestamp purchased_at
    }

    CASHFLOW_RECORDS {
        bigint id PK
        varchar transaction_code
        varchar type "TOPUP_RUBY / SUBSCRIPTION_PLAN / SHOP_PURCHASE"
        varchar direction "IN / OUT"
        bigint amount_vnd
        bigint ruby_amount
        bigint user_id
        varchar status "SUCCESS / PENDING / FAILED"
        varchar sepay_reference_code
        timestamp created_at
        timestamp completed_at
    }

    SUBSCRIPTION_PLANS ||--o{ PLAN_FEATURE_MAPPINGS : "configures"
    SUBSCRIPTION_FEATURES ||--o{ PLAN_FEATURE_MAPPINGS : "mapped_in"
    SUBSCRIPTION_PLANS ||--o{ SUBSCRIPTION_ORDERS : "ordered_as"
    SUBSCRIPTION_PLANS ||--o{ USER_SUBSCRIPTIONS : "active_on"
    USER_WALLETS ||--o{ TOPUP_TRANSACTIONS : "funded_by (logical user_id)"
    USER_WALLETS ||--o{ PURCHASE_TRANSACTIONS : "spent_on (logical user_id)"
    SHOP_ITEMS ||--o{ PURCHASE_TRANSACTIONS : "purchased_via (skin_item_id)"
```

---

## Clean Architecture Module Structure

Each business microservice separates domain rules from transport and persistence frameworks:

```text
<service-name>/src/main/java/com/nqt/<domain>/
├── domain/                 # Pure domain models, enums, and domain exceptions
├── usecase/
│   ├── boundary/           # Input ports & outbound gateway interfaces
│   ├── dto/                # Request/Response DTOs
│   └── interactor/         # Business use-case implementations (@Transactional)
├── interfaceadapters/
│   └── controller/         # REST controllers & Swagger annotations
└── infrastructure/
    ├── configuration/      # Spring, Kafka, OpenAPI, Data initializers
    ├── grpc/               # gRPC client adapters & server implementations
    ├── kafka/              # Kafka producers & consumers (social-service)
    ├── persistence/        # JPA entities, Spring Data repositories, adapters
    ├── realtime/           # SseEmitter managers (social & cashflow streams)
    ├── security/           # JWT interceptors & CurrentUserProvider
    └── storage/            # Supabase signed URL clients
```

---

## Tech Stack

- **Core Runtime:** Java 21, Spring Boot 3.2.5, Spring Cloud 2023.0.1 (Spring Cloud Gateway), Maven Multi-Module Reactor.
- **Communication:** RESTful APIs, **gRPC / Proto3** (`io.grpc` 1.65.0), **Apache Kafka 3.7.0** (KRaft), **Server-Sent Events (SSE)**.
- **Security:** Spring Security, OAuth2 Resource Server (Google OAuth2), Stateless JWT (`jjwt`), SePay API Key webhook guard.
- **Data & Storage:** PostgreSQL 16 (Database-per-Service), Spring Data JPA / Hibernate, Supabase Object Storage.
- **Media & AI:** FFmpeg (`cinema-service` timelapse rendering), Groq API (`onboarding-service` roadmap generation).
- **DevOps:** Multi-stage `Dockerfile` (single Maven reactor build + lightweight `eclipse-temurin:21-jre` runtime images with tuned JVM heap limits), Docker Compose, Jenkins CI/CD (`Jenkinsfile`).

---

## Getting Started (Local Development)

### Prerequisites
- **Docker** & **Docker Compose** (v2+)
- *(Optional, for local IDE runs / tests)* **JDK 21** & **Maven 3.9+**

### 1. Configure Environment Variables

Copy the template and fill in your credentials (never commit `.env`):

```bash
cp .env.example .env
```

Key environment variables in `.env`:
- **Database:** `DB_USER`, `DB_PASSWORD`
- **Security:** `JWT_SECRET`, `GOOGLE_OAUTH_CLIENT_IDS`
- **Payment (SePay):** `SEPAY_API_KEY`, `SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_NUMBER`, `SEPAY_ACCOUNT_NAME`
- **External APIs:** `GROQ_API_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `SUPABASE_URL`, `SUPABASE_SERVICE_KEY`

### 2. Start All Services with Docker Compose

```bash
docker compose up -d --build
```

Docker Compose will:
1. Start **PostgreSQL 16** and automatically create all 8 service databases via `init-db.sql`.
2. Start **Apache Kafka 3.7.0** in KRaft mode (no ZooKeeper required).
3. Build the multi-module Maven reactor once inside the Docker builder stage and launch all 9 Spring Boot containers (`api-gateway` + 8 domain services).

### 3. Verify Running Containers

```bash
docker compose ps
```

### 4. Stop & Clean Up

```bash
# Stop containers while preserving database volumes
docker compose down

# Stop containers and wipe PostgreSQL data volume (fresh reset)
docker compose down -v
```

---

## API Documentation (Aggregated Swagger UI)

All 8 domain services expose OpenAPI 3 specs aggregated under **API Gateway**:

- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Gateway Base Routes:**
  - `/api/auth/**` — Authentication & account management
  - `/api/onboarding/**` — Onboarding survey, AI goals, daily tasks & streaks
  - `/api/checkin/**` — Daily photo check-ins
  - `/api/cinema/**` — Weekly timelapse clip generation & playback
  - `/api/social/**` — Feed, posts, friendships, comments, high-fives & SSE notifications
  - `/api/shop/**` — Ruby wallet, SePay VietQR top-up/webhook, subscriptions & skin store
  - `/api/skin/**` — Avatar skin inventory & equip layers
  - `/api/manage/**` — Landing page inquiries & admin management

> **Local Payment Testing:** For local development without real bank transfers, `shop-service` exposes mock confirmation endpoints (`POST /api/shop/topup/mock-confirm/{transactionCode}` and `POST /api/shop/subscription/mock-confirm/{transactionCode}`).

---

## Testing & Benchmarking

### Run Unit Tests

```bash
# Run unit tests for shop-service (JUnit 5 + Mockito)
mvn test -pl shop-service
```

### Run with Higher JVM Heap Limits (Benchmark Mode)

By default, `docker-compose.yml` tunes each JVM (`-Xms96m -Xmx192m` / `-Xmx256m`, `SerialGC`) for low-memory VPS deployment. To run load tests locally with larger heap allocations (`-Xms128m -Xmx512m`), overlay `docker-compose.benchmark.yml`:

```bash
docker compose -f docker-compose.yml -f docker-compose.benchmark.yml up -d
```

---

## CI/CD Pipeline

The repository includes a [`Jenkinsfile`](Jenkinsfile) triggered on GitHub pushes to `main`:
1. **Checkout Code:** Pulls the latest `main` branch from GitHub.
2. **Deploy & Build:** Connects via SSH agent to the deployment host, syncs the repository, and executes `scripts/deploy.sh` to rebuild and roll out updated Docker containers.
3. **Verify Healthcheck:** Runs `docker compose ps` to confirm container health after rollout.
