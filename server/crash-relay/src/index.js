// The crash relay Worker (#248): POST /v1/crash, and a daily cleanup of old reports.
// The logic is in relay.js; this file only wires the real fetch.

import { createRelay } from './relay.js';

export default createRelay({ fetch: (input, init) => fetch(input, init) });
