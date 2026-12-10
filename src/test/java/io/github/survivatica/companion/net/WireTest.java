package io.github.survivatica.companion.net;

import java.io.IOException;
import java.util.List;
import java.util.Random;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WireTest
{
    @Test
    void smallMessageIsOneChunk() throws IOException
    {
        JsonObject body = new JsonObject();
        body.addProperty("name", "Région_01");
        List<byte[]> chunks = Wire.encode("hello", body);
        assertEquals(1, chunks.size());

        Wire.Message msg = new Wire.Assembler().accept(chunks.get(0));
        assertEquals("hello", msg.kind());
        assertEquals("Région_01", msg.body().get("name").getAsString());
    }

    @Test
    void largeMessageIsSplitUnderThePacketLimitAndReassembled() throws IOException
    {
        JsonObject body = new JsonObject();
        Random random = new Random(42);
        StringBuilder noise = new StringBuilder();
        for (int i = 0; i < 400_000; i++) noise.append((char) ('a' + random.nextInt(26))); // does not compress well
        body.addProperty("noise", noise.toString());

        List<byte[]> chunks = Wire.encode("big", body);
        assertTrue(chunks.size() > 1);
        chunks.forEach(c -> assertTrue(c.length <= 32_767 - 8, "chunk must fit a client to server packet"));

        Wire.Assembler assembler = new Wire.Assembler();
        Wire.Message msg = null;

        for (int i = 0; i < chunks.size(); i++)
        {
            msg = assembler.accept(chunks.get(i));
            if (i < chunks.size() - 1) assertNull(msg);
        }

        assertNotNull(msg);
        assertEquals(noise.toString(), msg.body().get("noise").getAsString());
    }

    @Test
    void newMessageDropsAnUnfinishedOne() throws IOException
    {
        JsonObject big = new JsonObject();
        Random random = new Random(1);
        StringBuilder noise = new StringBuilder();
        for (int i = 0; i < 100_000; i++) noise.append((char) ('a' + random.nextInt(26)));
        big.addProperty("noise", noise.toString());

        Wire.Assembler assembler = new Wire.Assembler();
        assertNull(assembler.accept(Wire.encode("big", big).get(0)));
        Wire.Message msg = assembler.accept(Wire.encode("small", new JsonObject()).get(0));
        assertEquals("small", msg.kind());
    }

    @Test
    void malformedChunksAreRejected()
    {
        Wire.Assembler assembler = new Wire.Assembler();
        assertThrows(IOException.class, () -> assembler.accept(new byte[3]));
        assertThrows(IOException.class, () -> assembler.accept(new byte[] { 0, 0, 0, 1, 0, 5, 0, 2, 1, 2 })); // index >= count
        assertThrows(IOException.class, () -> assembler.accept(new byte[] { 0, 0, 0, 1, 0, 0, 0, 1, 1, 2, 3 })); // not gzip
    }
}
