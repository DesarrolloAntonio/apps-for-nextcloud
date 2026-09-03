#!/usr/bin/env python3
"""Comprueba las migraciones de Room contra los esquemas exportados, sin device.

    python3 scripts/verifica-migraciones.py

Qué hace, para cada base con migración:

1. Construye una base **v1 de verdad**, con el `createSql` que Room exportó en
   `core/data/schemas/…/1.json` — no una aproximación escrita a mano.
2. Le mete datos que cubren los casos que importan (por ejemplo, un artículo por
   cada valor del enum viejo de News).
3. Ejecuta el **SQL de la migración de verdad**, extraído del fichero Kotlin: si
   alguien cambia la migración y no toca este script, aquí se ve.
4. Compara el resultado con `2.json`: columnas, índices y claves ajenas, y que no
   se haya perdido ni una fila.

Lo que NO cubre y hay que hacer en un device (ver `docs/TESTING_PENDING.md`):

- Que Room **reviente** al subir de versión sin `Migration`. Comprobado a mano el
  2026-09-03 subiendo Notes a v2 sin migración: `IllegalStateException: A migration
  from 1 to 2 was required but not found`. Los datos NO se tocan.
- Que una **bajada** de versión limpie y recree (`fallbackToDestructiveMigrationOnDowngrade`).
  Comprobado el mismo día con News v2→v3→v2: sin crash, `user_version` vuelve a 2 y
  los artículos se vuelven a sincronizar.
"""
import json
import os
import re
import sqlite3
import sys
import tempfile

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ESQUEMAS = os.path.join(RAIZ, "core/data/schemas/com.desarrollodroide.nextcloudapps.data.database.")
FUENTE = os.path.join(RAIZ, "core/data/src/commonMain/kotlin/com/desarrollodroide/nextcloudapps/data/database")

fallos = []


def crea(ruta_db, esquema_json):
    """Crea una base vacía con el `createSql` que exportó Room."""
    s = json.load(open(esquema_json))["database"]
    con = sqlite3.connect(ruta_db)
    con.execute("PRAGMA foreign_keys=ON")
    for e in s["entities"]:
        con.execute(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
        for indice in e.get("indices", []):
            con.execute(indice["createSql"].replace("${TABLE_NAME}", e["tableName"]))
    con.commit()
    return con


def inserta(con, tabla, valores):
    """Inserta rellenando lo que no se pase: 0 si la columna es NOT NULL, NULL si no."""
    info = list(con.execute(f"PRAGMA table_info(`{tabla}`)"))
    columnas = [r[1] for r in info]
    obligatoria = {r[1]: r[3] for r in info}
    for c in columnas:
        valores.setdefault(c, 0 if obligatoria[c] else None)
    ks = ",".join(f"`{c}`" for c in columnas)
    qs = ",".join("?" for _ in columnas)
    con.execute(f"INSERT INTO `{tabla}` ({ks}) VALUES ({qs})", [valores[c] for c in columnas])


def sql_de_la_migracion(fichero, nombre):
    """Saca las sentencias de un `val X: Migration = …` del Kotlin, concatenaciones incluidas."""
    src = open(os.path.join(FUENTE, fichero)).read()
    bloque = src[src.index(f"val {nombre}"):]
    bloque = bloque[:bloque.index("\n}\n")]
    sentencias = []
    for m in re.finditer(r'execSQL\(\s*(".*?")\s*\)', bloque, re.S):
        partes = re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
        sentencias.append("".join(partes).replace('\\"', '"'))
    return sentencias


def comprueba(titulo, condicion, detalle=""):
    print(f"  {'✅' if condicion else '❌'} {titulo}{'' if condicion else '  ' + detalle}")
    if not condicion:
        fallos.append(titulo)


def compara_con_esquema(con, esquema_json, tabla):
    ent = [e for e in json.load(open(esquema_json))["database"]["entities"] if e["tableName"] == tabla][0]
    esperadas = sorted(f["columnName"] for f in ent["fields"])
    reales = sorted(r[1] for r in con.execute(f"PRAGMA table_info(`{tabla}`)"))
    comprueba(f"columnas de `{tabla}` == esquema declarado", esperadas == reales,
              f"faltan {set(esperadas) - set(reales)} / sobran {set(reales) - set(esperadas)}")
    idx_esp = sorted(i["name"] for i in ent.get("indices", []))
    idx_real = sorted(r[1] for r in con.execute(f"PRAGMA index_list(`{tabla}`)") if not r[1].startswith("sqlite_"))
    comprueba(f"índices de `{tabla}` == esquema declarado", idx_esp == idx_real,
              f"faltan {set(idx_esp) - set(idx_real)} / sobran {set(idx_real) - set(idx_esp)}")


def news():
    print("News 1 → 2  (recrea `news_items` entera: es la de riesgo)")
    with tempfile.TemporaryDirectory() as d:
        con = crea(os.path.join(d, "news.db"), ESQUEMAS + "NewsDatabase/1.json")
        inserta(con, "news_feeds", {"id": 1, "url": "u", "title": "Feed", "accountId": "acc"})
        # Un artículo por cada valor del enum viejo: es lo que la migración reparte en dos columnas.
        viejos = ["SYNCED", "PENDING_READ", "PENDING_UNREAD", "PENDING_STAR", "PENDING_UNSTAR"]
        for i, estado in enumerate(viejos, start=1):
            inserta(con, "news_items", {"id": i, "guid": f"g{i}", "guidHash": f"h{i}", "title": f"T{i}",
                                        "feedId": 1, "unread": 1, "accountId": "acc", "syncStatus": estado})
        con.commit()
        antes = con.execute("select count(*) from news_items").fetchone()[0]

        for s in sql_de_la_migracion("NewsDatabaseFactory.kt", "NEWS_MIGRATION_1_2"):
            con.execute(s)
        con.commit()

        comprueba("no se pierde ningún artículo",
                  con.execute("select count(*) from news_items").fetchone()[0] == antes)
        esperado = {1: ("SYNCED", "SYNCED"), 2: ("PENDING_READ", "SYNCED"), 3: ("PENDING_UNREAD", "SYNCED"),
                    4: ("SYNCED", "PENDING_STAR"), 5: ("SYNCED", "PENDING_UNSTAR")}
        real = {r[0]: (r[1], r[2]) for r in con.execute("select id, readSyncStatus, starSyncStatus from news_items")}
        comprueba("cada pendiente cae en SU columna", esperado == real, f"{real}")
        compara_con_esquema(con, ESQUEMAS + "NewsDatabase/2.json", "news_items")
        comprueba("la clave ajena a `news_feeds` sobrevive",
                  bool(list(con.execute("PRAGMA foreign_key_list(news_items)"))))
        con.close()


def deck():
    print("Deck 1 → 2  (añade `referenceData` a `cards`)")
    with tempfile.TemporaryDirectory() as d:
        con = crea(os.path.join(d, "deck.db"), ESQUEMAS + "DeckDatabase/1.json")
        inserta(con, "boards", {"id": 1, "title": "B", "color": "0082c9", "accountId": "acc"})
        inserta(con, "stacks", {"id": 10, "title": "S", "boardId": 1, "accountId": "acc"})
        inserta(con, "cards", {"id": 100, "title": "C", "stackId": 10, "accountId": "acc"})
        inserta(con, "labels", {"id": 90, "title": "L", "color": "CC317C", "boardId": 1})
        inserta(con, "card_label_cross_ref", {"cardId": 100, "labelId": 90})
        con.commit()
        tablas = ["boards", "stacks", "cards", "labels", "card_label_cross_ref"]
        antes = {t: con.execute(f"select count(*) from `{t}`").fetchone()[0] for t in tablas}

        for s in sql_de_la_migracion("DeckDatabaseFactory.kt", "DECK_MIGRATION_1_2"):
            con.execute(s)
        con.commit()

        despues = {t: con.execute(f"select count(*) from `{t}`").fetchone()[0] for t in tablas}
        comprueba("no se pierde ninguna fila (ni por CASCADE)", antes == despues, f"{antes} → {despues}")
        comprueba("`referenceData` sale NULL en las tarjetas que ya estaban",
                  con.execute("select referenceData from cards where id=100").fetchone()[0] is None)
        compara_con_esquema(con, ESQUEMAS + "DeckDatabase/2.json", "cards")
        con.close()


if __name__ == "__main__":
    news()
    deck()
    print()
    if fallos:
        print(f"❌ {len(fallos)} comprobación(es) fallida(s)")
        sys.exit(1)
    print("✅ todo correcto")
