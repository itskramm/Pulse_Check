// Keep the existing route contract while using a pooled Supabase Postgres connection.
export function database(pool) {
  return {
    prepare(sql) {
      let index = 0;
      const text = sql.replace(/'(?:''|[^'])*'|\?/g, token => token === '?' ? `$${++index}` : token);
      const statement = values => ({
        bind: (...args) => statement(args),
        async first() { return (await pool.query(text, values)).rows[0] ?? null; },
        async all() { return { results: (await pool.query(text, values)).rows }; },
        async run() {
          const insert = /^\s*INSERT\s/i.test(text);
          const query = insert ? `${text.trim().replace(/;$/, '')} RETURNING id` : text;
          const result = await pool.query(query, values);
          return { success: true, meta: { last_row_id: result.rows[0]?.id, changes: result.rowCount } };
        }
      });
      return statement([]);
    }
  };
}
