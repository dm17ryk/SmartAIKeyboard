// The crash relay Worker (#248): POST /v1/crash, POST /v1/feedback (#278), and a daily cleanup.
// The logic is in relay.js; this file only wires the real fetch.

import { createRelay } from './relay.js';

export default createRelay({ fetch: (input, init) => fetch(input, init) });
