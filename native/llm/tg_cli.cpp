// Test tool for adb: runs the same engine as the app, without the app.
//   tg_cli -m model.gguf [-d auto|npu|gpu|cpu] [-n max_tokens] [-t temperature] -f prompt.txt
// The prompt file holds the already formatted chat prompt.
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <sstream>
#include <string>

#include "tg_engine.h"

int main(int argc, char ** argv) {
    tg::LoadOptions load;
    tg::GenerateOptions gen;
    gen.temperature = 0.0f;
    std::string prompt_file;
    for (int i = 1; i + 1 < argc; i += 2) {
        const std::string flag = argv[i];
        const std::string value = argv[i + 1];
        if (flag == "-m") {
            load.model_path = value;
        } else if (flag == "-d") {
            load.device = value == "npu" ? tg::Device::NPU
                        : value == "gpu" ? tg::Device::GPU
                        : value == "cpu" ? tg::Device::CPU
                                         : tg::Device::AUTO;
        } else if (flag == "-n") {
            gen.max_tokens = std::atoi(value.c_str());
        } else if (flag == "-t") {
            gen.temperature = (float) std::atof(value.c_str());
        } else if (flag == "-f") {
            prompt_file = value;
        }
    }
    if (load.model_path.empty() || prompt_file.empty()) {
        std::fprintf(stderr, "usage: tg_cli -m model.gguf [-d auto|npu|gpu|cpu] [-n N] [-t T] -f prompt.txt\n");
        return 2;
    }
    std::ifstream in(prompt_file, std::ios::binary);
    std::stringstream buffer;
    buffer << in.rdbuf();

    std::printf("devices:\n%s", tg::list_devices().c_str());
    std::string error;
    tg::Engine * engine = tg::load(load, error);
    if (engine == nullptr) {
        std::printf("load failed: %s\n", error.c_str());
        return 1;
    }
    std::printf("device: %s\n---\n", tg::used_device(engine).c_str());
    tg::Stats stats;
    tg::reset_cancel(engine);  // generate() leaves the stop flag to its caller (see tg_engine.h)
    const bool ok = tg::generate(
            engine, buffer.str(), gen,
            [](const std::string & piece) {
                std::fwrite(piece.data(), 1, piece.size(), stdout);
                std::fflush(stdout);
                return true;
            },
            stats, error);
    std::printf("\n---\n");
    if (!ok) {
        std::printf("generate failed: %s\n", error.c_str());
    }
    std::printf("prompt %d tok %.0f ms (%.1f t/s), output %d tok %.0f ms (%.1f t/s)\n", stats.prompt_tokens,
                stats.prompt_ms, stats.prompt_tokens * 1000.0 / (stats.prompt_ms + 1e-9), stats.generated_tokens,
                stats.generate_ms, stats.generated_tokens * 1000.0 / (stats.generate_ms + 1e-9));
    tg::release(engine);
    return ok ? 0 : 1;
}
