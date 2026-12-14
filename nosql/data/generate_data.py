#!/usr/bin/env python3
"""
RefactorLab NoSQL Dataset Generator (stdlib only, deterministic seed=42).

Generates realistic domain data aligned with RefactorLab's MySQL schema
(users, roles, code_snippet, refactoring_rule, analysis_result):
  - users.json     : 8 users (DEVELOPER / REVIEWER / ADMIN)
  - rules.json     : 15 refactoring rules for Java & SQL code smells
  - snippets.json  : 300 legacy Java/SQL snippets across 6 projects
  - analyses.json  : 1,200 analysis results spanning the last 180 days
"""

from __future__ import annotations

import hashlib
import json
import random
from datetime import datetime, timedelta, timezone
from pathlib import Path

RANDOM_SEED = 42
NUM_SNIPPETS = 300
NUM_ANALYSES = 1200
HISTORY_DAYS = 180

PROJECTS_AND_CLASSES: dict[str, list[str]] = {
    "LegacyBillingEngine": [
        "InvoiceCalculator",
        "TaxRuleProcessor",
        "MonthlyStatementBatch",
        "PaymentReconciler",
        "BillingQueryDAO",
    ],
    "CoreBankingLedger": [
        "AccountTransferService",
        "LedgerPostingEngine",
        "InterestAccrualJob",
        "AuditTrailRepository",
        "BalanceSnapshotDAO",
    ],
    "OrderFulfillmentService": [
        "OrderWorkflowManager",
        "ShipmentDispatcher",
        "CartCheckoutController",
        "DiscountEvaluator",
        "OrderSearchRepository",
    ],
    "InventorySyncWorker": [
        "WarehouseStockPoller",
        "SupplierFeedImporter",
        "SkuAllocationHandler",
        "StockReservationDAO",
        "ReorderThresholdJob",
    ],
    "CustomerPortalAPI": [
        "UserProfileController",
        "SessionTokenValidator",
        "NotificationDispatcher",
        "SupportTicketService",
        "CustomerLookupDAO",
    ],
    "ReportingWarehouseETL": [
        "DailyKpiAggregator",
        "RevenueRollupQuery",
        "ChurnCohortExtractor",
        "FinanceExportPipeline",
        "LegacyReportViewDAO",
    ],
}

COMPLEXITY_ORDER = ["LOW", "MEDIUM", "HIGH", "CRITICAL"]
COMPLEXITY_SCORE_RANGES: dict[str, tuple[int, int]] = {
    "LOW": (8, 25),
    "MEDIUM": (26, 50),
    "HIGH": (51, 75),
    "CRITICAL": (76, 98),
}


def build_users(base_time: datetime) -> list[dict]:
    raw_users = [
        ("admin_ayse", "Ayse Yilmaz", "ayse.yilmaz@refactorlab.io", ["ADMIN", "REVIEWER"], "ADMIN", "Platform Architecture"),
        ("rev_mehmet", "Mehmet Kaya", "mehmet.kaya@refactorlab.io", ["REVIEWER"], "REVIEWER", "Core Banking"),
        ("rev_zeynep", "Zeynep Demir", "zeynep.demir@refactorlab.io", ["REVIEWER", "DEVELOPER"], "REVIEWER", "Order & Payments"),
        ("rev_can", "Can Ozturk", "can.ozturk@refactorlab.io", ["REVIEWER"], "REVIEWER", "Data & Analytics"),
        ("dev_ali", "Ali Celik", "ali.celik@refactorlab.io", ["DEVELOPER"], "DEVELOPER", "Core Banking"),
        ("dev_elif", "Elif Sahin", "elif.sahin@refactorlab.io", ["DEVELOPER"], "DEVELOPER", "Order & Payments"),
        ("dev_burak", "Burak Arslan", "burak.arslan@refactorlab.io", ["DEVELOPER"], "DEVELOPER", "Inventory"),
        ("dev_selin", "Selin Aydin", "selin.aydin@refactorlab.io", ["DEVELOPER"], "DEVELOPER", "Data & Analytics"),
    ]
    users = []
    for idx, (username, full_name, email, roles, primary_role, team) in enumerate(raw_users, start=1):
        created_at = (base_time - timedelta(days=240 - idx * 5)).isoformat().replace("+00:00", "Z")
        users.append(
            {
                "id": idx,
                "username": username,
                "full_name": full_name,
                "email": email,
                "roles": roles,
                "primary_role": primary_role,
                "team": team,
                "enabled": True,
                "created_at": created_at,
            }
        )
    return users


def build_rules() -> list[dict]:
    rules_spec = [
        (
            "Long Method",
            "long-method",
            "JAVA_MAINTAINABILITY",
            "Extract Method",
            "HIGH",
            "JAVA",
            "Method exceeds 60 lines and mixes validation, calculation, and persistence concerns.",
            "public Receipt process(Order order) {\n    validate(order);\n    BigDecimal total = calculateTotal(order);\n    return persistReceipt(order, total);\n}",
        ),
        (
            "God Class",
            "god-class",
            "JAVA_ARCHITECTURE",
            "Extract Class",
            "CRITICAL",
            "JAVA",
            "Single class owns unrelated responsibilities, excessive fields, and high fan-out coupling.",
            "// Split into BillingCalculator, InvoiceFormatter, and InvoiceRepository\npublic class BillingOrchestrator {\n    private final BillingCalculator calculator;\n    private final InvoiceRepository repository;\n}",
        ),
        (
            "Feature Envy",
            "feature-envy",
            "JAVA_COUPLING",
            "Move Method",
            "MEDIUM",
            "JAVA",
            "Method accesses fields and getters of another domain object more heavily than its own state.",
            "// Moved into CustomerAccount entity\npublic boolean isEligibleForDiscount() {\n    return this.tier == Tier.GOLD && this.activeMonths >= 12;\n}",
        ),
        (
            "Duplicated Code",
            "duplicated-code",
            "JAVA_MAINTAINABILITY",
            "Extract Shared Utility",
            "MEDIUM",
            "JAVA",
            "Identical branching or mapping logic is copy-pasted across multiple methods or services.",
            "public final class MoneyFormatter {\n    public static String formatTry(BigDecimal amount) {\n        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag(\"tr-TR\")).format(amount);\n    }\n}",
        ),
        (
            "SQL Injection via String Concatenation",
            "sql-injection-string-concat",
            "SQL_SECURITY",
            "Parameterized PreparedStatement",
            "CRITICAL",
            "BOTH",
            "User-supplied input is concatenated directly into a raw SQL query string without binding.",
            "String sql = \"SELECT id, status FROM orders WHERE customer_code = ? AND region = ?\";\ntry (PreparedStatement ps = conn.prepareStatement(sql)) {\n    ps.setString(1, customerCode);\n    ps.setString(2, region);\n}",
        ),
        (
            "SELECT *",
            "select-star",
            "SQL_PERFORMANCE",
            "Explicit Column Projection",
            "MEDIUM",
            "SQL",
            "Wildcard projection fetches unnecessary LOB/text columns, breaks covering indexes, and inflates network I/O.",
            "SELECT o.id, o.customer_id, o.total_amount, o.created_at\nFROM orders o\nWHERE o.status = 'SHIPPED';",
        ),
        (
            "N+1 Query",
            "n-plus-1-query",
            "SQL_PERFORMANCE",
            "JOIN FETCH / Batch Fetching",
            "CRITICAL",
            "BOTH",
            "Collection iteration executes one SQL query per parent row instead of a single joined or batched fetch.",
            "SELECT o.id, o.order_no, i.sku, i.quantity\nFROM orders o\nINNER JOIN order_items i ON i.order_id = o.id\nWHERE o.created_at >= CURRENT_DATE - INTERVAL 7 DAY;",
        ),
        (
            "Magic Number",
            "magic-number",
            "JAVA_READABILITY",
            "Replace Magic Number with Symbolic Constant",
            "LOW",
            "JAVA",
            "Unexplained numeric literals embedded in business formulas obscure domain intent and risk drift.",
            "private static final BigDecimal VAT_RATE = new BigDecimal(\"0.20\");\nprivate static final int MAX_RETRY_ATTEMPTS = 3;",
        ),
        (
            "Deeply Nested Conditionals",
            "deeply-nested-conditionals",
            "JAVA_COMPLEXITY",
            "Replace Nested Conditional with Guard Clauses",
            "HIGH",
            "JAVA",
            "Four or more nested if/else blocks inflate cyclomatic complexity and obscure normal execution paths.",
            "if (account == null) return Result.notFound();\nif (!account.isActive()) return Result.inactive();\nif (amount.signum() <= 0) return Result.invalidAmount();\nreturn executeTransfer(account, amount);",
        ),
        (
            "Empty Catch Block",
            "empty-catch-block",
            "JAVA_RELIABILITY",
            "Structured Logging and Domain Exception",
            "HIGH",
            "JAVA",
            "Swallowing checked or runtime exceptions hides production failures and corrupts workflow state.",
            "try {\n    gateway.charge(request);\n} catch (IOException ex) {\n    log.error(\"Payment gateway timeout for order {}\", request.orderId(), ex);\n    throw new PaymentUnavailableException(\"Gateway call failed\", ex);\n}",
        ),
        (
            "Unclosed Resource",
            "unclosed-resource",
            "JAVA_RELIABILITY",
            "Try-With-Resources",
            "HIGH",
            "JAVA",
            "JDBC Connection, Statement, or InputStream opened without try-with-resources leaks pool handles.",
            "try (Connection conn = dataSource.getConnection();\n     PreparedStatement ps = conn.prepareStatement(SQL);\n     ResultSet rs = ps.executeQuery()) {\n    return mapRows(rs);\n}",
        ),
        (
            "Missing Index on Filter Column",
            "missing-index-filter",
            "SQL_PERFORMANCE",
            "Add Composite B-Tree Index",
            "HIGH",
            "SQL",
            "Frequent WHERE/ORDER BY predicates execute full table scans on high-cardinality operational tables.",
            "CREATE INDEX idx_ledger_account_posted_at\nON ledger_entries (account_id, posted_at DESC);",
        ),
        (
            "Correlated Subquery in SELECT",
            "correlated-subquery",
            "SQL_PERFORMANCE",
            "Rewrite with CTE and Window Function",
            "HIGH",
            "SQL",
            "Row-by-row correlated subquery in SELECT list scales quadratically on reporting tables.",
            "WITH latest_status AS (\n    SELECT order_id, status,\n           ROW_NUMBER() OVER (PARTITION BY order_id ORDER BY updated_at DESC) AS rn\n    FROM order_events\n)\nSELECT o.id, ls.status FROM orders o JOIN latest_status ls ON ls.order_id = o.id AND ls.rn = 1;",
        ),
        (
            "Primitive Obsession",
            "primitive-obsession",
            "JAVA_DESIGN",
            "Introduce Value Object",
            "LOW",
            "JAVA",
            "Domain concepts like Currency, IBAN, and Email are passed as raw Strings without invariant checks.",
            "public record Money(BigDecimal amount, Currency currency) {\n    public Money {\n        Objects.requireNonNull(amount);\n        Objects.requireNonNull(currency);\n    }\n}",
        ),
        (
            "Mutable Shared Static State",
            "mutable-shared-static-state",
            "JAVA_CONCURRENCY",
            "Dependency Injection with Immutable Bean",
            "CRITICAL",
            "JAVA",
            "Public static mutable maps/caches cause race conditions and cross-request data leaks under load.",
            "@Component\npublic class ExchangeRateCache {\n    private final ConcurrentMap<String, BigDecimal> rates = new ConcurrentHashMap<>();\n}",
        ),
    ]

    rules = []
    for idx, (smell_name, slug, category, technique, severity, lang_scope, desc, example) in enumerate(rules_spec, start=1):
        rules.append(
            {
                "id": idx,
                "smell_name": smell_name,
                "slug": slug,
                "category": category,
                "technique": technique,
                "severity": severity,
                "language_scope": lang_scope,
                "description": desc,
                "modernized_example": example,
            }
        )
    return rules


def generate_java_source(snippet_id: int, project: str, class_name: str, rng: random.Random) -> tuple[str, str]:
    method_names = [
        "processBatch",
        "reconcileAccounts",
        "evaluateRules",
        "syncPartnerFeed",
        "calculateSettlement",
        "dispatchOrder",
        "validateCustomer",
    ]
    method = rng.choice(method_names)
    threshold = rng.choice([17, 42, 86400, 1024, 365, 999])
    table = rng.choice(["invoices", "ledger_entries", "orders", "stock_items", "customer_tickets"])
    template_idx = snippet_id % 4

    if template_idx == 0:
        code = (
            f"// Project: {project} | Snippet #{snippet_id}\n"
            f"public class {class_name} {{\n"
            f"    public static java.util.Map<String, Object> CACHE = new java.util.HashMap<>();\n"
            f"    public void {method}(String tenantId, int mode) {{\n"
            f"        if (tenantId != null) {{\n"
            f"            if (mode > {threshold}) {{\n"
            f"                try {{\n"
            f"                    java.sql.Connection c = java.sql.DriverManager.getConnection(\"jdbc:mysql://db/app\");\n"
            f"                    java.sql.Statement st = c.createStatement();\n"
            f"                    st.executeQuery(\"SELECT * FROM {table} WHERE tenant_id = '\" + tenantId + \"'\");\n"
            f"                    CACHE.put(tenantId, mode * 0.18);\n"
            f"                }} catch (Exception ignored) {{}}\n"
            f"            }}\n"
            f"        }}\n"
            f"    }}\n"
            f"}}\n"
        )
        bottleneck = "SECURITY"
    elif template_idx == 1:
        code = (
            f"// Project: {project} | Snippet #{snippet_id}\n"
            f"public class {class_name} {{\n"
            f"    public double {method}(java.util.List<String> ids, String currency) {{\n"
            f"        double total = 0.0;\n"
            f"        for (String id : ids) {{\n"
            f"            // N+1 lookup inside tight loop\n"
            f"            double fee = fetchFeeFromDb(\"{table}\", id) * 1.18 + {threshold};\n"
            f"            if (currency.equals(\"TRY\")) {{\n"
            f"                if (fee > 500) {{\n"
            f"                    if (id.startsWith(\"VIP\")) {{\n"
            f"                        total += fee * 0.92;\n"
            f"                    }} else {{\n"
            f"                        total += fee;\n"
            f"                    }}\n"
            f"                }}\n"
            f"            }}\n"
            f"        }}\n"
            f"        return total;\n"
            f"    }}\n"
            f"}}\n"
        )
        bottleneck = "DB_QUERY"
    elif template_idx == 2:
        code = (
            f"// Project: {project} | Snippet #{snippet_id}\n"
            f"public class {class_name} {{\n"
            f"    public String {method}(Object customerObj, String rawIban, int days) {{\n"
            f"        if (days > {threshold}) {{\n"
            f"            String norm = rawIban.trim().toUpperCase();\n"
            f"            // Duplicated formatting & feature envy across customer getters\n"
            f"            return norm + \"-\" + String.valueOf(customerObj.hashCode()) + \"-{snippet_id}\";\n"
            f"        }}\n"
            f"        return \"LEGACY_\" + rawIban;\n"
            f"    }}\n"
            f"}}\n"
        )
        bottleneck = "MAINTAINABILITY"
    else:
        code = (
            f"// Project: {project} | Snippet #{snippet_id}\n"
            f"public class {class_name} {{\n"
            f"    public int {method}(java.io.File reportFile) {{\n"
            f"        int lines = 0;\n"
            f"        try {{\n"
            f"            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(reportFile));\n"
            f"            while (br.readLine() != null) {{ lines++; }}\n"
            f"        }} catch (Exception e) {{}}\n"
            f"        return lines + {threshold};\n"
            f"    }}\n"
            f"}}\n"
        )
        bottleneck = "IO"
    return code, bottleneck


def generate_sql_source(snippet_id: int, project: str, class_name: str, rng: random.Random) -> tuple[str, str]:
    tables = ["invoices", "ledger_entries", "orders", "stock_movements", "customer_sessions", "kpi_daily_facts"]
    tbl = rng.choice(tables)
    status = rng.choice(["OPEN", "PENDING", "FAILED", "ARCHIVED"])
    days = rng.choice([30, 60, 90, 180, 365])
    template_idx = snippet_id % 3

    if template_idx == 0:
        code = (
            f"-- Project: {project} | DAO: {class_name} | Snippet #{snippet_id}\n"
            f"SELECT *\n"
            f"FROM {tbl} t\n"
            f"WHERE LOWER(t.status) = LOWER('{status}')\n"
            f"  AND t.created_at >= DATE_SUB(NOW(), INTERVAL {days} DAY)\n"
            f"ORDER BY t.updated_at DESC;\n"
        )
        bottleneck = "DB_QUERY"
    elif template_idx == 1:
        code = (
            f"-- Project: {project} | DAO: {class_name} | Snippet #{snippet_id}\n"
            f"SELECT t.id, t.account_code,\n"
            f"       (SELECT MAX(e.created_at) FROM audit_events e WHERE e.ref_id = t.id) AS last_event_at,\n"
            f"       (SELECT COUNT(*) FROM audit_events e2 WHERE e2.ref_id = t.id) AS event_count\n"
            f"FROM {tbl} t\n"
            f"WHERE t.status = '{status}'\n"
            f"  AND t.batch_id = {1000 + snippet_id};\n"
        )
        bottleneck = "CPU"
    else:
        code = (
            f"-- Project: {project} | DAO: {class_name} | Snippet #{snippet_id}\n"
            f"-- Dynamic legacy filter built via string concatenation\n"
            f"SELECT * FROM {tbl} WHERE customer_key = '\" + userInputKey + \"' AND region_id = {snippet_id % 12 + 1};\n"
        )
        bottleneck = "SECURITY"
    return code, bottleneck


def build_snippets(users: list[dict], base_time: datetime, rng: random.Random) -> list[dict]:
    developers = [u["username"] for u in users if "DEVELOPER" in u["roles"]]
    project_names = list(PROJECTS_AND_CLASSES.keys())
    snippets = []

    for sid in range(1, NUM_SNIPPETS + 1):
        project = project_names[(sid - 1) % len(project_names)]
        class_name = rng.choice(PROJECTS_AND_CLASSES[project])
        language = "JAVA" if rng.random() < 0.65 else "SQL"
        owner = rng.choice(developers)

        if language == "JAVA":
            source_code, bottleneck = generate_java_source(sid, project, class_name, rng)
            title = f"{class_name} legacy handler #{sid}"
        else:
            source_code, bottleneck = generate_sql_source(sid, project, class_name, rng)
            title = f"{class_name} reporting query #{sid}"

        complexity = rng.choices(COMPLEXITY_ORDER, weights=[12, 33, 38, 17], k=1)[0]
        created_offset_days = rng.randint(15, 210)
        created_offset_mins = rng.randint(0, 1439)
        created_at = (
            base_time - timedelta(days=created_offset_days, minutes=created_offset_mins)
        ).isoformat().replace("+00:00", "Z")
        code_hash = hashlib.sha256(source_code.encode("utf-8")).hexdigest()

        snippets.append(
            {
                "id": sid,
                "title": title,
                "project_name": project,
                "class_name": class_name,
                "language": language,
                "source_code": source_code,
                "source_code_sha256": code_hash,
                "complexity_level": complexity,
                "bottleneck_type": bottleneck,
                "owner_username": owner,
                "created_at": created_at,
            }
        )
    return snippets


def build_analyses(
    users: list[dict],
    rules: list[dict],
    snippets: list[dict],
    base_time: datetime,
    rng: random.Random,
) -> list[dict]:
    reviewers = [u["username"] for u in users if "REVIEWER" in u["roles"]]
    java_rules = [r for r in rules if r["language_scope"] in ("JAVA", "BOTH")]
    sql_rules = [r for r in rules if r["language_scope"] in ("SQL", "BOTH")]

    approved_comments = [
        "Refactoring proposal reduces cyclomatic complexity cleanly; approved for sprint merge.",
        "Verified parameterized query prevents SQL injection; regression tests look solid.",
        "Good extraction boundaries and clear value object introduction.",
        "Confirmed query plan eliminates full table scan; approved.",
        "Matches architecture guidelines and removes shared mutable state.",
    ]
    rejected_comments = [
        "Suggested rewrite alters transactional boundary; please preserve rollback semantics.",
        "Need unit test coverage for edge cases before applying extracted method.",
        "Index recommendation overlaps with existing composite key; revisit predicate order.",
        "Proposed abstraction adds unnecessary indirection for hot path.",
    ]

    analyses = []
    for aid in range(1, NUM_ANALYSES + 1):
        # Ensure every snippet gets at least 1 analysis, then distribute remaining randomly
        snippet = snippets[aid - 1] if aid <= len(snippets) else rng.choice(snippets)
        pool = java_rules if snippet["language"] == "JAVA" else sql_rules

        num_smells = rng.choices([1, 2, 3, 4], weights=[25, 42, 24, 9], k=1)[0]
        num_smells = min(num_smells, len(pool))
        selected_rules = rng.sample(pool, k=num_smells)

        detected_smells = [r["smell_name"] for r in selected_rules]
        suggested_techniques = list(dict.fromkeys(r["technique"] for r in selected_rules))
        smells_embedded = [
            {
                "rule_id": r["id"],
                "smell_name": r["smell_name"],
                "slug": r["slug"],
                "category": r["category"],
                "technique": r["technique"],
                "severity": r["severity"],
            }
            for r in selected_rules
        ]

        engine_name = rng.choices(["RULE", "GEMINI"], weights=[55, 45], k=1)[0]
        before_level = snippet["complexity_level"]
        before_idx = COMPLEXITY_ORDER.index(before_level)
        improvement_steps = rng.choices([1, 2], weights=[72, 28], k=1)[0]
        after_idx = max(0, before_idx - improvement_steps)
        after_level = COMPLEXITY_ORDER[after_idx]

        before_lo, before_hi = COMPLEXITY_SCORE_RANGES[before_level]
        after_lo, after_hi = COMPLEXITY_SCORE_RANGES[after_level]
        score_before = rng.randint(before_lo, before_hi)
        score_after = min(score_before - 5, rng.randint(after_lo, after_hi))
        score_after = max(5, score_after)

        # Spread uniformly over the last 180 days (with slight recency bias for realistic trends)
        days_ago = int(rng.triangular(0, HISTORY_DAYS, 35))
        seconds_offset = rng.randint(0, 86399)
        created_dt = base_time - timedelta(days=days_ago, seconds=seconds_offset)
        created_at = created_dt.isoformat().replace("+00:00", "Z")

        # Reviewer approval workflow
        review_status = rng.choices(["APPROVED", "PENDING", "REJECTED"], weights=[56, 24, 20], k=1)[0]
        if review_status == "PENDING":
            reviewed_by = None
            reviewed_at = None
            review_comment = None
        else:
            reviewed_by = rng.choice(reviewers)
            review_delay_hours = rng.randint(1, 72)
            reviewed_dt = min(base_time, created_dt + timedelta(hours=review_delay_hours))
            reviewed_at = reviewed_dt.isoformat().replace("+00:00", "Z")
            review_comment = (
                rng.choice(approved_comments) if review_status == "APPROVED" else rng.choice(rejected_comments)
            )

        primary_rule = selected_rules[0]
        modernization_hint = (
            f"[{engine_name}] Detected {', '.join(detected_smells)} in "
            f"{snippet['project_name']}.{snippet['class_name']}. "
            f"Apply {', '.join(suggested_techniques)} to lower complexity from {before_level} to {after_level}."
        )

        analyses.append(
            {
                "id": aid,
                "snippet_id": snippet["id"],
                "project_name": snippet["project_name"],
                "class_name": snippet["class_name"],
                "language": snippet["language"],
                "owner_username": snippet["owner_username"],
                "source_code_sha256": snippet["source_code_sha256"],
                "engine_name": engine_name,
                "detected_smells": detected_smells,
                "suggested_techniques": suggested_techniques,
                "smells": smells_embedded,
                "modernization_hint": modernization_hint,
                "modernized_example": primary_rule["modernized_example"],
                "complexity_before": before_level,
                "complexity_after": after_level,
                "complexity_score_before": score_before,
                "complexity_score_after": score_after,
                "created_at": created_at,
                "review_status": review_status,
                "reviewed_by": reviewed_by,
                "reviewed_at": reviewed_at,
                "review_comment": review_comment,
            }
        )

    return analyses


def main() -> None:
    rng = random.Random(RANDOM_SEED)
    base_time = datetime.now(timezone.utc).replace(minute=0, second=0, microsecond=0)
    out_dir = Path(__file__).resolve().parent

    users = build_users(base_time)
    rules = build_rules()
    snippets = build_snippets(users, base_time, rng)
    analyses = build_analyses(users, rules, snippets, base_time, rng)

    outputs = {
        "users.json": users,
        "rules.json": rules,
        "snippets.json": snippets,
        "analyses.json": analyses,
    }
    for filename, payload in outputs.items():
        target = out_dir / filename
        with target.open("w", encoding="utf-8") as fh:
            json.dump(payload, fh, indent=2, ensure_ascii=False)
        print(f"Wrote {len(payload):>4} records -> {target}")


if __name__ == "__main__":
    main()
