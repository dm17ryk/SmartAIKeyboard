// Crash reports as the app would send them (#248): built like CrashReport.traceOf does on the phone.

import { randomUUID } from 'node:crypto';

/** A time inside the accepted range: 2026-12-10 12:00 UTC. */
export const NOW = Date.UTC(2026, 11, 10, 12, 0, 0);

export const JAVA_STACK = [
  'java.lang.IllegalStateException',
  '    at com.github.dm17ryk.smartaikeyboard.settings.SettingsActivity.onCreate(SettingsActivity.kt:42)',
  '    at com.github.dm17ryk.smartaikeyboard.settings.SettingsActivity$onCreate$1.invoke(SettingsActivity.kt:57)',
  '    at android.app.Activity.performCreate(Activity.java:8051)',
  'Caused by: java.lang.NullPointerException',
  '    at com.github.dm17ryk.smartaikeyboard.ime.Engine.load(Engine.kt:118)',
  '    at android.os.Handler.dispatchMessage(Handler.java:106)',
].join('\n');

export const NATIVE_STACK = 'Native crash in the llm process, signal 11 (SIGSEGV)';

/** A valid Java crash report; [overrides] replace or add fields. */
export function javaReport(overrides = {}) {
  return {
    schema: 1,
    kind: 'java',
    time: NOW - 60_000,
    appVersion: '1.4.0 (build 10400)',
    maker: 'samsung',
    model: 'SM-S938B',
    android: '16 (API 36)',
    process: 'app',
    stack: JAVA_STACK,
    installId: 'a1b2c3d4e5f6a7b8',
    ...overrides,
  };
}

/**
 * A valid feedback message from the app's form (#278); [overrides] replace or add fields. Each call
 * is a new message with its own messageId, as each Send in the app is; pass one to replay a message.
 */
export function feedbackMessage(overrides = {}) {
  return {
    schema: 1,
    messageId: randomUUID(),
    kind: 'bug',
    title: 'The space bar stops working',
    text: 'After a long press on the space bar, no key types.\nIt comes back when the keyboard closes.',
    contact: 'someone@example.com',
    device: { build: '1.4.0 (build 10400)', model: 'samsung SM-S938B', android: '16 (API 36)' },
    installId: 'f1e2d3c4-b5a6-4789-8abc-def012345678',
    ...overrides,
  };
}

/** A valid native crash report; [overrides] replace or add fields. */
export function nativeReport(overrides = {}) {
  return javaReport({ kind: 'native', process: 'llm', stack: NATIVE_STACK, signal: 11, ...overrides });
}
