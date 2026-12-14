# RefactorLab Polyglot NoSQL — Canlı Sunum Senaryosu (8–9 Dakika)

Bu belge, **RefactorLab** kod analizi ve refactoring platformunun 4 farklı NoSQL veritabanı (**Apache Cassandra 4.1**, **MongoDB 7**, **Riak KV 2.2.3**, **Neo4j 5 Community**) üzerinde **Docker Compose çok düğümlü (10 konteyner)** modda canlı demosu için hazırlanmış dakikası dakikasına sunum kılavuzudur.

- **Hedef Süre:** 8 dakika 30 saniye – 9 dakika 00 saniye
- **Ortam:** Windows PowerShell + Docker Desktop + Tarayıcı (`http://localhost:7474`)
- **Teslimat Notu:** Bu canlı sunuma ek olarak mimari diyagramları, tüm sorgu çıktılarını ve ekran görüntülerini içeren **PDF raporu** da teslim edilmelidir.

---

## 1. Sunum Öncesi Hazırlık Kontrol Listesi

### A) Bir Gece Önce Yapılacaklar
- [ ] **RAM / WSL2 Kontrolü:** Docker Desktop için en az **8–10 GB RAM** ayrıldığını doğrulayın (`%UserProfile%\.wslconfig`). 10 aktif konteyner birlikte ~6.5–8 GB RAM kullanır.
- [ ] **Yığını Sıfırdan Test Etme:**
  ```powershell
  docker compose -f nosql/docker-compose.yml up -d
  docker compose -f nosql/docker-compose.yml ps
  ```
  Tüm 10 konteynerin (`cass1..3`, `mongo1..3`, `riak1..3`, `neo4j`) `healthy`, tek seferlik `mongo-init` servisinin `Exited (0)` olduğunu doğrulayın (Cassandra ilk açılışta 60–90 sn sürebilir).
- [ ] **Sentetik Veri Üretimi ve Yükleme:**
  ```powershell
  pip install -r nosql/requirements.txt
  python nosql/data/generate_data.py
  python nosql/load/load_all.py
  ```
  `users.json` (8), `rules.json` (15), `snippets.json` (300) ve `analyses.json` (1200) kayıtlarının 4 veritabanına hatasız yüklendiğini doğrulayın.
- [ ] **Kuru Prova (Dry Run):** Aşağıdaki zaman çizelgesindeki tüm komutları kronometre tutarak baştan sona 1 kez deneyin (hedef: 8:30 dk).
- [ ] **Failover Sonrası Temizlik:** Kuru provada `mongo1` durdurulduysa geri başlatın (`docker start mongo1`) ve `mongo1`'in yeniden `PRIMARY` olduğunu kontrol edin.
- [ ] **Yedek Ekran Görüntüleri & PDF Raporu:** Her veritabanının dağıtık kanıt + sorgu çıktılarının ekran görüntülerini PDF raporuna ekleyin; sunum günü acil durum için PDF'yi hazır açık tutun.
- [ ] **Sunum Konforu:** Windows uyku modunu kapatın, bildirimleri (Rahatsız Etmeyin) açın, PowerShell yazı tipini **16–18 pt** büyütün ki hoca/sınıf rahat okusun.

### B) Sunumdan 15 Dakika Önce Yapılacaklar
- [ ] **Konteynerleri Başlat ve Sağlığını Doğrula:**
  ```powershell
  cd <repo klasörü>
  docker compose -f nosql/docker-compose.yml up -d
  docker compose -f nosql/docker-compose.yml ps
  ```
- [ ] **Hızlı Veri Kontrolü (boşsa yeniden yükle):**
  ```powershell
  docker exec mongo1 mongosh refactorlab --quiet --eval "db.analyses.countDocuments()"
  ```
  Sonuç `1200` değilse `python nosql/load/load_all.py` çalıştırın.
- [ ] **Demo Artık Kaydı Temizliği (`id=99999` kalmışsa):** Önceki provadan kalan `99999` kayıtları varsa temizleyin (normal akış sonunda hepsi silinir).
- [ ] **Windows Terminal'de 4 İsimli Sekme Açın** (hepsi `<repo klasörü>` dizininde):
  1. **`1-Genel-Mongo`** — MAC adresi, `docker ps`, MongoDB sorguları ve MongoDB Failover
  2. **`2-Cassandra`** — `nodetool status`, `cqlsh` dağıtık kanıt, CRUD ve karmaşık sorgu
  3. **`3-RiakKV`** — `riak-admin`, `curl.exe` CRUD, `n_val=3` ve `r=3` vs `r=1`
  4. **`4-Neo4j`** — `cypher-shell` sürüm kanıtı, CRUD (yedek terminal olarak da kullanılır)
- [ ] **Tarayıcı Sekmelerini Hazırlayın:**
  - **Sekme 1 — Neo4j Browser:** `http://localhost:7474` adresini açın, kullanıcı `neo4j` / şifre `refactorlab123` ile giriş yapın. En etkileyici `shortestPath` Cypher sorgusunu sorgu kutusuna önceden yapıştırıp bekletin (çalıştırmak için tek tık/Ctrl+Enter yeterli).
  - **Sekme 2 — PDF Raporu:** Hazırladığınız PDF raporu açık ama arka planda dursun (kapanışta hızlıca göstermek veya B Planı için).

---

## 2. Dakika Dakika Özet Zaman Çizelgesi (0:00 – 9:00)

| Zaman | Süre | Blok | Sekme / Pencere | Temel Hedef |
| :--- | :---: | :--- | :--- | :--- |
| **0:00 – 0:30** | 30 sn | Açılış & MAC Adresi Kanıtı | `1-Genel-Mongo` | Cihazın bana ait olduğunu `getmac` / `ipconfig` ile kanıtla |
| **0:30 – 1:00** | 30 sn | RefactorLab Hikâyesi (4 Model) | Sözlü / Mimari | Aynı domain verisini neden 4 farklı NoSQL modeline böldük? |
| **1:00 – 1:30** | 30 sn | 10 Konteyner Docker Modu Kanıtı | `1-Genel-Mongo` | `docker ps` ile çok düğümlü Docker ortamını göster |
| **1:30 – 2:45** | 75 sn | Apache Cassandra 4.1 (3 Düğüm) | `2-Cassandra` | `UN` 3 düğüm + `QUORUM` CRUD + agregasyon/zaman serisi |
| **2:45 – 4:00** | 75 sn | MongoDB 7 (`rs0` Replica Set) | `1-Genel-Mongo` | `PRIMARY/SECONDARY` + `w:majority` CRUD + `$facet` panel |
| **4:00 – 5:15** | 75 sn | Riak KV 2.2.3 (3 Düğüm Ring) | `3-RiakKV` | `member-status` + `curl.exe` CRUD + `n_val=3` / `r=3 vs r=1` |
| **5:15 – 6:30** | 75 sn | Neo4j 5 Community (Graf) | `4-Neo4j` + Tarayıcı | Community tek düğüm kanıtı + CRUD + görsel `shortestPath` |
| **6:30 – 7:30** | 60 sn | Canlı Failover (`stop mongo1`) | `1-Genel-Mongo` | `mongo1` kapat → yeni `PRIMARY` seçimi + kesintisiz okuma |
| **7:30 – 8:30** | 60 sn | Yapay Zekânın En Çok Yardımcı Olduğu An | Sözlü / Compose | Sorun, gönderilen prompt, cevap ve öğrenme süresine katkı |
| **8:30 – 9:00** | 30 sn | Kapanış & PDF Raporu | PDF / Sözlü | Özet, PDF teslimi vurgusu ve sorulara geçiş |

---

## 3. Detaylı Canlı Sunum Senaryosu (Kopyala–Yapıştır Hazır)

> **Okuma İpucu:** Her blokta önce ne söyleyeceğinizi doğal bir dille okuyun, hemen ardından PowerShell komutunu kopyalayıp ilgili sekmeye yapıştırın. Komut çalışırken "Ekranda Görünmesi Gereken" maddesini parmağınızla/imleçle işaret edin.

---

### Blok 1 — Açılış ve Cihaz MAC Adresi Kanıtı (`0:00 – 0:30`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `1-Genel-Mongo` |
| **Ne Söyleyeceğim** | "Merhaba hocam, bugün RefactorLab projem için kurduğum çoklu NoSQL mimarisini canlı olarak sunacağım. Ödev yönergesi gereği ilk olarak sunumu kendi bilgisayarımdan yaptığımı göstermek için ağ bağdaştırıcılarımın MAC adresini ekrana yazdırıyorum." |
| **Ekranda Görünmesi Gereken** | Makinenin fiziksel ağ adaptörlerinin `XX-XX-XX-XX-XX-XX` biçimindeki MAC adresleri tablosu. |

**Çalıştırılacak Komut (PowerShell):**
```powershell
getmac /v /fo table
```
*(Alternatif olarak hoca `ipconfig /all` isterse:)*
```powershell
ipconfig /all | Select-String -Pattern "adapter|Bağdaştırıcı|Physical Address|Fiziksel Adres"
```

---

### Blok 2 — 30 Saniyelik Proje Hikâyesi: RefactorLab & 4 NoSQL Modeli (`0:30 – 1:00`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | Sözlü anlatım (ekran `1-Genel-Mongo` üzerinde kalabilir) |
| **Ne Söyleyeceğim** | "Veri setim, geliştirdiğim **RefactorLab** kod analizi ve refactoring sunucu projesinden geliyor: 8 geliştirici/incelemeci, 15 refactoring kuralı, 300 kod parçacığı ve 1200 analiz kaydımız var. Tek bir veritabanına sıkıştırmak yerine *Polyglot Persistence* uyguladım: **Cassandra**'yı yüksek hızlı yazma ve zaman serisi analiz geçmişi için, **MongoDB**'yi iç içe geçmiş kod kokuları (`smells`) içeren zengin raporlar ve yönetici analitiği için, **Riak KV**'yi SHA-256 önbellek ve düşük gecikmeli anahtar-değer erişimi için, **Neo4j**'yi ise sınıflar, kod kokuları ve kurallar arasındaki çok adımlı ilişkileri graf olarak gezmek için kullandım." |
| **Ekranda Görünmesi Gereken** | (Komut yok — kısa ve net sözlü özet, 30 saniyeyi geçmeyin.) |

---

### Blok 3 — Docker Konteyner Modu Kanıtı: 10 Aktif Konteyner (`1:00 – 1:30`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `1-Genel-Mongo` |
| **Ne Söyleyeceğim** | "Kurulumu standalone yerine **Docker konteynerleri üzerinde çok düğümlü kümeler** halinde yaptım. `docker ps` çıktısında gördüğünüz gibi toplam **10 aktif konteyner** ayakta ve `healthy` durumda: 3 düğümlü Cassandra (`cass1..3`), 3 üyeli MongoDB Replica Set (`mongo1..3`), 3 düğümlü Riak KV (`riak1..3`) ve Community sürümü nedeniyle tek düğümlü Neo4j (`neo4j`). Ayrıca replica seti otomatik kuran `mongo-init` servisimiz görevini tamamlayıp çıkış yaptı." |
| **Ekranda Görünmesi Gereken** | 10 konteynerin tamamı `Up ... (healthy)` statüsünde, hepsi aynı `nosqlnet` köprü ağında. |

**Çalıştırılacak Komut (PowerShell):**
```powershell
docker ps --format "table {{.Names}}\t{{.Image}}\t{{.Status}}\t{{.Ports}}"
```

---

### Blok 4 — Apache Cassandra 4.1: Wide-Column, 3 Düğümlü Küme (`1:30 – 2:45`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `2-Cassandra` |
| **Ne Söyleyeceğim (Dağıtık Kanıt — 25 sn)** | "İlk veritabanımız Apache Cassandra 4.1. `nodetool status` ile 3 düğümün de `UN` yani *Up/Normal* olduğunu ve token halkasını paylaştığını görüyoruz. `system.peers` 2 eş düğümü, `DESCRIBE KEYSPACE refactorlab` ise `datacenter1` için replikasyon faktörünün **RF=3** olduğunu kanıtlıyor." |
| **Ne Söyleyeceğim (CRUD — 25 sn)** | "Şimdi `CONSISTENCY QUORUM` — yani 3 replikadan en az 2'sinin onayı — ile canlı CRUD yapıyorum: `LegacyBillingEngine` projesine `id=99999` demo analizini ekliyorum, partition+clustering anahtarıyla okuyorum, incelemeci onayıyla `APPROVED` yapıyorum ve sonunda siliyorum." |
| **Ne Söyleyeceğim (Karmaşık Sorgu — 25 sn)** | "Karmaşık alan sorgusu olarak iki güçlü yönü gösteriyorum: Birincisi `CoreBankingLedger` projesinin tek partition içinde ortalama karmaşıklık düşüşü agregasyonu, ikincisi ise `smell_counts_by_day` counter tablosundan `SQL Injection via String Concatenation` güvenlik kokusunun günlük zaman serisi trendi." |
| **Ekranda Görünmesi Gereken** | 1) `nodetool status` çıktısında 3 satır `UN`. 2) `system.peers` 2 satır ve `RF=3`. 3) `99999` kaydının önce `PENDING`, sonra `APPROVED` okunup silinmesi. 4) `CoreBankingLedger` ortalama skor düşüşü ve günlük SQL Injection sayıları. |

**1) Dağıtık Mod Kanıtı (PowerShell):**
```powershell
docker exec cass1 nodetool status
docker exec cass1 cqlsh -e "SELECT cluster_name, data_center, rack FROM system.local; SELECT peer, data_center, rack FROM system.peers; DESCRIBE KEYSPACE refactorlab;"
```

**2) Canlı CRUD (`CONSISTENCY QUORUM`, `id=99999`):**
```powershell
@'
USE refactorlab;
CONSISTENCY QUORUM;

INSERT INTO analyses_by_project (
    project, created_at, id, snippet_id, class_name, language,
    owner_username, engine_name, detected_smells, suggested_techniques,
    complexity_before, complexity_after, complexity_score_before,
    complexity_score_after, review_status, reviewed_by
) VALUES (
    'LegacyBillingEngine', '2026-12-13 12:00:00+0000', 99999, 1,
    'InvoiceCalculator', 'JAVA', 'dev_ali', 'GEMINI',
    ['Long Method', 'Magic Number'],
    ['Extract Method', 'Replace Magic Number with Symbolic Constant'],
    'HIGH', 'LOW', 72, 20, 'PENDING', null
);

SELECT project, id, class_name, review_status, reviewed_by FROM analyses_by_project
WHERE project = 'LegacyBillingEngine' AND created_at = '2026-12-13 12:00:00+0000' AND id = 99999;

UPDATE analyses_by_project SET review_status = 'APPROVED', reviewed_by = 'rev_mehmet'
WHERE project = 'LegacyBillingEngine' AND created_at = '2026-12-13 12:00:00+0000' AND id = 99999;

SELECT project, id, review_status, reviewed_by FROM analyses_by_project
WHERE project = 'LegacyBillingEngine' AND created_at = '2026-12-13 12:00:00+0000' AND id = 99999;

DELETE FROM analyses_by_project
WHERE project = 'LegacyBillingEngine' AND created_at = '2026-12-13 12:00:00+0000' AND id = 99999;
'@ | docker exec -i cass1 cqlsh
```

**3) En Etkileyici Karmaşık Sorgu (Agregasyon + Zaman Serisi):**
```powershell
@'
USE refactorlab;
SELECT COUNT(*) AS total_analyses,
       AVG(complexity_score_before) AS avg_score_before,
       AVG(complexity_score_after) AS avg_score_after,
       MIN(complexity_score_after) AS best_score_after,
       MAX(complexity_score_before) AS worst_score_before
FROM analyses_by_project
WHERE project = 'CoreBankingLedger';

SELECT smell, day, occurrences
FROM smell_counts_by_day
WHERE smell = 'SQL Injection via String Concatenation'
LIMIT 7;
'@ | docker exec -i cass1 cqlsh
```

---

### Blok 5 — MongoDB 7: Document Model, 3 Üyeli Replica Set (`2:45 – 4:00`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `1-Genel-Mongo` |
| **Ne Söyleyeceğim (Dağıtık Kanıt — 20 sn)** | "İkinci veritabanımız MongoDB 7. `rs.status()` çıktısında `rs0` replica setinde `mongo1`'in `PRIMARY`, `mongo2` ve `mongo3`'ün `SECONDARY` ve hepsinin sağlıklı (`health: 1`) olduğunu görüyoruz." |
| **Ne Söyleyeceğim (CRUD — 25 sn)** | "Belgelerimizde `smells` dizisi ve `snippet` alt belgesi gömülü tutulduğu için tek yazmada tüm analiz raporunu saklayabiliyoruz. `writeConcern: majority` ile `id: 99999` belgesini ekleyip okuyor, `APPROVED` olarak güncelliyor ve temizliyorum." |
| **Ne Söyleyeceğim (Karmaşık Sorgu — 30 sn)** | "MongoDB'deki en etkileyici sorgum `$facet` aggregation pipeline'ı: Tek bir veritabanı gidiş-gelişinde tüm RefactorLab Yönetici Paneli'ni üretiyor — onay durum dağılımı, en riskli 5 proje ve `RULE` ile `GEMINI` analiz motorlarının onay oranı ve ortalama kod kokusu karşılaştırması aynı çıktıda geliyor." |
| **Ekranda Görünmesi Gereken** | 1) 1 `PRIMARY` (`mongo1:27017`) + 2 `SECONDARY` (`mongo2`, `mongo3`). 2) `acknowledged: true` ile CRUD akışı. 3) `statusSummary`, `topRiskyProjects` ve `engineComparison` bloklarını içeren tek JSON panel çıktısı. |

**1) Dağıtık Mod Kanıtı (PowerShell):**
```powershell
docker exec mongo1 mongosh refactorlab --quiet --eval 'printjson(rs.status().members.map(m => ({name: m.name, state: m.stateStr, health: m.health})))'
```

**2) Canlı CRUD (`writeConcern: majority`, `id: 99999`):**
```powershell
@'
print("-- CREATE --");
printjson(db.analyses.insertOne({
  id: 99999, project_name: "LegacyBillingEngine", class_name: "InvoiceCalculator",
  engine_name: "GEMINI",
  detected_smells: ["Long Method", "SQL Injection via String Concatenation"],
  smells: [
    { rule_id: 1, smell_name: "Long Method", category: "JAVA_MAINTAINABILITY", severity: "HIGH" },
    { rule_id: 5, smell_name: "SQL Injection via String Concatenation", category: "SQL_SECURITY", severity: "CRITICAL" }
  ],
  snippet: { snippet_id: 1, language: "JAVA", owner_username: "dev_ali", complexity_level: "CRITICAL" },
  complexity_before: "CRITICAL", complexity_after: "MEDIUM",
  complexity_score_before: 88, complexity_score_after: 34,
  created_at: new Date(), review_status: "PENDING", reviewed_by: null
}, { writeConcern: { w: "majority", wtimeout: 5000 } }));

print("-- READ --");
printjson(db.analyses.findOne({ id: 99999 }, { _id: 0, id: 1, project_name: 1, review_status: 1, "snippet.owner_username": 1 }));

print("-- UPDATE --");
printjson(db.analyses.updateOne(
  { id: 99999 },
  { $set: { review_status: "APPROVED", reviewed_by: "rev_mehmet", review_comment: "PreparedStatement onaylandi." } },
  { writeConcern: { w: "majority", wtimeout: 5000 } }
));

print("-- DELETE --");
printjson(db.analyses.deleteOne({ id: 99999 }, { writeConcern: { w: "majority", wtimeout: 5000 } }));
'@ | docker exec -i mongo1 mongosh refactorlab --quiet
```

**3) En Etkileyici Karmaşık Sorgu (Tek Sorguda `$facet` Yönetici Paneli):**
```powershell
@'
printjson(db.analyses.aggregate([
  {
    $facet: {
      statusSummary: [
        { $group: { _id: "$review_status", count: { $sum: 1 } } },
        { $sort: { count: -1 } }
      ],
      topRiskyProjects: [
        {
          $group: {
            _id: "$project_name",
            totalAnalyses: { $sum: 1 },
            criticalBeforeCount: { $sum: { $cond: [{ $eq: ["$complexity_before", "CRITICAL"] }, 1, 0] } },
            avgBefore: { $avg: "$complexity_score_before" }
          }
        },
        { $sort: { criticalBeforeCount: -1, avgBefore: -1 } },
        { $limit: 5 },
        { $project: { _id: 0, project: "$_id", totalAnalyses: 1, criticalBeforeCount: 1, avgBefore: { $round: ["$avgBefore", 1] } } }
      ],
      engineComparison: [
        {
          $group: {
            _id: "$engine_name",
            total: { $sum: 1 },
            approved: { $sum: { $cond: [{ $eq: ["$review_status", "APPROVED"] }, 1, 0] } },
            avgSmellCount: { $avg: { $size: "$smells" } }
          }
        },
        {
          $project: {
            _id: 0, engine: "$_id", total: 1,
            approvalRatePct: { $round: [{ $multiply: [{ $divide: ["$approved", "$total"] }, 100] }, 1] },
            avgSmellCount: { $round: ["$avgSmellCount", 2] }
          }
        }
      ]
    }
  }
]).toArray());
'@ | docker exec -i mongo1 mongosh refactorlab --quiet
```

---

### Blok 6 — Riak KV 2.2.3: Key-Value, 3 Düğümlü Masterless Dynamo Ring (`4:00 – 5:15`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `3-RiakKV` |
| **Ne Söyleyeceğim (Dağıtık Kanıt — 20 sn)** | "Üçüncü veritabanımız Riak KV 2.2.3 — tamamen *masterless* Dynamo halkası. `riak-admin member-status` çıktısında 3 düğümün de `valid` olduğunu ve 64 vnode'un halkaya yaklaşık %33-%33-%33 dağıldığını görüyoruz; HTTP `/stats` da 3 `ring_members` döndürüyor." |
| **Ne Söyleyeceğim (CRUD — 25 sn)** | "Riak'ı RefactorLab'da SHA-256 tabanlı `analysis_cache` önbelleği olarak kullanıyorum. PowerShell'de gerçek `curl.exe` ile `w=2&dw=2` kullanarak `demo_analysis_cache_99999` anahtarını PUT ediyorum, GET ile okuyorum, `APPROVED` olarak güncelliyorum ve DELETE sonrası HTTP 404 dönerek silindiğini doğruluyorum." |
| **Ne Söyleyeceğim (Karmaşık İşlem — 30 sn)** | "Riak'ın güçlü yönü ayarlanabilir replikasyon parametreleri. `analysis_cache` bucket özelliklerinde `n_val=3` olduğunu — yani her anahtarın 3 düğüme birden yazıldığını — gösteriyorum; ardından gerçek bir önbellek anahtarını `r=3` (tüm replikalar) ve `r=1` (tek replika) ile okuyup tutarlılık-gecikme dengesini karşılaştırıyorum." |
| **Ekranda Görünmesi Gereken** | 1) `member-status` içinde 3 `valid` düğüm ve `ring_members` listesi. 2) PUT `HTTP 204` → GET `HTTP 200` → DELETE `HTTP 204` → GET `HTTP 404`. 3) `n_val : 3` ve `r=3` vs `r=1` HTTP 200 süre karşılaştırması. |

**1) Dağıtık Mod Kanıtı (PowerShell):**
```powershell
docker exec riak1 riak-admin member-status
$stats = (curl.exe -s "http://localhost:8098/stats") | ConvertFrom-Json
[PSCustomObject]@{ nodename=$stats.nodename; ring_members=($stats.ring_members -join ", "); partitions=$stats.ring_num_partitions } | Format-List
```

**2) Canlı CRUD (`analysis_cache`, `w=2&dw=2`):**
```powershell
$DemoKey = "demo_analysis_cache_99999"
'{"analysis_id":99999,"project_name":"LegacyBillingEngine","class_name":"InvoiceCalculator","review_status":"PENDING"}' | curl.exe -s -w "`nCREATE HTTP %{http_code}`n" -X PUT "http://localhost:8098/buckets/analysis_cache/keys/${DemoKey}?w=2&dw=2" -H "Content-Type: application/json" --data-binary "@-"
curl.exe -s -w "`nREAD HTTP %{http_code}`n" "http://localhost:8098/buckets/analysis_cache/keys/$DemoKey"
'{"analysis_id":99999,"project_name":"LegacyBillingEngine","class_name":"InvoiceCalculator","review_status":"APPROVED","reviewed_by":"rev_mehmet"}' | curl.exe -s -w "`nUPDATE HTTP %{http_code}`n" -X PUT "http://localhost:8098/buckets/analysis_cache/keys/${DemoKey}?w=2&dw=2" -H "Content-Type: application/json" --data-binary "@-"
curl.exe -s -w "`nDELETE HTTP %{http_code}`n" -X DELETE "http://localhost:8098/buckets/analysis_cache/keys/$DemoKey"
curl.exe -s -o NUL -w "Silme sonrasi GET HTTP %{http_code} (404 beklenir)`n" "http://localhost:8098/buckets/analysis_cache/keys/$DemoKey"
```

**3) En Etkileyici Karmaşık İşlem (`n_val=3` + `r=3` vs `r=1`):**
```powershell
$props = (curl.exe -s "http://localhost:8098/buckets/analysis_cache/props") | ConvertFrom-Json
[PSCustomObject]@{ bucket=$props.props.name; n_val=$props.props.n_val; r=$props.props.r; w=$props.props.w } | Format-List
$SampleKey = ((curl.exe -s "http://localhost:8098/buckets/analysis_cache/keys?keys=true") | ConvertFrom-Json).keys[0]
Write-Host "Ornek anahtar: $SampleKey"
curl.exe -s -o NUL -w "[r=3] HTTP %{http_code} | Sure: %{time_total}s`n" "http://localhost:8098/buckets/analysis_cache/keys/${SampleKey}?r=3"
curl.exe -s -o NUL -w "[r=1] HTTP %{http_code} | Sure: %{time_total}s`n" "http://localhost:8098/buckets/analysis_cache/keys/${SampleKey}?r=1"
```

---

### Blok 7 — Neo4j 5 Community: Property Graph Veritabanı (`5:15 – 6:30`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `4-Neo4j` + Tarayıcı (`http://localhost:7474`) |
| **Ne Söyleyeceğim (Sunucu Kanıtı — 15 sn)** | "Dördüncü veritabanımız Neo4j 5 Community. `CALL dbms.components()` ve `SHOW DATABASES` çıktısında sürümün `community` olduğunu görüyoruz; Neo4j'de çok düğümlü *Autonomous Clustering* yalnızca lisanslı Enterprise sürümünde bulunduğu için bilinçli olarak tek düğüm konteyner kurdum." |
| **Ne Söyleyeceğim (CRUD — 25 sn)** | "`cypher-shell` üzerinden `Snippet(1)` ve `Long Method` düğümlerine bağlı `Analysis(99999)` düğümünü oluşturuyor, ilişkisiyle okuyor, `rev_mehmet` kullanıcısından `REVIEWED` kenarı çekip `APPROVED` yapıyor ve `DETACH DELETE` ile temizliyorum." |
| **Ne Söyleyeceğim (Karmaşık Sorgu — 35 sn)** | "Şimdi tarayıcıdaki Neo4j Browser'a geçiyorum. Burada iki farklı projedeki sınıf — `LegacyBillingEngine.InvoiceCalculator` ile `CoreBankingLedger.AccountTransferService` — arasındaki ortak kod kokuları üzerinden **en kısa yolu (`shortestPath`)** görsel olarak buluyoruz. İlişkisel veritabanında 4–5 maliyetli JOIN gerektirecek bu çok adımlı ilişkiyi graf veritabanı milisaniyeler içinde düğüm ve kenarlarla görselleştiriyor." |
| **Ekranda Görünmesi Gereken** | 1) `Neo4j Kernel`, `community`, `online`. 2) `99999` düğümünün oluşturulup `APPROVED` edilmesi ve silinmesi. 3) Neo4j Browser (`localhost:7474`) üzerinde iki sınıfı ortak `Smell` düğümü üzerinden bağlayan görsel graf ağı. |

**1) Sunucu ve Community Edition Kanıtı + Canlı CRUD (`4-Neo4j` sekmesi, PowerShell):**
```powershell
@'
CALL dbms.components() YIELD name, versions, edition RETURN name, versions, edition;
SHOW DATABASES;

MATCH (sn:Snippet {id: 1}), (sm:Smell {name: 'Long Method'})
CREATE (a:Analysis { id: 99999, engine_name: 'GEMINI', review_status: 'PENDING', complexity_before: 'HIGH', complexity_after: 'LOW', created_at: datetime() })
CREATE (sn)-[:ANALYZED_BY]->(a)
CREATE (a)-[:DETECTED]->(sm)
RETURN a.id AS created_id, a.review_status AS status, sm.name AS smell;

MATCH (a:Analysis {id: 99999}), (rev:User {username: 'rev_mehmet'})
SET a.review_status = 'APPROVED'
MERGE (rev)-[r:REVIEWED]->(a)
SET r.status = 'APPROVED', r.comment = 'Extract Method onaylandi.'
RETURN a.id AS id, a.review_status AS status, rev.username AS reviewed_by;

MATCH (a:Analysis {id: 99999}) DETACH DELETE a;
'@ | docker exec -i neo4j cypher-shell -u neo4j -p refactorlab123
```

**2) En Etkileyici Karmaşık Graf Sorgusu — Tarayıcıda (`http://localhost:7474`) Çalıştırın:**
```cypher
MATCH (c1:Class {fqn: 'LegacyBillingEngine.InvoiceCalculator'}),
      (c2:Class {fqn: 'CoreBankingLedger.AccountTransferService'}),
      p = shortestPath((c1)-[:OF_CLASS|ANALYZED_BY|DETECTED*..8]-(c2))
RETURN p;
```
*(İsteğe bağlı olarak tablo çıktısı da görmek isterseniz `neo4j.cypher` içindeki 1. sorgu `RETURN ... length(p), shared_smells` ile aynısını metin olarak döner.)*

---

### Blok 8 — Canlı Failover Vurgusu: `mongo1` Durdurma → Yeni PRIMARY (`6:30 – 7:30`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | `1-Genel-Mongo` |
| **Ne Söyleyeceğim (0–15 sn)** | "Şimdi dağıtık kurulumun gerçekten çalıştığını canlı bir **arıza (failover) testiyle** kanıtlayayım. Az önce `mongo1`'in PRIMARY olduğunu görmüştük. Şimdi `docker stop mongo1` ile PRIMARY düğümü canlı canlı kapatıyorum." |
| **Ne Söyleyeceğim (15 sn bekleme sırasında — boşluk bırakmayın!)** | "MongoDB'nin Raft tabanlı seçim protokolü 10–15 saniye içinde kalan `mongo2` ve `mongo3` arasında yeni bir PRIMARY seçecek. Bu arada benzer failover senaryolarını Cassandra (`cass3` durduğunda `QUORUM` başarılı, `ALL` hata) ve Riak KV (`riak3` durduğunda `r=2` ile HTTP 200) için de hazırlayıp PDF raporumda belgeledim." |
| **Ne Söyleyeceğim (40–60 sn)** | "Bakalım seçim tamamlandı mı: Gördüğünüz gibi `mongo1` `not reachable/healthy` durumunda, ancak `mongo2` (veya `mongo3`) otomatik olarak **PRIMARY** oldu ve `analyses` koleksiyonundan 1200 belgeyi kesintisiz okuyabiliyoruz! Şimdi `docker start mongo1` ile düğümü geri ayağa kaldırıyorum; `priority: 2` olduğu için kısa süre içinde kümeye tekrar katılacak." |
| **Ekranda Görünmesi Gereken** | `mongo1` `health: 0` / `(not reachable/healthy)`, `mongo2` veya `mongo3` **`PRIMARY`**, ardından `db.analyses.countDocuments()` sonucu **`1200`**. |

**Çalıştırılacak Komutlar (PowerShell):**
```powershell
docker stop mongo1
Start-Sleep -Seconds 15
docker exec mongo2 mongosh --quiet --eval 'printjson(rs.status().members.map(m => ({name: m.name, state: m.stateStr, health: m.health})))'
docker exec mongo2 mongosh refactorlab --quiet --eval 'db.getMongo().setReadPref("secondaryPreferred"); db.analyses.countDocuments()'
docker start mongo1
```

---

### Blok 9 — Yapay Zekânın En Çok Yardımcı Olduğu An (`7:30 – 8:30`)

> **Ödev Şartı:** Bu bölümde **sorun**, **YZ'ye gönderilen prompt**, **alınan cevap** ve **öğrenme süresine katkı** açıkça anlatılmalıdır. Aşağıdaki olay bu proje sırasında gerçekten yaşandı.

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | İsteğe bağlı olarak `nosql/docker-compose.yml` dosyası ekranda açık tutulabilir (`cass1` heap ayarları ve `riak2` `COORDINATOR_NODE` satırları gösterilebilir). |
| **1) Karşılaşılan Sorun** | "En çok takıldığım an Riak kümesiydi. `docker compose up` yaptım; riak1 sürekli *unhealthy* kaldı, riak2 ve riak3 hiç başlamadı. İşin garibi, konteynerin içinde `riak ping` yazınca `pong` dönüyordu, yani Riak aslında çalışıyordu." |
| **2) YZ'ye Gönderdiğim Prompt** | "docker compose up ile 3 düğümlü Riak kümesi kuruyorum ama riak1 sürekli unhealthy kalıyor, riak2 ve riak3 hiç başlamıyor. Konteyner içinde `riak ping` pong dönüyor ama healthcheck'teki `curl -sf http://localhost:8098/ping` başarısız. Sorun ne?" |
| **3) YZ'den Gelen Cevap / Çözüm** | "Yapay zekâ önce `curl http://riak1:8098/ping` ile denememi istedi: OK döndü. Yani Riak HTTP arayüzünü localhost'ta değil konteynerin kendi IP'sinde dinliyordu. Sağlık kontrolünü `curl -sf http://$$(hostname):8098/ping` yaptık; `$$` Compose'un değişkeni kendisi yorumlamaması için kaçış. Bir buçuk dakika sonra `riak-admin member-status` → **Valid:3**." (Ekranda `docker-compose.yml` içindeki bu satırı göster.) |
| **4) Öğrenme Süresine Katkısı** | "Hata mesajı yanıltıcıydı: Riak çalışıyor ama Docker 'sağlıksız' diyordu. Tek başıma log okuyarak belki saatler sürecekti; yapay zekâ tek bir doğru test komutuyla 10 dakikada kök nedeni gösterdi. Buradan öğrendiğim: bir servisin hangi adreste dinlediği ile sağlık kontrolünün nereye baktığı aynı olmalı. Ayrıca yükleme betiğinde PyMongo'nun sözlüklere gizlice `_id` eklediği ikinci bir hatayı da aynı yöntemle bulduk." |

---

### Blok 10 — Kapanış ve PDF Raporu Vurgusu (`8:30 – 9:00`)

| Alan | İçerik |
| :--- | :--- |
| **Sekme** | PDF raporu (hızlıca ilk sayfa/mimari diyagram gösterilebilir) |
| **Ne Söyleyeceğim** | "Özetle; RefactorLab verilerini 4 farklı NoSQL paradigmasında, toplam 10 Docker konteyneri üzerinde canlı olarak çalıştırdık, dağıtık modlarını, CRUD ve karmaşık sorgularını ve canlı MongoDB failover senaryosunu doğruladık. Cassandra ve Riak failover testleri, tam veri modeli şemaları ve tüm sorgu çıktıları teslim ettiğim **PDF raporunda** da detaylı şekilde yer alıyor. Dinlediğiniz için teşekkür ederim, sorularınızı alabilirim." |
| **Ekranda Görünmesi Gereken** | PDF raporu veya `docker ps` sağlıklı küme özeti. |

---

## 4. B Planı — Canlı Demoda Bir Şey Ters Giderse

| Senaryo | Belirti | Hızlı Kurtarma Komutu / Hamlesi |
| :--- | :--- | :--- |
| **Genel: RAM / Docker Yavaşlaması** | Komutlar çok geç yanıt veriyor veya konteyner yeniden başlıyor | Kullanılmayan tarayıcı sekmelerini/IDE'leri kapatın. Hangi konteyner düşmüşse `docker ps -a` ile görüp `docker start <ad>` yapın. Gerekirse bitirdiğiniz DB'yi durdurup sıradakine geçin (ör. Cassandra bitince değil, sadece acil durumda!). |
| **Cassandra: `cass2`/`cass3` `UN` değil veya `cqlsh` timeout** | `nodetool status` 1–2 düğüm gösteriyor veya `Connection refused` | `docker start cass1 cass2 cass3` yapıp MongoDB bloğunu öne alın (Cassandra'ya 45–60 sn kazanırsınız). `QUORUM` 2 düğümle çalışır; 1 düğüm `DN` olsa bile CRUD çalışmaya devam eder. Hiç açılmazsa PDF raporundaki `nodetool status` ve `cqlsh` çıktılarını gösterin. |
| **MongoDB: `NotPrimaryError` veya Failover gecikmesi** | `mongo1` `SECONDARY` görünüyor veya `stop mongo1` sonrası 15 sn yetmedi | `mongo-init` çalışmamışsa `docker compose -f nosql/docker-compose.yml up mongo-init`. Failover'da seçim 15 sn'de bitmezse 5 sn daha bekleyip `rs.status()` komutunu tekrar çalıştırın (`Start-Sleep -Seconds 5`). |
| **Riak KV: 3 düğüm görünmüyor veya `curl` hatası** | `member-status` tek düğüm gösteriyor ya da PowerShell `Invoke-WebRequest` hatası veriyor | Her zaman `curl.exe` kullanın (`curl` değil!). Eğer `riak2`/`riak3` katılmadıysa manuel katılım: `docker exec riak2 riak-admin cluster join riak@riak1` (ve `riak3` için), ardından `docker exec riak1 riak-admin cluster plan` ve `docker exec riak1 riak-admin cluster commit`. `$SampleKey` boş gelirse `python nosql/load/load_all.py --only riak`. |
| **Neo4j: Tarayıcı (`7474`) açılmıyor / donuyor** | Browser beyaz ekran veriyor veya bağlantı kopuyor | Zaman kaybetmeden `4-Neo4j` terminal sekmesinden aynı `shortestPath` sorgusunu çalıştırın: `docker exec neo4j cypher-shell -u neo4j -p refactorlab123 "MATCH (c1:Class {fqn: 'LegacyBillingEngine.InvoiceCalculator'}), (c2:Class {fqn: 'CoreBankingLedger.AccountTransferService'}), p = shortestPath((c1)-[:OF_CLASS|ANALYZED_BY|DETECTED*..8]-(c2)) RETURN length(p) AS hop, [sm IN nodes(p) WHERE sm:Smell | sm.name] AS shared_smells;"` |
| **Süre Sıkışması (7. dakikada hâlâ Neo4j'deysek)** | 9 dakikayı aşma riski doğdu | Neo4j CRUD'unu sözlü özetleyip doğrudan görsel `shortestPath` + Failover + YZ anına geçin. **MAC adresi, 4 DB dağıtık kanıtı, failover ve YZ anı** puanda en kritik kalemlerdir; bunları asla atlamayın. |

---

## 5. Hocadan Gelebilecek 10 Muhtemel Soru ve Kısa Cevaplar

1. **CAP teoremi açısından kurduğunuz bu 4 veritabanı nerede konumlanıyor?**
   - **Cevap:** Ağ bölünmesi (P) anında **MongoDB** (`rs0` + `w=majority`) tek PRIMARY yapısı nedeniyle **CP** (tutarlılık odaklı) davranır; çoğunluk kaybolursa yazmayı durdurur. **Cassandra** ve **Riak KV** masterless Dynamo/ring mimarisiyle varsayılan olarak **AP** (erişilebilirlik odaklı) tasarlanmıştır, ancak `QUORUM`/`ALL` veya `r+w > n_val` seçerek güçlü tutarlılığa yaklaştırılabilirler (*tunable consistency*). **Neo4j Community** tek düğümlü çalıştığı için dağıtık CAP kapsamı dışındadır ve tek düğümde **ACID** garantisi verir.

2. **Cassandra'da `RF=3` ve `CONSISTENCY QUORUM` ne anlama geliyor? 1 düğüm çökerse ne olur?**
   - **Cevap:** `RF=3`, her verinin 3 farklı düğümde kopyasının tutulduğunu gösterir. `QUORUM` formülü $\lfloor RF / 2 \rfloor + 1 = 2$'dir. Hem okuma hem yazmada `R + W > RF` ($2 + 2 > 3$) sağlandığı için güçlü tutarlılık elde edilir. 1 düğüm (`cass3`) düştüğünde 2 replika ayakta kaldığı için `QUORUM` ve `ONE` sorguları kesintisiz çalışır, yalnızca `ALL` hata verir.

3. **MongoDB Replica Set'te neden 2 değil de 3 düğüm kurdunuz? `writeConcern: majority` ne işe yarar?**
   - **Cevap:** Yeni PRIMARY seçimi için oy çoğunluğu gerekir. 2 düğümlü bir kümede 1 düğüm düştüğünde kalan 1 düğüm çoğunluğu ($1/2$) sağlayamaz ve küme salt-okunur kalır. 3 düğümde 1 arıza tolere edilir ($2/3$ çoğunluk). `w: "majority"` ise bir yazma işleminin yalnızca PRIMARY'ye değil, çoğunluğa (en az 2 düğüme) replike edildikten sonra başarılı dönmesini garanti ederek failover anında veri kaybını (rollback) önler.

4. **Neo4j'yi neden diğerleri gibi 3 düğümlü küme olarak kurmadınız?**
   - **Cevap:** Neo4j 5 **Community Edition** yalnızca tek düğümlü (*single-node*) çalışmayı destekler. Çok düğümlü kümeleme (*Autonomous Clustering*) ve Raft tabanlı replikasyon yalnızca ticari lisanslı **Neo4j Enterprise Edition** özelliğidir. Bunu `CALL dbms.components()` çıktısıyla canlı olarak da gösterdik.

5. **Puanlama sıralamasında Kubernetes en üstte; neden Kubernetes yerine Docker Compose seçtiniz?**
   - **Cevap:** Tek bir dizüstü bilgisayarda 10 veritabanı düğümü zaten ~7–8 GB RAM tüketiyor; üzerine Minikube/Kind gibi bir Kubernetes control-plane ve etcd katmanı eklemek yerel makineyi kararsız hale getirecekti. Docker Compose ile 3'er düğümlü gerçek ağ topolojilerini deterministik ve hızlı biçimde ayağa kaldırdım. Üretimde Kubernetes'e geçmek gerekirse her veritabanını `StatefulSet`, kalıcı disk için `PersistentVolumeClaim` ve düğüm keşfi için `Headless Service` ile taşırım.

6. **Cassandra'da `analyses_by_project` tablosunun Primary Key'ini nasıl seçtiniz ve neden?**
   - **Cevap:** Cassandra'da tablo tasarımı *sorgu odaklıdır* (query-first). Ana sorgumuz "bir projenin en güncel analizlerini getir" olduğu için `PRIMARY KEY ((project), created_at, id)` ve `WITH CLUSTERING ORDER BY (created_at DESC, id DESC)` kullandım. `project` partition key olarak veriyi düğümlere dağıtır, `created_at DESC` ise veriyi diskte zaten yeniden eskiye sıralı tuttuğu için `ALLOW FILTERING` veya bellek içi sıralama gerekmez. İnceleme kuyruğu için de ayrı bir denormalize tablo (`analyses_by_reviewer_status`) oluşturdum.

7. **Riak KV'de `n_val=3`, `r` ve `w` değerleri ne işe yarar? `r=1` ile `r=3` farkı nedir?**
   - **Cevap:** `n_val=3` her anahtarın halkada 3 düğüme kopyalandığını belirler. `w` yazma sırasında kaç düğümden onay bekleneceğini, `r` ise okuma sırasında kaç düğümden cevap toplanacağını söyler. `r=1` en hızlı yanıtı verir ama ağ gecikmesi varsa eski (stale) veri okuyabilir; `r=3` tüm replikaların onayını beklediği için tutarlılığı artırır ama gecikmeyi yükseltir ve 1 düğüm kapalıysa başarısız olur.

8. **Aynı veriyi 4 farklı veritabanına koymak (Polyglot Persistence) tutarsızlık yaratmaz mı? Gerçek bir sistemde nasıl senkronize edersiniz?**
   - **Cevap:** Evet, gerçek üretim sisteminde doğrudan 4 veritabanına ayrı ayrı yazmak (dual-write) tutarsızlık riski taşır. Bu ödevde sentetik veriyi `load_all.py` ile kontrollü yükledik. Gerçek RefactorLab üretim mimarisinde ise bir **Source of Truth** (ör. MongoDB veya PostgreSQL) seçilir; değişiklikler **Transactional Outbox** veya **Debezium CDC** ile **Apache Kafka**'ya yayınlanır ve tüketici servisler Cassandra, Riak cache ve Neo4j grafını asenkron olarak günceller (eventual consistency).

9. **MongoDB'de `smells` listesini belgenin içine gömdünüz (embedding), ama `users` için `$lookup` (referencing) yaptınız. Neden?**
   - **Cevap:** Bir analizdeki kod kokuları (`smells`) sınırlı sayıdadır (1–5 adet), analiz belgesiyle birlikte okunur ve bağımsız değişmez; gömmek tek disk okumasıyla yüksek performans sağlar. Buna karşılık `users` koleksiyonundaki incelemeci bilgileri (`full_name`, `team`) birçok analizde tekrarlanır ve bağımsız güncellenebilir; referanslayıp raporlama anında `$lookup` yapmak veri tekrarını ve güncelleme anomalisini önler.

10. **Neo4j'deki `shortestPath` sorgusunu ilişkisel SQL veya MongoDB ile yazsaydınız ne değişirdi?**
    - **Cevap:** İki sınıf arasındaki en kısa yolun kaç adımda (hop) oluştuğu önceden bilinmez. SQL'de bunu yapmak için özyinelemeli `WITH RECURSIVE` CTE ve çok sayıda pahalı `JOIN` gerekir; veri büyüdükçe indeks tarama maliyeti katlanır. Neo4j ise **index-free adjacency** kullandığı için her düğüm doğrudan komşularının fiziksel işaretçisini tutar; sorgu maliyeti tüm veritabanının boyutuna değil, yalnızca gezilen yerel komşuluk büyüklüğüne bağlı kalır.
