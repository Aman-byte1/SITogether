# CHANGES.md — SITogether Upgrade with Six New Java Concepts

This upgrade works on top of the existing SITogether application
(JavaFX GUI + SQLite/JDBC persistence). **No feature was removed, the
architecture and the three-color design are unchanged, and no new
framework was introduced.** The six newly studied Java concepts were
integrated into the existing classes.

## What was added / changed

### New packages

| Package | Contents |
|---|---|
| `com.sitogether.exception` | `SitogetherException`, `RegistrationException`, `EventNotFoundException`, `RoomConflictException`, `DatabaseException` |
| `com.sitogether.util` | `CollectionSearchUtil` (generic findFirst/findAll/binary search iter.+recursive), `CollectionSortUtil` (insertion sort + production sorts), `EventIdComparator` |
| `com.sitogether.testutil` (test sources) | `TestData` — small factory for test model objects |
| `src/test/java/com/sitogether/...` | 8 JUnit 5 test classes (see below) |

### Concept 1 — Generics

- NEW `util/CollectionSearchUtil.java` with `findFirst(List<T>, Predicate<T>)`,
  `findAll(...)`, `binarySearchIterative(...)`, `binarySearchRecursive(...)`.
- NEW `util/CollectionSortUtil.java` with a generic `insertionSort(List<T>, Comparator<T>)`
  and `participantsSortedByName(List<P extends Participant>)`.
- `EventManager.findStudent / findStaff` now use the generic `findFirst`.
- NEW `EventManager.searchEventsByTitle(...)` (generic linear search);
  `ParticipantScreen.refreshEventsTable` uses it for the title search box.
- `RegistrationManager.findRegistration(...)` uses the generic `findFirst`.

### Concept 2 — Exception Handling

- NEW custom exception package (see table above).
- `RegistrationManager.registerParticipant / cancelRegistration` throw
  `RegistrationException` for forbidden operations instead of returning
  error strings (success messages unchanged).
- `EventManager.requireEvent(...)` throws `EventNotFoundException`;
  `AppContext.registerForEvent / cancelRegistration` resolve the event
  through it before acting.
- NEW `RoomManager.validateAvailable(...)` throws `RoomConflictException`;
  `AppContext.publishEvent / updateEventDetails` validate the room slot in
  the service layer (the GUI pre-checks stay as they are).
- All DAOs and `DatabaseConnection` wrap `SQLException` into
  `DatabaseException` (was: plain `RuntimeException`).
- GUI: `ParticipantScreen` shows registration rule messages inline and
  technical failures in a dialog; all other screens catch exceptions at the
  button handlers with readable messages. No stack traces are shown to users.
- `DatabaseConnection` reads the `sitogether.db` path when the first
  connection is opened (not at class load), so tests can use their own
  temporary database files.

### Concept 3 — JUnit Testing

- `pom.xml`: JUnit 5 (`org.junit.jupiter:junit-jupiter` 5.10.2) and
  Surefire 3.2.5 added; `mvn clean test` runs the tests.
- The old standalone programs `SmokeTest.java` and `GuiInteractionTest.java`
  (plain `main()` methods, no JUnit) were **converted** into proper JUnit 5
  tests and removed:
  - `dao/DatabaseIntegrationTest` (10 tests) — replaces SmokeTest: seeding,
    event round trip, registration/waitlist/attendance persistence, restart,
    DatabaseException, test-database isolation.
  - `gui/GuiInteractionTest` (6 tests, `@Tag("gui")`) — replaces the GUI
    program: registers through the real screens, publishes through the form,
    checks the edit-mode locks, verifies a database restart. Needs a display;
    runs with `mvn clean test -Pgui-tests` (e.g. inside `xvfb-run` on Linux).
- New unit tests: `RegistrationManagerTest` (20), `RoomManagerTest` (13),
  `CollectionSearchUtilTest` (7), `SearchAlgorithmsTest` (20),
  `CollectionSortUtilTest` (8), `CustomExceptionsTest` (6).
- Database tests use JUnit `@TempDir` databases — the application's
  `sitogether.db` is never read or written by tests.

### Concept 4 — Java Collection Framework

- Service/DAO signatures use the interface types (`List<T>`); `ArrayList`
  is only chosen in constructors.
- `EventManager` keeps a `HashMap<String, Event>` ID index for exact lookups.
- `RegistrationManager.enrollMandatoryParticipants` uses a `HashSet<String>`
  to prevent double enrollment.
- NEW `Event.waitlistQueue()` returns the waitlist as a FIFO
  `Queue<Registration>` (`ArrayDeque`); the promotion logic and the
  coordinator's waitlist table use it. The registration list stays the
  single source of truth for persistence, so database and memory cannot
  drift apart.

### Concept 5 — Recursion

- NEW `CollectionSearchUtil.binarySearchRecursive(...)` with explicit base
  cases, recursive cases and boundary updates; NEW `util/EventIdComparator`
  defines the consistent (numeric) event-ID ordering (E2 sorts before E10).
  Educational utility with JUnit tests; the production exact-ID lookup
  intentionally uses the `HashMap` index (documented in JAVA_CONCEPTS.md).

### Concept 6 — Sorting and Searching

- `RoomManager.recommendRooms` now sorts with the hand-written generic
  `insertionSort` (same stable smallest-first behavior as before, clearly
  implemented and tested instead of an inline loop).
- NEW `CollectionSortUtil.eventsSortedByDate(...)` — the participant portal's
  upcoming list is sorted by date and start time (Comparator-based).
- `AdminScreen.refreshPeople(...)` sorts students/staff alphabetically with
  `CollectionSortUtil.participantsSortedByName(...)`.
- Linear search (partial titles, case-insensitive) and both binary searches
  live in `CollectionSearchUtil` and are tested.

### Build and files

- `pom.xml` was recreated (it was missing from the previous archive):
  Java 17 (`maven.compiler.release=17`), JavaFX 21.0.5 (javafx-controls +
  javafx-maven-plugin 0.0.8 for `mvn javafx:run`), SQLite JDBC 3.45.1.0,
  JUnit 5 + Surefire 3.2.5, and a `gui-tests` profile that also runs the
  GUI-tagged tests with the platform JavaFX natives on the test classpath.
- NEW documents: `JAVA_CONCEPTS.md`, `DATABASE_DESIGN.md`, this file.
- `README.md` updated (testing section, updated project structure).
- `sitogether.db` is NOT included in the archive: it is a runtime file
  (`.gitignore` ignores `*.db`) and the application creates a fresh database
  with future-dated sample events on first start.
- `target/` build output and the leftover `.github/modernize` tooling
  folder are not included.

## Verified behavior (kept intact)

- All four portals (Student, Staff, Coordinator/Instructor, Administrator).
- Event create/edit with locked type/audience fields in edit mode.
- Optional and mandatory participation, eligibility rules.
- Capacity limits, FIFO waitlists, promotion on cancellation.
- Attendance recording, event status management.
- Room management with conflict detection, guest speakers.
- SQLite persistence incl. FIFO order across restarts.
- The Deep Teal / Orange / White design (CSS unchanged).

## Final verification pass (this revision)

A full review pass was performed on this exact code base. Commands and
results (Linux, JDK 21, Maven 3.9.9):

1. `mvn clean test` — **104 tests, 0 failures, 0 errors, 0 skipped**
   (Surefire reports in `target/surefire-reports`).
2. `mvn clean test -Pgui-tests` inside an Xvfb virtual display —
   **6 GUI tests, all passed** (the real JavaFX screens were driven:
   registration through the student portal, event publication through the
   coordinator form, edit-mode locks, database restart).
3. `mvn javafx:run` inside the same virtual display — the application
   started and initialized a **fresh `sitogether.db`**; the SQLite file was
   inspected afterwards and contained all five tables and the complete
   sample data (4 students, 6 staff, 28 rooms, 4 future-dated events,
   14 auto-enrollments).

### Fixed during this pass

- `EventIdComparator` now guarantees ONE consistent (transitive) ordering
  for **every** ID shape. The previous fallback compared numeric IDs by
  number but fell back to text when either ID was non-numeric, which broke
  transitivity for mixed lists (E9 < E10, E10 < E1z, yet E9 > E1z) and
  crashed on a null ID. The fixed rule: numeric IDs (E + digits) always
  sort before text-shaped/malformed IDs ("E1z", "E-5", "X5", "E", ""),
  numeric IDs by their number, text IDs case-insensitively, null IDs last.
  7 new tests in `SearchAlgorithmsTest` cover numeric, non-numeric,
  malformed, mixed and null IDs, first/last-element and single-element
  binary search, and a shuffle-sort-search round trip that uses ONE
  comparator instance for sorting and both binary searches.
- 1 new test in `RegistrationManagerTest`: registering again while already
  **waitlisted** is refused (an edge case of the duplicate-registration
  rule).
- Documentation test counts corrected to the real Surefire numbers
  (104 + 6 GUI).

Nothing else was changed — no feature was removed, no architecture change.
