# RefactorLab Polyglot NoSQL Mimarisi

Bu klasor, RefactorLab kod analizi ve refactoring platformunun verilerini 4 farkli NoSQL veritabani modelinde (Document, Wide-Column, Key-Value, Graph) calistiran Docker Compose ortamini, veri yukleyiciyi, demo sorgularini ve failover testlerini icerir.

## 1. Mimari Ozeti

| Veritabani | Veri Modeli | Dugum Yapisi | Portlar | RefactorLab Icin Neden Uygun? |
| --- | --- | --- | --- | --- |
| **MongoDB 7** | Belge (Document) | 3 uyeli Replica Set (`mongo1..3`, `rs0`, `w=majority`) | `27017` | Ic ice gecmis `smells` dizisi ve `snippet` alt belgesiyle zengin analiz raporlarini tek belgede saklar; `$unwind`, `$lookup`, `$facet` ile yonetici paneli analitigi sunar. |
| **Apache Cassandra 4.1** | Genis Sutun (Wide-Column) | 3 dugumlu dagitik halka (`cass1..3`, `RF=3`, `QUORUM`) | `9042` | Sorgu odakli (`analyses_by_project`, `analyses_by_reviewer_status`, `smell_counts_by_day`) tablolarla yuksek yazma hizi, zaman serisi siralama ve ayarlanabilir tutarlilik saglar. |
| **Riak KV 2.2.3** | Anahtar-Deger (Key-Value) | 3 dugumlu masterless Dynamo ring (`riak1..3`, `n_val=3`) | `8098` (HTTP), `8087` (PB) | SHA-256 tabanli `analysis_cache`, `user_sessions` ve `rules` erisimlerinde dusuk gecikmeli anahtar okuma ve yuksek erisilebilirlik (AP) sunar. |
| **Neo4j 5 Community** | Graf (Property Graph) | Tek dugum (`neo4j`, auth: `neo4j/refactorlab123`) | `7474` (HTTP), `7687` (Bolt) | `User`, `Project`, `Class`, `Snippet`, `Analysis`, `Smell`, `Rule`, `Technique` arasindaki cok adimli iliskileri, en kisa yol (`shortestPath`) ve birlikte gorulme analizlerini dogal olarak sorgular. |

---

## 2. Kurulum ve Baslatma Adimlari

Proje kok dizininden (`RefactorLab`) asagidaki adimlari sirayla calistirin:

### Adim 1: Konteynerleri Baslatma
```powershell
docker compose -f nosql/docker-compose.yml up -d
```
Tum servislerin `healthy` olmasini ve `mongo-init` servisinin `Exited (0)` ile tamamlanmasini bekleyin (ozellikle Cassandra ilk acilista ~60-90 sn surebilir):
```powershell
docker compose -f nosql/docker-compose.yml ps
```

### Adim 2: Python Bagimliliklarini Yukleme
```powershell
pip install -r nosql/requirements.txt
```

### Adim 3: Sentetik Veri Setini Uretme
```powershell
python nosql/data/generate_data.py
```
Bu komut `nosql/data/` altinda `users.json` (8), `rules.json` (15), `snippets.json` (300) ve `analyses.json` (1200) dosyalarini uretir.

### Adim 4: Verileri 4 Veritabanina Yukleme
```powershell
python nosql/load/load_all.py
```
Tek bir veritabanini yeniden yuklemek icin `--only` parametresi kullanilabilir (`mongo`, `cassandra`, `riak`, `neo4j`):
```powershell
python nosql/load/load_all.py --only mongo
```

---

## 3. Sorgu Dosyalarini Calistirma

> Not: Windows PowerShell `<` ile stdin yonlendirmesini desteklemez; PowerShell'de `Get-Content ... | docker exec -i ...`, Git Bash / Linux'ta `docker exec -i ... < ...` kullanin.

### Apache Cassandra (`nosql/queries/cassandra.cql`)
```powershell
# PowerShell
Get-Content nosql/queries/cassandra.cql | docker exec -i cass1 cqlsh
# Bash / CMD
docker exec -i cass1 cqlsh < nosql/queries/cassandra.cql
```
Ek dagitik kanit komutlari:
```powershell
docker exec cass1 nodetool status
docker exec cass1 nodetool ring refactorlab
```

### MongoDB (`nosql/queries/mongodb.js`)
```powershell
# PowerShell
Get-Content nosql/queries/mongodb.js | docker exec -i mongo1 mongosh refactorlab
# Bash / CMD
docker exec -i mongo1 mongosh refactorlab < nosql/queries/mongodb.js
```

### Neo4j (`nosql/queries/neo4j.cypher`)
```powershell
# PowerShell
Get-Content nosql/queries/neo4j.cypher | docker exec -i neo4j cypher-shell -u neo4j -p refactorlab123
# Bash / CMD
docker exec -i neo4j cypher-shell -u neo4j -p refactorlab123 < nosql/queries/neo4j.cypher
```
Neo4j Browser arayuzu: `http://localhost:7474` (`neo4j` / `refactorlab123`).

### Riak KV (`nosql/queries/riak.ps1`)
```powershell
powershell -ExecutionPolicy Bypass -File nosql/queries/riak.ps1
```

### Canli Failover Testleri
MongoDB, Cassandra ve Riak KV icin dugum durdurma ve kurtarma adimlari [nosql/demo/failover_demo.md](demo/failover_demo.md) dosyasindadir.

---

## 4. RAM ve Kaynak Notlari

Tum yigin (10 aktif konteyner) ayni anda calistiginda yaklasik **6.5 - 8 GB RAM** tuketir:
- **Cassandra x3** (`MAX_HEAP_SIZE=512M` x 3 + off-heap): ~2.2 - 2.5 GB
- **MongoDB x3** (`wiredTigerCacheSizeGB=0.5` x 3): ~1.8 GB
- **Riak KV x3**: ~1.5 - 2.0 GB
- **Neo4j x1** (512M heap + 256M pagecache): ~1.0 GB

**Oneri:** Docker Desktop / WSL2 icin en az **8-10 GB RAM** ayirin (`.wslconfig`). 8 GB RAM'li makinelerde veritabanlarini gruplar halinde baslatabilirsiniz:
```powershell
docker compose -f nosql/docker-compose.yml up -d mongo1 mongo2 mongo3 mongo-init
docker compose -f nosql/docker-compose.yml up -d cass1 cass2 cass3
docker compose -f nosql/docker-compose.yml up -d riak1 riak2 riak3
docker compose -f nosql/docker-compose.yml up -d neo4j
```

---

## 5. Sorun Giderme (Troubleshooting)

- **Cassandra `cass2`/`cass3` gec basliyor veya `cqlsh` baglanti reddediyor:** `cass1` saglikli olduktan sonra dugumlerin gossip ile halkaya katilmasi 1-2 dakika surebilir. `docker exec cass1 nodetool status` ile 3 dugumun de `UN` olmasini bekleyin.
- **MongoDB `NotPrimaryError` veya replica set baslatilmadi:** `docker logs mongo-init` ciktisini kontrol edin. Gerekirse `docker compose -f nosql/docker-compose.yml up mongo-init` ile yeniden calistirin. Host uzerinden `load_all.py` `directConnection=true` ile `mongo1:27017` uzerinden baglanir.
- **PowerShell `curl` hatasi:** PowerShell'de `curl` komutu `Invoke-WebRequest` takma adidir; `riak.ps1` bu nedenle acikca `curl.exe` kullanir.
- **Riak `ring_members` 3 dugum gostermiyor:** `riak2` ve `riak3` `COORDINATOR_NODE=riak1` ile otomatik katilir; ilk acilista 15-30 sn bekleyip `docker exec riak1 riak-admin member-status` ile dogrulayin.
- **Python 3.12+ `cassandra-driver` `asyncore` hatasi:** `nosql/requirements.txt` icindeki `pyasyncore` paketinin yuklu oldugundan emin olun.
- **Temiz sifirlama (tum verileri siler):** `docker compose -f nosql/docker-compose.yml down -v`
