// Crash signatures (#248): reports of the same bug share one, so they land on one issue.
// Pure logic, apart from crypto.subtle for the hash.

/** Frames of the app's own code. */
export const APP_PACKAGE = 'com.github.dm17ryk.smartaikeyboard.';
/** Frames that make up a signature. */
export const SIGNATURE_FRAMES = 5;

/** "    at a.b.C.method(File.kt:12)" -> "a.b.C.method". */
const JAVA_FRAME = /^\s+at\s+([^\s(]+)\(/;
const NATIVE_FRAME = /^\s*(native:\s*)?#\d+\s/;

/**
 * The signature of [report]: SHA-256 hex of its kind, then the exception class and the top app
 * frames (Java), or the signal and the top frames (native). Line numbers, addresses, offsets and
 * synthetic lambda numbers are left out, so a rebuild or a moved line keeps the signature.
 * @param {import('./validate.js').CrashReport} report
 * @returns {Promise<string>}
 */
export async function signatureOf(report) {
  const parts = report.kind === 'native'
    ? ['native', `signal ${signalOf(report) ?? 'unknown'}`, ...nativeFrames(report.stack).slice(0, SIGNATURE_FRAMES)]
    : ['java', exceptionClass(report.stack), ...javaFramesForSignature(report.stack)];
  return sha256Hex(parts.join('\n'));
}

/** The outermost exception's class name, without a message; "unknown" when there is none. */
export function exceptionClass(stack) {
  const head = stack.split('\n').find((line) => line !== '' && !/^\s/.test(line));
  const name = head?.replace(/^Caused by:\s*/, '').match(/^[^\s:]+/)?.[0];
  return name ?? 'unknown';
}

/** The first app frame (normalised), or the first frame when none is the app's; null without frames. */
export function topAppFrame(stack) {
  const frames = javaFrames(stack);
  return frames.find(isAppFrame) ?? frames[0] ?? null;
}

/** The first native frame (normalised); null without frames. */
export function topNativeFrame(stack) {
  return nativeFrames(stack)[0] ?? null;
}

/** The signal of a native crash: the field, or "signal N" in the stack; null when unknown. */
export function signalOf(report) {
  if (report.signal !== undefined) return report.signal;
  const found = report.stack.match(/\bsignal (\d+)/);
  return found ? Number(found[1]) : null;
}

/**
 * [name] ("pkg.Class$inner.method") with the numbers the compiler makes up removed: anonymous
 * classes ($1), Kotlin lambdas ($lambda$0, $lambda-0), Java lambdas (lambda$name$0) and D8's
 * $$ExternalSyntheticLambda0. These change when unrelated code moves.
 */
export function normaliseJavaFrame(name) {
  return name
    .replace(/(\$\$ExternalSynthetic[A-Za-z]*)\d+/g, '$1')
    .replace(/\$lambda[$-]?\d+/g, '$lambda')
    .replace(/\$\d+(?=[$.]|$)/g, '');
}

/**
 * One native frame ("#00 pc 0004f2a8  /apex/.../libc.so (abort+164) (BuildId: ...)") without its
 * number, address, offset and build id, and with the library's name only: "libc.so (abort)".
 * The folder an app is installed in has random parts (/data/app/~~Xy==/...), so it is left out.
 */
export function normaliseNativeFrame(line) {
  return line
    .trim()
    .replace(/^native:\s*/, '')
    .replace(/^#\d+\s+pc\s+(0x)?[0-9a-fA-F]+\s*/, '')
    .replace(/\s*\(BuildId: [0-9a-fA-F]+\)/g, '')
    .replace(/\+(0x)?[0-9a-fA-F]+\)/g, ')')
    .replace(/0x[0-9a-fA-F]+/g, '')
    .replace(/\S*\/([^/\s]+)/g, '$1')
    .replace(/\s+/g, ' ')
    .trim();
}

/** The app frames of the whole trace (all causes), or the top frames when the app has none. */
function javaFramesForSignature(stack) {
  const frames = javaFrames(stack);
  const app = frames.filter(isAppFrame);
  return (app.length > 0 ? app : frames).slice(0, SIGNATURE_FRAMES);
}

function javaFrames(stack) {
  return stack.split('\n').map((line) => line.match(JAVA_FRAME)?.[1]).filter(Boolean).map(normaliseJavaFrame);
}

function nativeFrames(stack) {
  return stack.split('\n').filter((line) => NATIVE_FRAME.test(line)).map(normaliseNativeFrame);
}

function isAppFrame(frame) {
  return frame.startsWith(APP_PACKAGE);
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
