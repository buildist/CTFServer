/*
 * Jacob_'s Capture the Flag for Minecraft Classic and ClassiCube
 * Copyright (c) 2010-2014 Jacob Morgan
 * Based on OpenCraft v0.2
 *
 * OpenCraft License
 *
 * Copyright (c) 2009 Graham Edgecombe, S�ren Enevoldsen and Brett Russell.
 * All rights reserved.
 *
 * Distribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *     * Distributions of source code must retain the above copyright notice,
 *       this list of conditions and the following disclaimer.
 *
 *     * Distributions in binary form must reproduce the above copyright
 *       notice, this list of conditions and the following disclaimer in the
 *       documentation and/or other materials provided with the distribution.
 *
 *     * Neither the name of the OpenCraft nor the names of its
 *       contributors may be used to endorse or promote products derived from
 *       this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 */
package org.opencraft.server.net.codec;

import org.apache.mina.core.buffer.IoBuffer;
import org.apache.mina.core.session.IoSession;
import org.apache.mina.filter.codec.CumulativeProtocolDecoder;
import org.apache.mina.filter.codec.ProtocolDecoderOutput;
import org.opencraft.server.net.MinecraftSession;
import org.opencraft.server.net.packet.Packet;
import org.opencraft.server.net.packet.PacketDefinition;
import org.opencraft.server.net.packet.PacketField;
import org.opencraft.server.net.packet.PacketManager;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.Map;

/**
 * An implement of a <code>ProtocolDecoder</code> which decodes buffers into Minecraft packet
 * objects then dispatches them.
 *
 * @author Graham Edgecombe
 */
public final class MinecraftProtocolDecoder extends CumulativeProtocolDecoder {

  /** The current packet being decoded. */
  private PacketDefinition currentPacket = null;

  private PacketManager manager;

  public MinecraftProtocolDecoder(PacketManager manager) {
    this.manager = manager;
  }

  public static Packet decode(PacketDefinition definition, IoBuffer buffer) {
    Map<String, Object> values = new HashMap<>();
    for (PacketField field : definition.getFields()) {
      Object value = null;
      switch (field.getType()) {
        case BYTE:
          value = buffer.get();
          break;
        case SHORT:
          value = buffer.getShort();
          break;
        case INT:
          value = buffer.getInt();
          break;
        case LONG:
          value = buffer.getLong();
          break;
        case BYTE_ARRAY:
          value = new byte[1024];
          buffer.get((byte[]) value);
          break;
        case BYTE_ARRAY_256:
          value = new byte[256];
          buffer.get((byte[]) value);
          break;
        case BYTE_ARRAY_320:
          value = new byte[320];
          buffer.get((byte[]) value);
          break;
        case STRING:
          byte[] bytes = new byte[64];
          buffer.get(bytes);
          try {
            value = new String(bytes, 0, 64, "Cp437");
          } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
          }
          if (definition.getOpcode() != 13) {
            value = ((String) value).trim();
          }
          break;
      }
      values.put(field.getName(), value);
    }

    return new Packet(definition, values);
  }

  @Override
  protected boolean doDecode(IoSession session, IoBuffer buffer, ProtocolDecoderOutput out)
      throws Exception {
    MinecraftSession minecraftSession = ((MinecraftSession) session.getAttribute("attachment"));
    if (currentPacket == null) {
      if (buffer.remaining() >= 1) {
        int opcode = buffer.getUnsigned();
        switch (opcode) {
          case 5:
          case 7:
          case 8:
            if (minecraftSession.isExtensionSupported("ExtendedBlocks")) {
              currentPacket = manager.getIncomingAltPacket(opcode);
            } else {
              currentPacket = manager.getIncomingPacket(opcode);
            }
            break;
          default:
            currentPacket = manager.getIncomingPacket(opcode);
        }
        if (currentPacket == null) {
          throw new IOException("Unknown incoming packet type (opcode = " + opcode + ").");
        }
      } else {
        return false;
      }
    }
    if (buffer.remaining() >= currentPacket.getLength()) {
      Packet packet = decode(currentPacket, buffer);
      currentPacket = null;
      out.write(packet);
      return true;
    } else {
      return false;
    }
  }
}
