# Moteur d'images, compilé avec Vulkan : 15 à 40 minutes la première fois, puis gardé en cache
# tant que ces lignes ne changent pas.
FROM docker.io/library/ubuntu:26.04 AS moteur
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates git cmake ninja-build g++ glslc libvulkan-dev spirv-headers
RUN git init -q /sd && cd /sd \
 && git fetch -q --depth 1 https://github.com/leejet/stable-diffusion.cpp b76a6c3a84194cfbfd3cc36c368a825c40129e48 \
 && git checkout -q FETCH_HEAD \
 && git submodule update -q --init --depth 1 ggml \
 && cmake -S . -B build -G Ninja -DCMAKE_BUILD_TYPE=Release -DSD_VULKAN=ON -DSD_OPENSSL=OFF -DSD_WEBP=OFF -DSD_WEBM=OFF \
      -DGGML_NATIVE=OFF -DGGML_AVX=ON -DGGML_AVX2=ON -DGGML_FMA=ON -DGGML_F16C=ON \
 && cmake --build build --target sd-cli \
 && strip build/bin/sd-cli

# FLUX.2 klein 4B et ses deux compagnons : licence Apache 2.0, 5,1 Go en tout
FROM docker.io/library/ubuntu:26.04 AS poids
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl
RUN mkdir /models && cd /models \
 && curl -fsSL --retry 3 -o dit.gguf https://huggingface.co/leejet/FLUX.2-klein-4B-GGUF/resolve/3b1f5a9dc3abb32238b053aeb3d823c30afdacbd/flux-2-klein-4b-Q4_0.gguf \
 && curl -fsSL --retry 3 -o llm.gguf https://huggingface.co/unsloth/Qwen3-4B-GGUF/resolve/22c9fc8a8c7700b76a1789366280a6a5a1ad1120/Qwen3-4B-Q4_K_M.gguf \
 && curl -fsSL --retry 3 -o vae.safetensors https://huggingface.co/black-forest-labs/FLUX.2-klein-4B/resolve/e7b7dc27f91deacad38e78976d1f2b499d76a294/vae/diffusion_pytorch_model.safetensors \
 && echo "d1023499ef3f2f82ff7c50e6778495195c1b6cc34835741778868428111f9ff4  dit.gguf" > SHA256SUMS \
 && echo "f6f851777709861056efcdad3af01da38b31223a3ba26e61a4f8bf3a2195813a  llm.gguf" >> SHA256SUMS \
 && echo "ca70d2202afe6415bdbcb8793ba8cd99fd159cfe6192381504d6c4d3036e0f04  vae.safetensors" >> SHA256SUMS \
 && sha256sum --check SHA256SUMS

FROM docker.io/library/ubuntu:26.04
# mesa-vulkan-drivers : pilotes AMD (RADV) et Intel
RUN apt-get update \
 && apt-get install -y --no-install-recommends python3 python3-venv libvulkan1 mesa-vulkan-drivers libgomp1 \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN python3 -m venv /venv && /venv/bin/pip install --no-cache-dir -r requirements.txt
COPY --from=moteur /sd/build/bin/sd-cli /usr/local/bin/sd-cli
COPY --from=moteur /sd/LICENSE licenses/stable-diffusion.cpp.txt
COPY --from=poids /models /models
COPY server server
# Les matrices coopératives font planter cette version du moteur.
ENV GGML_VK_DISABLE_COOPMAT=1 GGML_VK_DISABLE_COOPMAT2=1
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 HOME=/tmp
# Le secret Podman est monté sur ce fichier : il doit exister, car la racine est en lecture seule.
RUN mkdir /secrets && touch /secrets/code
USER 1000:1000
EXPOSE 8000
CMD ["/venv/bin/uvicorn", "server.main:app", "--host", "0.0.0.0", "--port", "8000", "--no-access-log", "--no-server-header"]
