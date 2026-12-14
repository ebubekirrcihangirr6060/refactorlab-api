// =============================================================================
// RefactorLab - MongoDB 7 Demo Sorgulari (3 Uyeli Replica Set: rs0)
// Calistirma (PowerShell):
//   Get-Content nosql/queries/mongodb.js | docker exec -i mongo1 mongosh refactorlab
// =============================================================================

print("\n=== (A) DAGITIK MOD KANITI (REPLICA SET rs0) ===");

// Replica set uyelerinin rollerini (PRIMARY / SECONDARY) ve saglik durumlarini gosterir
print("\n-- rs.status() uyeleri --");
printjson(
  rs.status().members.map(m => ({
    _id: m._id,
    name: m.name,
    stateStr: m.stateStr,
    health: m.health,
    optimeDate: m.optimeDate
  }))
);

// Bagli dugumun replica set topolojisini, primary bilgisini ve tum host listesini gosterir
print("\n-- db.hello() topoloji ozeti --");
const hello = db.hello();
printjson({
  setName: hello.setName,
  isWritablePrimary: hello.isWritablePrimary,
  primary: hello.primary,
  me: hello.me,
  hosts: hello.hosts
});

// Replica set konfigurasyonunu ve oncelik (priority) ayarlarini dogrular
print("\n-- rs.conf() uyeleri --");
printjson(rs.conf().members);

print("\n=== (B) CRUD ISLEMLERI (writeConcern: majority) ===");

// CREATE: Yeni bir analiz belgesi ekler ve cogunluk replikalarina (majority) yazildigini garanti eder
print("\n-- CREATE --");
printjson(
  db.analyses.insertOne(
    {
      id: 99999,
      project_name: "LegacyBillingEngine",
      class_name: "InvoiceCalculator",
      engine_name: "GEMINI",
      detected_smells: ["Long Method", "SQL Injection via String Concatenation"],
      suggested_techniques: ["Extract Method", "Parameterized PreparedStatement"],
      smells: [
        {
          rule_id: 1,
          smell_name: "Long Method",
          slug: "long-method",
          category: "JAVA_MAINTAINABILITY",
          technique: "Extract Method",
          severity: "HIGH"
        },
        {
          rule_id: 5,
          smell_name: "SQL Injection via String Concatenation",
          slug: "sql-injection-string-concat",
          category: "SQL_SECURITY",
          technique: "Parameterized PreparedStatement",
          severity: "CRITICAL"
        }
      ],
      snippet: {
        snippet_id: 1,
        title: "InvoiceCalculator demo snippet",
        language: "JAVA",
        project_name: "LegacyBillingEngine",
        class_name: "InvoiceCalculator",
        owner_username: "dev_ali",
        complexity_level: "CRITICAL",
        bottleneck_type: "SECURITY"
      },
      complexity_before: "CRITICAL",
      complexity_after: "MEDIUM",
      complexity_score_before: 88,
      complexity_score_after: 34,
      created_at: new Date(),
      review_status: "PENDING",
      reviewed_by: null,
      reviewed_at: null,
      review_comment: null
    },
    { writeConcern: { w: "majority", wtimeout: 5000 } }
  )
);

// READ: Eklenen demo kaydini okur
print("\n-- READ --");
printjson(
  db.analyses.findOne(
    { id: 99999 },
    { _id: 0, id: 1, project_name: 1, review_status: 1, "snippet.owner_username": 1, detected_smells: 1 }
  )
);

// UPDATE: Incelemeci onayini (APPROVED) yansitir
print("\n-- UPDATE --");
printjson(
  db.analyses.updateOne(
    { id: 99999 },
    {
      $set: {
        review_status: "APPROVED",
        reviewed_by: "rev_mehmet",
        reviewed_at: new Date(),
        review_comment: "PreparedStatement onerisi dogrulandi ve onaylandi."
      }
    },
    { writeConcern: { w: "majority", wtimeout: 5000 } }
  )
);

// DELETE: Demo kaydini siler
print("\n-- DELETE --");
printjson(
  db.analyses.deleteOne(
    { id: 99999 },
    { writeConcern: { w: "majority", wtimeout: 5000 } }
  )
);

print("\n=== (C) KARMASIK AGGREGATION PIPELINE SORGULARI ===");

// 1) En sik tespit edilen ilk 10 kod kokusunu (smell), kategori bilgisini ve ortalama karmasiklik dususunu hesaplar
print("\n-- Sorgu C1: En sik gorulen 10 kod kokusu --");
printjson(
  db.analyses.aggregate([
    { $unwind: "$smells" },
    {
      $group: {
        _id: "$smells.smell_name",
        category: { $first: "$smells.category" },
        severity: { $first: "$smells.severity" },
        occurrences: { $sum: 1 },
        avgComplexityDrop: {
          $avg: { $subtract: ["$complexity_score_before", "$complexity_score_after"] }
        }
      }
    },
    { $sort: { occurrences: -1 } },
    { $limit: 10 },
    {
      $project: {
        _id: 0,
        smell: "$_id",
        category: 1,
        severity: 1,
        occurrences: 1,
        avgComplexityDrop: { $round: ["$avgComplexityDrop", 2] }
      }
    }
  ]).toArray()
);

// 2) Her incelemecinin (reviewer) toplam inceleme sayisini ve onay oranini users koleksiyonu ile $lookup yaparak hesaplar
print("\n-- Sorgu C2: Incelemeci bazinda onay orani ($lookup) --");
printjson(
  db.analyses.aggregate([
    { $match: { review_status: { $in: ["APPROVED", "REJECTED"] }, reviewed_by: { $ne: null } } },
    {
      $group: {
        _id: "$reviewed_by",
        totalReviewed: { $sum: 1 },
        approvedCount: { $sum: { $cond: [{ $eq: ["$review_status", "APPROVED"] }, 1, 0] } },
        rejectedCount: { $sum: { $cond: [{ $eq: ["$review_status", "REJECTED"] }, 1, 0] } }
      }
    },
    {
      $lookup: {
        from: "users",
        localField: "_id",
        foreignField: "username",
        as: "reviewerInfo"
      }
    },
    { $unwind: "$reviewerInfo" },
    {
      $project: {
        _id: 0,
        reviewer: "$_id",
        fullName: "$reviewerInfo.full_name",
        team: "$reviewerInfo.team",
        totalReviewed: 1,
        approvedCount: 1,
        rejectedCount: 1,
        approvalRatePct: {
          $round: [{ $multiply: [{ $divide: ["$approvedCount", "$totalReviewed"] }, 100] }, 1]
        }
      }
    },
    { $sort: { approvalRatePct: -1 } }
  ]).toArray()
);

// 3) Son 180 gunun aylik analiz trendini ve motor (RULE vs GEMINI) dagilimini $dateTrunc ile zaman serisi olarak cikarir
print("\n-- Sorgu C3: Aylik analiz ve motor trendi ($dateTrunc) --");
printjson(
  db.analyses.aggregate([
    {
      $group: {
        _id: {
          month: { $dateTrunc: { date: "$created_at", unit: "month" } },
          engine: "$engine_name"
        },
        analysisCount: { $sum: 1 },
        avgScoreBefore: { $avg: "$complexity_score_before" },
        avgScoreAfter: { $avg: "$complexity_score_after" }
      }
    },
    { $sort: { "_id.month": 1, "_id.engine": 1 } },
    {
      $project: {
        _id: 0,
        month: { $dateToString: { format: "%Y-%m", date: "$_id.month" } },
        engine: "$_id.engine",
        analysisCount: 1,
        avgScoreBefore: { $round: ["$avgScoreBefore", 1] },
        avgScoreAfter: { $round: ["$avgScoreAfter", 1] }
      }
    }
  ]).toArray()
);

// 4) Yonetici paneli (dashboard) icin durum dagilimi, en riskli projeler ve motor performansini tek sorguda $facet ile uretir
print("\n-- Sorgu C4: Tek sorguda RefactorLab Yonetici Paneli ($facet) --");
printjson(
  db.analyses.aggregate([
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
              criticalBeforeCount: {
                $sum: { $cond: [{ $eq: ["$complexity_before", "CRITICAL"] }, 1, 0] }
              },
              avgBefore: { $avg: "$complexity_score_before" }
            }
          },
          { $sort: { criticalBeforeCount: -1, avgBefore: -1 } },
          { $limit: 5 },
          {
            $project: {
              _id: 0,
              project: "$_id",
              totalAnalyses: 1,
              criticalBeforeCount: 1,
              avgBefore: { $round: ["$avgBefore", 1] }
            }
          }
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
              _id: 0,
              engine: "$_id",
              total: 1,
              approvalRatePct: {
                $round: [{ $multiply: [{ $divide: ["$approved", "$total"] }, 100] }, 1]
              },
              avgSmellCount: { $round: ["$avgSmellCount", 2] }
            }
          }
        ]
      }
    }
  ]).toArray()
);
