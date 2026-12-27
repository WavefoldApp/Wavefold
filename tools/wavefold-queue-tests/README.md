# Collaborative queue test fixtures
Generate original stereo 24-bit/192 kHz audio fixtures with FFmpeg:
    mkdir -p fixtures
    ffmpeg -f lavfi -i 'sine=frequency=440:sample_rate=192000:duration=40' -ac 2 -c:a pcm_s24le fixtures/tone.wav
    ffmpeg -i fixtures/tone.wav -c:a flac -sample_fmt s32 fixtures/tone.flac
The Kotlin JVM tests in HostedAudioQueueTest read directory from JVM system property wf.fixture. The fixtures are synthetic and not included in the source delivery. Use native Android device tests to check actual decoder and Tor behavior; byte-level equality alone does not establish bit-perfect physical audio.
