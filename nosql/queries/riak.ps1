# =============================================================================
# RefactorLab - Riak KV 2.2.3 Demo Sorgulari (3 Dugumlu Dynamo Ring, n_val=3)
# Calistirma (PowerShell):
#   powershell -ExecutionPolicy Bypass -File nosql/queries/riak.ps1
# =============================================================================

$ErrorActionPreference = "Continue"
$BaseUrl = "http://localhost:8098"
$DemoKey = "demo_analysis_cache_99999"

Write-Host "`n=== (A) DAGITIK MOD KANITI (3 DUGUMLU DYNAMO RING) ===" -ForegroundColor Cyan

# Kume uyelerinin durumunu (valid) ve halka dagilim yuzdelerini gosterir
Write-Host "`n-- riak-admin member-status --" -ForegroundColor Yellow
docker exec riak1 riak-admin member-status

# Halka (ring) hazirlik durumunu ve vnode sahiplik bilgisini gosterir
Write-Host "`n-- riak-admin ring-status --" -ForegroundColor Yellow
docker exec riak1 riak-admin ring-status

# HTTP /stats uzerinden dugum adini ve ring_members listesini okur
Write-Host "`n-- HTTP /stats (ring_members) --" -ForegroundColor Yellow
$stats = (curl.exe -s "$BaseUrl/stats") | ConvertFrom-Json
[PSCustomObject]@{
    nodename            = $stats.nodename
    ring_members        = ($stats.ring_members -join ", ")
    ring_num_partitions = $stats.ring_num_partitions
} | Format-List

Write-Host "`n=== (B) CRUD ISLEMLERI (bucket: analysis_cache) ===" -ForegroundColor Cyan

# CREATE (PUT): analysis_cache bucketina yeni bir onbellek kaydi yazar (w=2, dw=2)
Write-Host "`n-- CREATE (PUT) --" -ForegroundColor Yellow
$createBody = @'
{
  "cache_key_sha256": "demo_analysis_cache_99999",
  "analysis_id": 99999,
  "snippet_id": 1,
  "project_name": "LegacyBillingEngine",
  "class_name": "InvoiceCalculator",
  "language": "JAVA",
  "engine_name": "GEMINI",
  "detected_smells": ["Long Method", "Magic Number"],
  "suggested_techniques": ["Extract Method", "Replace Magic Number with Symbolic Constant"],
  "complexity_before": "HIGH",
  "complexity_after": "LOW",
  "review_status": "PENDING",
  "reviewed_by": null,
  "cached_at": "2026-12-13T12:00:00Z"
}
'@
$createBody | curl.exe -s -w "`nHTTP %{http_code}`n" -X PUT "$BaseUrl/buckets/analysis_cache/keys/${DemoKey}?w=2&dw=2" -H "Content-Type: application/json" --data-binary "@-"

# READ (GET): Eklenen demo kaydini okur
Write-Host "`n-- READ (GET) --" -ForegroundColor Yellow
curl.exe -s -w "`nHTTP %{http_code}`n" "$BaseUrl/buckets/analysis_cache/keys/$DemoKey"

# UPDATE (PUT): Ayni anahtari APPROVED durumu ile gunceller
Write-Host "`n-- UPDATE (PUT) --" -ForegroundColor Yellow
$updateBody = @'
{
  "cache_key_sha256": "demo_analysis_cache_99999",
  "analysis_id": 99999,
  "snippet_id": 1,
  "project_name": "LegacyBillingEngine",
  "class_name": "InvoiceCalculator",
  "language": "JAVA",
  "engine_name": "GEMINI",
  "detected_smells": ["Long Method", "Magic Number"],
  "suggested_techniques": ["Extract Method", "Replace Magic Number with Symbolic Constant"],
  "complexity_before": "HIGH",
  "complexity_after": "LOW",
  "review_status": "APPROVED",
  "reviewed_by": "rev_mehmet",
  "cached_at": "2026-12-13T12:05:00Z"
}
'@
$updateBody | curl.exe -s -w "`nHTTP %{http_code}`n" -X PUT "$BaseUrl/buckets/analysis_cache/keys/${DemoKey}?w=2&dw=2" -H "Content-Type: application/json" --data-binary "@-"

# Guncellenen kaydi tekrar okuyarak dogrular
curl.exe -s -w "`nHTTP %{http_code}`n" "$BaseUrl/buckets/analysis_cache/keys/$DemoKey"

# DELETE: Demo kaydini siler ve 404 dondugunu dogrular
Write-Host "`n-- DELETE --" -ForegroundColor Yellow
curl.exe -s -w "`nHTTP %{http_code}`n" -X DELETE "$BaseUrl/buckets/analysis_cache/keys/$DemoKey"
curl.exe -s -o NUL -w "Silme sonrasi GET HTTP %{http_code} (404 beklenir)`n" "$BaseUrl/buckets/analysis_cache/keys/$DemoKey"

Write-Host "`n=== (C) KARMASIK ISLEMLER VE HATA TOLERANSI ===" -ForegroundColor Cyan

# 1) analysis_cache bucketindaki anahtarlari listeler (yalnizca demo/bakim amacli)
Write-Host "`n-- C1: analysis_cache anahtar listesi --" -ForegroundColor Yellow
$keysJson = (curl.exe -s "$BaseUrl/buckets/analysis_cache/keys?keys=true") | ConvertFrom-Json
Write-Host "Toplam anahtar sayisi: $($keysJson.keys.Count)"
$keysJson.keys | Select-Object -First 5 | ForEach-Object { Write-Host "  - $_" }
$SampleKey = $keysJson.keys[0]

# 2) Bucket ozelliklerinden n_val=3 replikasyon ayarini kontrol eder
Write-Host "`n-- C2: Bucket props (n_val=3 dogrulamasi) --" -ForegroundColor Yellow
$props = (curl.exe -s "$BaseUrl/buckets/analysis_cache/props") | ConvertFrom-Json
[PSCustomObject]@{
    bucket     = $props.props.name
    n_val      = $props.props.n_val
    allow_mult = $props.props.allow_mult
    r          = $props.props.r
    w          = $props.props.w
} | Format-List

# 3) Ayni anahtari r=3 (tum replikalar) ve r=1 (tek replika) tutarlilik seviyesiyle okur
Write-Host "`n-- C3: GET r=3 vs r=1 karsilastirmasi (key=$SampleKey) --" -ForegroundColor Yellow
Write-Host "[r=3]"
curl.exe -s -w "`nHTTP %{http_code} | Sure: %{time_total}s`n" "$BaseUrl/buckets/analysis_cache/keys/${SampleKey}?r=3"
Write-Host "[r=1]"
curl.exe -s -w "`nHTTP %{http_code} | Sure: %{time_total}s`n" "$BaseUrl/buckets/analysis_cache/keys/${SampleKey}?r=1"

# 4) Dugum arizasi demosu: riak3 durdurulur, kalan 2 dugumle okumanin surdugu kanitlanir
Write-Host "`n-- C4: Dugum arizasi demosu (stop riak3 -> GET -> start riak3) --" -ForegroundColor Yellow
docker stop riak3 | Out-Null
Start-Sleep -Seconds 3

# riak3 kapaliyken r=2 (quorum) ve r=1 okumalarinin basarili oldugunu gosterir
Write-Host "[riak3 DURDURULDU] GET ?r=2 sonucu:"
curl.exe -s -w "`nHTTP %{http_code}`n" "$BaseUrl/buckets/analysis_cache/keys/${SampleKey}?r=2"
Write-Host "[riak3 DURDURULDU] GET ?r=1 sonucu:"
curl.exe -s -w "`nHTTP %{http_code}`n" "$BaseUrl/buckets/analysis_cache/keys/${SampleKey}?r=1"

# riak3 dugumunu tekrar baslatarak kumeyi eski haline getirir
Write-Host "`nriak3 yeniden baslatiliyor..." -ForegroundColor Green
docker start riak3 | Out-Null
Start-Sleep -Seconds 5
docker exec riak1 riak-admin member-status
