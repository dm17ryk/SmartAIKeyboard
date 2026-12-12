title: Model catalogue: find, filter and download models from Hugging Face
issue: 327
events: settings_models, settings_model, settings_downloads, catalog_refresh, model_download
---
Models is now a catalogue of public GGUF text models from Hugging Face, with search, sort, filters and three picks For this phone.
Downloads run in the background with a notification: pause, resume, cancel, retry, Wi-Fi only unless you allow mobile data.
Each downloaded file is checked like a file you add before it is listed; Add your own also takes a download link.

Test:
- Open Settings > On-device AI > Models: the list loads, Gemma 4 E4B is first, marked Default, and For this phone shows three picks with their sizes.
- Search "qwen", sort by Size, then open Filters: tap Org and pick two makers, Size 1-3B, Quant Q4_K_M; the list and the picks narrow; Clear all brings everything back.
- Tap a model: its page shows its files with exact sizes, its license and Open on Hugging Face. Download a small file (under 1 GB).
- In Downloads (the ⬇ button, with a count while one runs): watch the size, percent and speed; Pause, Resume; turn the screen off for a minute: it goes on.
- When it ends, the model is on this phone and in Your models; tap Use and run a style in the panel.
- Turn Wi-Fi off with mobile data on: the download waits for Wi-Fi until Use mobile data is switched on.
- Airplane mode, then ⟳: the saved list stays and the page says it is offline.
- Add your own > A download link: paste a link to a .gguf file; its size shows before it downloads.

Watch for:
- A download stuck at 100 % or Checking for more than a minute.
- A greyed model that would in fact fit, or a pick that is too big for the phone.
- The list or a page freezing while it loads.
