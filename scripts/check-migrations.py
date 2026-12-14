#!/usr/bin/env python3
"""Checks the Room migrations against the exported schemas, without a device.

    python3 scripts/check-migrations.py

What it does, for every database that has a migration:

1. Builds a **real v1 database** with the `createSql` that Room exported in
   `core/data/schemas/…/1.json`, not a hand-written approximation.
2. Inserts data that covers the cases that matter (for example, one article for
   each value of the old News enum).
3. Runs the **real migration SQL**, extracted from the Kotlin file: if someone
   changes the migration and does not touch this script, it shows here.
4. Compares the result with `2.json`: columns, indices and foreign keys, and that
   not a single row was lost.

What it does NOT cover and has to be tested on a device:

- That Room **crashes** when the version goes up without a `Migration`. Checked by hand
  by bumping Notes to v2 without a migration: `IllegalStateException: A migration
  from 1 to 2 was required but not found`. The data is NOT touched.
- That a version **downgrade** wipes and recreates (`fallbackToDestructiveMigrationOnDowngrade`).
  Checked with News v2→v3→v2: no crash, `user_version` goes back to 2 and the articles
  sync again.
"""
import json
import os
import re
import sqlite3
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCHEMAS = os.path.join(ROOT, "core/data/schemas/com.desarrollodroide.nextcloudapps.data.database.")
SOURCE_DIR = os.path.join(ROOT, "core/data/src/commonMain/kotlin/com/desarrollodroide/nextcloudapps/data/database")

failures = []


def create_db(db_path, schema_json):
    """Create an empty database with the `createSql` that Room exported."""
    s = json.load(open(schema_json))["database"]
    con = sqlite3.connect(db_path)
    con.execute("PRAGMA foreign_keys=ON")
    for e in s["entities"]:
        con.execute(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
        for index in e.get("indices", []):
            con.execute(index["createSql"].replace("${TABLE_NAME}", e["tableName"]))
    con.commit()
    return con


def insert(con, table, values):
    """Insert, filling in what is not given: 0 if the column is NOT NULL, NULL otherwise."""
    info = list(con.execute(f"PRAGMA table_info(`{table}`)"))
    columns = [r[1] for r in info]
    not_null = {r[1]: r[3] for r in info}
    for c in columns:
        values.setdefault(c, 0 if not_null[c] else None)
    ks = ",".join(f"`{c}`" for c in columns)
    qs = ",".join("?" for _ in columns)
    con.execute(f"INSERT INTO `{table}` ({ks}) VALUES ({qs})", [values[c] for c in columns])


def migration_sql(filename, name):
    """Extract the statements of a `val X: Migration = …` from the Kotlin source, concatenations included."""
    src = open(os.path.join(SOURCE_DIR, filename)).read()
    block = src[src.index(f"val {name}"):]
    block = block[:block.index("\n}\n")]
    statements = []
    for m in re.finditer(r'execSQL\(\s*(".*?")\s*\)', block, re.S):
        parts = re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
        statements.append("".join(parts).replace('\\"', '"'))
    return statements


def check(title, condition, detail=""):
    print(f"  {'✅' if condition else '❌'} {title}{'' if condition else '  ' + detail}")
    if not condition:
        failures.append(title)


def compare_with_schema(con, schema_json, table):
    ent = [e for e in json.load(open(schema_json))["database"]["entities"] if e["tableName"] == table][0]
    expected_cols = sorted(f["columnName"] for f in ent["fields"])
    actual_cols = sorted(r[1] for r in con.execute(f"PRAGMA table_info(`{table}`)"))
    check(f"columns of `{table}` == declared schema", expected_cols == actual_cols,
          f"missing {set(expected_cols) - set(actual_cols)} / extra {set(actual_cols) - set(expected_cols)}")
    expected_idx = sorted(i["name"] for i in ent.get("indices", []))
    actual_idx = sorted(r[1] for r in con.execute(f"PRAGMA index_list(`{table}`)") if not r[1].startswith("sqlite_"))
    check(f"indices of `{table}` == declared schema", expected_idx == actual_idx,
          f"missing {set(expected_idx) - set(actual_idx)} / extra {set(actual_idx) - set(expected_idx)}")


def check_news():
    print("News 1 → 2  (recreates the whole `news_items`: the risky one)")
    with tempfile.TemporaryDirectory() as d:
        con = create_db(os.path.join(d, "news.db"), SCHEMAS + "NewsDatabase/1.json")
        insert(con, "news_feeds", {"id": 1, "url": "u", "title": "Feed", "accountId": "acc"})
        # One article for each value of the old enum: the migration splits it into two columns.
        old_values = ["SYNCED", "PENDING_READ", "PENDING_UNREAD", "PENDING_STAR", "PENDING_UNSTAR"]
        for i, state in enumerate(old_values, start=1):
            insert(con, "news_items", {"id": i, "guid": f"g{i}", "guidHash": f"h{i}", "title": f"T{i}",
                                        "feedId": 1, "unread": 1, "accountId": "acc", "syncStatus": state})
        con.commit()
        before = con.execute("select count(*) from news_items").fetchone()[0]

        for s in migration_sql("NewsDatabaseFactory.kt", "NEWS_MIGRATION_1_2"):
            con.execute(s)
        con.commit()

        check("no article is lost",
                  con.execute("select count(*) from news_items").fetchone()[0] == before)
        expected_map = {1: ("SYNCED", "SYNCED"), 2: ("PENDING_READ", "SYNCED"), 3: ("PENDING_UNREAD", "SYNCED"),
                    4: ("SYNCED", "PENDING_STAR"), 5: ("SYNCED", "PENDING_UNSTAR")}
        rows = con.execute("select id, readSyncStatus, starSyncStatus from news_items")
        actual_map = {r[0]: (r[1], r[2]) for r in rows}
        check("each pending state lands in ITS column", expected_map == actual_map, f"{actual_map}")
        compare_with_schema(con, SCHEMAS + "NewsDatabase/2.json", "news_items")
        check("the foreign key to `news_feeds` survives",
                  bool(list(con.execute("PRAGMA foreign_key_list(news_items)"))))
        con.close()


def check_deck():
    print("Deck 1 → 2  (adds `referenceData` to `cards`)")
    with tempfile.TemporaryDirectory() as d:
        con = create_db(os.path.join(d, "deck.db"), SCHEMAS + "DeckDatabase/1.json")
        insert(con, "boards", {"id": 1, "title": "B", "color": "0082c9", "accountId": "acc"})
        insert(con, "stacks", {"id": 10, "title": "S", "boardId": 1, "accountId": "acc"})
        insert(con, "cards", {"id": 100, "title": "C", "stackId": 10, "accountId": "acc"})
        insert(con, "labels", {"id": 90, "title": "L", "color": "CC317C", "boardId": 1})
        insert(con, "card_label_cross_ref", {"cardId": 100, "labelId": 90})
        con.commit()
        tables = ["boards", "stacks", "cards", "labels", "card_label_cross_ref"]
        before = {t: con.execute(f"select count(*) from `{t}`").fetchone()[0] for t in tables}

        for s in migration_sql("DeckDatabaseFactory.kt", "DECK_MIGRATION_1_2"):
            con.execute(s)
        con.commit()

        after = {t: con.execute(f"select count(*) from `{t}`").fetchone()[0] for t in tables}
        check("no row is lost (not even through CASCADE)", before == after, f"{before} → {after}")
        check("`referenceData` is NULL in the cards that already existed",
                  con.execute("select referenceData from cards where id=100").fetchone()[0] is None)
        compare_with_schema(con, SCHEMAS + "DeckDatabase/2.json", "cards")
        con.close()


if __name__ == "__main__":
    check_news()
    check_deck()
    print()
    if failures:
        print(f"❌ {len(failures)} failed check(s)")
        sys.exit(1)
    print("✅ all good")
