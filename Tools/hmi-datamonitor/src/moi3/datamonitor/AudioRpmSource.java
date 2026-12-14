package moi3.datamonitor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Set;

/** Reads the factory audio sound-info publication without invoking the audio control API. */
final class AudioRpmSource {
    static final String ID = "MCU|I-CAN|0x3DC|MO_Drehzahl_01";
    private static final Path FILE = Paths.get("/dev/shm/shm_audio_sound_info");
    private static final int RECORD_SIZE = 104;
    private final SignalBook book;
    private Integer previous;
    private long nextPoll;

    AudioRpmSource(SignalBook book) {
        this.book = book;
    }

    void reconcile(Set<String> visible, long now) {
        if (!Boolean.getBoolean("moi3.oncar") || !visible.contains(ID) || now < nextPoll) return;
        nextPoll = now + 1000;
        readSample(FILE);
    }

    void readSample(Path path) {
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                clear();
                return;
            }
            try (SeekableByteChannel channel = Files.newByteChannel(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
                if (channel.size() != RECORD_SIZE) { clear(); return; }
                ByteBuffer first = readRecord(channel);
                channel.position(0);
                ByteBuffer second = readRecord(channel);
                if (first.position() == RECORD_SIZE && second.position() == RECORD_SIZE
                        && Arrays.equals(first.array(), second.array())) accept(Arrays.copyOf(first.array(), RECORD_SIZE));
                else clear();
            }
        } catch (IOException | RuntimeException unavailable) {
            clear();
        }
    }

    private static ByteBuffer readRecord(SeekableByteChannel channel) throws IOException {
        ByteBuffer record = ByteBuffer.allocate(RECORD_SIZE + 1);
        while (record.hasRemaining() && channel.read(record) > 0) { /* bounded read */ }
        return record;
    }

    private void accept(byte[] record) {
        if (record.length != RECORD_SIZE) { clear(); return; }
        ByteBuffer data = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN);
        int rpm = data.getInt(0x44);
        if (data.getInt(0) != 100 || rpm < 0 || rpm > 16383) { clear(); return; }
        if (previous != null && previous == rpm) return;
        previous = rpm;
        book.define(ID, "Gateway_73 shaft speed", "Audio Management shared record");
        book.recordMcuCache(ID, rpm, "rpm", "Integer RPM from Gateway_73. Source age and quality unavailable. On parallel hybrids this is gearbox input speed.");
    }

    private void clear() {
        if (previous != null) book.pause(ID);
        previous = null;
    }
}
