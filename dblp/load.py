#!/usr/bin/env python3
"""Load the CSVs written by DblpExport.java into DuckDB.

Rows are identified by DBLP key in the CSVs; numeric IDs are assigned here
by ordering on the key, so they are stable for a given snapshot.
"""
import argparse
import os

import duckdb

parser = argparse.ArgumentParser()
parser.add_argument('--input-dir', default='export', help='directory with the CSVs from DblpExport.java')
parser.add_argument('--output', default='dblp.duckdb', help='DuckDB database to create')
args = parser.parse_args()

def csv(name):
    path = os.path.join(args.input_dir, name)
    return f"read_csv('{path}', header=true, quote='\"', escape='\"', all_varchar=true)"

with duckdb.connect(args.output) as conn:
    conn.execute(f"""
        CREATE OR REPLACE TABLE Publication AS
        SELECT
            (row_number() OVER (ORDER BY key))::BIGINT AS publication_id,
            key::TEXT AS key,
            title::TEXT AS title,
        FROM {csv('publication.csv')};

        CREATE OR REPLACE TABLE Person AS
        SELECT
            (row_number() OVER (ORDER BY key))::BIGINT AS person_id,
            name::TEXT AS name,
            key::TEXT AS key,
        FROM {csv('person.csv')};

        CREATE OR REPLACE TABLE HasAuthor AS
        SELECT DISTINCT pub.publication_id, p.person_id
        FROM {csv('has_author.csv')} a
        JOIN Person p ON p.key = a.person_key
        JOIN Publication pub ON pub.key = a.publication_key;
    """)

    # Sanity checks
    [(raw_authorships,)] = conn.execute(f"SELECT count(*) FROM {csv('has_author.csv')}").fetchall()
    [(dup_pub,)] = conn.execute("SELECT count(*) - count(DISTINCT key) FROM Publication").fetchall()
    [(dup_person,)] = conn.execute("SELECT count(*) - count(DISTINCT key) FROM Person").fetchall()
    [(dangling,)] = conn.execute(f"""
        SELECT count(*)
        FROM {csv('has_author.csv')} a
        ANTI JOIN Person p ON p.key = a.person_key
    """).fetchall()
    dangling += conn.execute(f"""
        SELECT count(*)
        FROM {csv('has_author.csv')} a
        ANTI JOIN Publication pub ON pub.key = a.publication_key
    """).fetchall()[0][0]
    assert dup_pub == 0, f"{dup_pub} duplicate publication keys"
    assert dup_person == 0, f"{dup_person} duplicate person keys"
    assert dangling == 0, f"{dangling} authorship rows reference unknown keys"

    for table in ['Publication', 'Person', 'HasAuthor']:
        [(count,)] = conn.execute(f"SELECT count(*) FROM {table}").fetchall()
        print(f"{table}: {count} rows")
    print(f"Dropped {raw_authorships - conn.execute('SELECT count(*) FROM HasAuthor').fetchall()[0][0]} duplicate authorships")
