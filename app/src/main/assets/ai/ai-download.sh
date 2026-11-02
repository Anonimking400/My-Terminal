#!/bin/bash
<<<<<<< HEAD
# Pengunduh model GGUF yang tahan putus koneksi.
#   ai-download.sh LINK_LANGSUNG.gguf
#   ai-download.sh USER/REPO [POLA]        (POLA bawaan: Q4_K_M)
# Variabel opsional:
#   FRESH=1       hapus unduhan lama lalu mulai dari awal
#   MAX_TRIES=60  jumlah percobaan ulang saat koneksi putus
#   MODELS_DIR    folder tujuan (bawaan: ~/models)
#
# Cara kerja: data ditulis ke NAMA.gguf.part, otomatis dilanjutkan kalau koneksi putus
# atau macet, diperiksa ukuran + SHA-256 di akhir, lalu diganti nama jadi NAMA.gguf.

MODELS="${MODELS_DIR:-$HOME/models}"
MAX_TRIES="${MAX_TRIES:-60}"
RETRY_BASE="${RETRY_BASE:-5}"
mkdir -p "$MODELS" || exit 1

if ! command -v curl >/dev/null 2>&1; then
  apt update && apt install -y curl || exit 1
fi

hdr_val() { grep -i "^$1:" | tail -1 | tr -d '\r"' | cut -d' ' -f2-; }
fsize() { stat -c %s "$1" 2>/dev/null || echo 0; }

retry_wait() {
  local w=$(( $1 < 6 ? $1 * RETRY_BASE : 6 * RETRY_BASE ))
  echo "Menunggu $w detik, lalu mencoba lagi... (percobaan $1 dari $MAX_TRIES)"
  sleep "$w"
}

# ---------- tentukan link dan nama berkas ----------
src="$1"
if [[ "$src" == http* ]]; then
  url="$src"
  name="$(basename "${url%%\?*}")"
else
  repo="$src"
  pat="${2:-Q4_K_M}"
  echo "Mencari file di Hugging Face: $repo ($pat)..."
  try=0
  while :; do
    try=$((try+1))
    list="$(curl -fsSL --connect-timeout 20 --max-time 60 \
      "https://huggingface.co/api/models/$repo/tree/main?recursive=true")"
    rc=$?
    [ $rc -eq 0 ] && break
    if [ $rc -eq 22 ]; then
      echo "Repo tidak ditemukan atau butuh login: $repo"
      exit 1
    fi
    if [ "$try" -ge "$MAX_TRIES" ]; then
      echo "Gagal menghubungi Hugging Face. Cek internet lalu coba lagi."
      exit 1
    fi
    echo "Belum bisa terhubung ke Hugging Face."
    retry_wait "$try"
  done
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

out="$MODELS/$name"
part="$out.part"
meta="$out.meta"

if [ "${FRESH:-0}" = "1" ]; then
  rm -f "$part" "$meta" "$out"
  echo "Mulai dari awal (unduhan lama dihapus)."
fi

# ---------- ukuran dan SHA-256 yang diharapkan ----------
size=""
sha=""
hdr=""
try=0
while :; do
  try=$((try+1))
  hdr="$(curl -sI --connect-timeout 20 --max-time 40 "$url")"
  [ -n "$hdr" ] && break
  if [ "$try" -ge "$MAX_TRIES" ]; then break; fi
  echo "Menunggu jaringan..."
  retry_wait "$try"
done
size="$(printf '%s\n' "$hdr" | hdr_val x-linked-size)"
sha="$(printf '%s\n' "$hdr" | hdr_val x-linked-etag)"
if [ -z "$size" ] && [ -n "$hdr" ]; then
  size="$(curl -sIL --connect-timeout 20 --max-time 40 "$url" | hdr_val content-length)"
fi
case "$size" in ''|*[!0-9]*) size="" ;; esac
[ "${#sha}" -eq 64 ] || sha=""

verify() {
  local f="$1"
  if [[ "$name" == *.gguf ]] && [ "$(head -c 4 "$f" 2>/dev/null)" != "GGUF" ]; then
    echo "Isi berkas bukan model GGUF yang valid."
    return 1
  fi
  if [ -n "$size" ] && [ "$(fsize "$f")" != "$size" ]; then
    echo "Ukuran tidak cocok ($(fsize "$f") dari $size byte)."
    return 1
  fi
  if [ -n "$sha" ]; then
    echo "Memeriksa keutuhan (SHA-256)..."
    local got
    got="$(sha256sum "$f" | cut -d' ' -f1)"
    if [ "$got" != "$sha" ]; then
      echo "SHA-256 tidak cocok."
      return 1
    fi
  fi
  return 0
}

# ---------- berkas lama dengan nama final ----------
if [ -f "$out" ] && [ ! -f "$part" ]; then
  fsz="$(fsize "$out")"
  if [ -z "$size" ]; then
    echo "Model sudah ada: $out"
    exit 0
  elif [ "$fsz" -eq "$size" ]; then
    if verify "$out"; then
      echo "Model sudah lengkap: $out"
      rm -f "$meta"
      exit 0
    fi
    echo "Berkas lama rusak, diunduh ulang."
    rm -f "$out"
  elif [ "$fsz" -lt "$size" ]; then
    echo "Berkas lama belum lengkap ($((fsz/1048576)) dari $((size/1048576)) MB). Melanjutkan..."
    mv "$out" "$part"
  else
    echo "Berkas lama lebih besar dari seharusnya, diunduh ulang."
    rm -f "$out"
  fi
fi

# ---------- cek ruang penyimpanan ----------
if [ -n "$size" ]; then
  have="$(fsize "$part")"
  free_kb="$(df -Pk "$MODELS" | tail -1 | tr -s ' ' | cut -d' ' -f4)"
  need_kb=$(( (size - have) / 1024 + 102400 ))
  if [ -n "$free_kb" ] && [ "$free_kb" -lt "$need_kb" ]; then
    echo "Ruang penyimpanan tidak cukup: butuh sekitar $((need_kb/1024)) MB, tersedia $((free_kb/1024)) MB."
    exit 1
  fi
fi

printf 'url=%s\nsize=%s\nsha=%s\n' "$url" "$size" "$sha" > "$meta"

# ---------- unduh dengan lanjut otomatis ----------
fetch() {
  local try=0 code rc
  while :; do
    try=$((try+1))
    code="$(curl -L -C - --fail --connect-timeout 20 --speed-limit 5000 --speed-time 30 \
            --progress-bar -w '%{http_code}' -o "$part" "$url")"
    rc=$?
    [ $rc -eq 0 ] && return 0
    if [ -n "$size" ] && [ -f "$part" ] && [ "$(fsize "$part")" = "$size" ]; then
      return 0
    fi
    case "$rc:$code" in
      22:416)
        [ -z "$size" ] && return 0
        echo
        echo "Berkas sebagian tidak cocok dengan server; mulai dari awal."
        rm -f "$part"
        ;;
      22:401|22:403)
        echo
        echo "Akses ditolak (HTTP $code). Model ini mungkin butuh login atau persetujuan lisensi."
        return 2
        ;;
      22:404)
        echo
        echo "File tidak ditemukan di server (HTTP 404)."
        return 2
        ;;
      23:*)
        echo
        echo "Gagal menulis ke penyimpanan. Ruang penuh?"
        return 2
        ;;
      33:*)
        echo
        echo "Server tidak mendukung lanjutan; mengunduh dari awal."
        rm -f "$part"
        ;;
    esac
    if [ "$try" -ge "$MAX_TRIES" ]; then
      echo
      echo "Gagal setelah $try percobaan."
      return 1
    fi
    echo
    echo "Terputus (kode $rc). Bagian yang sudah ada tersimpan: $(( $(fsize "$part") / 1048576 )) MB."
    retry_wait "$try"
  done
}

echo "Mengunduh : $name"
[ -n "$size" ] && echo "Ukuran    : $((size/1048576)) MB"
[ -f "$part" ] && echo "Dilanjutkan dari $(( $(fsize "$part") / 1048576 )) MB"
echo "Tujuan    : $out"

fetch
rc=$?
if [ $rc -ne 0 ]; then
  echo "Unduhan belum selesai. Buka lagi AI lokal lalu tekan Lanjutkan."
  exit 1
fi

echo
echo "Memeriksa berkas..."
if ! verify "$part"; then
  echo "Berkas rusak. Mengunduh ulang dari awal..."
  rm -f "$part"
  fetch
  rc=$?
  if [ $rc -ne 0 ]; then
    echo "Unduhan belum selesai. Buka lagi AI lokal lalu tekan Lanjutkan."
    exit 1
  fi
  if ! verify "$part"; then
    rm -f "$part" "$meta"
    echo "Masih rusak. Coba lagi nanti atau pakai sumber lain."
    exit 1
  fi
fi

mv "$part" "$out"
rm -f "$meta"
echo
echo "Selesai: $out"
=======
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
>>>>>>> branch 'main' of https://github.com/Anonimking400/My-Terminal.git
