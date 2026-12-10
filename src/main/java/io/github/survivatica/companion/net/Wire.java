package io.github.survivatica.companion.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Message transport between client and server: a message is a kind plus a JSON body, gzipped and cut into
 * chunks small enough for one custom payload packet each (client to server packets are limited to 32 KiB,
 * a distribution request for a big build is larger). No Minecraft types: unit tested.
 */
public final class Wire
{
    /** Bytes of message per chunk. */
    public static final int CHUNK_SIZE = 30_000;
    /** Chunk header: message id (int), index (short), count (short). */
    public static final int HEADER = 8;
    public static final int MAX_CHUNKS = 1024;
    /** Limit on the uncompressed size of a received message. */
    public static final int MAX_MESSAGE_BYTES = 64 * 1024 * 1024;

    private static final AtomicInteger NEXT_ID = new AtomicInteger();

    public record Message(String kind, JsonObject body) {}

    private Wire()
    {
    }

    public static List<byte[]> encode(String kind, JsonObject body)
    {
        JsonObject root = new JsonObject();
        root.addProperty("k", kind);
        root.add("b", body);

        byte[] zipped;

        try
        {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes))
            {
                gzip.write(root.toString().getBytes(StandardCharsets.UTF_8));
            }

            zipped = bytes.toByteArray();
        }
        catch (IOException e)
        {
            throw new IllegalStateException(e); // in memory, cannot happen
        }

        int count = Math.max(1, (zipped.length + CHUNK_SIZE - 1) / CHUNK_SIZE);

        if (count > MAX_CHUNKS)
        {
            throw new IllegalArgumentException("message too large: " + zipped.length + " bytes compressed");
        }

        int id = NEXT_ID.incrementAndGet();
        List<byte[]> chunks = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            int from = i * CHUNK_SIZE;
            int len = Math.min(CHUNK_SIZE, zipped.length - from);
            ByteBuffer chunk = ByteBuffer.allocate(HEADER + len);
            chunk.putInt(id).putShort((short) i).putShort((short) count).put(zipped, from, len);
            chunks.add(chunk.array());
        }

        return chunks;
    }

    /** Puts chunks back together, one message at a time (chunks of a connection arrive in order). */
    public static final class Assembler
    {
        private int id;
        private byte[][] parts;
        private int received;

        /** @return the message once its last chunk is in, else null. Throws on malformed data. */
        public Message accept(byte[] chunk) throws IOException
        {
            if (chunk.length < HEADER)
            {
                throw new IOException("chunk too short");
            }

            ByteBuffer buf = ByteBuffer.wrap(chunk);
            int msgId = buf.getInt();
            int index = buf.getShort() & 0xFFFF;
            int count = buf.getShort() & 0xFFFF;

            if (count == 0 || count > MAX_CHUNKS || index >= count)
            {
                throw new IOException("bad chunk header " + index + "/" + count);
            }

            if (this.parts == null || this.id != msgId || this.parts.length != count)
            {
                this.id = msgId; // a new message (an unfinished previous one is dropped)
                this.parts = new byte[count][];
                this.received = 0;
            }

            if (this.parts[index] == null)
            {
                this.received++;
            }

            this.parts[index] = java.util.Arrays.copyOfRange(chunk, HEADER, chunk.length);

            if (this.received < count)
            {
                return null;
            }

            ByteArrayOutputStream zipped = new ByteArrayOutputStream();
            for (byte[] part : this.parts) zipped.write(part);
            this.parts = null;

            byte[] raw = unzip(zipped.toByteArray());
            JsonObject root = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject body = root.has("b") && root.get("b").isJsonObject() ? root.getAsJsonObject("b") : new JsonObject();
            return new Message(root.get("k").getAsString(), body);
        }

        public void reset()
        {
            this.parts = null;
        }
    }

    private static byte[] unzip(byte[] zipped) throws IOException
    {
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(zipped)))
        {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;

            while ((n = in.read(buf)) > 0)
            {
                out.write(buf, 0, n);

                if (out.size() > MAX_MESSAGE_BYTES)
                {
                    throw new IOException("message too large once unzipped");
                }
            }

            return out.toByteArray();
        }
    }
}
