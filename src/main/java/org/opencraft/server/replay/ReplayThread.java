package org.opencraft.server.replay;

import java.io.IOException;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.opencraft.server.Server;
import org.opencraft.server.game.GameMode;
import org.opencraft.server.io.LevelGzipper;
import org.opencraft.server.model.Entity;
import org.opencraft.server.model.Player;
import org.opencraft.server.model.World;
import org.opencraft.server.net.ActionSender;
import org.opencraft.server.net.MinecraftSession;
import org.opencraft.server.net.packet.Packet;
import org.opencraft.server.net.packet.UnparsedPacket;
import org.opencraft.server.replay.ReplayFile.ReplayChunk;

import static org.opencraft.server.replay.ReplayFile.adjust;

public class ReplayThread extends Thread {

  private static final ThreadLocal<NumberFormat> NUMBER_FORMATTER =
      ThreadLocal.withInitial(() -> new DecimalFormat("#.##"));

  private final Player player;
  private final int day;
  private final int month;
  private final int year;
  private final int id;
  private final boolean onlyViewMetadata;
  private final List<ReplayChunk> chunksRead = new ArrayList<>();

  public ReplayThread(Player player, int day, int month, int year, int id, boolean onlyViewMetadata) {
    Objects.requireNonNull(player);

    this.player = player;
    this.day = day;
    this.month = month;
    this.year = year;
    this.id = id;
    this.onlyViewMetadata = onlyViewMetadata;

    setName(player.getName() + "'s replay thread");
    setDaemon(true);
  }

  public static boolean thisThread() {
    return (Thread.currentThread() instanceof ReplayThread);
  }

  /*
   * Returns true if (and only if) the given player is watching a replay and
   * the current operation over this player is executed by any thread other than ReplayThread.
   */
  public static boolean isUnsafe(Player player) {
    return player.watchingReplay && !thisThread();
  }

  private static String timestampToMmSs(int timestamp) {
    int seconds = timestamp / 1000;
    int minutes = seconds / 60;
    seconds -= minutes * 60;

    return adjust(minutes, 2) + ":" + adjust(seconds, 2);
  }

  private void clearLocalEntities() { // partially a copy-paste from UpdateTask.java
    Set<Entity> le = player.getLocalEntities();
    Object[] localEntities = le.toArray();
    for (Object object : localEntities) {
      Entity localEntity = (Entity) object;
      le.remove(localEntity);
      if (localEntity instanceof Player) {
        player.getActionSender().sendRemovePlayer((Player) localEntity);
      } else {
        player.getActionSender().sendRemoveEntity(localEntity);
      }
    }
  }

  private void clearAnnouncementAndKillFeed() {
    GameMode gameMode = World.getWorld().getGameMode();
    gameMode.clearKillFeedFor(player);
    gameMode.sendAnnouncement(player, "");
  }

  private void doLogic(ReplayFile file) throws IOException, InterruptedException {
    String map = file.getMap();
    player.sendMessage("- &eMap: " + map);
    player.sendMessage("- &eDate: " + (new Date(file.getRoundStartTimestamp())));
    player.sendMessage("- &eRecording started: " + (new Date(file.getRecordingStartTimestamp())));
    if (onlyViewMetadata) return;

    player.sendMessage("- &eUse '/leave' or '/replay stop' commands to quit viewer mode");

    ReplayChunk previous = null;
    boolean reverse = false;
    boolean reverseAutoSet = false;
    int chunkI = 0;
    ReverseData reverseData = new ReverseData();
    boolean forwarding = false;
    int forwardingTo = 0;
    boolean liveChatDisabled = false;
    global: while (true) {
      ReplayFile.ReplayChunk chunk;
      boolean shouldAddChunk = false;
      if (reverse) {
        if (chunkI < 0) break;

        chunk = chunksRead.get(chunkI);
      } else {
        if (chunkI < chunksRead.size()) {
          chunk = chunksRead.get(chunkI);
        } else if (file.isNextChunkAvailable()) {
          chunk = file.readNextChunk();
          shouldAddChunk = true;
        } else {
          break;
        }
      }
      int delta = chunk.deltaMillis();
      if (forwarding && (reverse ? delta <= forwardingTo : delta >= forwardingTo)) {
        player.sendMessage("- &eReached the given timestamp: &f" + timestampToMmSs(forwardingTo));
        player.replaySpeed = 1.0D;
        if (reverseAutoSet) {
          reverse = false;
          reverseAutoSet = false;
        }

        forwarding = false;
      }
      chunk.sleepUntilSendingThisChunk(player, previous);
      if (player.requestedToLeaveReplay) return;
      checkUsedCommand();

      List<Packet> packets = chunk.packets();
      MinecraftSession session = player.getSession();
      for (
          int i = (reverse ? packets.size() - 1 : 0);
          (reverse ? i >= 0 : i < packets.size());
          i += (reverse ? -1 : 1)
      ) {
        Packet packet = packets.get(i);
        if (packet instanceof UnparsedPacket) {
          packets.set(i, (packet = ((UnparsedPacket) packet).parse()));
        }
        if (reverse) {
          String name = packet.getDefinition().getName();

          if (name.startsWith("level_")) break global; // we've reached the beginning

          if (packet.reversed != null) session.send(packet.reversed);
          else                         session.send(packet);

          continue;
        }
        reverseData.createReversedPacketIfNeeded(packet);

        session.send(packet);
      }
      previous = chunk;
      if (shouldAddChunk) chunksRead.add(chunk);
      chunkI += (reverse ? -1 : 1);

      int previousDelta = chunk.deltaMillis();
      synchronized (player) {
        if (player.replaySpeedChanged) {
          if (forwarding) {
            player.sendMessage("- &eForwarding the replay was cancelled");
            player.sendMessage("- &eTry &f/replay time <mm/ss>&e again if needed");

            forwarding = false;
          }
          player.sendMessage("- &eThe replay speed is now &f" +
              NUMBER_FORMATTER.get().format(player.replaySpeed) + "x");

          player.replaySpeedChanged = false;
        }
        if (player.replayTimestampChanged) {
          player.replayTimestampChanged = false;

          if (player.replayTimestamp < previousDelta && !reverse) {
            reverse = true;
            reverseAutoSet = true;
            chunkI--;
          }
          forwarding = true;
          forwardingTo = player.replayTimestamp;
          double newReplaySpeed = 100.0D;
          int toWait = (int) ((forwardingTo - previousDelta) / (newReplaySpeed * 1000));
          player.sendMessage("- &eYou will be brought to the specified timestamp in &f" + toWait + "&es.");
          player.sendMessage("- &eLet us forward some events a real quick...");
          player.replaySpeed = newReplaySpeed;

          /*
           * Nothing bad should happen if "/replay time" is executed multiple
           * times during forwarding = true. All necessary checks are already done.
           */
        }
        if (player.askedReplayTimestamp) {
          player.sendMessage("- &eThe current timestamp is &f" + timestampToMmSs(previousDelta));

          player.askedReplayTimestamp = false;
        }
        if (player.askedToPauseReplay) {
          player.askedToPauseReplay = false;

          player.sendMessage("- &ePaused");
          boolean asked;
          while (!(asked = player.askedToResumeReplay) && shouldWait()) {
            player.wait(100L); // the lock will be lifted here
          }
          player.askedToResumeReplay = false;

          if (asked) player.sendMessage("- &eResumed");
        }
        if (player.askedToToggleReplayReverseMode) {
          if (!reverseAutoSet) {
            reverse = !reverse;
            if (reverse) chunkI--;
            player.sendMessage("- &eReverse mode: &f" + (reverse ? "on" : "off"));
          } else {
            player.sendMessage("- &ePlease try again after the forwarding mode finishes");
          }

          player.askedToToggleReplayReverseMode = false;
        }
        if (liveChatDisabled != player.noLiveChatDuringReplay) {
          liveChatDisabled = player.noLiveChatDuringReplay;

          player.sendMessage("- &eLive chat: &f" + (liveChatDisabled ? "off" : "on"));
        }
      }
    }
    if (forwarding) {
      player.sendMessage("- &eCould not bring you to &f" + timestampToMmSs(forwardingTo));
      player.sendMessage("- &eLooks like the replay is shorter than that");
      player.sendMessage("");
    }
    player.sendMessage("- &eFinished reading the replay, type /leave to quit the viewer");
    if (forwarding) player.sendMessage("- &ePlease start it again if needed");
  }

  @Override
  public void run() {
    if (!onlyViewMetadata) {
      synchronized (player) {
        if (player.watchingReplay) {
          player.sendMessage("- &eYou are already watching a replay");

          return;
        }
        player.watchingReplay = true;
        player.usedCommandDuringReplay = false;
        player.replaySpeed = 1.0D;
        player.replaySpeedChanged = false;
        player.replayTimestampChanged = false;
        player.askedReplayTimestamp = false;
        player.askedToPauseReplay = false;
        player.askedToResumeReplay = false;
        player.askedToToggleReplayReverseMode = false;
        player.noLiveChatDuringReplay = false;
      }
    }

    ReplayFile file_ = null;
    boolean finishedLogic = false;
    try (ReplayFile file = new ReplayFile(day, month, year, id)) {
      file.setReading(true);

      if (!file.canRead()) {
        player.sendMessage("- &eCould not find such a replay");

        return;
      }
      if (ReplayManager.getInstance().isBusy(file)) {
        player.sendMessage("- &eThis replay file is not ready yet");

        return;
      }
      file.open();
      file.readHeader();
      if (!file.canRead()) {
        // replay was captured using a newer version of the server software
        player.sendMessage("- &eCannot read this replay, this might be a temporary issue");

        return;
      }
      file_ = file; // intentionally assigning at the point the header was read

      if (!onlyViewMetadata) {
        clearLocalEntities();
        clearAnnouncementAndKillFeed();

        GameMode.removeBlockDefAndZones(player, World.getWorld().getLevel());
      }
      doLogic(file);
      finishedLogic = true;

      if (!onlyViewMetadata) {
        synchronized (player) {
          while (shouldWait()) {
            checkUsedCommand();
            boolean usedSubcommand = false;
            if (player.replaySpeedChanged) {
              usedSubcommand = true;
              player.replaySpeedChanged = false;
            } else if (player.replayTimestampChanged) {
              usedSubcommand = true;
              player.replayTimestampChanged = false;
            } else if (player.askedReplayTimestamp) {
              usedSubcommand = true;
              player.askedReplayTimestamp = false;
            } else if (player.askedToPauseReplay) {
              usedSubcommand = true;
              player.askedToPauseReplay = false;
            } else if (player.askedToResumeReplay) {
              usedSubcommand = true;
              player.askedToResumeReplay = false;
            } else if (player.askedToToggleReplayReverseMode) {
              usedSubcommand = true;
              player.askedToToggleReplayReverseMode = false;
            }
            if (usedSubcommand) {
              player.sendMessage("- &ePlease start the replay again to use this command");
            }

            player.wait(100L);
          }

          if (player.requestedToLeaveReplay) {
            player.requestedToLeaveReplay = false;
          }
        }
      }
    } catch (InterruptedException e) {
      interrupt();

      if (!finishedLogic) player.sendMessage("- &eThe operation was interrupted");
    } catch (IOException e) {
      Server.log("I/O error " + (finishedLogic ?
          "during waiting for player to quit" : "during reading a replay"));
      Server.log(e);

      if (!finishedLogic) player.sendMessage("- &eAn error occurred while reading the replay");
    } catch (Throwable t) {
      Server.log("Unknown error in " + player.getName() + "'s ReplayThread");
      Server.log(t);

      player.sendMessage("- &cAn unknown error occurred. Please contact the server administrator");
    } finally {
      if (!onlyViewMetadata) {
        MinecraftSession session = player.getSession();
        if (session.getPlayer() != null) { // still connected?
          clearAnnouncementAndKillFeed();

          ActionSender actionSender = player.getActionSender();
          for (short id = 0; id < 255; id++) { // do not remove -1 (255)
            actionSender.sendRemovePlayerName(id);
            actionSender.sendRemoveEntity(id);
          }
          if (file_ != null && file_.getFileVersion() >= 2) {
            // manually doing GameMode#removeBlockDefAndZones without loading the level
            for (short id : file_.getCustomBlockIds()) {
              actionSender.sendRemoveBlockDefinition(id);
            }
            if (file_.hasRedSpawnSelectionCuboid()) {
              actionSender.sendRemoveSelectionCuboid(0);
            }
            if (file_.hasBlueSpawnSelectionCuboid()) {
              actionSender.sendRemoveSelectionCuboid(1);
            }
          }
          LevelGzipper.getLevelGzipper().gzipLevel(session);
        }

        synchronized (player) {
          player.watchingReplay = false;
          player.usedCommandDuringReplay = false;
        }

        player.getUI().invalidateHUD();
      }
    }
  }

  // expected to be executed under synchronized (player) {...}
  private boolean shouldWait() {
    return !player.requestedToLeaveReplay && player.getId() != -1;
  }

  private void checkUsedCommand() {
    if (player.usedCommandDuringReplay) {
      player.sendMessage("- &eUnfortunately, you cannot use any commands except /leave");
      player.sendMessage("- &ewhile watching a replay. This may be a temporary limitation");

      player.usedCommandDuringReplay = false;
    }
  }
}
