#!/usr/bin/env python3
"""
RefactorLab Polyglot NoSQL Loader.

Loads generated JSON files (nosql/data/*.json) into all four NoSQL databases:
  1. MongoDB 7 (3-member replica set rs0, writeConcern=majority)
  2. Apache Cassandra 4.1 (3-node ring, RF=3, prepared statements, QUORUM)
  3. Riak KV 2.2.3 (3-node Dynamo ring, n_val=3, HTTP API on :8098)
  4. Neo4j 5 Community (property graph, constraints + UNWIND batches)

Usage:
    python nosql/load/load_all.py
    python nosql/load/load_all.py --only mongo
    python nosql/load/load_all.py --only cassandra
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
import time
from collections import Counter
from datetime import datetime
from pathlib import Path
from typing import Any

import requests
from cassandra import ConsistencyLevel
from cassandra.cluster import Cluster
from neo4j import GraphDatabase
from pymongo import ASCENDING, DESCENDING, MongoClient, WriteConcern


DATA_DIR = Path(__file__).resolve().parent.parent / "data"

MONGO_URI = os.getenv("MONGO_URI", "mongodb://localhost:27017/?directConnection=true")
CASSANDRA_HOSTS = os.getenv("CASSANDRA_HOSTS", "127.0.0.1").split(",")
CASSANDRA_PORT = int(os.getenv("CASSANDRA_PORT", "9042"))
RIAK_BASE_URL = os.getenv("RIAK_BASE_URL", "http://localhost:8098").rstrip("/")
NEO4J_URI = os.getenv("NEO4J_URI", "bolt://localhost:7687")
NEO4J_USER = os.getenv("NEO4J_USER", "neo4j")
NEO4J_PASS = os.getenv("NEO4J_PASS", "refactorlab123")


def parse_iso(ts: str | None) -> datetime | None:
    if not ts:
        return None
    return datetime.fromisoformat(ts.replace("Z", "+00:00"))


def load_json_dataset() -> tuple[list[dict], list[dict], list[dict], list[dict]]:
    required = ["users.json", "rules.json", "snippets.json", "analyses.json"]
    missing = [name for name in required if not (DATA_DIR / name).exists()]
    if missing:
        raise FileNotFoundError(
            f"Missing data files in {DATA_DIR}: {missing}. "
            "Run `python nosql/data/generate_data.py` first."
        )
    users = json.loads((DATA_DIR / "users.json").read_text(encoding="utf-8"))
    rules = json.loads((DATA_DIR / "rules.json").read_text(encoding="utf-8"))
    snippets = json.loads((DATA_DIR / "snippets.json").read_text(encoding="utf-8"))
    analyses = json.loads((DATA_DIR / "analyses.json").read_text(encoding="utf-8"))
    return users, rules, snippets, analyses


# =============================================================================
# 1. MongoDB 7 (Replica Set rs0, writeConcern=majority)
# =============================================================================
def load_mongodb(
    users: list[dict],
    rules: list[dict],
    snippets: list[dict],
    analyses: list[dict],
) -> None:
    print("\n[1/4] Loading MongoDB (db=refactorlab, writeConcern=majority)...")
    t0 = time.perf_counter()

    client = MongoClient(MONGO_URI, serverSelectionTimeoutMS=15000)
    try:
        # Verify replica set connectivity
        hello = client.admin.command("hello")
        print(f"      Connected: setName={hello.get('setName')}, primary={hello.get('primary')}")

        wc_majority = WriteConcern(w="majority", wtimeout=10000)
        db = client.get_database("refactorlab", write_concern=wc_majority)

        # Clean existing collections for idempotent loads
        for col_name in ("users", "rules", "snippets", "analyses"):
            db.get_collection(col_name, write_concern=wc_majority).drop()

        # Users
        users_col = db.get_collection("users", write_concern=wc_majority)
        user_docs = [{**u, "created_at": parse_iso(u["created_at"])} for u in users]
        users_col.insert_many(user_docs)
        users_col.create_index([("username", ASCENDING)], unique=True)
        users_col.create_index([("primary_role", ASCENDING)])

        # Rules
        rules_col = db.get_collection("rules", write_concern=wc_majority)
        rules_col.insert_many([dict(r) for r in rules])  # kopya: _id eklenmesi Riak/Neo4j verisini bozmasin
        rules_col.create_index([("smell_name", ASCENDING)], unique=True)
        rules_col.create_index([("slug", ASCENDING)], unique=True)
        rules_col.create_index([("category", ASCENDING)])

        # Snippets
        snippets_col = db.get_collection("snippets", write_concern=wc_majority)
        snippet_docs = [{**s, "created_at": parse_iso(s["created_at"])} for s in snippets]
        snippets_col.insert_many(snippet_docs)
        snippets_col.create_index([("id", ASCENDING)], unique=True)
        snippets_col.create_index([("project_name", ASCENDING), ("class_name", ASCENDING)])
        snippets_col.create_index([("owner_username", ASCENDING)])
        snippets_col.create_index([("source_code_sha256", ASCENDING)])

        # Analyses (document-centric: embedded smells array + embedded snippet subdoc)
        snippet_by_id = {s["id"]: s for s in snippets}
        analyses_col = db.get_collection("analyses", write_concern=wc_majority)
        analysis_docs = []
        for a in analyses:
            sn = snippet_by_id[a["snippet_id"]]
            analysis_docs.append(
                {
                    "id": a["id"],
                    "project_name": a["project_name"],
                    "class_name": a["class_name"],
                    "engine_name": a["engine_name"],
                    "detected_smells": a["detected_smells"],
                    "suggested_techniques": a["suggested_techniques"],
                    "smells": a["smells"],
                    "snippet": {
                        "snippet_id": sn["id"],
                        "title": sn["title"],
                        "language": sn["language"],
                        "project_name": sn["project_name"],
                        "class_name": sn["class_name"],
                        "owner_username": sn["owner_username"],
                        "complexity_level": sn["complexity_level"],
                        "bottleneck_type": sn["bottleneck_type"],
                        "source_code_sha256": sn["source_code_sha256"],
                    },
                    "modernization_hint": a["modernization_hint"],
                    "modernized_example": a["modernized_example"],
                    "complexity_before": a["complexity_before"],
                    "complexity_after": a["complexity_after"],
                    "complexity_score_before": a["complexity_score_before"],
                    "complexity_score_after": a["complexity_score_after"],
                    "created_at": parse_iso(a["created_at"]),
                    "review_status": a["review_status"],
                    "reviewed_by": a["reviewed_by"],
                    "reviewed_at": parse_iso(a["reviewed_at"]),
                    "review_comment": a["review_comment"],
                }
            )
        analyses_col.insert_many(analysis_docs)
        analyses_col.create_index([("id", ASCENDING)], unique=True)
        analyses_col.create_index([("project_name", ASCENDING), ("created_at", DESCENDING)])
        analyses_col.create_index([("review_status", ASCENDING), ("created_at", DESCENDING)])
        analyses_col.create_index([("reviewed_by", ASCENDING), ("review_status", ASCENDING)])
        analyses_col.create_index([("smells.smell_name", ASCENDING)])
        analyses_col.create_index([("created_at", DESCENDING)])

        print(
            f"      Done in {time.perf_counter() - t0:.2f}s -> "
            f"users={len(user_docs)}, rules={len(rules)}, "
            f"snippets={len(snippet_docs)}, analyses={len(analysis_docs)}"
        )
    finally:
        client.close()


# =============================================================================
# 2. Apache Cassandra 4.1 (NetworkTopologyStrategy datacenter1:3, QUORUM)
# =============================================================================
def load_cassandra(analyses: list[dict]) -> None:
    print("\n[2/4] Loading Cassandra (keyspace=refactorlab, RF=3, consistency=QUORUM)...")
    t0 = time.perf_counter()

    cluster = Cluster(contact_points=CASSANDRA_HOSTS, port=CASSANDRA_PORT)
    session = cluster.connect()
    try:
        peers = list(session.execute("SELECT peer, data_center FROM system.peers"))
        print(f"      Connected to Cassandra ring (peers visible: {len(peers)}, total nodes: {len(peers) + 1})")

        session.execute(
            """
            CREATE KEYSPACE IF NOT EXISTS refactorlab
            WITH replication = {'class': 'NetworkTopologyStrategy', 'datacenter1': 3}
            AND durable_writes = true
            """
        )
        session.set_keyspace("refactorlab")

        # Query-first table 1: project timeline
        session.execute(
            """
            CREATE TABLE IF NOT EXISTS analyses_by_project (
                project text,
                created_at timestamp,
                id int,
                snippet_id int,
                class_name text,
                language text,
                owner_username text,
                engine_name text,
                detected_smells list<text>,
                suggested_techniques list<text>,
                complexity_before text,
                complexity_after text,
                complexity_score_before int,
                complexity_score_after int,
                review_status text,
                reviewed_by text,
                PRIMARY KEY ((project), created_at, id)
            ) WITH CLUSTERING ORDER BY (created_at DESC, id DESC)
            """
        )

        # Query-first table 2: review approval queue
        session.execute(
            """
            CREATE TABLE IF NOT EXISTS analyses_by_reviewer_status (
                review_status text,
                created_at timestamp,
                id int,
                reviewed_by text,
                project text,
                class_name text,
                engine_name text,
                detected_smells list<text>,
                review_comment text,
                PRIMARY KEY ((review_status), created_at, id)
            ) WITH CLUSTERING ORDER BY (created_at DESC, id DESC)
            """
        )

        # Query-first table 3: daily smell counters
        session.execute(
            """
            CREATE TABLE IF NOT EXISTS smell_counts_by_day (
                smell text,
                day date,
                occurrences counter,
                PRIMARY KEY ((smell), day)
            ) WITH CLUSTERING ORDER BY (day DESC)
            """
        )

        for tbl in ("analyses_by_project", "analyses_by_reviewer_status", "smell_counts_by_day"):
            session.execute(f"TRUNCATE refactorlab.{tbl}")

        ins_project = session.prepare(
            """
            INSERT INTO analyses_by_project (
                project, created_at, id, snippet_id, class_name, language,
                owner_username, engine_name, detected_smells, suggested_techniques,
                complexity_before, complexity_after, complexity_score_before,
                complexity_score_after, review_status, reviewed_by
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """
        )
        ins_project.consistency_level = ConsistencyLevel.QUORUM

        ins_status = session.prepare(
            """
            INSERT INTO analyses_by_reviewer_status (
                review_status, created_at, id, reviewed_by, project,
                class_name, engine_name, detected_smells, review_comment
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """
        )
        ins_status.consistency_level = ConsistencyLevel.QUORUM

        upd_counter = session.prepare(
            """
            UPDATE smell_counts_by_day
            SET occurrences = occurrences + ?
            WHERE smell = ? AND day = ?
            """
        )
        upd_counter.consistency_level = ConsistencyLevel.QUORUM

        daily_smell_counts: Counter[tuple[str, Any]] = Counter()

        for a in analyses:
            created_dt = parse_iso(a["created_at"])
            session.execute(
                ins_project,
                (
                    a["project_name"],
                    created_dt,
                    a["id"],
                    a["snippet_id"],
                    a["class_name"],
                    a["language"],
                    a["owner_username"],
                    a["engine_name"],
                    a["detected_smells"],
                    a["suggested_techniques"],
                    a["complexity_before"],
                    a["complexity_after"],
                    a["complexity_score_before"],
                    a["complexity_score_after"],
                    a["review_status"],
                    a["reviewed_by"],
                ),
            )
            session.execute(
                ins_status,
                (
                    a["review_status"],
                    created_dt,
                    a["id"],
                    a["reviewed_by"],
                    a["project_name"],
                    a["class_name"],
                    a["engine_name"],
                    a["detected_smells"],
                    a["review_comment"],
                ),
            )
            day_val = created_dt.date()
            for smell in a["detected_smells"]:
                daily_smell_counts[(smell, day_val)] += 1

        for (smell, day_val), inc in daily_smell_counts.items():
            session.execute(upd_counter, (inc, smell, day_val))

        print(
            f"      Done in {time.perf_counter() - t0:.2f}s -> "
            f"analyses_by_project={len(analyses)}, "
            f"analyses_by_reviewer_status={len(analyses)}, "
            f"smell_counts_by_day={len(daily_smell_counts)} daily buckets"
        )
    finally:
        cluster.shutdown()


# =============================================================================
# 3. Riak KV 2.2.3 (HTTP API :8098, n_val=3)
# =============================================================================
def load_riak(
    users: list[dict],
    rules: list[dict],
    snippets: list[dict],
    analyses: list[dict],
) -> None:
    print(f"\n[3/4] Loading Riak KV ({RIAK_BASE_URL}, n_val=3, quorum w=2)...")
    t0 = time.perf_counter()

    http = requests.Session()
    http.headers.update({"Content-Type": "application/json"})

    ping = http.get(f"{RIAK_BASE_URL}/ping", timeout=10)
    ping.raise_for_status()
    stats = http.get(f"{RIAK_BASE_URL}/stats", timeout=10).json()
    print(
        f"      Connected: node={stats.get('nodename')}, "
        f"ring_members={stats.get('ring_members')}"
    )

    # Note: Riak defaults to n_val=3; explicitly enforce n_val=3 on all 3 buckets
    for bucket in ("analysis_cache", "user_sessions", "rules"):
        resp = http.put(
            f"{RIAK_BASE_URL}/buckets/{bucket}/props",
            json={"props": {"n_val": 3, "allow_mult": False}},
            timeout=10,
        )
        resp.raise_for_status()

    # Bucket 1: analysis_cache (key = sha256 of snippet source code -> latest analysis JSON)
    latest_by_sha: dict[str, dict] = {}
    for a in analyses:
        sha = a["source_code_sha256"]
        prev = latest_by_sha.get(sha)
        if prev is None or a["created_at"] > prev["created_at"]:
            latest_by_sha[sha] = a

    snippet_by_sha = {s["source_code_sha256"]: s for s in snippets}
    for sha, a in latest_by_sha.items():
        sn = snippet_by_sha[sha]
        cache_entry = {
            "cache_key_sha256": sha,
            "analysis_id": a["id"],
            "snippet_id": sn["id"],
            "project_name": a["project_name"],
            "class_name": a["class_name"],
            "language": a["language"],
            "engine_name": a["engine_name"],
            "detected_smells": a["detected_smells"],
            "suggested_techniques": a["suggested_techniques"],
            "complexity_before": a["complexity_before"],
            "complexity_after": a["complexity_after"],
            "review_status": a["review_status"],
            "reviewed_by": a["reviewed_by"],
            "cached_at": a["created_at"],
        }
        r = http.put(
            f"{RIAK_BASE_URL}/buckets/analysis_cache/keys/{sha}?w=2&dw=2",
            json=cache_entry,
            timeout=10,
        )
        r.raise_for_status()

    # Bucket 2: user_sessions (key = username)
    for u in users:
        session_token = hashlib.sha256(f"refactorlab:{u['username']}:2026".encode()).hexdigest()[:32]
        session_doc = {
            "username": u["username"],
            "full_name": u["full_name"],
            "roles": u["roles"],
            "team": u["team"],
            "session_token": session_token,
            "preferred_engine": "GEMINI" if u["id"] % 2 == 0 else "RULE",
            "active": True,
        }
        r = http.put(
            f"{RIAK_BASE_URL}/buckets/user_sessions/keys/{u['username']}?w=2&dw=2",
            json=session_doc,
            timeout=10,
        )
        r.raise_for_status()

    # Bucket 3: rules (key = smell slug)
    for rule in rules:
        r = http.put(
            f"{RIAK_BASE_URL}/buckets/rules/keys/{rule['slug']}?w=2&dw=2",
            json=rule,
            timeout=10,
        )
        r.raise_for_status()

    print(
        f"      Done in {time.perf_counter() - t0:.2f}s -> "
        f"analysis_cache={len(latest_by_sha)}, user_sessions={len(users)}, rules={len(rules)}"
    )


# =============================================================================
# 4. Neo4j 5 Community (Constraints + UNWIND Batch Loading)
# =============================================================================
def load_neo4j(
    users: list[dict],
    rules: list[dict],
    snippets: list[dict],
    analyses: list[dict],
) -> None:
    print(f"\n[4/4] Loading Neo4j ({NEO4J_URI}, constraints + UNWIND batches)...")
    t0 = time.perf_counter()

    driver = GraphDatabase.driver(NEO4J_URI, auth=(NEO4J_USER, NEO4J_PASS))
    try:
        driver.verify_connectivity()
        with driver.session() as session:
            # 1. Constraints first
            constraints = [
                "CREATE CONSTRAINT user_username_uniq IF NOT EXISTS FOR (u:User) REQUIRE u.username IS UNIQUE",
                "CREATE CONSTRAINT project_name_uniq IF NOT EXISTS FOR (p:Project) REQUIRE p.name IS UNIQUE",
                "CREATE CONSTRAINT class_fqn_uniq IF NOT EXISTS FOR (c:Class) REQUIRE c.fqn IS UNIQUE",
                "CREATE CONSTRAINT snippet_id_uniq IF NOT EXISTS FOR (s:Snippet) REQUIRE s.id IS UNIQUE",
                "CREATE CONSTRAINT analysis_id_uniq IF NOT EXISTS FOR (a:Analysis) REQUIRE a.id IS UNIQUE",
                "CREATE CONSTRAINT smell_name_uniq IF NOT EXISTS FOR (sm:Smell) REQUIRE sm.name IS UNIQUE",
                "CREATE CONSTRAINT rule_id_uniq IF NOT EXISTS FOR (r:Rule) REQUIRE r.id IS UNIQUE",
                "CREATE CONSTRAINT technique_name_uniq IF NOT EXISTS FOR (t:Technique) REQUIRE t.name IS UNIQUE",
            ]
            for cypher in constraints:
                session.run(cypher)

            # Clear previous graph data for idempotent runs
            session.run("MATCH (n) DETACH DELETE n")

            # 2. Users
            session.run(
                """
                UNWIND $rows AS row
                MERGE (u:User {username: row.username})
                SET u.id = row.id,
                    u.full_name = row.full_name,
                    u.email = row.email,
                    u.primary_role = row.primary_role,
                    u.roles = row.roles,
                    u.team = row.team
                """,
                rows=users,
            )

            # 3. Rules, Smells, Techniques + FIXED_BY + USES_TECHNIQUE
            session.run(
                """
                UNWIND $rows AS row
                MERGE (sm:Smell {name: row.smell_name})
                SET sm.slug = row.slug,
                    sm.category = row.category,
                    sm.severity = row.severity
                MERGE (r:Rule {id: row.id})
                SET r.smell_name = row.smell_name,
                    r.category = row.category,
                    r.description = row.description,
                    r.language_scope = row.language_scope
                MERGE (t:Technique {name: row.technique})
                MERGE (sm)-[:FIXED_BY]->(r)
                MERGE (r)-[:USES_TECHNIQUE]->(t)
                """,
                rows=rules,
            )

            # 4. Projects, Classes, Snippets + OWNS, IN_PROJECT, OF_CLASS
            snippet_rows = [
                {
                    **s,
                    "class_fqn": f"{s['project_name']}.{s['class_name']}",
                }
                for s in snippets
            ]
            session.run(
                """
                UNWIND $rows AS row
                MERGE (p:Project {name: row.project_name})
                MERGE (c:Class {fqn: row.class_fqn})
                SET c.name = row.class_name,
                    c.project_name = row.project_name
                MERGE (c)-[:IN_PROJECT]->(p)
                MERGE (sn:Snippet {id: row.id})
                SET sn.title = row.title,
                    sn.language = row.language,
                    sn.complexity_level = row.complexity_level,
                    sn.bottleneck_type = row.bottleneck_type,
                    sn.source_code_sha256 = row.source_code_sha256,
                    sn.created_at = datetime(row.created_at)
                WITH row, p, c, sn
                MATCH (u:User {username: row.owner_username})
                MERGE (u)-[:OWNS]->(sn)
                MERGE (sn)-[:IN_PROJECT]->(p)
                MERGE (sn)-[:OF_CLASS]->(c)
                """,
                rows=snippet_rows,
            )

            # 5. Analyses + ANALYZED_BY + DETECTED + REVIEWED (batched in chunks of 300)
            batch_size = 300
            for start in range(0, len(analyses), batch_size):
                chunk = analyses[start : start + batch_size]
                session.run(
                    """
                    UNWIND $rows AS row
                    MERGE (a:Analysis {id: row.id})
                    SET a.engine_name = row.engine_name,
                        a.review_status = row.review_status,
                        a.complexity_before = row.complexity_before,
                        a.complexity_after = row.complexity_after,
                        a.complexity_score_before = row.complexity_score_before,
                        a.complexity_score_after = row.complexity_score_after,
                        a.created_at = datetime(row.created_at)
                    WITH row, a
                    MATCH (sn:Snippet {id: row.snippet_id})
                    MERGE (sn)-[:ANALYZED_BY]->(a)
                    WITH row, a
                    UNWIND row.detected_smells AS smell_name
                    MATCH (sm:Smell {name: smell_name})
                    MERGE (a)-[:DETECTED]->(sm)
                    """,
                    rows=chunk,
                )

                reviewed_chunk = [row for row in chunk if row["reviewed_by"]]
                if reviewed_chunk:
                    session.run(
                        """
                        UNWIND $rows AS row
                        MATCH (rev:User {username: row.reviewed_by})
                        MATCH (a:Analysis {id: row.id})
                        MERGE (rev)-[rel:REVIEWED]->(a)
                        SET rel.status = row.review_status,
                            rel.reviewed_at = datetime(row.reviewed_at),
                            rel.comment = row.review_comment
                        """,
                        rows=reviewed_chunk,
                    )

            counts = session.run(
                """
                MATCH (n)
                WITH count(n) AS nodes
                MATCH ()-[r]->()
                RETURN nodes, count(r) AS rels
                """
            ).single()
            print(
                f"      Done in {time.perf_counter() - t0:.2f}s -> "
                f"nodes={counts['nodes']}, relationships={counts['rels']}"
            )
    finally:
        driver.close()


def main() -> None:
    parser = argparse.ArgumentParser(description="Load RefactorLab dataset into all 4 NoSQL DBs.")
    parser.add_argument(
        "--only",
        choices=["all", "mongo", "cassandra", "riak", "neo4j"],
        default="all",
        help="Target database to load (default: all)",
    )
    args = parser.parse_args()

    users, rules, snippets, analyses = load_json_dataset()
    print(
        f"Loaded JSON dataset from {DATA_DIR}: "
        f"{len(users)} users, {len(rules)} rules, {len(snippets)} snippets, {len(analyses)} analyses."
    )

    if args.only in ("all", "mongo"):
        load_mongodb(users, rules, snippets, analyses)
    if args.only in ("all", "cassandra"):
        load_cassandra(analyses)
    if args.only in ("all", "riak"):
        load_riak(users, rules, snippets, analyses)
    if args.only in ("all", "neo4j"):
        load_neo4j(users, rules, snippets, analyses)

    print("\nAll requested NoSQL loads completed successfully.")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"\nERROR: {exc}", file=sys.stderr)
        sys.exit(1)
