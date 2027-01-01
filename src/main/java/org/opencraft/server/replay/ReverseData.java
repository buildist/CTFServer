package org.opencraft.server.replay;

import org.opencraft.server.net.PersistingPacketManager;
import org.opencraft.server.net.packet.Packet;
import org.opencraft.server.net.packet.PacketBuilder;
import org.opencraft.server.net.packet.PacketDefinition;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

public class ReverseData {

  /**
   * A light version of {@link org.opencraft.server.model.Level}
   * for ReplayThread use, to make it able to properly reverse block updates.
   */
  public static class LevelData {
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
      int oldType = (lowBytes[index] & 0xFF) | ((highBytes[index] & 0xFF) << 8);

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

  private final LevelData levelData = new LevelData();
  private final List<Packet> extAddPlayerNamePackets = new ArrayList<>();
  private final List<Packet> extAddEntity2Packets = new ArrayList<>();
  private final List<Packet> messages = new ArrayList<>();

  public void createReversedPacketIfNeeded(Packet packet) throws IOException {
    if (!levelData.isReady()) levelData.decode(packet);
    if (levelData.processTilePacket(packet)) return;

    if (packet.reversed != null || packet.noReversedPacket) return;

    Packet reversed = null;
    int opcode = packet.getDefinition().getOpcode();
    switch (opcode) {
      case 22 -> { // extAddPlayerName
        extAddPlayerNamePackets.add(packet);

        int nameId = packet.getNumericField("id").intValue();
        PacketBuilder extRemovePlayerNameBuilder = new PacketBuilder(
            PersistingPacketManager.getPacketManager().getOutgoingPacket(24));
        extRemovePlayerNameBuilder.putShort("id", nameId);

        reversed = extRemovePlayerNameBuilder.toPacket();
      }
      case 24 -> { // extRemovePlayerName
        int nameId = packet.getNumericField("id").intValue();

        for (int i = extAddPlayerNamePackets.size() - 1; i >= 0; i--) {
          Packet extAddPlayerNamePacket = extAddPlayerNamePackets.get(i);
          int id = extAddPlayerNamePacket.getNumericField("id").intValue();

          if (nameId == id) {
            reversed = extAddPlayerNamePacket;

            break;
          }
        }
      }
      case 33 -> { // extAddEntity2
        extAddEntity2Packets.add(packet);

        int id = packet.getNumericField("id").intValue();
        PacketBuilder removeEntityBuilder = new PacketBuilder(
            PersistingPacketManager.getPacketManager().getOutgoingPacket(12));
        removeEntityBuilder.putByte("id", id);

        reversed = removeEntityBuilder.toPacket();
      }
      case 12 -> { // removeEntity
        int id = packet.getNumericField("id").intValue();

        for (int i = extAddEntity2Packets.size() - 1; i >= 0; i--) {
          Packet extAddEntity2Packet = extAddEntity2Packets.get(i);
          int entityId = extAddEntity2Packet.getNumericField("id").intValue();

          if (id == entityId) {
            reversed = extAddEntity2Packet;

            break;
          }
        }
      }
      case 13 -> {
        // check if it's a normal chat message
        if (packet.getNumericField("id").intValue() == 0) messages.add(packet);
      }
    }
    if (opcode != 13 && !messages.isEmpty()) {
      int size;
      if ((size = messages.size()) >= 2) {
        for (int i = 0; i < size; i++) {
          int reversedI = size - i - 1;
          if (i == reversedI) continue;

          messages.get(i).reversed = messages.get(reversedI);
        }
      }

      messages.clear();
    }

    packet.reversed = reversed;

    if (reversed == null) packet.noReversedPacket = true;
  }
}
