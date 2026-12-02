"""Copy existing accounts/app data using the authenticated Wrangler and Supabase CLIs.

Run from the repository root. Defaults to counts only; --apply copies into empty
target tables in one transaction, preserving IDs, password hashes and sessions.
"""
import argparse
import json
import os
import subprocess
import tempfile

TABLES = ['users', 'contacts', 'notifications', 'alert_history', 'videos',
          'video_sharing', 'location_updates', 'fcm_tokens', 'verification_codes', 'sessions']


def literal(value):
    if value is None:
        return 'NULL'
    if isinstance(value, (int, float)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()
    statements = ['BEGIN;', 'SET search_path TO pulsecheck;']
    for table in TABLES:
        result = subprocess.run(['wrangler', 'd1', 'execute', 'pulsecheck-db', '--remote',
                                 '--config', 'pulsecheck-api/wrangler.toml', '--json',
                                 '--command', f'SELECT * FROM {table}'],
                                check=True, capture_output=True, text=True)
        rows = json.loads(result.stdout)[0]['results']
        print(f'{table}: {len(rows)} rows')
        statements.append(f"DO $$ BEGIN IF EXISTS (SELECT 1 FROM {table}) THEN RAISE EXCEPTION 'Target {table} must be empty'; END IF; END $$;")
        for row in rows:
            columns = ','.join('"' + key.replace('"', '""') + '"' for key in row)
            values = ','.join(literal(value) for value in row.values())
            statements.append(f'INSERT INTO {table} ({columns}) VALUES ({values});')
        statements.append(f"SELECT setval(pg_get_serial_sequence('{table}', 'id'), COALESCE(MAX(id), 1), MAX(id) IS NOT NULL) FROM {table};")
    statements.append('COMMIT;')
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
