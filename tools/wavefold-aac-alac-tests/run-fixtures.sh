#!/usr/bin/env bash
# Only generated tones, no user files or third-party recordings.
set -euo pipefail
dir="${1:?fixture output directory}"
mkdir -p "$dir"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'sine=frequency=440:sample_rate=48000:duration=1' -ac 2 -c:a pcm_s16le "$dir/source.wav"
ffmpeg -hide_banner -loglevel error -y -i "$dir/source.wav" -c:a aac -b:a 128k -f adts "$dir/tone.aac"
ffmpeg -hide_banner -loglevel error -y -i "$dir/source.wav" -c:a aac -b:a 128k -f mp4 "$dir/aac.m4a"
ffmpeg -hide_banner -loglevel error -y -i "$dir/source.wav" -c:a alac -f mp4 "$dir/alac.m4a"
ffmpeg -hide_banner -loglevel error -y -i "$dir/source.wav" -c:a alac -movflags +frag_keyframe+empty_moov -f mp4 "$dir/fragmented-alac.m4a"
ffmpeg -hide_banner -loglevel error -y -i "$dir/source.wav" -c:a libmp3lame -f mp4 "$dir/mp3.mp4"
cp "$dir/tone.aac" "$dir/tone.adts"
cp "$dir/aac.m4a" "$dir/aac.mp4"
cp "$dir/aac.m4a" "$dir/aac.alac"
cp "$dir/alac.m4a" "$dir/alac.mp4"
cp "$dir/alac.m4a" "$dir/tone.alac"
printf fake-alac > "$dir/fake.alac"
head -c 7 "$dir/tone.aac" > "$dir/truncated.aac"
printf 'ID3\x03\x00\x00\x00\x00\x00\x00' > "$dir/id3.aac"
cat "$dir/tone.aac" >> "$dir/id3.aac"
for f in tone.aac tone.adts aac.m4a aac.mp4 aac.alac alac.m4a alac.mp4 tone.alac fragmented-alac.m4a id3.aac; do
  ffmpeg -hide_banner -loglevel error -i "$dir/$f" -f null -
done
ffmpeg -hide_banner -loglevel error -i "$dir/source.wav" -f s16le "$dir/source.pcm"
ffmpeg -hide_banner -loglevel error -i "$dir/alac.m4a" -f s16le "$dir/alac.pcm"
cmp "$dir/source.pcm" "$dir/alac.pcm"
echo 'PASS: FFmpeg decoded all synthetic AAC/ALAC variants, and ALAC output exactly matches original PCM.'
