/**
 * SQL predicate comparing stored phone numbers while tolerating formatting and
 * the app's Philippine 09xx / +639xx representations.
 * Callers must pass fixed SQL column expressions, never request input.
 */
export function phoneNumbersMatchSql(left, right) {
  const digits = column => `regexp_replace(${column}, '\\D', '', 'g')`;
  const normalized = column => `regexp_replace(${digits(column)}, '^(63|0)', '')`;
  return `${normalized(left)} = ${normalized(right)}`;
}
