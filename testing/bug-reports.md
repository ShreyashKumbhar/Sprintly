# Defect log

## BUG-01 — Cross-project workflow stage accepted during task creation

- **Component:** `Backend` `ProjectController.createTask`
- **Severity:** High (project data isolation / integrity)
- **Reproduction:** As a user who owns projects A and B, send `POST /api/projects/{A}/tasks` with a valid title and priority but `stageId` belonging to B.
- **Expected:** Reject the request because the selected stage is not part of project A.
- **Original behavior:** The endpoint loaded the stage by ID without checking its project, allowing a task to reference project A while pointing at a stage in project B.
- **Status:** Fixed. `createTask` now returns HTTP 400 for a cross-project stage. Regression assertion: `taskCreationAndStageDeletionCannotCrossProjectBoundary`.
- **Verification:** `taskCreationAndStageDeletionCannotCrossProjectBoundary` passed in the backend integration suite (7 tests total).

## BUG-03 — Newly created project response omitted its owner and workflow stages

- **Component:** `Backend` `ProjectController.createProject`
- **Severity:** Medium (client board cannot render the workflow immediately after project creation)
- **Reproduction:** Create a project and inspect the response from `POST /api/projects`.
- **Expected:** The response includes the owner membership count and the four persisted default workflow stages.
- **Original behavior:** The response contained `memberCount: 0` and `stages: []` because the project remained attached to the persistence context with its initially empty inverse collections while member/stage records were saved separately.
- **Status:** Fixed by clearing the persistence context before reloading the project for its response.
- **Verification:** Project creation assertion passed in the backend integration suite (7 tests total).

## BUG-04 — Deleting a task with status history violated a foreign key

- **Component:** `Backend` `TaskController.deleteTask`
- **Severity:** Medium (task deletion fails after a task has been moved)
- **Reproduction:** Create a task, move it to another stage so history exists, then delete it as project owner.
- **Expected:** HTTP 204 and the task plus its history are removed.
- **Original behavior:** Deleting the task raised a database integrity error because `task_status_history.task_id` still referenced it.
- **Status:** Fixed by deleting the task's status history before deleting the task.
- **Verification:** Task lifecycle API test passed after moving and deleting a task; included in the 7-test successful backend run.

## BUG-02 — Stage deletion route did not verify stage ownership

- **Component:** `Backend` `ProjectController.deleteStage`
- **Severity:** High (unauthorized cross-project deletion)
- **Reproduction:** As owner of project A, send `DELETE /api/projects/{A}/stages/{stageB}` where `stageB` belongs to project B and is empty.
- **Expected:** Reject the request and preserve project B's stage.
- **Original behavior:** Authorization checked ownership of A, then deleted the supplied stage ID without checking the stage's project.
- **Status:** Fixed. The endpoint now returns HTTP 400 when the stage belongs to another project. Regression assertion: `taskCreationAndStageDeletionCannotCrossProjectBoundary`.
- **Verification:** `taskCreationAndStageDeletionCannotCrossProjectBoundary` passed in the backend integration suite (7 tests total).

## BUG-05 — Servlet error dispatch replaced API errors with HTTP 403

- **Component:** `Backend` `SecurityConfig`
- **Severity:** Medium (live REST clients received an authorization response instead of validation/conflict details)
- **Reproduction:** Against Docker Compose, submit a blank-title task, attempt to delete a populated stage, or reference a stage from another project. MVC resolves the intended 400/409 response, but the live server returns an empty 403 because the servlet `ERROR` dispatch to `/error` is subject to the authenticated-request rule.
- **Expected:** Preserve the controller/framework status: 400 for validation and cross-project references; 409 for a populated stage.
- **Original behavior:** Live Docker API returned HTTP 403 for these requests, despite MockMvc returning the declared 400/409 statuses.
- **Status:** Fixed by permitting `DispatcherType.ERROR` in the security chain.
- **Verification:** Re-ran the 26 live HTTP cases against the rebuilt Docker app. Invalid signup/task now return 400, populated stage deletion returns 409, and cross-project stage operations return 400. All 26 live cases passed.
