// Small HTTP helpers for the relay (#248). The request's address headers are never read.

/** A JSON response that is never cached. */
export function json(status, body, headers = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', ...headers },
  });
}

/** An error answer: {"error": reason}. */
export function error(status, reason, headers = {}) {
  return json(status, { error: reason }, headers);
}

/** The request's media type without parameters, lower case: "application/json". */
export function mediaType(request) {
  return (request.headers.get('content-type') ?? '').split(';')[0].trim().toLowerCase();
}

/**
 * The body as UTF-8 text, read up to [maxBytes]. A body larger than that, by its Content-Length
 * or by what actually arrives, is not read further: {tooLarge: true}. {text: null} when the bytes
 * are not UTF-8.
 * @returns {Promise<{tooLarge: true} | {tooLarge: false, text: string | null}>}
 */
export async function readBodyCapped(request, maxBytes) {
  const declared = Number(request.headers.get('content-length'));
  if (Number.isFinite(declared) && declared > maxBytes) return { tooLarge: true };
  if (request.body === null) return { tooLarge: false, text: '' };
  const reader = request.body.getReader();
  const chunks = [];
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > maxBytes) {
      await reader.cancel();
      return { tooLarge: true };
    }
    chunks.push(value);
  }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  try {
    return { tooLarge: false, text: new TextDecoder('utf-8', { fatal: true }).decode(bytes) };
  } catch {
    return { tooLarge: false, text: null };
  }
}
