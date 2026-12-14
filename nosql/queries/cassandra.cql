-- =============================================================================
-- RefactorLab - Apache Cassandra 4.1 Demo Sorgulari (3 Dugumlu Dagitik Kume)
-- Calistirma (PowerShell):
--   Get-Content nosql/queries/cassandra.cql | docker exec -i cass1 cqlsh
-- =============================================================================

-- =============================================================================
-- (A) DAGITIK MOD KANITI (PROVE DISTRIBUTED MODE)
-- =============================================================================
-- Not: 3 dugumun UN (Up/Normal) durumunu ve token dagilimini kanitlamak icin
-- host terminalinde once su komutu calistirin:
--   docker exec cass1 nodetool status
--   docker exec cass1 nodetool ring refactorlab

-- Bagli oldugumuz dugumun (cass1) veri merkezi ve rack bilgisini gosterir
SELECT cluster_name, data_center, rack, host_id, release_version FROM system.local;

-- Kumedeki diger es dugumleri (cass2 ve cass3) listeler; 2 satir donmesi 3 dugumlu kumeyi kanitlar
SELECT * FROM system.peers;

-- Es dugumlerin yalnizca IP adreslerini ozet olarak listeler
SELECT peer, data_center, rack FROM system.peers;

-- Keyspace replikasyon faktorunun datacenter1 icin RF=3 oldugunu kanitlar
DESCRIBE KEYSPACE refactorlab;

USE refactorlab;

-- Okuma/yazma tutarlilik seviyesini QUORUM (floor(3/2)+1 = 2 replika) olarak ayarlar
CONSISTENCY QUORUM;

-- Dagitim izlemeyi (TRACING) acarak sorgunun koordinator ve replika dugumler arasinda nasil kostugunu kanitlar
TRACING ON;
SELECT project, id, class_name, engine_name, review_status
FROM refactorlab.analyses_by_project
WHERE project = 'LegacyBillingEngine'
LIMIT 3;
TRACING OFF;

-- =============================================================================
-- (B) CRUD ISLEMLERI (CREATE, READ, UPDATE, DELETE)
-- =============================================================================

-- CREATE: LegacyBillingEngine projesi icin yeni bir analiz kaydi ekler (QUORUM)
INSERT INTO refactorlab.analyses_by_project (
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

-- READ: Eklenen demo kaydini partition + clustering anahtari ile dogrudan okur
SELECT project, created_at, id, class_name, review_status, reviewed_by, detected_smells
FROM refactorlab.analyses_by_project
WHERE project = 'LegacyBillingEngine'
  AND created_at = '2026-12-13 12:00:00+0000'
  AND id = 99999;

-- UPDATE: Inceleme (reviewer) onay akisini simule ederek kaydin durumunu APPROVED yapar
UPDATE refactorlab.analyses_by_project
SET review_status = 'APPROVED',
    reviewed_by = 'rev_mehmet'
WHERE project = 'LegacyBillingEngine'
  AND created_at = '2026-12-13 12:00:00+0000'
  AND id = 99999;

-- Guncellenmis kaydi dogrular
SELECT project, id, review_status, reviewed_by
FROM refactorlab.analyses_by_project
WHERE project = 'LegacyBillingEngine'
  AND created_at = '2026-12-13 12:00:00+0000'
  AND id = 99999;

-- DELETE: Demo CRUD kaydini siler
DELETE FROM refactorlab.analyses_by_project
WHERE project = 'LegacyBillingEngine'
  AND created_at = '2026-12-13 12:00:00+0000'
  AND id = 99999;

-- =============================================================================
-- (C) KARMASIK ALAN SORGULARI (COMPLEX DOMAIN QUERIES)
-- =============================================================================

-- 1) LegacyBillingEngine projesindeki en guncel 10 kod analizini clustering sirasina (created_at DESC) gore getirir
SELECT project, created_at, id, class_name, engine_name, complexity_before, complexity_after, review_status
FROM refactorlab.analyses_by_project
WHERE project = 'LegacyBillingEngine'
LIMIT 10;

-- 2) Inceleme bekleyen (PENDING) analiz kuyrugundaki en son 15 kaydi hizli partition okumasiyla listeler
SELECT review_status, created_at, id, project, class_name, engine_name, detected_smells
FROM refactorlab.analyses_by_reviewer_status
WHERE review_status = 'PENDING'
LIMIT 15;

-- 3) SQL Injection via String Concatenation guvenlik kokusunun gunluk tespit sayilarini counter tablosundan zaman serisi olarak getirir
SELECT smell, day, occurrences
FROM refactorlab.smell_counts_by_day
WHERE smell = 'SQL Injection via String Concatenation'
LIMIT 30;

-- 4) CoreBankingLedger projesindeki toplam analiz sayisi ile refactoring oncesi ve sonrasi ortalama karmasiklik puanlarini hesaplar
SELECT COUNT(*) AS total_analyses,
       AVG(complexity_score_before) AS avg_score_before,
       AVG(complexity_score_after) AS avg_score_after,
       MIN(complexity_score_after) AS best_score_after,
       MAX(complexity_score_before) AS worst_score_before
FROM refactorlab.analyses_by_project
WHERE project = 'CoreBankingLedger';
