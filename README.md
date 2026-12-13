# MedCore Digital Healthcare Management System (DHMS) – Phase 1

**Mission:** *"Improve Patient Safety, Eliminate Hospital Management Failures, and Make Healthcare Transparent and Accessible."*

## Architecture Overview
- **Frontend (`backend/src/main/resources/static/`)**: Responsive Light-Theme HTML5, CSS3, ES6+ JavaScript with centralized 6-language i18n (`en`, `ta`, `hi`, `te`, `ml`, `kn`), strict Content-Security-Policy compatibility (zero inline scripts), and separate visual experiences for Patients (`patient-dashboard.html`) and Doctors (`doctor-dashboard.html` + `emergency.html`).
- **Backend (`backend/`)**: Java 17 + Spring Boot 3.3.5 + Spring Security (BCrypt strength 12, stateful-revocable JWT sessions, role-based access control, consent enforcement, audit logging).
- **Database (`database/schema.sql`)**: Normalized MySQL 8.0+ schema (17 relational tables with foreign keys, check constraints, indexes, and transactional billing).
- **Native Performance Module (`cpp-engine/`)**: C++17 Emergency Triage Acuity Scoring & Doctor Load-Balancing Engine (advisory-only scoring assisting qualified clinicians).

## Local Setup & Run Instructions

### 1. Provision MySQL 8.0+
```sql
SOURCE database/schema.sql;
SOURCE database/seed_data.sql;
```
Create a `.env` file from `.env.example` and configure `DHMS_DB_HOST`, `DHMS_DB_PORT`, `DHMS_DB_NAME`, `DHMS_DB_USER`, `DHMS_DB_PASSWORD`, and `DHMS_JWT_SECRET`.

### 2. Compile the C++17 Emergency Triage Engine (Optional Native Acceleration)
```bash
cd cpp-engine
g++ -std=c++17 -O2 -Wall -Wextra -Iinclude src/triage_engine.cpp -o triage_engine.exe
```
If the native binary is not built, `CppTriageBridgeService` reports `BINARY_NOT_BUILT` in `/api/integrations/status` and uses the matching deterministic Java advisory scoring engine.

### 3. Build & Run Spring Boot
```bash
cd backend
mvn test
mvn spring-boot:run
```
Open `http://localhost:8080` in your browser.

*(For automated verification without a local MySQL daemon, run with `--spring.profiles.active=localtest`.)*

### 4. Automated MySQL Backups
Run `database/backup_mysql.ps1` with `DHMS_DB_PASSWORD` set in the environment.
