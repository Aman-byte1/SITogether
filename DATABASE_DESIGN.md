# Database Design — SITogether (Upgraded)

SITogether uses a single SQLite database file (`sitogether.db` by default, overridable via the `sitogether.db` system property).

## Tables

- `students` — student accounts (id, name, email, department, year, password hash).
- `staff` — staff accounts (id, name, email, role, password hash).
- `rooms` — bookable rooms (id, name, type, capacity, facilities).
- `events` — campus events (id, title, type, date, time, room, capacity, participation, scope, targets, status).
- `event_guest_speakers` — guest speakers attached to an event.
- `registrations` — student/staff registrations for events (status, attendance).
- `waitlists` — waitlisted participants per event.

## Connection

`DatabaseConnection` (in `com.sitogether.dao`) opens the SQLite connection, enables foreign keys, and creates the schema on first run. All DAO classes (`StudentDAO`, `StaffDAO`, `RoomDAO`, `EventDAO`, `RegistrationDAO`) share this connection.

## Seeding

`SampleDataSeeder` populates demo students, staff, rooms, and events on an empty database so the application is usable on first launch.
