// =============================================================================
// RefactorLab - Neo4j 5 Community Demo Sorgulari (Graf Veritabani)
// Calistirma (PowerShell):
//   Get-Content nosql/queries/neo4j.cypher | docker exec -i neo4j cypher-shell -u neo4j -p refactorlab123
// =============================================================================

// =============================================================================
// (A) SUNUCU VE VERITABANI BILGISI
// Not: Neo4j 5 Community Edition yalnizca tek dugumlu (single-node) calisir;
// coklu dugum kumeleme (Autonomous Clustering) Enterprise Edition ozelligidir.
// =============================================================================

// Neo4j surumunu ve Community Edition bilgisini gosterir
CALL dbms.components() YIELD name, versions, edition
RETURN name, versions, edition;

// Aktif veritabanlarini ve durumlarini listeler (Community surumunde tek dugum)
SHOW DATABASES;

// =============================================================================
// (B) CRUD ISLEMLERI (CREATE, READ, UPDATE, DELETE)
// =============================================================================

// CREATE: Mevcut Snippet (id=1) ve Smell (Long Method) ile iliskili demo Analysis dugumu olusturur
MATCH (sn:Snippet {id: 1}), (sm:Smell {name: 'Long Method'})
CREATE (a:Analysis {
    id: 99999,
    engine_name: 'GEMINI',
    review_status: 'PENDING',
    complexity_before: 'HIGH',
    complexity_after: 'LOW',
    complexity_score_before: 74,
    complexity_score_after: 22,
    created_at: datetime()
})
CREATE (sn)-[:ANALYZED_BY]->(a)
CREATE (a)-[:DETECTED]->(sm)
RETURN a.id AS created_id, a.review_status AS status, sn.id AS snippet_id, sm.name AS smell;

// READ: Olusturulan demo analiz dugumunu bagli snippet ve smell ile birlikte okur
MATCH (sn:Snippet)-[:ANALYZED_BY]->(a:Analysis {id: 99999})-[:DETECTED]->(sm:Smell)
RETURN a.id AS id, a.engine_name AS engine, a.review_status AS status, sn.title AS snippet, sm.name AS smell;

// UPDATE: Analizi APPROVED durumuna alir ve rev_mehmet ile REVIEWED iliskisi kurar
MATCH (a:Analysis {id: 99999}), (rev:User {username: 'rev_mehmet'})
SET a.review_status = 'APPROVED'
MERGE (rev)-[r:REVIEWED]->(a)
SET r.status = 'APPROVED',
    r.reviewed_at = datetime(),
    r.comment = 'Extract Method refactoring onerisi onaylandi.'
RETURN a.id AS id, a.review_status AS status, rev.username AS reviewed_by, r.comment AS comment;

// DELETE: Demo analiz dugumunu ve tum iliskilerini siler
MATCH (a:Analysis {id: 99999})
DETACH DELETE a;

// =============================================================================
// (C) KARMASIK GRAF SORGULARI (COMPLEX GRAPH QUERIES)
// =============================================================================

// 1) Iki farkli sinif (Class) arasindaki ortak kod kokulari (Smell) uzerinden en kisa yolu bulur
MATCH (c1:Class {fqn: 'LegacyBillingEngine.InvoiceCalculator'}),
      (c2:Class {fqn: 'CoreBankingLedger.AccountTransferService'}),
      p = shortestPath((c1)-[:OF_CLASS|ANALYZED_BY|DETECTED*..8]-(c2))
RETURN c1.fqn AS source_class,
       c2.fqn AS target_class,
       length(p) AS hop_count,
       [sm IN nodes(p) WHERE sm:Smell | sm.name] AS shared_smells,
       [n IN nodes(p) | labels(n)[0] + ':' + coalesce(n.fqn, n.name, toString(n.id))] AS path_nodes;

// 2) Ayni analiz icinde en sik birlikte gorulen kod kokusu (Smell) ciftlerini ve onerilen teknikleri bulur
MATCH (s1:Smell)<-[:DETECTED]-(a:Analysis)-[:DETECTED]->(s2:Smell)
WHERE s1.name < s2.name
OPTIONAL MATCH (s1)-[:FIXED_BY]->(:Rule)-[:USES_TECHNIQUE]->(t1:Technique)
OPTIONAL MATCH (s2)-[:FIXED_BY]->(:Rule)-[:USES_TECHNIQUE]->(t2:Technique)
RETURN s1.name AS smell_1,
       s2.name AS smell_2,
       count(DISTINCT a) AS co_occurrences,
       t1.name AS technique_1,
       t2.name AS technique_2
ORDER BY co_occurrences DESC
LIMIT 10;

// 3) Incelemecilerin (Reviewer) toplam inceleme, onay/red sayilari ve onay oranlarini hesaplar
MATCH (rev:User)-[r:REVIEWED]->(a:Analysis)
WITH rev,
     count(a) AS total_reviewed,
     sum(CASE WHEN r.status = 'APPROVED' THEN 1 ELSE 0 END) AS approved_count,
     sum(CASE WHEN r.status = 'REJECTED' THEN 1 ELSE 0 END) AS rejected_count,
     avg(a.complexity_score_before - a.complexity_score_after) AS avg_complexity_drop
RETURN rev.username AS reviewer,
       rev.full_name AS full_name,
       rev.team AS team,
       total_reviewed,
       approved_count,
       rejected_count,
       round(100.0 * approved_count / total_reviewed, 1) AS approval_rate_pct,
       round(avg_complexity_drop, 1) AS avg_complexity_drop
ORDER BY approval_rate_pct DESC, total_reviewed DESC;

// 4) Proje bazinda siddet agirlikli kod kokusu ve ortalama karmasikliktan risk skoru hesaplar
MATCH (p:Project)<-[:IN_PROJECT]-(sn:Snippet)-[:ANALYZED_BY]->(a:Analysis)-[:DETECTED]->(sm:Smell)
WITH p,
     count(DISTINCT sn) AS snippet_count,
     count(DISTINCT a) AS analysis_count,
     count(sm) AS smell_hits,
     sum(CASE sm.severity
           WHEN 'CRITICAL' THEN 4
           WHEN 'HIGH' THEN 3
           WHEN 'MEDIUM' THEN 2
           ELSE 1
         END) AS severity_weight,
     avg(a.complexity_score_before) AS avg_score_before
RETURN p.name AS project,
       snippet_count,
       analysis_count,
       smell_hits,
       round(avg_score_before, 1) AS avg_score_before,
       round((severity_weight * 1.0 / analysis_count) * (avg_score_before / 10.0), 2) AS risk_score
ORDER BY risk_score DESC;
