# Sunum oncesi hazirlik: Docker'i acar, 10 konteyneri baslatir, saglik ve veri kontrolu yapar.
# Calistir:  powershell -ExecutionPolicy Bypass -File hazirlik.ps1
$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
function Ok($m){ Write-Host "[ OK ] $m" -ForegroundColor Green }
function Bad($m){ Write-Host "[HATA] $m" -ForegroundColor Red; $script:fail++ }
$fail = 0

# 1) Docker Desktop
docker info *> $null
if ($LASTEXITCODE -ne 0) {
  Write-Host "Docker Desktop aciliyor..."
  Start-Process "$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe"
  for ($i=0; $i -lt 60; $i++) { Start-Sleep 5; docker info *> $null; if ($LASTEXITCODE -eq 0) { break } }
}
docker info *> $null
if ($LASTEXITCODE -eq 0) { Ok "Docker calisiyor" } else { Bad "Docker acilmadi"; exit 1 }

# 2) Kumeleri baslat ve saglikli olmalarini bekle
docker compose up -d 2>&1 | Out-Null
$names = 'cass1','cass2','cass3','mongo1','mongo2','mongo3','riak1','riak2','riak3','neo4j'
Write-Host "Konteynerlerin saglikli olmasi bekleniyor (en fazla 5 dk)..."
for ($i=0; $i -lt 60; $i++) {
  $healthy = ($names | Where-Object { (docker inspect -f '{{.State.Health.Status}}' $_ 2>$null) -eq 'healthy' }).Count
  if ($healthy -eq 10) { break }; Start-Sleep 5
}
foreach ($n in $names) {
  $h = docker inspect -f '{{.State.Health.Status}}' $n 2>$null
  if ($h -eq 'healthy') { Ok "$n healthy" } else { Bad "$n durumu: $h" }
}

# 3) Dagitik mod ve veri kontrolu
$cass = docker exec cass1 nodetool status 2>$null | Select-String '^UN' | Measure-Object | ForEach-Object Count
if ($cass -eq 3) { Ok "Cassandra: 3 dugum UN" } else { Bad "Cassandra UN dugum sayisi: $cass" }

$rs = docker exec mongo1 mongosh --quiet --eval 'rs.status().members.map(m=>m.stateStr).sort().join(",")' 2>$null
if ($rs -eq 'PRIMARY,SECONDARY,SECONDARY') { Ok "MongoDB replica set: $rs" } else { Bad "MongoDB rs: $rs" }

$riak = docker exec riak1 riak-admin member-status 2>$null | Select-String 'Valid:3'
if ($riak) { Ok "Riak: Valid:3" } else { Bad "Riak halkasi 3 dugum degil" }

$mc = docker exec mongo1 mongosh --quiet refactorlab --eval 'db.analyses.countDocuments()' 2>$null
$nc = docker exec neo4j cypher-shell -u neo4j -p refactorlab123 --format plain 'MATCH (a:Analysis) RETURN count(a)' 2>$null | Select-Object -Last 1
$cc = docker exec cass1 cqlsh -e 'SELECT count(*) FROM refactorlab.analyses_by_project;' 2>$null | Select-String '^\s*\d+\s*$' | ForEach-Object { $_.ToString().Trim() }
Write-Host "Veri: Mongo=$mc  Cassandra=$cc  Neo4j=$nc (beklenen 1200 civari)"
if ([int]$mc -lt 1200 -or [int]$cc -lt 1200 -or [int]$nc -lt 1200) {
  Write-Host "Eksik veri var, yeniden yukleniyor..."
  python load/load_all.py
}

# 4) MAC adresi (sunumun ilk adimi)
getmac /v /fo table

if ($fail -eq 0) { Write-Host "`nHER SEY HAZIR. Iyi sunumlar!" -ForegroundColor Green }
else { Write-Host "`n$fail sorun var. SUNUM_SENARYOSU.md icindeki B Planina bak." -ForegroundColor Yellow }
