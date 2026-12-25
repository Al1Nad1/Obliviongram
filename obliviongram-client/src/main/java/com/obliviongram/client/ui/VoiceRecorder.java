package com.obliviongram.client.ui;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight PCM WAV voice recorder and player using standard Java Sound API.
 */
public final class VoiceRecorder {
    private static final AudioFormat FORMAT = new AudioFormat(16_000f, 16, 1, true, false);

    private TargetDataLine line;
    private ByteArrayOutputStream rawBuffer;
    private Thread captureThread;
    private final AtomicBoolean recording = new AtomicBoolean(false);

    public boolean isRecording() {
        return recording.get();
    }

    public void start() throws LineUnavailableException {
        if (!recording.compareAndSet(false, true)) return;
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            recording.set(false);
            throw new LineUnavailableException("No supported microphone input found.");
        }
        line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(FORMAT);
        line.start();
        rawBuffer = new ByteArrayOutputStream();
        captureThread = new Thread(() -> {
            byte[] chunk = new byte[4096];
            while (recording.get()) {
                int n = line.read(chunk, 0, chunk.length);
                if (n > 0) rawBuffer.write(chunk, 0, n);
            }
        }, "obliviongram-voice-rec");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    public byte[] stopAndGetWav() throws IOException {
        if (!recording.compareAndSet(true, false)) return new byte[0];
        if (line != null) {
            line.stop();
            line.close();
        }
        try {
            if (captureThread != null) captureThread.join(500);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        byte[] pcm = rawBuffer.toByteArray();
        try (AudioInputStream ais = new AudioInputStream(
                new ByteArrayInputStream(pcm), FORMAT, pcm.length / FORMAT.getFrameSize());
             ByteArrayOutputStream wavOut = new ByteArrayOutputStream()) {
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, wavOut);
            return wavOut.toByteArray();
        }
    }

    public static void playWavAsync(byte[] wavBytes) {
        Thread t = new Thread(() -> {
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wavBytes))) {
                Clip clip = AudioSystem.getClip();
                clip.open(ais);
                clip.start();
                clip.addLineListener(ev -> {
                    if (ev.getType() == LineEvent.Type.STOP) {
                        clip.close();
                    }
                });
            } catch (Exception ignored) {
            }
        }, "obliviongram-voice-play");
        t.setDaemon(true);
        t.start();
    }
}
