# DispatchIQ

**A delivery dispatch and fleet management platform with automated driver matching, role-based dashboards, and live delivery tracking.**

Customers create delivery requests, dispatchers assign orders to drivers automatically or manually, and drivers manage assignments and share their location. Customers can then follow the delivery progress on a live map.

## Features
 
**Customers**
- Create delivery orders with pickup and drop-off locations, priority, and special instructions
- Delivery history with status at a glance
- Click an order to see the assigned driver's name, phone number, vehicle plate, and their live position on a map
 
**Dispatchers**
- Queue of unassigned (`PENDING`) deliveries with one-click **Auto Match**
- Review queue for auto-matched assignments, with approve, accept, and reject actions
- Detailed assignment view with customer contact info, route addresses, and notes
- Can act on behalf of a driver without being blocked by GPS freshness (MVP behavior)
 
**Drivers**
- Browser-based geolocation (permission prompt, then periodic updates)
- Online / offline toggle
- Detailed assignment cards: pickup and drop-off, customer name and phone, instructions, deadlines, and one-tap navigation links
- Accept or reject new requests
 
**Onboarding and administration**
- Applicants register as dispatchers/drivers together with their vehicle (license plate, VIN, capacity, current location) and are held in a `PENDING_APPROVAL` state
- Admin review queue showing each applicant's profile next to their attached vehicle
- One-click approval that marks both the account and the vehicle `APPROVED`, then notifies the applicant by email and SMS
- Duplicate license plates and VINs are rejected at registration
- Admin accounts cannot be self-registered: only a single pre-approved admin, configured on the server, is accepted
- Admin views of all users and all dispatchers
 
**Platform**
- JWT authentication with role-based authorization
- Idempotent assignment creation via `Idempotency-Key` headers
- Pessimistic locking on accept to prevent double-accepting a delivery
- Geospatial queries on PostGIS, routing through OSRM, geocoding through Photon
- OpenAPI / Swagger documentation

## Tech Stack

| Layer             | Technology                                               |
| ----------------- | -------------------------------------------------------- |
| Backend           | Java 21, Spring Boot 3, Spring Security, Spring Data JPA |
| Database          | PostgreSQL 16 and PostGIS                                |
| Cache             | Redis 7                                                  |
| Authentication    | JWT                                                      |
| Routing/geocoding | OSRM and Photon                                          |
| Frontend          | Next.js, React, and TypeScript                           |
| Maps              | Leaflet, React-Leaflet, and CARTO tiles                  |
| Workspace         | Nx, Maven, npm                                           |
| Containers        | Docker and Docker Compose                                |

## Architecture

```mermaid
flowchart LR
    Customer[Customer]
    Dispatcher[Dispatcher]
    Driver[Driver]

    subgraph Frontend["Next.js Frontend :3000"]
        UI[Role dashboards]
        Proxy[API proxy and rewrites]
    end

    subgraph Backend["Spring Boot Backend :8080"]
        Security[JWT security and RBAC]
        Controllers[REST controllers]
        Services[Business services]
        Matcher[Driver matcher]
    end

    Database[(PostgreSQL + PostGIS)]
    Redis[(Redis)]
    OSRM[OSRM routing]
    Photon[Photon geocoding]

    Customer --> UI
    Dispatcher --> UI
    Driver --> UI
    UI --> Proxy --> Security --> Controllers --> Services
    Services --> Matcher
    Services --> Database
    Services --> Redis
    Services --> OSRM
    Services --> Photon
    Driver -. location updates every 30 seconds .-> Controllers
    Customer -. tracking polls every 5 seconds .-> Controllers
```

Live tracking is currently implemented with polling: drivers send location updates every 30 seconds, and the customer tracking panel refreshes every 5 seconds.

## Getting Started

### Prerequisites

- Java 21
- Node.js 20.9 or newer and npm
- Docker and Docker Compose
- Git

### 1. Clone and install

```bash
git clone https://github.com/Melatwolde/DispatchIQ-se4801-group-3.git
cd DispatchIQ-se4801-group-3
npm install
```

Copy the environment templates and update secrets and service URLs as needed:

```bash
cp .env.example .env
cp frontend/.env.example frontend/.env.local
```

### 2. Start infrastructure

```bash
docker compose up -d postgres redis pgadmin osrm
```

This starts PostgreSQL/PostGIS on port `5432`, Redis on `6379`, pgAdmin on `5050`, and OSRM on `5000`.

> The Compose OSRM service expects a prepared map file at `~/osrm-data/ethiopia-260610.osrm`. If that file is unavailable, start the remaining infrastructure and leave OSRM disabled until the map data is prepared.

### 3. Run the backend

```bash
npx nx serve backend
```

The API is available at `http://localhost:8080`.

Swagger UI:

`http://localhost:8080/swagger-ui/index.html`

### 4. Run the frontend

```bash
npx nx dev frontend
```

Open `http://localhost:3000`.

### 5. Run with Docker

To build and run the backend container with the supporting services:

```bash
docker compose up --build
```

The backend reads service hosts from `docker-compose.yml` and uses the variables in `.env`.

## Configuration

| Property or variable               | Default                                       | Description                             |
| ---------------------------------- | --------------------------------------------- | --------------------------------------- |
| `SPRING_DATASOURCE_URL`            | `jdbc:postgresql://localhost:5432/dispatchiq` | PostgreSQL JDBC URL                     |
| `SPRING_DATASOURCE_USERNAME`       | `postgres`                                    | Database username                       |
| `SPRING_DATASOURCE_PASSWORD`       | `postgres123`                                 | Database password                       |
| `SPRING_JPA_HIBERNATE_DDL_AUTO`    | `validate`                                    | Hibernate schema behavior               |
| `JWT_SECRET`                       | Development fallback                          | JWT signing secret                      |
| `JWT_EXPIRATION`                   | `86400000`                                    | Access-token lifetime in milliseconds   |
| `JWT_REFRESH_EXPIRATION`           | `604800000`                                   | Refresh-token lifetime in milliseconds  |
| `SPRING_DATA_REDIS_HOST`           | `localhost`                                   | Redis host                              |
| `SPRING_DATA_REDIS_PORT`           | `6379`                                        | Redis port                              |
| `SPRING_ROUTING_OSRM_URL`          | `http://localhost:5000`                       | OSRM routing URL                        |
| `dispatchiq.location.allow-manual` | `true`                                        | Allows manual locations for local demos |

Do not commit real secrets. Use environment variables or the untracked `.env` and `frontend/.env.local` files.

### Database Notes

- Delivery priority and status are PostgreSQL enum types.
- Java enum values must match the corresponding database enum values.
- `proof_of_delivery_json` is stored as JSONB.
- Pickup and drop-off coordinates use `geography(Point, 4326)`.
- Flyway migrations are enabled.

## Roles and Access
 
| Role | Capabilities |
|---|---|
| `CUSTOMER` | Create deliveries, view and track their own deliveries |
| `DRIVER` | Update own location, go online or offline, view, accept, and reject own assignments |
| `DISPATCHER` | Registers with a vehicle and must be approved by an admin. Can do everything a driver can, plus: auto-match, approve, review queue, view any assignment or delivery, accept or reject on behalf of a driver |
| `MANAGER` | Assignment oversight, performance and analytics |
| `ADMIN` | Review and approve new dispatcher/driver applicants and their vehicles, view all users and dispatchers, audit |
 
Authorization is enforced twice: URL rules in `SecurityConfig` and method-level `@PreAuthorize` checks. Resource ownership (for example, a customer tracking only their own delivery) is checked in the service layer.
 
---
 
## Registration and Approval
 
Customers are active immediately after registering. Dispatchers/drivers go through an admin approval step so that only verified people and vehicles can take jobs.
 
```mermaid
sequenceDiagram
    actor A as Applicant
    participant API as Backend
    actor Ad as Admin
 
    A->>API: Register (profile + license plate, VIN, capacity)
    API-->>A: Account created, no token (PENDING_APPROVAL)
    Ad->>API: List pending applicants
    API-->>Ad: Profile with attached vehicle
    Ad->>API: Approve
    API->>API: User and vehicle set to APPROVED
    API-->>A: Email and SMS notification
    A->>API: Log in
```
 
Rules enforced at registration:
 
- A license plate and a VIN are required for dispatcher applicants, and both must be unique across all vehicles
- Emails must be unique (case-insensitive)
- Phone numbers are reduced to digits before storage
- Admin registration succeeds only for the single pre-approved email and password configured in `app.admin.registration-email` and `app.admin.registration-password`
- A dispatcher registration returns no token; a token is issued at login
 
Approval is performed from the admin dashboard, which opens a review modal showing the applicant and their vehicle side by side. Confirming it sets the user's and the vehicle's onboarding status to `APPROVED` and sends the notification.
 

## Assignment Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ASSIGNED: Create assignment
    ASSIGNED --> ACCEPTED: Accept
    ASSIGNED --> REJECTED: Reject
    ACCEPTED --> IN_TRANSIT
    IN_TRANSIT --> COMPLETED
    REJECTED --> [*]
    COMPLETED --> [*]
```

## API Overview

Full interactive documentation is available through Swagger UI.

| Area           | Method and path                                | Description                                 |
| -------------- | ---------------------------------------------- | ------------------------------------------- |
| Authentication | `POST /api/v1/auth/login`                      | Log in and receive tokens                   |
| Deliveries     | `GET / POST /api/deliveries`                   | List or create deliveries                   |
| Deliveries     | `GET / PUT /api/deliveries/{id}`               | Read or update a delivery                   |
| Deliveries     | `PATCH /api/deliveries/{id}/status`            | Update status                               |
| Deliveries     | `POST /api/deliveries/{id}/cancel`             | Cancel a delivery                           |
| Assignments    | `POST /api/v1/assignments`                     | Create or automatically match an assignment |
| Assignments    | `POST /api/v1/assignments/{id}/accept`         | Accept an assignment                        |
| Assignments    | `POST /api/v1/assignments/{id}/reject`         | Reject an assignment                        |
| Assignments    | `GET /api/v1/assignments/dispatcher-review`    | Dispatcher review queue                     |
| Tracking       | `GET /api/v1/tracking/deliveries/{deliveryId}` | Track a delivery                            |
| Driver         | `PUT /api/v1/drivers/me/location`              | Update the driver's location                |
| Driver         | `POST /api/v1/drivers/me/online`               | Go online                                   |
| Driver         | `POST /api/v1/drivers/me/offline`              | Go offline                                  |
| Routing        | `GET /api/routing/route`                       | OSRM route proxy                            |
| Geospatial     | `GET /api/geospatial/geocode`                  | Address geocoding                           |
| Administration | `GET /api/v1/admin/all-users`                  | List users                                  |

## Project Structure

```text
DispatchIQ-se4801-group-3/
├── apps/
│   └── backend/               Spring Boot application
│       └── src/main/java/com/dispatchiq/backend/
│           ├── api/           Controllers, DTOs, and exceptions
│           ├── entity/        JPA entities and enums
│           ├── repository/    Spring Data repositories
│           ├── service/       Matching, tracking, and assignment logic
│           ├── security/      JWT and Spring Security
│           └── idempotency/   Idempotency handling
├── frontend/                  Next.js application
│   ├── src/app/               App Router pages and API routes
│   ├── src/components/        Dashboard, map, and tracking components
│   └── src/lib/               API clients and React hooks
├── libs/
│   ├── api-client/            Shared API services
│   └── types/                 Shared TypeScript types
├── docker-compose.yml
├── pom.xml
└── package.json
```

## Known Limitations

- Tracking uses polling rather than WebSockets or SSE.
- Browser geolocation updates stop when the driver page is closed or backgrounded.
- The trip lifecycle is modeled, but not all status transitions have complete driver-facing controls.
- OSRM requires separately prepared map data.
- Vehicle and fleet management features are limited.

## Roadmap

- [ ] Driver controls to start and complete trips
- [ ] Proof-of-delivery upload
- [ ] Real-time tracking over WebSocket or SSE
- [ ] Route polyline and ETA display
- [ ] Assignment notifications
- [ ] Complete vehicle management
- [ ] Automated tests and CI
- [ ] Manager analytics dashboards

## Contributing

1. Create a feature branch:
   ```bash
   git switch -c feat/<short-description>
   ```
2. Follow [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, ...).
3. Keep pull requests focused and describe how they were tested.
4. Request a review before merging into `main`.

## Team

SE 4801, Group 3

| Contributor        | Repository account                          |
| ------------------ | ------------------------------------------- |
| Melat Woldegiorgis | [Melatwolde](https://github.com/Melatwolde) |
| Hermoges           | [hermoges](https://github.com/hermoges)     |


