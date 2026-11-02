#!/bin/bash
# Pemakaian:
#   ai-download.sh LINK_LANGSUNG.gguf
#   ai-download.sh USER/REPO [POLA]      (POLA bawaan: Q4_K_M)
mkdir -p "$HOME/models"

if ! command -v curl >/dev/null 2>&1; then
  apt update && apt install -y curl || exit 1
fi

src="$1"
if [[ "$src" == http* ]]; then
  url="$src"
  name="$(basename "${url%%\?*}")"
else
  repo="$src"
  pat="${2:-Q4_K_M}"
  echo "Mencari file di Hugging Face: $repo ($pat)..."
  list="$(curl -fsSL "https://huggingface.co/api/models/$repo/tree/main?recursive=true")" || {
    echo "Gagal menghubungi Hugging Face (cek internet atau nama repo)."
    exit 1
  }
  file="$(printf '%s' "$list" \
    | grep -o '"path": *"[^"]*\.gguf"' \
    | sed 's/.*"path": *"//; s/"$//' \
    | grep -i -- "$pat" \
    | grep -v -i -E 'mmproj|-0000[0-9]+-of-' \
    | head -1)"
  if [ -z "$file" ]; then
    echo "Tidak ada file .gguf dengan kode '$pat' di repo itu."
    exit 1
  fi
  url="https://huggingface.co/$repo/resolve/main/$file?download=true"
  name="$(basename "$file")"
fi

out="$HOME/models/$name"
echo "Mengunduh: $name"
echo "Tujuan   : $out"
if curl -L -C - --fail --progress-bar -o "$out" "$url"; then
  echo
  echo "Selesai: $out"
else
  echo
  echo "Unduhan gagal atau terputus. Jalankan lagi untuk melanjutkan."
  exit 1
fi
