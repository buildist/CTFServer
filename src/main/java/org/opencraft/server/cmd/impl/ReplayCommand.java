package org.opencraft.server.cmd.impl;

import static org.opencraft.server.replay.ReplayFile.adjust;

import java.io.File;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.opencraft.server.cmd.Command;
import org.opencraft.server.cmd.CommandParameters;
import org.opencraft.server.model.Player;
import org.opencraft.server.net.MinecraftSession;
import org.opencraft.server.replay.ReplayFile;
import org.opencraft.server.replay.ReplayManager;
import org.opencraft.server.replay.ReplayThread;
import org.opencraft.server.util.Pair;

public class ReplayCommand implements Command {

  public static final int UNSPECIFIED = -2;
  public static final int BAD = -1;
  public static final int SHOULD_EXIT = 0;
  public static final int CONTEXT_EXPECTING_DAY = 1;
  public static final int CONTEXT_EXPECTING_MONTH = 2;
  public static final int CONTEXT_EXPECTING_YEAR = 3;
  public static final int CONTEXT_EXPECTING_ID = 4;
  public static final byte MODE_REPLAY = 0;
  public static final byte MODE_ONLY_VIEW_METADATA = 1;
  public static final byte MODE_VIEW_IDS = 2;
  public static final byte MODE_MARK_IMPORTANT = 3;

  private static final ReplayCommand INSTANCE = new ReplayCommand();
  private static final Map<String, Byte> REPLAY_PARAM_MODE_MAP = Map.of(
      "view", MODE_REPLAY,
      "save", MODE_MARK_IMPORTANT,
      "meta", MODE_ONLY_VIEW_METADATA,
      "info", MODE_ONLY_VIEW_METADATA,
      "list", MODE_VIEW_IDS
  );
  private static final List<String> VIEWER_ONLY_SUBCOMMANDS =
      List.of("stop", "speed", "time", "pause", "resume");

  private final byte mode;
  private final boolean spectatorModeRequired;

  public ReplayCommand() {
    this(MODE_REPLAY, true);
  }

  public ReplayCommand(byte mode, boolean spectatorModeRequired) {
    this.mode = mode;
    this.spectatorModeRequired = spectatorModeRequired;
  }

  public static ReplayCommand getCommand() {
    return INSTANCE;
  }

  public static int[] parseArguments(Player player, CommandParameters params) {
    int day = UNSPECIFIED;
    int month = UNSPECIFIED;
    int year = UNSPECIFIED;
    int id = UNSPECIFIED;

    int context = 0;
    for (int i = 0; i < params.getArgumentCount(); i++) {
      String argument = params.getStringArgument(i);
      boolean shouldClearContextLater = (context != 0);
      switch (context) {
        case CONTEXT_EXPECTING_DAY: {
          if (checkAlreadySpecified(player, day)) return result(false, day, month, year, id);
          day = nonNegativeInteger(player, params.getStringArgument(i));

          break;
        }
        case CONTEXT_EXPECTING_MONTH: {
          if (checkAlreadySpecified(player, month)) return result(false, day, month, year, id);
          month = nonNegativeInteger(player, params.getStringArgument(i));

          break;
        }
        case CONTEXT_EXPECTING_YEAR: {
          if (checkAlreadySpecified(player, year)) return result(false, day, month, year, id);
          year = nonNegativeInteger(player, params.getStringArgument(i));

          break;
        }
        case CONTEXT_EXPECTING_ID: {
          if (checkAlreadySpecified(player, id)) return result(false, day, month, year, id);
          id = nonNegativeInteger(player, params.getStringArgument(i));

          break;
        }
        default: {
          if (argument.equalsIgnoreCase("day")) {
            context = CONTEXT_EXPECTING_DAY;
          } else if (argument.equalsIgnoreCase("month")) {
            context = CONTEXT_EXPECTING_MONTH;
          } else if (argument.equalsIgnoreCase("year")) {
            context = CONTEXT_EXPECTING_YEAR;
          } else if (argument.equalsIgnoreCase("id")) {
            context = CONTEXT_EXPECTING_ID;
          } else {
            if (player != null) {
              player.sendMessage("- &eUnrecognized parameter (at i=" + i + "): " + argument);
            }

            return result(false, day, month, year, id);
          }

          break;
        }
      }
      if (shouldClearContextLater) context = 0;
    }

    return result(true, day, month, year, id);
  }

  // alternative syntax offered by Venk
  public static int[] parseArguments2(Player player, CommandParameters params, int offset) {
    Calendar calendar = Calendar.getInstance();
    int day = calendar.get(Calendar.DAY_OF_MONTH);
    int month = calendar.get(Calendar.MONTH) + 1;
    int year = calendar.get(Calendar.YEAR);
    int id = UNSPECIFIED;
    boolean autoSelectedDate = true;

    int count = params.getArgumentCount();
    boolean atLeastTwoArgs = (count >= offset + 2);
    if (count >= offset + 1) {
      String date = params.getStringArgument(offset);
      int maybeId;
      if ((maybeId = nonNegativeInteger(null, date)) != BAD) {
        if (atLeastTwoArgs) {
          player.sendMessage("- &eToo many parameters. Please make sure date is specified before id");
        }

        return result(!atLeastTwoArgs, day, month, year, maybeId, autoSelectedDate);
      }
      String[] dateParts = date.split("/");
      if (dateParts.length != 3) {
        if (player != null) player.sendMessage("- &eBad date format: " + date);

        return result(false, day, month, year, id, autoSelectedDate);
      }
      month = nonNegativeInteger(player, dateParts[0]);
      day = nonNegativeInteger(player, dateParts[1]);
      year = nonNegativeInteger(player, dateParts[2]);

      autoSelectedDate = false;
    }
    if (count >= offset + 2) {
      id = nonNegativeInteger(player, params.getStringArgument(offset + 1));
    }

    return result(true, day, month, year, id, autoSelectedDate);
  }

  private static int[] result(boolean success, int day, int month, int year, int id) {
    return result(success, day, month, year, id, false);
  }

  private static int[] result(
      boolean success, int day, int month, int year, int id, boolean autoSelectedDate
  ) {
    return new int[] { (success ? 1 : SHOULD_EXIT), day, month, year, id, (autoSelectedDate ? 1 : 0) };
  }

  private static boolean checkAlreadySpecified(Player player, int parameter) {
    if (parameter >= BAD) {
      if (player != null) player.sendMessage("- &eDetected a parameter that was specified twice");

      return true;
    }

    return false;
  }

  private static int nonNegativeInteger(Player player, String parameter) {
    int result;
    try {
      result = Integer.parseInt(parameter);
    } catch (NumberFormatException e) {
      if (player != null) player.sendMessage("- &e\"" + parameter + "\" cannot be converted to integer");

      return BAD;
    }
    if (result < 0) {
      if (player != null) player.sendMessage("- &e\"" + parameter + "\": expected a non-negative integer");

      return BAD;
    }

    return result;
  }

  @Override
  @SuppressWarnings("SynchronizationOnLocalVariableOrMethodParameter")
  public void execute(Player player, CommandParameters params) {
    if (player.team != -1 && spectatorModeRequired) {
      player.sendMessage("- &ePlease join the spectator team to use this command");

      return;
    }
    String firstParameter =
        (params.getArgumentCount() == 0 ? null : params.getStringArgument(0).toLowerCase());
    String firstParameterLc = (firstParameter != null ? firstParameter.toLowerCase() : null);
    boolean typedReplayAndHasParameter = (mode == MODE_REPLAY && firstParameter != null);
    if (player.watchingReplay) {
      if (typedReplayAndHasParameter) {
        switch (firstParameterLc) {
          case "stop": {
            player.stopWatchingReplay();

            break;
          }
          case "speed": {
            double min = 0.5D;
            double max = 4.0D;
            String badSpeedMessage = "- &ePlease specify a decimal from " + min + " to " + max;
            if (params.getArgumentCount() < 2) {
              player.sendMessage(badSpeedMessage);

              return;
            }
            String unparsedSpeed = params.getStringArgument(1);
            double speed;
            try {
              speed = Double.parseDouble(unparsedSpeed);
            } catch (NumberFormatException e) {
              player.sendMessage(badSpeedMessage);

              return;
            }
            if (Double.isNaN(speed)) {
              player.sendMessage(badSpeedMessage);

              return;
            }
            synchronized (player) {
              double oldSpeed = player.replaySpeed;
              player.replaySpeed = Math.max(Math.min(speed, max), min);
              player.replaySpeedChanged = (oldSpeed != player.replaySpeed);
            }

            break;
          }
          case "time": {
            if (params.getArgumentCount() < 2) {
              player.askedReplayTimestamp = true;

              return;
            }
            int timestamp = mmSsToTimestamp(params.getStringArgument(1));
            if (timestamp < 0) {
              boolean hadLiveChatOff = player.noLiveChatDuringReplay;
              if (hadLiveChatOff) player.noLiveChatDuringReplay = false;
              player.sendMessage("- &eExpected a timestamp in mm:ss format");
              if (hadLiveChatOff) player.noLiveChatDuringReplay = true; // fixme

              return;
            }
            synchronized (player) {
              player.replayTimestamp = timestamp;
              player.replayTimestampChanged = true;
            }

            break;
          }
          case "pause": {
            player.askedToPauseReplay = true;

            break;
          }
          case "resume": {
            synchronized (player) {
              player.askedToResumeReplay = true;

              player.notifyAll();
            }

            break;
          }
          case "reverse": {
            player.askedToToggleReplayReverseMode = true;

            break;
          }
          case "mute": {
            player.noLiveChatDuringReplay = true;

            break;
          }
          case "unmute": {
            player.noLiveChatDuringReplay = false;

            break;
          }
        }

        return;
      }
      player.usedCommandDuringReplay = true;

      return;
    }
    if (typedReplayAndHasParameter && VIEWER_ONLY_SUBCOMMANDS.contains(firstParameterLc)) {
      player.sendMessage("- &eThis subcommand is available only in viewer mode");

      return;
    }
    byte mode = this.mode;
    boolean newSyntax = false;
    int offset = 0;
    String subcommand = "";
    if (typedReplayAndHasParameter) {
      if (nonNegativeInteger(null, firstParameter) != BAD) {
        newSyntax = true;
      } else if (REPLAY_PARAM_MODE_MAP.containsKey(firstParameter)) {
        mode = REPLAY_PARAM_MODE_MAP.get(firstParameter);
        newSyntax = true;
        offset++;
        subcommand = firstParameter + " ";
      }
    }
    if (mode == MODE_VIEW_IDS && (firstParameter == null || firstParameter.contains("/"))) {
      newSyntax = true;
    }
    int[] result = (newSyntax ? parseArguments2(player, params, offset) :
                                parseArguments(player, params));
    if (result[0] == SHOULD_EXIT) return;

    int day = result[1];
    int month = result[2];
    int year = result[3];
    int id = result[4];
    boolean autoSelectedDate = (result[5] == 1);

    boolean needId = (mode != MODE_VIEW_IDS);
    if ((day < 0) || (month < 0) || (year < 0) || (id < 0 && needId)) {
      if (newSyntax) { // can happen only if id is required (thus it's not /replays)
        player.sendMessage("- &eUsage: &f/replay " + subcommand + "[mm/dd/yyyy] <id>");

        return;
      }
      player.sendMessage("- &eMissing required parameter(s)");
      player.sendMessage("- &eExpected to receive &fday <number> month <number>");
      player.sendMessage("   year <number>" + (needId ? " id <number>" : "") + " &ein any order");
      player.sendMessage("- &eDates in the &fmm/dd/yyyy&e format are also supported");
      if (needId) {
        player.sendMessage("- &eUse &f/replays &eif you need help with finding out");
        player.sendMessage("   &ethe replay id. Provide a date in the same way");
      }

      return;
    }

    if (autoSelectedDate) {
      player.sendMessage(String.format("- &eUsing the current server date: %s/%s/%d (mm/dd/yyyy)",
          adjust(month, 2), adjust(day, 2), year
      ));
    }
    boolean onlyViewMetadata = false;
    if (mode == MODE_REPLAY || (onlyViewMetadata = (mode == MODE_ONLY_VIEW_METADATA))) {
      if (!onlyViewMetadata) {
        MinecraftSession session = player.getSession();
        if (!session.isExtensionSupported("MessageTypes") ||
            !session.isExtensionSupported("EnvMapAspect") ||
            !session.isExtensionSupported("EnvColors") ||
            !session.isExtensionSupported("ExtPlayerList", 2) ||
            !session.isExtensionSupported("CustomParticles") ||
            !session.isExtensionSupported("FastMap")
        ) {
          player.sendMessage("- &eYour client does not support one of the required extension");
          player.sendMessage("- &ePlease update the game to the latest version to view replays");

          return;
        }
      }

      (new ReplayThread(player, day, month, year, id, onlyViewMetadata)).start();
    } else if (mode == MODE_MARK_IMPORTANT) {
      if (!player.isOp()) {
        player.sendMessage("- &eYou must be OP to do that!");

        return;
      }
      Pair<String, String> filenames = ReplayFile.getFilenames(day, month, year, id);
      String generalFilename = filenames.getFirst();
      File important = new File(filenames.getSecond());

      if (important.exists()) {
        player.sendMessage("- &eThis replay is already marked as important");

        return;
      }
      if (ReplayManager.getInstance().isBusy(generalFilename)) {
        player.sendMessage("- &eThe server still has not finished writing to this replay");
        player.sendMessage("- &ePlease try again after this game");

        return;
      }
      File replayFile = new File(generalFilename);
      if (!replayFile.exists()) {
        player.sendMessage("- &eThe specified replay does not exist");

        return;
      }
      if (!replayFile.renameTo(important)) {
        player.sendMessage("- &eFailed to mark this replay as important");

        return;
      }

      player.sendMessage("- &eThis replay is now safe from automatic cleanup");
    } else { // mode == MODE_VIEW_IDS
      List<Integer> availableIds = ReplayFile.availableIds(day, month, year);
      String answer = (availableIds.isEmpty() ? "&c<none>" :
          availableIds.stream().map(String::valueOf).collect(Collectors.joining(", ")));

      player.sendMessage("- &eAvailable IDs: " + answer);
    }
  }

  private int mmSsToTimestamp(String time) {
    String[] parts = time.split(":");
    if (parts.length != 2) return BAD;

    int minutes = nonNegativeInteger(null, parts[0]);
    int seconds = nonNegativeInteger(null, parts[1]);
    if (minutes < 0 || minutes > 59 || seconds < 0 || seconds > 59) return BAD;

    return (minutes * 60_000) + seconds * 1_000;
  }
}
