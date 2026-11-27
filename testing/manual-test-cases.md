# Sprintly manual test execution

Execution was performed against the live Docker Compose app on 2026-11-26 using the reproducible API script and Selenium UI suite. The API script executed 26 assertions (26 PASS, 0 FAIL); Selenium executed 4 browser tests (4 PASS, 0 FAIL). Test identities are generated per run with `example.test` addresses in the local Compose database.

| ID | Module | Test Scenario | Preconditions | Test Steps | Test Data | Expected Result | Actual Result | Status |
|---|---|---|---|---|---|---|---|---|
| AUTH-01 | Authentication | Register a valid account | App running; unique email | Submit valid signup via UI and API | Generated `example.test` email; synthetic password | Registration succeeds and routes to login | API HTTP 200; Selenium signup and login workflow passed | PASS |
| AUTH-02 | Authentication | Reject duplicate email | AUTH-01 account exists | Register again with same email and new username | Existing generated email | HTTP 400; duplicate email message | HTTP 400 observed | PASS |
| AUTH-03 | Authentication | Login with valid credentials | AUTH-01 account exists | Submit the registered credentials | Generated test account | JWT returned; dashboard opens | API HTTP 200; Selenium reached dashboard | PASS |
| AUTH-04 | Authentication | Reject incorrect password | AUTH-01 account exists; logged out | Submit correct email and wrong password | `wrong-password` | Login rejected; no JWT stored; API HTTP 403 | API HTTP 403; Selenium stayed on login with alert and no token | PASS |
| AUTH-05 | Authentication | Reject missing JWT | Backend running | GET `/api/test/me` without Authorization | No token | Request denied with HTTP 403 | HTTP 403 observed | PASS |
| AUTH-06 | Authentication | Reject invalid JWT | Backend running | GET `/api/test/me` with Bearer token | `invalid.token.value` | Request denied with HTTP 403 | HTTP 403 observed | PASS |
| AUTH-07 | Authentication | Validate incomplete registration | App running | Submit signup form with required values empty; send invalid fields to API | Blank username; invalid password | Browser blocks submit; API rejects with HTTP 400 | Selenium browser validation passed; API HTTP 400 | PASS |
| PROJ-01 | Project/Task Management | Create and retrieve project | Logged in as owner | Create project and open board | Generated project name | Response includes owner and four default stages | API memberCount=1/stages=4; Selenium board showed all four stages | PASS |
| TASK-01 | Project/Task Management | Create task | PROJ-01 project open | Add task in To Do | Generated task title, priority high | HTTP 200; task appears in To Do | API HTTP 200; Selenium task visible on board | PASS |
| TASK-02 | Project/Task Management | Reject task without title | Owner membership | POST task with blank title | `title=" "`, valid priority and stage | HTTP 400 validation response | HTTP 400 observed | PASS |
| TASK-03 | Project/Task Management | Edit task | Task exists | Update task title and priority | Generated edited title | HTTP 200; updated fields returned | HTTP 200 observed | PASS |
| TASK-04 | Project/Task Management | Move task between stages | Task exists | PATCH task stage to In Progress; GET task again | Existing task and stage ID | HTTP 200; stageId remains destination after fresh read | PATCH and subsequent GET both returned HTTP 200 with destination stageId | PASS |
| ROLE-01 | Project/Task Management | Viewer cannot mutate task | Viewer is a project member; task exists | Invite/accept as viewer; create, edit, delete task via API | Generated viewer account | Each mutation returns HTTP 403 | All three requests returned HTTP 403 | PASS |
| ROLE-02 | Project/Task Management | Participant cannot delete task | Participant membership; task exists | Invite/accept as participant; DELETE task | Generated participant account | HTTP 403 | HTTP 403 observed | PASS |
| STAGE-01 | Project/Task Management | Prevent deleting populated stage | A stage contains a task | Delete its stage as owner | Existing project and populated stage IDs | HTTP 409; stage and task remain | HTTP 409 observed | PASS |
| TASK-05 | Project/Task Management | Prevent cross-project stage references | Owner of two projects | Create task in A using B stage; delete B stage through A route | IDs from two generated projects | Both operations return HTTP 400 | Both requests returned HTTP 400 | PASS |
| TASK-06 | Project/Task Management | Delete task with movement history | Task has been moved | Delete task as owner | Existing task ID | HTTP 204; history removed | HTTP 204 observed after create and move | PASS |
| STAGE-02 | Project/Task Management | Delete empty stage | Owner; stage has no tasks | Delete unused stage | Existing empty stage ID | HTTP 204 | HTTP 204 observed | PASS |
