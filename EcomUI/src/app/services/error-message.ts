/** The server answers with { message } or with plain text. Anything else falls back. */
export function errorMessage(err: any, fallback: string): string {
  const body = err?.error;
  if (typeof body === 'string' && body && !body.startsWith('<')) return body;
  return body?.errors?.[0] || body?.message || fallback;
}
