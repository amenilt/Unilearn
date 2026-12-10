# Tests des fonctionnalites synchrones et asynchrones (MS3 + partie groupe MS5)
# Prealable : docker compose up -d  puis  start-demo-async.cmd
$ms3 = "http://localhost:8083/api/claims"; $ms2 = "http://localhost:8086/api/quizzes"
$ms4 = "http://localhost:8084/api/questions"; $ms5 = "http://localhost:8085/api"
$tmp = Join-Path $env:TEMP "t-body.json"
function Call($titre, $m, $url, $obj) {
  Write-Host "`n=== $titre ===" -ForegroundColor Cyan; Write-Host "$m $url"
  if ($obj) { $j = ($obj | ConvertTo-Json -Depth 8 -Compress); Write-Host "Corps : $j"; $j | Out-File -Encoding ascii $tmp
    $o = curl.exe -s -w "`n[HTTP %{http_code}]" -X $m $url -H "Content-Type: application/json" --data-binary "@$tmp" }
  else { $o = curl.exe -s -w "`n[HTTP %{http_code}]" -X $m $url }
  Write-Host $o; return ($o -split "`n")[0]
}

# --- Donnees de MS2 (quiz du cours 1) : etu-001 et etu-002 passent le quiz ---
$q = Call "Preparation MS2 : creer un quiz (cours 1)" POST $ms2 @{ courseId=1; title="Microservices - chapitre 3"; duration=10; questions=@(
  @{ text="Role d'Eureka ?"; points=5; options=@(@{text="Annuaire de services";correct=$true},@{text="Base de donnees";correct=$false}) },
  @{ text="Feign est ... ?"; points=5; options=@(@{text="Synchrone";correct=$true},@{text="Asynchrone";correct=$false}) }) } | ConvertFrom-Json
$qid = $q.id; $q1 = $q.questions[0]; $q2 = $q.questions[1]
Call "Preparation MS2 : etu-001 repond faux aux 2 questions (0/10)" POST "$ms2/$qid/submit" @{ studentId="etu-001"; answers=@(@{questionId=$q1.id;optionId=$q1.options[1].id},@{questionId=$q2.id;optionId=$q2.options[1].id}) } | Out-Null
Call "Preparation MS2 : etu-002 repond juste a une question (5/10)" POST "$ms2/$qid/submit" @{ studentId="etu-002"; answers=@(@{questionId=$q1.id;optionId=$q1.options[0].id},@{questionId=$q2.id;optionId=$q2.options[1].id}) } | Out-Null

# --- SYNC 1 : contestation de note (MS3 -> MS2) ---
Call "SYNC 1 : etu-001 conteste sa note (attendu 201, priorite HIGH car 0/10)" POST "$ms3/quiz-contest" @{ studentId="etu-001"; quizId=$qid; reason="La question 2 avait deux bonnes reponses" } | Out-Null
Call "SYNC 1 : 2e contestation de la meme tentative (attendu 409)" POST "$ms3/quiz-contest" @{ studentId="etu-001"; quizId=$qid; reason="Encore" } | Out-Null
Call "SYNC 1 : etu-003 n'a pas passe le quiz (attendu 404)" POST "$ms3/quiz-contest" @{ studentId="etu-003"; quizId=$qid; reason="?" } | Out-Null

# --- SYNC 2 : signalement forum (MS3 -> MS4) ---
$fq = Call "Preparation MS4 : etu-002 pose une question au forum du cours 1" POST $ms4 @{ courseId=1; authorId="etu-002"; title="Erreur Eureka au demarrage"; body="Mon service ne s'enregistre pas dans Eureka"; tags=@("eureka") } | ConvertFrom-Json
Call "SYNC 2 : etu-003 signale la question (attendu 201)" POST "$ms3/forum-report" @{ reporterId="etu-003"; questionId=$fq.id; reason="OFF_TOPIC"; details="Hors sujet" } | Out-Null
Call "SYNC 2 : etu-001 signale la meme question (attendu 201, priorite HIGH : 2e signalement)" POST "$ms3/forum-report" @{ reporterId="etu-001"; questionId=$fq.id; reason="SPAM" } | Out-Null
Call "SYNC 2 : l'auteur signale son propre message (attendu 409)" POST "$ms3/forum-report" @{ reporterId="etu-002"; questionId=$fq.id; reason="SPAM" } | Out-Null

# --- SYNC 3 : reclamation cours (MS-ETUDIANTS + MS1 + MS4) ---
$r = Call "Preparation MS4 : reponse de l'enseignant" POST "$ms4/$($fq.id)/answers" @{ authorId="ens-010"; body="Verifier eureka.client.service-url.defaultZone" } | ConvertFrom-Json
Call "Preparation MS4 : accepter la reponse (question resolue)" PATCH "http://localhost:8084/api/answers/$($r.id)/accept" $null | Out-Null
Call "SYNC 3 : etu-003 reclame sur le cours 1 (attendu 201 + assignedTo ens-010 + suggestion forum)" POST $ms3 @{ studentId="etu-003"; courseId=1; subject="Probleme Eureka"; description="Mon service ne s'enregistre pas dans Eureka" } | Out-Null

# --- SYNC 4 : dossier (MS1 + MS2 + MS4) ---
Call "SYNC 4 : dossier de etu-001 pour le cours 1" GET "$ms3/dossier?studentId=etu-001&courseId=1" $null | Out-Null

# --- GROUPE sync : duel avec fair-play (MS5 -> MS3) et vainqueur via MS2 (MS5 -> MS2) ---
$d = Call "GROUPE SYNC 1 : etu-001 defie etu-002 (MS5 verifie le fair-play dans MS3)" POST "$ms5/duels" @{ challengerId="etu-001"; opponentId="etu-002"; quizId=$qid } | ConvertFrom-Json
Call "GROUPE SYNC 2 : vainqueur calcule avec les notes officielles de MS2" POST "$ms5/duels/$($d.id)/resolve-from-quiz" $null | Out-Null

# --- GROUPE async 2 + MS3 async 3 : contestation du duel -> RabbitMQ -> MS3 ---
Call "GROUPE ASYNC 2 : etu-001 (perdant) conteste le duel (attendu 202, message RabbitMQ)" POST "$ms5/duels/$($d.id)/dispute" @{ userId="etu-001"; reason="CHEATING"; details="etu-002 avait les reponses" } | Out-Null
Start-Sleep 3
$dc = Call "MS3 ASYNC 3 : reclamation DUEL_DISPUTE creee automatiquement" GET "$ms3`?type=DUEL_DISPUTE" $null | ConvertFrom-Json
$claimId = @($dc)[0].id

# --- MS3 async 1 + GROUPE async 1 : statut -> RabbitMQ -> MS5 ---
Call "MS3 ASYNC 1 : litige pris en charge" PATCH "$ms3/$claimId/status" @{ status="IN_PROGRESS" } | Out-Null
Call "MS3 ASYNC 1 : litige confirme (RESOLVED) -> MS5 annule le duel" PATCH "$ms3/$claimId/status" @{ status="RESOLVED" } | Out-Null
Start-Sleep 3
Call "GROUPE ASYNC 1 : le duel est CANCELLED dans MS5" GET "$ms5/duels/$($d.id)" $null | Out-Null
Call "GROUPE ASYNC 1 : notifications de etu-001 dans MS5" GET "$ms5/notifications/etu-001" $null | Out-Null
Call "Fair-play de etu-002 apres le litige confirme" GET "$ms3/fair-play/etu-002" $null | Out-Null

# --- MS3 async 2 : escalade (reclamations OPEN depuis plus de 2 min) ---
Call "MS3 ASYNC 2 : reclamations escaladees (URGENT)" GET "$ms3`?priority=URGENT" $null | Out-Null
