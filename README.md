# FlagFlow — Feature Flag & Remote Config Platform

Monorepo containing both the backend service and the frontend dashboard UI.

## Repository Structure

- [`backend/`](./backend) — Spring Boot API, MongoDB & Redis configuration, Docker Compose files, observability setup, SDKs, and documentation. See [`backend/README.md`](./backend/README.md).
- [`frontend/`](./frontend) — Next.js Feature Flag & Remote Config UI (`flagflow`) and design documents (`DESIGN.md`, `flagflow-design-document.html`). See [`frontend/README.md`](./frontend/README.md).

## Quick Start

### Backend
```bash
cd backend
docker compose up -d
./mvnw spring-boot:run
```

### Frontend
```bash
cd frontend
npm install
npm run dev
```
