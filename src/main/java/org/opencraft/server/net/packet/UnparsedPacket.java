package org.opencraft.server.net.packet;

import org.apache.mina.core.buffer.IoBuffer;
import org.opencraft.server.net.PersistingPacketManager;
import org.opencraft.server.net.codec.MinecraftProtocolDecoder;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.HashMap;

public class UnparsedPacket extends Packet {

  private final byte[] rawPacket;

  public UnparsedPacket(byte[] rawPacket) {
    super(null, new HashMap<>());

    this.rawPacket = rawPacket;
  }

  public Packet parse() {
    int length = rawPacket.length;
    if (length == 0) throw new IllegalStateException("Empty packet");

    int opcode = Byte.toUnsignedInt(rawPacket[0]);
    length--;
    PacketManager manager = PersistingPacketManager.getPacketManager();

    PacketDefinition definition;
    try {
      definition = manager.getOutgoingPacket(opcode);
      if (definition.getLength() != length) {
        definition = manager.getOutgoingAltPacket(opcode);
        if (definition.getLength() != length) {
          throw new IllegalStateException("Failed to find a packet "
              + "definition for opcode " +opcode + " which length would match " + length);
        }
      }
    } catch (ArrayIndexOutOfBoundsException | NullPointerException e) {
      throw new IllegalStateException("Unknown opcode " + opcode);
    }

    return MinecraftProtocolDecoder.decode(definition,
        IoBuffer.wrap(rawPacket, 1, (rawPacket.length - 1)));
  }

  @Override
  public int getLength() {
    return rawPacket.length;
  }

  @Override
  public byte[] toByteArray() {
    return rawPacket;
  }
}
