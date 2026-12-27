package org.opencraft.server.replay;

import org.opencraft.server.net.packet.Packet;
import org.opencraft.server.net.packet.PacketBuilder;
import org.opencraft.server.net.packet.PacketDefinition;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * A light copy of the level state at the moment the server began recording a game.
 * Useful to be able to restore block states (somewhere in the beginning?) when the
 * replay is viewed in reverse mode.
 */
public class LevelData {
  private int volume;
  private ByteArrayOutputStream lowBytesCompressed;
  private ByteArrayOutputStream highBytesCompressed;
  private byte[] lowBytes;
  private byte[] highBytes;
  private int width;
  private int height;
  private int depth;
  private boolean ready;

  private static byte[] inflate(ByteArrayOutputStream stream, int expectedLength) throws IOException {
    byte[] result = new byte[expectedLength];

    Inflater inflater = new Inflater(true);
    try (InflaterInputStream inputStream =
        new InflaterInputStream(new ByteArrayInputStream(stream.toByteArray()), inflater)
    ) {
      int read;
      if ((read = inputStream.readNBytes(result, 0, expectedLength)) != expectedLength) {
        throw new EOFException("Read " + read + ", expected to read " + expectedLength + " byte(s)");
      }
    } finally {
      inflater.end();
    }

    return result;
  }

  public void decode(Packet packet) throws IOException {
    PacketDefinition definition = packet.getDefinition();
    switch (definition.getName()) {
      case "level_init" -> {
        volume = packet.getNumericField("size").intValue();
        lowBytesCompressed = new ByteArrayOutputStream(volume);
        highBytesCompressed = new ByteArrayOutputStream(volume);
      }
      case "level_block" -> {
        byte[] chunkData = packet.getByteArrayField("chunk_data");
        int length = packet.getNumericField("chunk_length").intValue();
        if (length < chunkData.length) {
          chunkData = Arrays.copyOf(chunkData, length);
        }
        switch (packet.getNumericField("percent").intValue()) {
          case 0 -> lowBytesCompressed.write(chunkData);
          case 1 -> highBytesCompressed.write(chunkData);
        }
      }
      case "level_finish" -> {
        width = packet.getNumericField("width").intValue();
        height = packet.getNumericField("height").intValue();
        depth = packet.getNumericField("depth").intValue();

        lowBytes = inflate(lowBytesCompressed, volume);
        highBytes = inflate(highBytesCompressed, volume);
        lowBytesCompressed = null;
        highBytesCompressed = null;

        ready = true;
      }
    }
  }

  public boolean isReady() {
    return ready;
  }

  public boolean processTilePacket(Packet packet) {
    PacketDefinition definition;
    if ((definition = packet.getDefinition()).getOpcode() != 6) return false;
    if (packet.reversed != null) return true;

    int x = packet.getNumericField("x").intValue();
    int y = packet.getNumericField("y").intValue();
    int z = packet.getNumericField("z").intValue();
    int type = packet.getNumericField("type").intValue();
    if (!ready || x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) return true;

    int index = (z * this.height + y) * this.width + x;
    int oldType = lowBytes[index] | ((int) highBytes[index] << 8);

    lowBytes[index] = (byte) (type & 0x00FF);
    highBytes[index] = (byte) ((type & 0xFF00) >> 8);

    PacketBuilder builder = new PacketBuilder(definition);
    builder.putShort("x", x);
    builder.putShort("y", y);
    builder.putShort("z", z);
    builder.putShort("type", oldType);

    packet.reversed = builder.toPacket();

    return true;
  }
}
