import { test } from 'node:test';
import assert from 'node:assert/strict';
import { signatureOf, exceptionClass, normaliseJavaFrame, normaliseNativeFrame, topAppFrame } from '../src/signature.js';
import { JAVA_STACK, javaReport, nativeReport } from './samples.js';

test('a signature is 64 hex characters (SHA-256)', async () => {
  assert.match(await signatureOf(javaReport()), /^[0-9a-f]{64}$/);
});

test('reports that differ only in line numbers share a signature', async () => {
  const moved = JAVA_STACK.replace(':42)', ':45)').replace(':118)', ':131)').replace(':8051)', ':8100)');
  assert.notEqual(moved, JAVA_STACK);
  assert.equal(await signatureOf(javaReport({ stack: moved })), await signatureOf(javaReport()));
});

test('different exceptions have different signatures', async () => {
  const other = JAVA_STACK.replace('java.lang.IllegalStateException', 'java.lang.IllegalArgumentException');
  assert.notEqual(await signatureOf(javaReport({ stack: other })), await signatureOf(javaReport()));
});

test('different app frames have different signatures', async () => {
  const other = JAVA_STACK.replace('SettingsActivity.onCreate(', 'SettingsActivity.onResume(');
  assert.notEqual(await signatureOf(javaReport({ stack: other })), await signatureOf(javaReport()));
});

test('device, version, time and install do not change the signature', async () => {
  const elsewhere = javaReport({ maker: 'Google', model: 'Pixel 9', appVersion: '1.5.0 (build 10500)', time: 1_700_000_000_000, installId: 'zzzzzzzzzzzzzzzz' });
  assert.equal(await signatureOf(elsewhere), await signatureOf(javaReport()));
});

test('framework frames below the app frames do not change the signature', async () => {
  const other = JAVA_STACK.replace('android.app.Activity.performCreate(Activity.java:8051)', 'android.app.Instrumentation.callActivityOnCreate(Instrumentation.java:1)');
  assert.equal(await signatureOf(javaReport({ stack: other })), await signatureOf(javaReport()));
});

test('the kind is part of the signature', async () => {
  assert.notEqual(await signatureOf(javaReport({ kind: 'native' })), await signatureOf(javaReport()));
});

test('without app frames, the top frames are used', async () => {
  const a = 'java.lang.RuntimeException\n    at android.view.View.draw(View.java:1)';
  const b = 'java.lang.RuntimeException\n    at android.widget.TextView.onDraw(TextView.java:1)';
  assert.notEqual(await signatureOf(javaReport({ stack: a })), await signatureOf(javaReport({ stack: b })));
});

test('synthetic lambda and anonymous class suffixes are normalised', () => {
  const base = 'com.github.dm17ryk.smartaikeyboard.ime.Keys';
  assert.equal(normaliseJavaFrame(`${base}$onTap$1.invoke`), `${base}$onTap.invoke`);
  assert.equal(normaliseJavaFrame(`${base}$onTap$2.invoke`), `${base}$onTap.invoke`);
  assert.equal(normaliseJavaFrame(`${base}$$ExternalSyntheticLambda0.run`), `${base}$$ExternalSyntheticLambda.run`);
  assert.equal(normaliseJavaFrame(`${base}$$ExternalSyntheticLambda7.run`), `${base}$$ExternalSyntheticLambda.run`);
  assert.equal(normaliseJavaFrame(`${base}.start$lambda$3`), `${base}.start$lambda`);
  assert.equal(normaliseJavaFrame(`${base}.start$lambda-12`), `${base}.start$lambda`);
  assert.equal(normaliseJavaFrame(`${base}.lambda$start$0`), `${base}.lambda$start`);
  assert.equal(normaliseJavaFrame(`${base}.start`), `${base}.start`);
});

test('reports differing only in lambda numbers share a signature', async () => {
  const other = JAVA_STACK.replace('SettingsActivity$onCreate$1.invoke', 'SettingsActivity$onCreate$4.invoke');
  assert.equal(await signatureOf(javaReport({ stack: other })), await signatureOf(javaReport()));
});

test('the exception class is the outermost one, without a message', () => {
  assert.equal(exceptionClass(JAVA_STACK), 'java.lang.IllegalStateException');
  assert.equal(exceptionClass('java.lang.IllegalStateException: some text\n    at a.B.c(B.kt:1)'), 'java.lang.IllegalStateException');
  assert.equal(exceptionClass(''), 'unknown');
});

test('the top app frame is the first frame in the app package', () => {
  assert.equal(topAppFrame(JAVA_STACK), 'com.github.dm17ryk.smartaikeyboard.settings.SettingsActivity.onCreate');
  assert.equal(topAppFrame('java.lang.Error\n    at android.view.View.draw(View.java:1)'), 'android.view.View.draw');
  assert.equal(topAppFrame('java.lang.Error'), null);
});

test('native frames lose their addresses, offsets and build ids', () => {
  const a = '    #00 pc 000000000004f2a8  /apex/com.android.runtime/lib64/bionic/libc.so (abort+164) (BuildId: 0123abcd)';
  const b = '    #00 pc 00000000000511c0  /apex/com.android.runtime/lib64/bionic/libc.so (abort+180) (BuildId: 4567ef01)';
  assert.equal(normaliseNativeFrame(a), normaliseNativeFrame(b));
  assert.equal(normaliseNativeFrame(a), 'libc.so (abort)');
  assert.equal(normaliseNativeFrame('  native: #01 pc 0x7f12 /data/app/lib/arm64/libllama.so'), 'libllama.so');
});

test('native frames keep only the library name, so random install folders do not split a signature', () => {
  const frame = (folder) => `    #03 pc 0000000000012345  /data/app/~~${folder}==/com.github.dm17ryk.smartaikeyboard-${folder}==/lib/arm64/libllama.so (ggml_compute+12)`;
  assert.equal(normaliseNativeFrame(frame('Ab3dE')), normaliseNativeFrame(frame('Zx9qW')));
  assert.equal(normaliseNativeFrame(frame('Ab3dE')), 'libllama.so (ggml_compute)');
});

test('native crashes with the same signal and frames share a signature despite addresses', async () => {
  const frames = (pc) => `${nativeReport().stack}\n    #00 pc ${pc}  /data/app/lib/arm64/libllama.so (ggml_compute+${pc.length}) (BuildId: ${pc})`;
  assert.equal(await signatureOf(nativeReport({ stack: frames('0000000000001234') })), await signatureOf(nativeReport({ stack: frames('000000000000abcd') })));
});

test('native crashes with different signals differ', async () => {
  const abort = nativeReport({ signal: 6, stack: 'Native crash in the llm process, signal 6 (SIGABRT)' });
  assert.notEqual(await signatureOf(abort), await signatureOf(nativeReport()));
});

test('the signal is read from the stack when the field is missing', async () => {
  const report = nativeReport();
  delete report.signal;
  assert.equal(await signatureOf(report), await signatureOf(nativeReport()));
});
