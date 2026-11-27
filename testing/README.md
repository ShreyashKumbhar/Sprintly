# Sprintly testing

## Backend tests and coverage

Requires Java 21+ and network access on the first Maven run. From `Backend`:

```powershell
./mvnw.cmd clean verify
```

The test profile uses an isolated in-memory H2 database. The suite exercises signup/duplicate registration, valid and invalid login, absent and invalid JWTs, project retrieval/default stages, task create/edit/move/delete, input validation, owner/viewer authorization, populated stage deletion, and cross-project stage boundaries. JaCoCo HTML is written to `Backend/target/site/jacoco/index.html`.

Latest backend result: 7/7 tests passed. JaCoCo reports 46% instruction coverage and 50% line coverage overall. Important class line coverage: `AuthController` 86%, `ProjectController` 44%, `TaskController` 82%, `RbacService` 75%, and `JwtUtils` 75%. These are the observed numbers from the generated report; untouched controllers account for much of the remaining uncovered code.

## Start the application for manual and browser tests

From the repository root:

```powershell
docker compose up --build -d
```

Wait for the frontend at `http://localhost:1999` and backend at `http://localhost:8080`. Use a fresh test user and never use real personal credentials. Manual cases and their honest execution states are in `manual-test-cases.md`.

## Selenium WebDriver

Requires Chrome/Chrome for Testing, Java 21+, Maven wrapper, running Sprintly services, and initial network access so Selenium Manager can resolve/download a compatible ChromeDriver. Run from `testing/selenium`:

```powershell
..\..\Backend\mvnw.cmd -f pom.xml test
```

Override the app URL if needed:

```powershell
..\..\Backend\mvnw.cmd -f pom.xml test "-Dapp.baseUrl=http://localhost:1999"
```

JUnit browser tests create uniquely named accounts through the signup UI. Chrome runs headlessly. Each successful test stores a real browser screenshot; failures also store screenshots when a browser session was established. Screenshots go to `testing/screenshots/` by default. Browser results are under `testing/selenium/target/surefire-reports/`.

## Evidence and known execution boundary

Latest live results: 26/26 API assertions passed, 7/7 backend JUnit tests passed, and 4/4 Selenium browser tests passed. The frontend production build also completed successfully. API output is saved in `test-results/manual-api-latest.txt`; backend test output is in `test-results/backend-junit.txt`; Selenium reports are generated under `selenium/target/surefire-reports/`. Real browser screenshots are saved under `screenshots/`. Re-run the commands above to refresh generated evidence. `bug-reports.md` records five reproduced defects and their fixes.
