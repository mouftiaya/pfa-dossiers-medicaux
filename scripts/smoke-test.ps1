# Scénario de test de bout en bout, via la passerelle (http://localhost:8080).
# Prérequis : tous les services démarrés (start-all.ps1 / start-all.bat).
# Usage : powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
# Le script CRÉE un patient de test ("Test Smoke") : il ne modifie ni ne supprime aucune donnée existante.
$ErrorActionPreference = "Stop"
$gw = "http://localhost:8080"
function Step($m) { Write-Host "`n== $m" -ForegroundColor Cyan }
function Ok($m)   { Write-Host "   OK  $m" -ForegroundColor Green }

function Login($u, $p) {
  Invoke-RestMethod -Method Post -Uri "$gw/api/auth/login" -ContentType "application/json" `
    -Body (@{ username = $u; password = $p } | ConvertTo-Json)
}
function Api($method, $path, $token, $body = $null) {
  $h = @{ Authorization = "Bearer $token" }
  if ($body -ne $null) {
    Invoke-RestMethod -Method $method -Uri "$gw$path" -Headers $h -ContentType "application/json" -Body ($body | ConvertTo-Json -Depth 8)
  } else { Invoke-RestMethod -Method $method -Uri "$gw$path" -Headers $h }
}

Step "1. Connexion médecin"
$doc = (Login "doctor" "doctor123").token
Ok "token reçu"

Step "2. Nouveau patient"
$patient = Api Post "/api/patients" $doc @{
  firstName = "Test"; lastName = "Smoke"; dateOfBirth = "1980-05-12"; gender = "Homme"
  phone = "0600000000"; email = "test.smoke@example.com"; diabetesType = "TYPE_2"
  allergies = "Aucune"; medicalHistory = "Diabète de type 2 depuis 5 ans"
  emergencyContactName = "Contact Test"; emergencyContactPhone = "0611111111"; emergencyContactRelation = "Épouse"
}
$patId = $patient.id
Ok "patient créé, id = $patId"

Step "3. Les 4 analyses (un résultat avec 4 valeurs)"
$params = Api Get "/api/results/parameters" $doc
$byCode = @{}; foreach ($p in $params) { $byCode[$p.code] = $p.id }
$today = (Get-Date).ToString("yyyy-MM-dd")
$result = Api Post "/api/results" $doc @{
  patientId = $patId; resultDate = $today
  values = @(
    @{ parameterId = $byCode["GLYCEMIA"];    value = 1.45 },   # g/L  (au-dessus de la référence)
    @{ parameterId = $byCode["HBA1C"];       value = 7.8  },   # %    (au-dessus de l'objectif)
    @{ parameterId = $byCode["CREATININE"];  value = 9.5  },   # mg/L (normale)
    @{ parameterId = $byCode["LDL"];         value = 1.20 }    # g/L  (normal)
  )
}
Ok "résultat créé, id = $($result.id), statut = $($result.status)"
$result.values | ForEach-Object { Write-Host ("      {0,-12} {1,6}  -> {2}" -f $_.parameter.code, $_.value, $_.interpretation.status) }

Step "4. Validation par le médecin"
$validated = Api Post "/api/results/$($result.id)/validate" $doc
Ok "statut = $($validated.status)"

Step "5. Consultation (planifiée puis menée à terme)"
$tomorrow = (Get-Date).AddDays(1).ToString("yyyy-MM-dd")
$c = Api Post "/api/consultations" $doc @{
  patientId = $patId; consultationDate = $tomorrow; appointmentTime = "10:30:00"
  reason = "Suivi du diabète"; status = "SCHEDULED"
}
Ok "consultation id = $($c.id), statut = $($c.status)"
try {
  $null = Api Patch "/api/consultations/$($c.id)/status" $doc @{ status = "IN_PROGRESS" }
  Ok "passage à IN_PROGRESS accepté"
} catch {
  Write-Host "   (refus attendu ou non : une consultation planifiée dans le futur ne peut pas être démarrée) : $($_.Exception.Message)" -ForegroundColor Yellow
}
try {
  $null = Api Patch "/api/consultations/$($c.id)/status" $doc @{ status = "CANCELLED" }
  Ok "consultation planifiée annulée (CANCELLED)"
} catch { Write-Host "   annulation refusée : $($_.Exception.Message)" -ForegroundColor Yellow }

# Consultation du jour, terminée directement
$c2 = Api Post "/api/consultations" $doc @{
  patientId = $patId; consultationDate = $today; reason = "Contrôle HbA1c"
  notes = "Patient en bonne forme"; symptoms = "Soif, fatigue"; diagnosis = "Diabète de type 2 déséquilibré"
  treatment = "Metformine 1000 mg x2"; recommendations = "Régime, marche 30 min/jour"; status = "COMPLETED"
}
Ok "consultation du jour id = $($c2.id), statut = $($c2.status)"

Step "6. Analyse IA du résultat validé"
$ai = Api Post "/api/ai/analyses" $doc @{ labResultId = $result.id; consultationId = $c2.id }
Ok "suggestion id = $($ai.suggestionId), confiance = $($ai.confidence)"
Write-Host $ai.suggestedDiagnosis
$sug = Api Get "/api/ai/suggestions?patientId=$patId" $doc
$sid = $sug[0].id
$dec = Api Put "/api/ai/suggestions/$sid/decision" $doc @{ decision = "APPROVE" }
Ok "décision enregistrée, statut = $($dec.status)"

Step "7. Vérifications de lecture"
$list = Api Get "/api/patients/page?q=Smoke&page=0&size=5" $doc
Ok "recherche patient : $($list.totalElements) trouvé(s)"
$res = Api Get "/api/results?patientId=$patId" $doc
Ok "$($res.Count) résultat(s) pour le patient"
$cons = Api Get "/api/consultations/search?patientId=$patId" $doc
Ok "consultations du patient : $(@($cons.content).Count + @($cons).Count)"

Step "8. Alertes (assistant) et journal d'audit (admin)"
$ass = (Login "assistant" "assistant123").token
$sum = Api Get "/api/alerts/summary" $ass
Ok "résumé des alertes : $($sum | ConvertTo-Json -Compress)"
$adm = (Login "admin" "admin123").token
$audit = Api Get "/api/audit-logs" $adm
Ok "entrées d'audit : $(@($audit).Count)"

Write-Host "`nTERMINÉ. Patient de test id=$patId (à supprimer depuis l'interface si vous le souhaitez)." -ForegroundColor Green
