title: On-device language model on the NPU, with a download and a Try it page
issue: 131
pr: 132
merged: 2026-12-09T23:02:30Z
events: settings_ai, llm_run
tested: 2026-12-10
---
The keyboard can run a language model on the phone's NPU, with GPU and CPU fallback.
Settings > On-device AI downloads the model and has a Try it box.

Test:
- Open Settings > On-device AI and download the model.
- Type a short text in Try it and run it; note the speed shown.

Watch for:
- A download that stalls or restarts.
- The phone getting very hot during a run.
