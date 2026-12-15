# DATABASE_DESIGN.md — The SITogether SQLite Database

SITogether stores everything in ONE SQLite file, `sitogether.db`, created in
the folder the application is started from. All access goes through the DAO
classes in `com.sitogether.dao` using JDBC `PreparedStatement`s. The file
and the tables are created automatically on the first start
(`DatabaseConnection.createTables()`), and an empty database is filled with
sample data by `SampleDataSeeder`.

## Tables

### students
| column | type | meaning |
|---|---|---|
| student_id | TEXT PRIMARY KEY | SIT format `SIT-ST-YYYY-NNNNN` |
| full_name | TEXT NOT NULL | student's name |
| department | TEXT NOT NULL | e.g. AI, EE, Space Science |
| year | INTEGER NOT NULL | academic year (1-7) |

### staff
| column | type | meaning |
|---|---|---|
| staff_id | TEXT PRIMARY KEY | SIT format `SIT-SF-NNNN` |
| full_name | TEXT NOT NULL | staff member's name |
| role | TEXT NOT NULL | `StaffRole` name, e.g. LIBRARIAN |

### rooms
| column | type | meaning |
|---|---|---|
| room_name | TEXT PRIMARY KEY | e.g. "Lecture Hall 1", "Classroom 001" |
| capacity | INTEGER NOT NULL | number of seats |
| room_type | TEXT NOT NULL | `RoomType` name (CLASSROOM, LECTURE_HALL, ...) |

### events (one table for all three event types)
| column | type | meaning |
|---|---|---|
| event_id | TEXT PRIMARY KEY | E1, E2, E3, ... |
| event_type | TEXT NOT NULL | Seminar / Workshop / Club Gathering — decides which subclass is rebuilt on load |
| title | TEXT NOT NULL | event title |
| description | TEXT NOT NULL | short description |
| date | TEXT NOT NULL | ISO text, `YYYY-MM-DD` |
| start_time / end_time | TEXT NOT NULL | ISO text, `HH:MM` |
| capacity | INTEGER NOT NULL | maximum participants |
| participation | TEXT NOT NULL | MANDATORY / OPTIONAL |
| scope | TEXT NOT NULL | `EventScope` name (audience) |
| target_department | TEXT | department for SELECTED_STUDENTS |
| target_year | INTEGER | academic year filter, 0 = any |
| target_staff_roles | TEXT | comma separated `StaffRole` names, e.g. `LIBRARIAN,CHEF` |
| room_name | TEXT NOT NULL | FK-style reference to rooms.room_name |
| speaker_name / speaker_org / speaker_topic / speaker_contact | TEXT | the guest speaker in four columns (NULL when none) |
| status | TEXT NOT NULL | UPCOMING / COMPLETED / CANCELLED |

### registrations
| column | type | meaning |
|---|---|---|
| reg_id | INTEGER PRIMARY KEY AUTOINCREMENT | insertion order number |
| event_id | TEXT NOT NULL | reference to events |
| participant_id | TEXT NOT NULL | student or staff ID (prefixes never overlap) |
| status | TEXT NOT NULL | CONFIRMED / WAITLISTED / CANCELLED |
| attendance | TEXT NOT NULL | NOT_RECORDED / PRESENT / ABSENT |

## Design decisions

1. **One events table, three Java subclasses.** All event types share the
   same columns; `event_type` stores the subclass name and `EventDAO`
   rebuilds the right object (`Seminar`, `Workshop`, `ClubGathering`) on
   load. This keeps the database simple and the OOP inheritance intact.
2. **Everything that can be shown again is TEXT in ISO format.** Dates
   (`2026-12-21`), times (`14:00`) and enum names are stored as readable
   text — easy to inspect with any SQLite tool and trivially parseable.
3. **The guest speaker lives in the event row.** Every speaker belongs to
   exactly one event, so a separate table was not needed.
4. **Registrations are written in order, loaded in order.** `reg_id` is an
   auto-increment counter. `RegistrationDAO.saveAllForEvent(...)` rewrites
   the complete registration list of an event (delete + insert in the
   current order) inside ONE transaction; `loadAll` reads with
   `ORDER BY reg_id`. This is how the FIFO waitlist order survives every
   restart.
5. **One shared connection.** SITogether is a single-user desktop program;
   `DatabaseConnection` opens one connection that all DAOs share. Closing
   the application closes the connection cleanly.
6. **Room objects are reconnected after loading.** Events store the room
   NAME; on load each event receives the shared `Room` object of that name,
   so the room-conflict checks keep working across restarts.
7. **No foreign key constraints.** SQLite keeps the design simple; the
   DAOs skip incomplete rows (e.g. a registration whose participant
   disappeared) instead of failing the whole load.

## Testing and isolation

- Tests never touch the application's `sitogether.db`. The system property
  `sitogether.db` redirects the connection to a JUnit `@TempDir` file
  (`DatabaseIntegrationTest`), and each test class uses its own directory.
- A fresh (or deleted) database is initialized automatically with sample
  data: 4 students, 6 staff members, 28 rooms and 4 events dated relative
  to the first start (today +3, +6, +7 and +11 days), so the sample events
  are always upcoming.
