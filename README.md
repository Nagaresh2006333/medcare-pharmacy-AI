# Med-Care Pharmacy AI

A full-stack, multi-role pharmacy web application built with **Java 25**, **Spring Boot 4.2.1**, **Spring AI 2.1.1 (Google Gemini)**, **MySQL 8.x** (plus optional **H2 demo mode**), and **React 19 + Vite 8.4 + Bootstrap 5**.

---

## Architecture & Folder Tree

```text
med-care-pharmacy-ai/
├── .vscode/
│   └── settings.json               # Java source paths only (no frontend src)
├── docker-compose.yml              # MySQL 8.4 local container
├── README.md
├── medcare-backend/
│   ├── pom.xml                     # Spring Boot 4.2.1, Spring AI 2.1.1, JJWT 0.13.0
│   ├── uploads/                    # Runtime storage for prescriptions & medicine images
│   └── src/
│       ├── main/java/com/example/medcare/
│       │   ├── MedCareApplication.java
│       │   ├── ai/                 # GeminiClientFactory, Assistant SSE, Rx Scanner, Substitutes, Safety
│       │   ├── config/             # SecurityConfig, WebConfig, AiRateLimitFilter, AiSessionConfig, DataSeeder
│       │   ├── controller/         # REST controllers (Auth, User, Address, Medicine, Cart, Rx, Order, Admin)
│       │   ├── dto/                # Java record DTOs (never exposes password hashes)
│       │   ├── entity/             # JPA entities (User, Address, Medicine, CartItem, Prescription, Order, OrderItem)
│       │   ├── exception/          # GlobalExceptionHandler & typed exceptions
│       │   ├── repository/         # Spring Data JPA repositories
│       │   ├── security/           # JwtService (0.13.0), single JwtAuthenticationFilter, UserDetails
│       │   └── service/            # Business logic + atomic stock deduction/restoration + FileStorageService
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── application-demo.properties
│       └── test/java/com/example/medcare/
│           └── MedCareApplicationTests.java
└── medcare-frontend/
    ├── package.json                # React 19, Vite 8.4, @vitejs/plugin-react 6.4, Bootstrap 5
    ├── vite.config.js              # Port 5173, proxies /api & /uploads -> :8080
    ├── index.html
    └── src/
        ├── api/client.js           # Axios instance with Bearer JWT interceptor
        ├── context/                # AuthContext, CartContext, ToastContext
        ├── utils/                  # format.js, image.js (SVG fallback)
        ├── components/             # Navbar, Sidebar, ProtectedRoute, PublicRoute, MedicineCard, SafetyBanner, StatusBadge
        └── pages/                  # Login, Register, Dashboard, Medicines, AI Assistant & Rx, Cart/Checkout, Orders, Profile, Admin
```

---

## Default Demo Credentials (Seeded)

| Role | Email | Password |
| :--- | :--- | :--- |
| **Customer** (`ROLE_USER`) | `user@medcare.local` | `User@1234` |
| **Admin / Pharmacist** (`ROLE_ADMIN`) | `admin@medcare.local` | `Admin@123` |

Seeded catalog includes **20 realistic medicines** with:
- Same-salt substitute pairs (`Dolo 650` out of stock ↔ `Pacimol 650` in stock; `Pan 40` out of stock ↔ `Pantocid 40` in stock; `Azithral 500` ↔ `Azee 500`; `Cetzine 10` ↔ `Okacet 10`)
- Low-stock items (`<= 10` units)
- Batches expiring within 60 days (`Ecosprin 75`, `Ascoril LS Syrup`)

---

## Running with PowerShell (Windows)

### Option A: Quick Start with H2 Demo Mode (no MySQL required)

```powershell
# Terminal 1 - Backend (uses JDK 25)
cd medcare-backend
$env:JAVA_HOME = "C:\path\to\jdk-25"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
# Optional: enable live Google Gemini
# $env:GEMINI_API_KEY = "YOUR_GEMINI_API_KEY"
mvn spring-boot:run -D"spring-boot.run.profiles=demo"
```

```powershell
# Terminal 2 - Frontend
cd medcare-frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

### Option B: Full MySQL 8.x Mode (Docker Compose)

```powershell
# Start MySQL 8.4
docker compose up -d

# Backend with MySQL
cd medcare-backend
$env:DB_URL = "jdbc:mysql://localhost:3306/medcare_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME = "medcare"
$env:DB_PASSWORD = "medcare_root_pwd"
# Optional: $env:GEMINI_API_KEY = "YOUR_GEMINI_API_KEY"
mvn spring-boot:run
```

---

## Running with Bash (macOS / Linux)

```bash
# Optional: start MySQL
docker compose up -d

# Backend (H2 demo mode)
cd medcare-backend
export GEMINI_API_KEY="YOUR_GEMINI_API_KEY"   # optional; omit for LOCAL_DB_FALLBACK
mvn spring-boot:run -Dspring-boot.run.profiles=demo

# Backend (MySQL mode)
DB_USERNAME=medcare DB_PASSWORD=medcare_root_pwd mvn spring-boot:run

# Frontend
cd ../medcare-frontend
npm install
npm run dev
```

---

## Running Automated Tests

```powershell
cd medcare-backend
$env:JAVA_HOME = "C:\path\to\jdk-25"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn test
```

---

## Verification Checklist

- [x] **RBAC**: `/api/health` and `/api/ai/status` are public; `/api/medicines` requires JWT; `/api/admin/**` requires `ROLE_ADMIN`.
- [x] **Single JWT Filter**: `JwtAuthenticationFilter` handles valid/invalid/expired tokens cleanly and returns HTTP 401 JSON.
- [x] **Stock Deduction & Restoration**: Placing an order deducts stock atomically inside `@Transactional`; cancelling restores stock atomically.
- [x] **Duplicate-Salt & Drug-Class Safety**: `POST /api/ai/safety-check` detects duplicate active salts (e.g., `Pacimol 650` + `Calpol 500`), Aspirin + NSAID, dual NSAIDs, and dual antibiotics.
- [x] **Graceful AI Fallback**: Boots cleanly without `GEMINI_API_KEY` and reports `mode: "LOCAL_DB_FALLBACK"` vs `"GEMINI_LIVE"`.
- [x] **No Sampling Overrides on Gemini 3.5 Flash-Lite**: Only `model` is set on `GoogleGenAiChatOptions`.
- [x] **Jackson 3 Safe**: Uses `tools.jackson.databind.*` everywhere (annotations stay `com.fasterxml.jackson.annotation.*`).
- [x] **Rate Limiting**: Per-IP 30 req/min limiter on `/api/ai/**`.
- [x] **Safe Uploads**: UUID prefixing, extension allow-list, path-traversal guard, and multi-location `/uploads/**` handler.
