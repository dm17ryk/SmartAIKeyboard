title: Your own models: add a GGUF model file and run it in the panel; Gemma stays the default
issue: 327
events: settings_models
---
Settings > On-device AI > Models lists the default model and your own, and picks the one the panel, the tools and AI translation use.
Add a .gguf model file from the phone: it is checked (a model, a chat template the keyboard can write, room on the phone and in memory) and copied in.
A model that does not load or stops the model process goes back to Gemma 4 E4B with a message; the panel names the model it used.

Test:
- Open Settings > On-device AI > Models: Gemma 4 E4B is first, marked Default.
- Tap Add a model file and pick a small instruct GGUF (a Qwen2.5 0.5B or Llama 3.2 1B Q4_K_M): it copies with progress and is listed.
- Tap Use on it, open the Fix & style panel and run a style: the status line names the model.
- Pick a file that is not a model, and a model too big for the phone: each is refused with a plain message.
- Delete your model: Gemma 4 E4B is in use again. Reset to default also brings it back.

Watch for:
- A model that writes nonsense or never stops: its chat template may be one the keyboard reads wrongly.
- The keyboard closing or freezing when a model fails to load.
