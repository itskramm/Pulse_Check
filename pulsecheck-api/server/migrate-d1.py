"""Reconcile app data using the authenticated Wrangler and Supabase CLIs.

Run from the repository root. Defaults to counts only; --verify compares each row.
--apply upserts D1 rows by ID in one transaction, preserving IDs, password hashes,
and sessions without deleting Supabase-only rows or modifying D1.
"""
import argparse
import json
import os
import re
import subprocess
import tempfile
from decimal import Decimal, InvalidOperation

TABLES = ['users', 'contacts', 'notifications', 'alert_history', 'videos',
          'video_sharing', 'location_updates', 'fcm_tokens', 'verification_codes', 'sessions']


def literal(value):
    if value is None:
        return 'NULL'
    if isinstance(value, (int, float)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def identifier(value):
    return '"' + value.replace('"', '""') + '"'


def normalized(value):
    if isinstance(value, bool):
        return value
    if isinstance(value, (int, float)):
        return Decimal(str(value))
    if isinstance(value, str) and re.fullmatch(r'-?(?:\d+(?:\.\d*)?|\.\d+)', value):
        try:
            return Decimal(value)
        except InvalidOperation:
            pass
    return value


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--apply', action='store_true')
    parser.add_argument('--verify', action='store_true', help='compare D1 rows with the linked Supabase rows')
    parser.add_argument('--table', choices=TABLES, help='limit preview or verification to one table')
    args = parser.parse_args()
    if args.apply and args.verify:
        parser.error('--apply and --verify cannot be used together')
    statements = ['BEGIN;', 'SET search_path TO pulsecheck;']
    mismatches = 0
    for table in ([args.table] if args.table else TABLES):
        result = subprocess.run(['wrangler', 'd1', 'execute', 'pulsecheck-db', '--remote',
                                 '--config', 'pulsecheck-api/wrangler.toml', '--json',
                                 '--command', f'SELECT * FROM {table}'],
                                check=True, capture_output=True, text=True)
        rows = json.loads(result.stdout)[0]['results']
        if args.verify:
            result = subprocess.run(['supabase', 'db', 'query', '--linked', '--output-format', 'json',
                                     f'SELECT * FROM pulsecheck.{table} ORDER BY id'],
                                    check=True, capture_output=True, text=True)
            target_rows = json.loads(result.stdout)['rows']
            source_by_id = {row.get('id'): row for row in rows}
            target_by_id = {row.get('id'): row for row in target_rows}
            different = []
            different_columns = set()
            differences = {}
            swapped_coordinates = 0
            if source_by_id.keys() != target_by_id.keys():
                different.append('IDs')
            for row_id in source_by_id.keys() & target_by_id.keys():
                source, target = source_by_id[row_id], target_by_id[row_id]
                if table == 'location_updates' and all(
                    normalized(source.get(source_key)) == normalized(target.get(target_key))
                    for source_key, target_key in [('latitude', 'longitude'), ('longitude', 'latitude')]
                ):
                    swapped_coordinates += 1
                columns = [key for key in source if key not in target or normalized(source[key]) != normalized(target[key])]
                if columns:
                    different.append(str(row_id))
                    different_columns.update(columns)
                    for key in columns:
                        source_value = normalized(source.get(key))
                        target_value = normalized(target.get(key))
                        category = 'non_numeric'
                        if isinstance(source_value, Decimal) and isinstance(target_value, Decimal):
                            category = 'precision_only' if abs(source_value - target_value) <= Decimal('0.000001') else 'substantive'
                        differences.setdefault(key, {}).setdefault(category, 0)
                        differences[key][category] += 1
            mismatches += len(different)
            coordinate_note = f'; swapped coordinate pairs: {swapped_coordinates}' if table == 'location_updates' else ''
            print(f'{table}: {len(rows)} D1 rows, {len(target_rows)} Supabase rows, '
                  f'{"match" if not different else f"mismatch ({len(different)} rows/IDs; columns: {", ".join(sorted(different_columns))}; classes: {differences}{coordinate_note})"}')
            continue
        print(f'{table}: {len(rows)} rows')
        for row in rows:
            column_names = list(row)
            columns = ','.join(identifier(key) for key in column_names)
            values = ','.join(literal(value) for value in row.values())
            updates = ','.join(f'{identifier(key)}=EXCLUDED.{identifier(key)}' for key in column_names if key != 'id')
            conflict = f' ON CONFLICT ("id") DO UPDATE SET {updates}' if updates else ' ON CONFLICT ("id") DO NOTHING'
            statements.append(f'INSERT INTO pulsecheck.{table} ({columns}) VALUES ({values}){conflict};')
        statements.append(f"SELECT setval(pg_get_serial_sequence('pulsecheck.{table}', 'id'), COALESCE(MAX(id), 1), MAX(id) IS NOT NULL) FROM pulsecheck.{table};")
    statements.append('COMMIT;')
    if args.verify:
        if mismatches:
            raise SystemExit(f'Verification found {mismatches} row or ID mismatches; no data changed.')
        print('All D1 rows match Supabase by ID and source columns. No data changed.')
        return
    if not args.apply:
        print('Preview only. Pause writes to the old API before running --apply.')
        return
    descriptor, path = tempfile.mkstemp(suffix='.sql')
    try:
        with os.fdopen(descriptor, 'w') as output:
            output.write('\n'.join(statements))
        result = subprocess.run(['supabase', 'db', 'query', '--linked', '--file', path], capture_output=True, text=True)
        if result.returncode:
            raise RuntimeError('Migration failed; transaction rolled back. Inspect database schema and CLI connectivity.')
        print('Migration committed. Source D1 data was not modified.')
    finally:
        os.unlink(path)


if __name__ == '__main__':
    main()
