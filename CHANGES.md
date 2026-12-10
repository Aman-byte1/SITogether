# CHANGES — SITogether

## Upgraded version (Dec 2 – Dec 10, 2026)

- Added Maven build configuration (`pom.xml`) and updated `.gitignore`.
- Added database design document (`DATABASE_DESIGN.md`) and `DatabaseConnection`.
- Implemented DAO layer: `StudentDAO`, `StaffDAO`, `RoomDAO`, `EventDAO`, `RegistrationDAO`, `SampleDataSeeder`.
- Added `AppContext` to wire DAOs and service managers.
- Added JavaFX GUI: shared theme/helper classes, welcome/participant/coordinator/admin screens, event form, participants pane.
- Added CSS stylesheet (`sitogether.css`).
- Added `SmokeTest` and `GuiInteractionTest`.
- Added UI screenshots under `docs/screenshots/`.
- Updated `README.md` for the upgraded version.
- Removed legacy console entry point `Main.java` in favor of `SitogetherApp`.
