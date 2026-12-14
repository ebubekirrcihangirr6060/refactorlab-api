# RefactorLab NoSQL Canli Failover (Hata Toleransi) Demosu

Bu dokuman, 3 dugumlu dagitik NoSQL kumelerinde (`MongoDB rs0`, `Cassandra 4.1`, `Riak KV 2.2.3`) bir dugum durduruldugunda sistemin kesintisiz calistigini kanitlamak icin hazirlanmis **Windows PowerShell** komutlarini icerir.

> Not: `Neo4j 5 Community` tek dugumlu calistigi icin failover senaryosuna dahil degildir.

---

## 1. MongoDB 7 Replica Set (`rs0`) — Otomatik PRIMARY Secimi

Baslangicta `mongo1` (`priority: 2`) PRIMARY, `mongo2` ve `mongo3` SECONDARY rolundedir.

```powershell
# 1) Mevcut rolleri kontrol et
docker exec mongo2 mongosh --quiet --eval "rs.status().members.map(m => ({name: m.name, state: m.stateStr, health: m.health}))"

# 2) PRIMARY dugumu (mongo1) durdur
docker stop mongo1

# 3) Yeni PRIMARY secimi icin kisa sure bekle (~10-15 sn)
Start-Sleep -Seconds 15

# 4) mongo2 uzerinden yeni PRIMARY secildigini kanitla (mongo2 veya mongo3 PRIMARY olur)
docker exec mongo2 mongosh --quiet --eval "rs.status().members.map(m => ({name: m.name, state: m.stateStr, health: m.health}))"

# 5) Aktif PRIMARY uzerinde okumanin surdugunu dogrula
docker exec mongo2 mongosh refactorlab --quiet --eval "db.getMongo().setReadPref('secondaryPreferred'); db.analyses.countDocuments()"
```

**Geri Yukleme (Restore):**
```powershell
docker start mongo1
Start-Sleep -Seconds 15
# mongo1 priority=2 oldugu icin kumeye katilip tekrar PRIMARY olur
docker exec mongo1 mongosh --quiet --eval "rs.status().members.map(m => ({name: m.name, state: m.stateStr, health: m.health}))"
```

---

## 2. Apache Cassandra 4.1 (`cass1..3`, `RF=3`) — Tunable Consistency (`QUORUM` vs `ONE` vs `ALL`)

Keyspace `refactorlab`, `datacenter1: 3` replikasyon faktorune sahiptir. 1 dugum dusse bile `QUORUM` (2/3) ve `ONE` (1/3) basarili olur, `ALL` (3/3) hata verir.

```powershell
# 1) Baslangic durumu: 3 dugum de UN (Up/Normal) gorunmeli
docker exec cass1 nodetool status

# 2) cass3 dugumunu durdur
docker stop cass3
Start-Sleep -Seconds 5

# 3) cass3'un DN (Down/Normal) oldugunu dogrula
docker exec cass1 nodetool status

# 4) CONSISTENCY QUORUM okumasi -> BASARILI (2/3 replika ayakta)
docker exec cass1 cqlsh -e "CONSISTENCY QUORUM; SELECT project, id, class_name, review_status FROM refactorlab.analyses_by_project WHERE project='LegacyBillingEngine' LIMIT 3;"

# 5) CONSISTENCY ONE okumasi -> BASARILI (1/3 replika yeterli)
docker exec cass1 cqlsh -e "CONSISTENCY ONE; SELECT project, id, class_name, review_status FROM refactorlab.analyses_by_project WHERE project='LegacyBillingEngine' LIMIT 3;"

# 6) CONSISTENCY ALL okumasi -> HATA (Unavailable: 3 replika gerekli, 2 mevcut)
docker exec cass1 cqlsh -e "CONSISTENCY ALL; SELECT project, id, class_name, review_status FROM refactorlab.analyses_by_project WHERE project='LegacyBillingEngine' LIMIT 3;"
```

**Geri Yukleme (Restore):**
```powershell
docker start cass3
Start-Sleep -Seconds 30
# Tum dugumlerin tekrar UN oldugunu dogrula
docker exec cass1 nodetool status
```

---

## 3. Riak KV 2.2.3 (`riak1..3`, `n_val=3`) — Masterless Dynamo Okuma Devamliligi

Riak KV'de her anahtar 3 dugume replike edilir (`n_val=3`). `riak3` durduruldugunda `riak1` uzerinden `GET` sorgulari basariyla donmeye devam eder.

```powershell
# 1) Baslangic halka durumunu goruntule
docker exec riak1 riak-admin member-status

# 2) analysis_cache bucketindan ornek bir anahtar al
$Key = ((curl.exe -s "http://localhost:8098/buckets/analysis_cache/keys?keys=true") | ConvertFrom-Json).keys[0]
Write-Host "Test anahtari: $Key"

# 3) riak3 dugumunu durdur
docker stop riak3
Start-Sleep -Seconds 3

# 4) riak3 kapaliyken GET (r=2 quorum ve r=1) hala HTTP 200 doner
curl.exe -s -w "`nHTTP %{http_code}`n" "http://localhost:8098/buckets/analysis_cache/keys/${Key}?r=2"
curl.exe -s -w "`nHTTP %{http_code}`n" "http://localhost:8098/buckets/analysis_cache/keys/${Key}?r=1"
```

**Geri Yukleme (Restore):**
```powershell
docker start riak3
Start-Sleep -Seconds 5
docker exec riak1 riak-admin member-status
```

---

## Tum Dugumleri Hizli Geri Yukleme ve Dogrulama

Demo sonunda tum konteynerlerin saglikli (`healthy`) oldugunu tek seferde dogrulamak icin:

```powershell
docker start mongo1 cass3 riak3
Start-Sleep -Seconds 20
docker compose -f nosql/docker-compose.yml ps
```
