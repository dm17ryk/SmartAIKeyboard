title: On-device AI shows the model in use, and Try it runs it
issue: 341
events: settings_ai
---
On-device AI names the model the keyboard runs now (the default or your own), with its size, quantisation, chat format, where it last ran and the panels that use it; Change model opens Models.
Try it runs that model with its own chat format, and its info line names it.
A model downloaded from Hugging Face is titled by its repository and quantisation; the name inside its file is listed under it.

Test:
- On Models, tap Use on a model you downloaded from the catalogue, then go back to On-device AI: the Model section names it, with Your own.
- Run Try it: the answer comes from that model, and the line under it names the model and NPU, GPU or CPU.
- On Models, tap Reset to default: On-device AI shows Gemma 4 E4B, Default, and Try it runs it.
- A catalogue model's card on Models and Downloads is titled like "SmolLM2 360M Instruct · Q8_0", with "Name in the file" under it.

Watch for:
- Try it answering in a garbled format with a model of your own (a wrong chat format).
