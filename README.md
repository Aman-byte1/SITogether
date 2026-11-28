# SITogether

SITogether is a Java console application for viewing and managing campus events, rooms, participants, and event registrations at Shaggar Institute of Technology. It currently uses sample data loaded when the application starts.

## Project structure

```text
SITogether/
├── README.md
└── src/
    ├── main/java/com/sitogether/
    │   ├── app/       # Console entry point and menus
    │   ├── enums/     # Event, registration, room, and staff types/statuses
    │   ├── model/     # Events, rooms, participants, and registrations
    │   └── service/   # Event, room, and registration management
    └── test/java/     # Lightweight Java tests
```

## Team and contribution responsibilities

Each role should contribute changes in its area through a focused branch and pull request. Only the GitHub usernames supplied so far are listed; confirm the remaining usernames before assigning repository access.

| Team member | Role | Expected contribution |
| --- | --- | --- |
| Amanuel Gizachew | Team lead and integration coordinator | Coordinate issues and milestones, review pull requests, and integrate completed work. |
| Ahlam Abate Mohammed (`@Ahlam-A-M`) | Event domain contributor | Improve event models and enums in `src/main/java/com/sitogether/model/` and `enums/`, with tests for changed behavior. |
| Saron Fiseha Tadesse (`@saronfiseha`) | Services contributor | Improve event, room, or registration workflows in `src/main/java/com/sitogether/service/`, with focused tests. |
| Beki Damtew Gudure (GitHub username to confirm) | QA and test contributor | Add and maintain tests under `src/test/java/`, run them, and report reproducible defects. |
| Suud Abrar Gelan (GitHub username to confirm) | Documentation contributor | Improve setup and usage documentation and keep instructions accurate as features change. |
| Amanuel Birhanu Hadgu (`@amanbirhanu`) | Console experience contributor | Improve user-facing console flows and provide verification notes or tests for changes. |

## Compile and run

From the repository root in PowerShell, compile the application:

```powershell
$out = Join-Path $env:TEMP "sitogether-classes"
New-Item -ItemType Directory -Force $out | Out-Null
javac -d $out (Get-ChildItem src\main\java -Recurse -Filter *.java | ForEach-Object FullName)
java -cp $out com.sitogether.app.Main
```

The sample data is in memory and resets when the application exits.

## Run the lightweight tests

Compile the application and test sources, then run each test class:

```powershell
$out = Join-Path $env:TEMP "sitogether-test-classes"
New-Item -ItemType Directory -Force $out | Out-Null
javac -d $out (Get-ChildItem src\main\java, src\test\java -Recurse -Filter *.java | ForEach-Object FullName)
java -cp $out com.sitogether.model.StudentIdValidationTest
java -cp $out com.sitogether.model.EventRegistrationTest
```

These initial tests use only the JDK; no external test framework is configured yet.
