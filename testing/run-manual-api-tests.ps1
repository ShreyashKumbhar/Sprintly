param([string]$BaseUrl = 'http://localhost:8080')
$ErrorActionPreference = 'Stop'
$cases = [System.Collections.Generic.List[object]]::new()
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 10)
$password = 'PracticalPass123'
$ownerEmail = "manual.$suffix@example.test"
$viewerEmail = "viewer.$suffix@example.test"
$participantEmail = "participant.$suffix@example.test"
$ownerName = "manual_$suffix"
$viewerName = "viewer_$suffix"
$participantName = "member_$suffix"

function Invoke-Api([string]$Method, [string]$Path, [object]$Body = $null, [string]$Token = '') {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $args = @{ Uri = "$BaseUrl$Path"; Method = $Method; Headers = $headers; SkipHttpErrorCheck = $true; TimeoutSec = 20 }
    if ($null -ne $Body) { $args.ContentType = 'application/json'; $args.Body = $Body | ConvertTo-Json -Depth 10 -Compress }
    $response = Invoke-WebRequest @args
    $parsed = $null
    if ($response.Content) { try { $parsed = $response.Content | ConvertFrom-Json } catch { $parsed = $response.Content } }
    return @{ Status = [int]$response.StatusCode; Data = $parsed }
}

function Record-Case([string]$Id, [string]$Name, [bool]$Passed, [string]$Observed) {
    $script:cases.Add([pscustomobject]@{ Id = $Id; Name = $Name; Status = $(if ($Passed) { 'PASS' } else { 'FAIL' }); Actual = $Observed })
}

function Assert-Status([string]$Id, [string]$Name, $Result, [int]$Expected) {
    Record-Case $Id $Name ($Result.Status -eq $Expected) "HTTP $($Result.Status); expected HTTP $Expected"
}

$created = Invoke-Api POST '/api/auth/signup' @{ email = $ownerEmail; username = $ownerName; password = $password }
Assert-Status 'AUTH-01' 'Register a valid account' $created 200
$duplicate = Invoke-Api POST '/api/auth/signup' @{ email = $ownerEmail; username = "other_$suffix"; password = $password }
Assert-Status 'AUTH-02' 'Reject duplicate email registration' $duplicate 400
$login = Invoke-Api POST '/api/auth/signin' @{ email = $ownerEmail; password = $password }
Assert-Status 'AUTH-03' 'Login with valid credentials and receive JWT' $login 200
$ownerToken = $login.Data.token
$wrong = Invoke-Api POST '/api/auth/signin' @{ email = $ownerEmail; password = 'wrong-password' }
Assert-Status 'AUTH-04' 'Reject incorrect password' $wrong 403
Assert-Status 'AUTH-05' 'Reject protected request without JWT' (Invoke-Api GET '/api/test/me') 403
Assert-Status 'AUTH-06' 'Reject protected request with invalid JWT' (Invoke-Api GET '/api/test/me' $null 'invalid.token.value') 403
$badSignup = Invoke-Api POST '/api/auth/signup' @{ email = "bad.$suffix@example.test"; username = 'x'; password = '123' }
Assert-Status 'AUTH-07' 'Reject invalid signup fields' $badSignup 400

$projectResult = Invoke-Api POST '/api/projects' @{ name = "Manual $suffix"; description = 'API practical fixture' } $ownerToken
Assert-Status 'PROJ-01' 'Create project with default workflow' $projectResult 200
$project = $projectResult.Data
Record-Case 'PROJ-02' 'Project response includes owner and four stages' ($project.memberCount -eq 1 -and $project.stages.Count -eq 4) "memberCount=$($project.memberCount); stages=$($project.stages.Count)"
$projectId = $project.id
$todo = $project.stages[0].id
$doing = $project.stages[1].id
$review = $project.stages[2].id

$taskResult = Invoke-Api POST "/api/projects/$projectId/tasks" @{ title = "Task $suffix"; priority = 'high'; stageId = $todo } $ownerToken
Assert-Status 'TASK-01' 'Create task in To Do' $taskResult 200
$task = $taskResult.Data
$taskId = $task.id
$invalidTask = Invoke-Api POST "/api/projects/$projectId/tasks" @{ title = ' '; priority = 'low'; stageId = $todo } $ownerToken
Assert-Status 'TASK-02' 'Reject task with blank title' $invalidTask 400
$updated = Invoke-Api PUT "/api/tasks/$taskId" @{ title = "Edited $suffix"; priority = 'medium'; stageId = $todo } $ownerToken
Record-Case 'TASK-03' 'Edit task title' ($updated.Status -eq 200 -and $updated.Data.title -eq "Edited $suffix") "HTTP $($updated.Status); title=$($updated.Data.title)"
$moved = Invoke-Api PATCH "/api/tasks/$taskId/move" @{ stageId = $doing } $ownerToken
Record-Case 'TASK-04' 'Move task to In Progress' ($moved.Status -eq 200 -and $moved.Data.stageId -eq $doing) "HTTP $($moved.Status); stageId=$($moved.Data.stageId)"
$afterMove = Invoke-Api GET "/api/tasks/$taskId" $null $ownerToken
Record-Case 'TASK-04P' 'Verify moved task persists after a fresh GET' ($afterMove.Status -eq 200 -and $afterMove.Data.stageId -eq $doing) "HTTP $($afterMove.Status); stageId=$($afterMove.Data.stageId)"
Assert-Status 'STAGE-01' 'Prevent deleting a stage that contains a task' (Invoke-Api DELETE "/api/projects/$projectId/stages/$doing" $null $ownerToken) 409

$viewerSignup = Invoke-Api POST '/api/auth/signup' @{ email = $viewerEmail; username = $viewerName; password = $password }
Assert-Status 'ROLE-01A' 'Register viewer account' $viewerSignup 200
$viewerToken = (Invoke-Api POST '/api/auth/signin' @{ email = $viewerEmail; password = $password }).Data.token
$invite = Invoke-Api POST "/api/projects/$projectId/invite" @{ email = $viewerEmail; role = 'viewer' } $ownerToken
Assert-Status 'ROLE-01B' 'Owner invites viewer' $invite 200
Assert-Status 'ROLE-01C' 'Viewer accepts invitation' (Invoke-Api POST "/api/invitations/$($invite.Data.token)/accept" @{} $viewerToken) 200
$viewerCreate = Invoke-Api POST "/api/projects/$projectId/tasks" @{ title = 'Forbidden viewer task'; priority = 'low'; stageId = $todo } $viewerToken
Assert-Status 'ROLE-01D' 'Viewer cannot create task' $viewerCreate 403
$viewerEdit = Invoke-Api PUT "/api/tasks/$taskId" @{ title = 'Forbidden edit'; priority = 'low'; stageId = $doing } $viewerToken
Assert-Status 'ROLE-01E' 'Viewer cannot edit task' $viewerEdit 403
$viewerDelete = Invoke-Api DELETE "/api/tasks/$taskId" $null $viewerToken
Assert-Status 'ROLE-01F' 'Viewer cannot delete task' $viewerDelete 403

$participantSignup = Invoke-Api POST '/api/auth/signup' @{ email = $participantEmail; username = $participantName; password = $password }
$participantToken = (Invoke-Api POST '/api/auth/signin' @{ email = $participantEmail; password = $password }).Data.token
$participantInvite = Invoke-Api POST "/api/projects/$projectId/invite" @{ email = $participantEmail; role = 'participant' } $ownerToken
$accepted = Invoke-Api POST "/api/invitations/$($participantInvite.Data.token)/accept" @{} $participantToken
$participantDelete = Invoke-Api DELETE "/api/tasks/$taskId" $null $participantToken
Assert-Status 'ROLE-02' 'Participant cannot delete task' $participantDelete 403

$secondProject = (Invoke-Api POST '/api/projects' @{ name = "Other $suffix"; description = 'boundary fixture' } $ownerToken).Data
$foreignStage = $secondProject.stages[0].id
$crossCreate = Invoke-Api POST "/api/projects/$projectId/tasks" @{ title = 'Cross project'; priority = 'low'; stageId = $foreignStage } $ownerToken
Assert-Status 'TASK-05A' 'Reject task using another project stage' $crossCreate 400
$crossDelete = Invoke-Api DELETE "/api/projects/$projectId/stages/$foreignStage" $null $ownerToken
Assert-Status 'TASK-05B' 'Reject deletion of another project stage' $crossDelete 400
Assert-Status 'TASK-06' 'Owner deletes task and associated history' (Invoke-Api DELETE "/api/tasks/$taskId" $null $ownerToken) 204
Assert-Status 'STAGE-02' 'Owner deletes empty workflow stage' (Invoke-Api DELETE "/api/projects/$projectId/stages/$review" $null $ownerToken) 204

$output = $cases | Format-Table -AutoSize | Out-String
$output | Write-Output
$passed = @($cases | Where-Object Status -eq 'PASS').Count
$failed = $cases.Count - $passed
"TOTAL=$($cases.Count); PASS=$passed; FAIL=$failed"
$resultPath = Join-Path $PSScriptRoot 'test-results/manual-api-latest.txt'
@("Executed $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz') against $BaseUrl", "TOTAL=$($cases.Count); PASS=$passed; FAIL=$failed", $output) | Set-Content -Encoding utf8 $resultPath
if ($failed -gt 0) { exit 1 }
