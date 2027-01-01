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
package org.opencraft.server.model;

import de.gesundkrank.jskills.IPlayer;
import de.gesundkrank.jskills.Rating;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.opencraft.server.Configuration;
import org.opencraft.server.Constants;
import org.opencraft.server.Server;
import org.opencraft.server.game.GameMode;
import org.opencraft.server.game.impl.CTFGameMode;
import org.opencraft.server.game.impl.GameSettings;
import org.opencraft.server.net.ActionSender;
import org.opencraft.server.net.FakePlayerBase;
import org.opencraft.server.net.FakePlayerBase.FakeMinecraftSession;
import org.opencraft.server.net.MinecraftSession;
import org.opencraft.server.net.PingList;
import org.opencraft.server.persistence.LoadPersistenceRequest;
import org.opencraft.server.persistence.SavePersistenceRequest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.Map;
import org.opencraft.server.util.TeamUtils;
import tf.jacobsc.utils.DuelKt;
import tf.jacobsc.utils.RatingKt;
import tf.jacobsc.utils.RatingSystem;
import tf.jacobsc.utils.RatingType;

/**
 * Represents a connected player.
 *
 * @author Graham Edgecombe
 */
public class Player extends Entity implements IPlayer {

  public static short NAME_ID = 0;

  // Shared
  private final MinecraftSession session;
  private final String name;
  private final Map<String, Object> attributes = new HashMap<String, Object>();
  public short nameId;
  public boolean isNewPlayer = false;
  public boolean appendingChat = false;
  public String partialChatMessage = "";
  public String lastMessage;
  public String announcement = "";
  public long lastTNTTime;
  public long lastMessageTime;
  public long lastPacketTime;
  public long lastQuoteTime;
  public int heldBlock = 0;
  public boolean isInSmokeZone = false;
  public boolean joinedDuringTournamentMode;
  public boolean muted = false;
  public boolean frozen = false;
  public boolean AFK = false;
  public long moveTime = 0;
  public int team = -1;
  public int outOfBoundsBlockChanges = 0;
  public int lagTNTs = 0;
  public int placeBlock = -1;
  public boolean placeSolid = false;
  public boolean isHidden = false;
  public boolean isLegal = true;
  public Position lastLegalPosition = new Position(0, 0, 0);
  public int boxStartX = -1;
  public int boxStartY = -1;
  public int boxStartZ = -1;
  public int buildMode;
  public Position linePosition;
  public Rotation lineRotation;
  public long flamethrowerTime = 0;
  public float flamethrowerFuel = Constants.FLAME_THROWER_FUEL;
  private boolean flamethrowerEnabled = false;
  public long creeperTime;
  public long grenadeTime;
  public long lineTime;
  public long rocketTime;
  public Position rocketStartPosition;
  public long smokeGrenadeTime;
  public int headBlockType = 0;
  public Position headBlockPosition = null;
  public int currentRoundPointsEarned = 0;
  public Player duelChallengedBy = null;
  public Player duelPlayer = null;

  // Stats
  public int kills = 0;
  public int defKills = 0;
  public int midKills = 0;
  public int atkKills = 0;
  public int highestKillStreak = 0;
  public int highestDeathStreak = 0;
  public int mineKills = 0;
  public int tntKills = 0;
  public int tagKills = 0;
  public int deaths = 0;
  public int mineDeaths = 0;
  public int tntDeaths = 0;
  public int tagDeaths = 0;
  public int grenadeKills = 0;
  public int grenadeDeaths = 0;
  public int grenadesThrown = 0;
  public int rocketKills = 0;
  public int rocketDeaths = 0;
  public int rocketsShot = 0;
  public int flagsTaken = 0;
  public int flagsLost = 0;
  public int linesUsed = 0;
  public int pointsSpent = 0;
  public int captures = 0;
  public int duelKills = 0;

  public int bountySet = 0;
  public Player bountied = null;
  public Player bountiedBy = null;
  public int bountyKills = 0;
  public int bountyAmount = 0;
  public boolean bountyMode = false;
  public int lastAmount = 0;
  public boolean bountyActive = false;
  public HashSet<String> ignorePlayers = new HashSet<String>();
  private ActionSender actionSender = null;
  private Player instance;
  private Thread followThread;
  private AtomicBoolean follow = new AtomicBoolean(false);
  public ChatMode chatMode = ChatMode.DEFAULT;
  public Player chatPlayer;
  public boolean sendCommandLog = false;
  public final PingList pingList = new PingList();
  private final PlayerUI ui;
  public Position safePosition = new Position(0, 0, 0);
  private int currentRoundPoints = Constants.INITIAL_PLAYER_POINTS;
  public boolean streamerMode = false;
  public Player following = null;
  public int followingIndex = -1;
  public String followMode = "none";
  public volatile boolean watchingReplay;
  public volatile boolean requestedToLeaveReplay;
  public volatile boolean usedCommandDuringReplay;
  public volatile double replaySpeed;
  public boolean replaySpeedChanged;
  public int replayTimestamp;
  public boolean replayTimestampChanged;
  public volatile boolean askedReplayTimestamp;
  public volatile boolean askedToPauseReplay;
  public volatile boolean askedToResumeReplay;
  public volatile boolean askedToToggleReplayReverseMode;
  public volatile boolean noLiveChatDuringReplay;

  // CTF
  public final LinkedList<Mine> mines = new LinkedList<Mine>();
  public int killstreak = 0;
  public int deathstreak = 0;
  private long safeTime = 0;
  public boolean hasTNT = false;
  public int tntX;
  public int tntY;
  public int tntZ;
  public int tntRadius = 2;
  public boolean hasFlag = false;
  public boolean brush = false;
  public boolean hasVoted = false;
  public boolean hasNominated = false;
  // STORE STUFF
  public int bigTNTRemaining = 0;
  public boolean isCreepering = false;
  public long edgeZoneEntryTime = 0;

  // Laser Tag
  private int ammo;
  private int health;
  public boolean isDead = false;
  public boolean isReloading = false;
  public int reloadStep = 0;

  public Player(MinecraftSession session, String name) {
    this.session = session;
    this.name = name;
    instance = this;
    nameId = NAME_ID;
    NAME_ID++;
    if (NAME_ID == 256) {
      NAME_ID = 0;
    }
    ui = World.getWorld().getGameMode().createPlayerUI(this);
    setAmmo(GameSettings.getInt("Ammo"));
    setHealth(GameSettings.getInt("Health"));
    setPoints(GameSettings.getInt("InitialPoints"));
  }

  public Rating getRating(RatingType type) {
    String name = type.lowerName();
    Object mu = getAttribute(name + "RatingMu");
    Object sigma = getAttribute(name + "RatingSigma");
    if (mu == null || sigma == null) {
      return RatingSystem.Companion.getDefaultRating();
    }

    try {
      return new Rating((double) mu, (double) sigma);
    } catch (Exception e) {
      return RatingSystem.Companion.getDefaultRating();
    }
  }

  public Rating getTeamRating() {
    return getRating(RatingType.Team);
  }

  public Rating getDuelRating() {
    return getRating(RatingType.Duel);
  }

  public Rating getCasualRating() {
    return getRating(RatingType.Casual);
  }

  public Integer getRatedGamesFor(RatingType type) {
    return getIntAttribute(type.lowerName() + "MatchesCount");
  }

  public void setRating(RatingType type, Rating rating) {
    String name = type.lowerName();
    setAttribute(name + "RatingMu", rating.getMean());
    setAttribute(name + "RatingSigma", rating.getStandardDeviation());
    incIntAttribute(name + "MatchesCount");
  }

  public boolean isUsingManualTNT() {
    Object manualTNT = getAttribute("manualTNT");

    if (manualTNT == null) {
      return false;
    }

    return (boolean) manualTNT;
  }

  public void enableManualTNT() {
    setAttribute("manualTNT", true);
  }

  public void disableManualTNT() {
    setAttribute("manualTNT", false);
  }

  public void hideTntParticles() {
    setAttribute("tntParticles", false);
  }

  public void showTntParticles() {
    setAttribute("tntParticles", true);
  }

  public boolean shouldShowTntParticles() {
    Object tntParticles = getAttribute("tntParticles");

    if (tntParticles == null) {
      return true;
    }

    return (boolean) tntParticles;
  }

  public boolean canSee(Player otherPlayer) {
    Player camera = FakePlayerBase.CAMERA_MAN;
    if (otherPlayer == camera) return false;

    // Hide spectators in tourney mode
    if (team == -1 && otherPlayer.team == -1 && GameSettings.getBoolean("Tournament") && World.getWorld().getGameMode().tournamentGameStarted) {
      return false;
    }

    // Don't allow cameraman to see spectators
    return !otherPlayer.isHidden && (otherPlayer.team != -1 || (team == -1 && this != camera));
  }

  public int getAmmo() {
    return ammo;
  }

  public void setAmmo(int value) {
    this.ammo = value;
  }

  public int getHealth() {
    return health;
  }

  public void setHealth(int value) {
    this.health = value;
  }

  public static Position getSpawnPos() {
    Level l = World.getWorld().getLevel();
    boolean done = false;
    int x = 0;
    int z = l.ceiling - 4;
    int y = 0;
    for (int i = 0; i < 1000; i++) {
      x = (int) (Math.random() * l.getWidth());
      y = (int) (Math.random() * l.getDepth());
      int block = 0;

      for (z = l.ceiling - 4; z > 0; z--) {
        block = l.getBlock(x, y, z);
        if (block != 0) {
          break;
        }
      }
      if (block != 0) {
        done = true;
        z += 2;
        break;
      }
    }
    return new Position(x * 32 + 16, y * 32 + 16, z * 32 + 16);
  }

  public static Player getPlayer(String name, ActionSender source) {
    Player player = null;
    for (Player p : World.getWorld().getPlayerList().getPlayers()) {
      if (p.getName().toLowerCase().equals(name.toLowerCase())) {
        return p;
      }
      if (p.getName().toLowerCase().contains(name.toLowerCase())) {
        if (player == null) {
          player = p;
        } else {
          player = null;
          if (source != null) {
            source.sendChatMessage("- &e\"" + name + "\" matches multiple players.");
          }
          break;
        }
      }
    }
    return player;
  }

  public static Player setAttributeFor(String name, String k, String v, ActionSender source) {
    Player player = getPlayer(name, source);
    if (player != null) {
      player.setAttribute(k, v);
      return player;
    } else {
      Player p = new Player(null, name);
      try {
        new LoadPersistenceRequest(p).perform();
        p.setAttribute(k, v);
        new SavePersistenceRequest(p).perform();
      } catch (Exception e) {
        source.sendChatMessage("- &eError setting attribute: " + e.toString());
        Server.log(e);
      }
      return null;
    }
  }

  public static String getAttributeFor(String name, String k, ActionSender source) {
    Player player = getPlayer(name, source);
    if (player != null) {
      if (player.getAttribute(k) == null) {
        return null;
      } else {
        return player.getAttribute(k).toString();
      }
    } else {
      Player p = new Player(null, name);
      try {
        new LoadPersistenceRequest(p).perform();
        if (p.getAttribute(k) == null) {
          return null;
        } else {
          return p.getAttribute(k).toString();
        }
      } catch (Exception e) {
        source.sendChatMessage("- &eError getting attribute: " + e.toString());
        Server.log(e);
      }
      return null;
    }
  }

  public void removeMine(Mine m) {
    synchronized (mines) {
      mines.remove(m);
    }
  }

  public void clearMines() {
    synchronized (mines) {
      for (Mine m : mines) {
        World.getWorld().removeMine(m);
        World.getWorld().getLevel().setBlock((m.x - 16) / 32, (m.y - 16) / 32, (m.z - 16) / 32, 0);
      }
      mines.clear();
    }
  }

  public void clearTnt() {
    if (hasTNT) {
      hasTNT = false;
      World.getWorld().getLevel().setBlock(tntX, tntY, tntZ, 0);
      tntX = 0;
      tntY = 0;
      tntZ = 0;
    }
  }

  public void ignore(Player p) {
    if (p.isOp()) {
      getActionSender().sendChatMessage("- &eYou cannot ignore operators.");
    } else {
      String name = p.name;
      if (!ignorePlayers.contains(name)) {
        ignorePlayers.add(name);
        getActionSender()
            .sendChatMessage(
                "- &eNow ignoring " + p.parseName() + ". Use this " + "command again to stop");
      } else {
        ignorePlayers.remove(name);
        getActionSender().sendChatMessage("- &eNo longer ignoring " + p.getColoredName());
      }
    }
  }

  public boolean isIgnored(Player p) {
    return ignorePlayers.contains(p.name);
  }

  public void sendMessage(String message) {
    getActionSender().sendChatMessage(message);
  }

  public void toggleFlameThrower() {
    if (!World.getWorld().getGameMode().tournamentGameStarted) {
      this.getActionSender().sendChatMessage("- &eThe game has not started!");
      return;
    }

    if (team == -1) {
      return;
    }

    if (isFlamethrowerEnabled()) {
      disableFlameThrower();
    } else {
      enableFlameThrower();
    }
    flamethrowerTime = System.currentTimeMillis();
  }

  public void enableFlameThrower() {
    this.flamethrowerEnabled = true;
    this.getActionSender().sendChatMessage("- &eFlame thrower enabled.");
  }

  public void disableFlameThrower() {
    if (flamethrowerEnabled) {
      if (this.linePosition != null) {
        World.getWorld().getLevel().clearFire(this, this.linePosition, this.lineRotation);
      }
      this.flamethrowerEnabled = false;
      this.getActionSender().sendChatMessage("- &eFlame thrower disabled.");
    }
  }

  public boolean isFlamethrowerEnabled() {
    return this.flamethrowerEnabled;
  }
  /// Def = in player's own third. Mid = middle third. Atk = enemy third.
  public void calculateKillSide(Player defender) {
    int width = World.getWorld().getLevel().getWidth();
    int enemyX = defender.getPosition().toBlockPos().getX();

    int third = width / 3;

    if (this.team == 0) {
      if (enemyX < third) {
        this.defKills++;
      } else if (enemyX < third * 2) {
        this.midKills++;
      } else {
        this.atkKills++;
      }
    } else if (this.team == 1) {
      if (enemyX > width - third) {
        this.defKills++;
      } else if (enemyX > third) {
        this.midKills++;
      } else {
        this.atkKills++;
      }
    }
  }

  public void gotKill(Player defender) {
    if (defender.team == -1 || defender.team == team) {
      return;
    }

    kills++;
    calculateKillSide(defender);
    deathstreak = 0;
    killstreak++;
    if (killstreak > highestKillStreak) {
      highestKillStreak = killstreak;
    }
    Killstats.kill(this, defender);
    if (killstreak % 5 == 0) {
      World.getWorld()
          .broadcast("- " + getColoredName() + " &bhas a killstreak of " + killstreak + "!");
    }
    setIfMax("maxKillstreak", killstreak);
    if (duelPlayer == defender) {
      duelKills++;
      if (duelKills == 3) {
        World.getWorld()
            .broadcast(
                "- "
                    + getColoredName()
                    + " &bhas defeated "
                    + duelPlayer.getColoredName()
                    + " &bin a duel!");
        incStat("duelWins");
        (new RatingSystem(RatingType.Duel)).setRatings(this, duelPlayer);
        getActionSender().sendChatMessage("- &eDR: " + RatingKt.displayRating(getDuelRating()));
        duelPlayer.getActionSender().sendChatMessage("- &eDR: " + RatingKt.displayRating(duelPlayer.getDuelRating()));
        duelPlayer.incStat("duelLosses");

        duelChallengedBy = null;

        duelPlayer.duelChallengedBy = null;

        duelPlayer.duelPlayer = null;
        duelPlayer = null;

        sendToTeamSpawn();
      }
    }
    KillLog.getInstance().logKill(this, defender);
  }

  public void follow(final Player p) {
    if (p == null && followThread != null) {
      follow.set(false);
    } else if (p != null) {
      if (followThread != null) {
        follow.set(false);
        followThread.interrupt();
        try {
          followThread.join(1);
        } catch (InterruptedException ex) {
          return;
        }
      }
      follow.set(true);
      followThread =
          new Thread(
              () -> {
                while (follow.get()) {
                  Position pos = p.getPosition();
                  Rotation r = p.getRotation();
                  getActionSender().sendTeleport(pos, r);
                  try {
                    Thread.sleep(1000);
                  } catch (InterruptedException ex) {
                  }
                }
              });
      followThread.start();
    }
  }

  public void died(Player attacker) {
    deaths++;
    this.isCreepering = false;
    if (killstreak >= 10) {
      World.getWorld()
          .broadcast(
              "- "
                  + attacker.getColoredName()
                  + " &bended "
                  + getColoredName()
                  + "&b's killstreak of "
                  + killstreak);
    }

    killstreak = 0;
    deathstreak++;
    if (deathstreak > highestDeathStreak) {
      highestDeathStreak = deathstreak;
    }

    attacker.setIfMax("maxKillstreakEnded", killstreak);
    incStat("deaths");
    World.getWorld().getGameMode().checkForUnbalance(this);
    if (isFlamethrowerEnabled()) {
      disableFlameThrower();
    }
    if (this.bountyMode) {
      if (this.team == -1) {
        this.bountiedBy.addPoints(this.bountyAmount);
        this.bountied = null;
        this.bountiedBy = null;
        this.bountyMode = false;
      } else {
        if (this == attacker) {
          // nothing
        } else {
          if (attacker == this.bountiedBy) {
            // nothing
          } else {
            if (this.bountied == this) {
              attacker.bountyKills++;
              if (attacker.bountyKills == attacker.lastAmount + 5) {
                World.getWorld()
                    .broadcast(
                        "- "
                            + attacker.getColoredName()
                            + " &bhas collected "
                            + "the bounty of "
                            + this.bountyAmount
                            + "on "
                            + this.getColoredName()
                            + "!");
                attacker.addPoints(this.bountyAmount);
                this.bountied = null;
                this.bountiedBy = null;
                this.bountyMode = false;
                this.bountyAmount = 0;
                attacker.lastAmount = attacker.bountyKills;
              }
            }
          }
        }
      }
    }

    if (org.opencraft.server.game.impl.GameSettings.getBoolean("Elimination")) {
      World.getWorld().getGameMode().checkEliminationLives(this);
    }
  }

  public String getNameChar() {
    if (isOp()) {
      if (team == 0) {
        return TeamUtils.getDarkerColorCode(GameSettings.getString("Team1Color"));
      } else if (team == 1) {
        return TeamUtils.getDarkerColorCode(GameSettings.getString("Team2Color"));
      } else {
        return "&8";
      }
    } else {
      if (team == 0) {
        return TeamUtils.getColorCode(GameSettings.getString("Team1Color"));
      } else if (team == 1) {
        return TeamUtils.getColorCode(GameSettings.getString("Team2Color"));
      } else {
        return "&7";
      }
    }
  }

  public boolean isVIP() {
    return (!GameSettings.getBoolean("Tournament")
        && getAttribute("VIP") != null
        && getAttribute("VIP").equals("true"))
        || isOp();
  }

  public boolean isOp() {
    return (getAttribute("IsOperator") != null && getAttribute("IsOperator").equals("true"));
  }

  public String parseName() {
    return getNameChar() + name + "&e";
  }

  public void makeInvisible() {
    for (Player p : World.getWorld().getPlayerList().getPlayers(true)) {
      if (this != p) {
        p.getActionSender().sendRemoveEntity(instance);
      }
    }
  }

  public void makeVisible() {
    for (Player p : World.getWorld().getPlayerList().getPlayers(true)) {
      if (this != p && p.team == -1) {
        if (p.getSession().isExtensionSupported("ExtPlayerList", 2)) {
          p.getActionSender().sendExtSpawn(instance);
        } else {
          p.getActionSender().sendSpawn(instance);
        }
      }
    }
  }

  public void autoJoinTeam() {
    GameMode gameMode = World.getWorld().getGameMode();
    String team;
    if (gameMode.redPlayers > gameMode.bluePlayers) {
      team = "blue";
    } else if (gameMode.bluePlayers > gameMode.redPlayers) {
      team = "red";
    } else {
      if (Math.random() < 0.5) {
        team = "red";
      } else {
        team = "blue";
      }
    }
    joinTeam(team);
  }

  public void joinTeam(String team) {
    joinTeam(team, true);
  }

  public void joinTeam(String team, boolean sendMessage) {
    if (!(team.equals("red") || team.equals("blue") || team.equals("spec"))) {
      return;
    }

    if (!team.equals("spec") && GameSettings.getBoolean("Elimination")) {
      Map<Player, Integer> eliminationLives = World.getWorld().getGameMode().eliminationLives;
      if (!eliminationLives.containsKey(this)) {
        int defaultLives = GameSettings.getInt("EliminationLives");
        eliminationLives.put(this, defaultLives);
      }
    }

    if (this.team == -1 && !team.equals("spec")) {
      getActionSender()
          .sendChatMessage(
              "- &aThis map was contributed by: " + World.getWorld().getLevel().getCreator());
    }
    this.following = null;
    this.isCreepering = false;
    if (isHidden && !team.equals("spec")) {
      Server.log(getName() + " is now unhidden");
      makeVisible();
      getActionSender().sendChatMessage("- &eYou are now visible");
      isHidden = false;
    }

    if (this.following != null) {
      this.getActionSender().sendAddPlayer(this.following, false); // Show the previous followed player if the follower switches targets
    }

    this.following = null;
    this.followMode = "none";
    this.followingIndex = -1;
    this.makeVisible();

    Level l = World.getWorld().getLevel();
    GameMode gameMode = World.getWorld().getGameMode();
    if (gameMode.voting) {
      return;
    }
    if (this.team == 0) {
      gameMode.redPlayers--;
    } else if (this.team == 1) {
      gameMode.bluePlayers--;
    }
    RatingKt.checkForTeamAbandonment(this);
    int diff = gameMode.redPlayers - gameMode.bluePlayers;
    boolean unbalanced = false;
    if (!GameSettings.getBoolean("Tournament")) {
      if (diff >= 1 && team.equals("red")) {
        unbalanced = true;
      } else if (diff <= -1 && team.equals("blue")) {
        unbalanced = true;
      }
    }
    for (Player p : World.getWorld().getPlayerList().getPlayers(true)) {
      if (p != this) {
        p.getActionSender().sendRemovePlayer(this);
      }
    }
    gameMode.playerChangedTeam(this);
    if (team.equals("red")) {
      if (this.team == -1) {
        makeVisible();
      }
      if (unbalanced && gameMode.redPlayers > gameMode.bluePlayers) {
        gameMode.bluePlayers++;
        this.team = 1;
        team = "blue";

        session.getActionSender().sendHotbar((short) Constants.BLOCK_TNT_BLUE, 0); // Add blue TNT to the hotbar
        session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_BLUE, 1); // Add blue TNT to the block menu
        session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_RED, 0); // Remove red TNT from the block menu

        getActionSender().sendChatMessage("- Red team is full.");
      } else {
        gameMode.redPlayers++;
        this.team = 0;


      }
    } else if (team.equals("blue")) {
      if (this.team == -1) {
        makeVisible();
      }
      if (unbalanced && gameMode.bluePlayers > gameMode.redPlayers) {
        gameMode.redPlayers++;
        this.team = 0;
        team = "red";

        session.getActionSender().sendHotbar((short) Constants.BLOCK_TNT_RED, 0); // Add red TNT to the hotbar
        session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_RED, 1); // Add red TNT to the block menu
        session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_BLUE, 0); // Remove blue TNT from the block menu

        this.getActionSender().sendChatMessage("- Blue team is full.");
      } else {
        gameMode.bluePlayers++;
        this.team = 1;
      }
    } else {
      this.team = -1;
    }

    if (this.team == 0) {
      session.getActionSender().sendHotbar((short) Constants.BLOCK_TNT_RED, 0); // Add red TNT to the hotbar
      session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_RED, 1); // Add red TNT to the block menu
      session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_BLUE, 0); // Remove blue TNT from the block menu
    } else if (this.team == 1) {
      session.getActionSender().sendHotbar((short) Constants.BLOCK_TNT_BLUE, 0); // Add blue TNT to the hotbar
      session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_BLUE, 1); // Add blue TNT to the block menu
      session.getActionSender().sendInventoryOrder((short) Constants.BLOCK_TNT_RED, 0); // Remove red TNT from the block menu
    }

    DuelKt.abandonDuel(this);
    for (Player p : World.getWorld().getPlayerList().getPlayers(true)) {
      if (p.canSee(this)) {
        p.getActionSender().sendAddPlayer(this, p == this);
      }

      if (p == this) {
        continue;
      }

      if (!canSee(p)) {
        getActionSender().sendRemoveEntity(p);
      } else {
        if (p.getSession().isExtensionSupported("ExtPlayerList", 2)) {
          getActionSender().sendExtSpawn(p);
        } else {
          getActionSender().sendSpawn(p);
        }
      }
    }

    if (sendMessage) {
      World.getWorld().broadcast("- " + parseName() + " joined the " + team + " team");
    }

    session.getActionSender()
        .sendHackControl(Configuration.getConfiguration().isTest() || this.team == -1);

    Position position = getTeamSpawn();
    getActionSender().sendTeleport(position, getTeamSpawnRotation());
    setPosition(position);
    clearMines();
    clearTnt();

    if (isNewPlayer) {
      setAttribute("rules", "true");
      isNewPlayer = false;
    }
  }

  public void setInt(String a, int value) {
    setAttribute(a, value);
  }

  public void setIfMax(String a, int value) {
    if (value > getInt(a)) {
      setInt(a, value);
    }
  }

  public int getInt(String a) {
    return (Integer) getAttribute(a);
  }

  public void incStat(String a) {
    if (getAttribute(a) == null) {
      setAttribute(a, 0);
    }
    setAttribute(a, (Integer) getAttribute(a) + 1);
  }

  public void addPoints(int n) {
    currentRoundPointsEarned += n;
    currentRoundPoints += n;
  }

  public int getPoints() {
    return currentRoundPoints;
  }

  public void setPoints(int n) {
    currentRoundPoints = n;
  }

  public void subtractPoints(int n) {
    currentRoundPoints -= n;
  }

  public void kickForHacking() {
    getActionSender().sendLoginFailure("You were kicked for hacking!");
    getSession().close();
    World.getWorld().broadcast("- &e" + getName() + " was kicked for hacking!");
  }

  public void sendToTeamSpawn() {
    // If player dies while flamethrower is on, don't leave remnants on the map.
    if (isFlamethrowerEnabled()) {
      World.getWorld().getLevel().clearFire(this, linePosition, lineRotation);
    }
    getActionSender().sendTeleport(getTeamSpawn(), new Rotation(team == 0 ? 64 : 192, 0));
  }

  public Position getTeamSpawn() {
    if (World.getWorld().getLevel().mode == Level.TDM) {
      return World.getWorld().getLevel().getTDMSpawn();
    }
    switch (team) {
      case 0:
        return World.getWorld().getLevel().redSpawnPosition;
      case 1:
        return World.getWorld().getLevel().blueSpawnPosition;
      case -1:
        return Math.random() < 0.5
            ? World.getWorld().getLevel().redSpawnPosition
            : World.getWorld().getLevel().blueSpawnPosition;
      default:
        return null;
    }
  }

  public Rotation getTeamSpawnRotation() {
    switch (team) {
      case 0:
        return World.getWorld().getLevel().redSpawnRotation;
      case 1:
        return World.getWorld().getLevel().blueSpawnRotation;
      case -1:
        return Math.random() < 0.5
            ? World.getWorld().getLevel().redSpawnRotation
            : World.getWorld().getLevel().blueSpawnRotation;
      default:
        return null;
    }
  }

  public String getSkinUrl() {
    return null;
  }

  /**
   * Sets an attribute of this player.
   *
   * @param name  The name of the attribute.
   * @param value The value of the attribute.
   * @return The old value of the attribute, or <code>null</code> if there was no previous attribute
   * with that name.
   */
  public Object setAttribute(String name, Object value) {
    return attributes.put(name, value);
  }

  /**
   * Gets an attribute.
   *
   * @param name The name of the attribute.
   * @return The attribute, or <code>null</code> if there is not an attribute with that name.
   */
  public Object getAttribute(String name) {
    return attributes.get(name);
  }

  public Integer getIntAttribute(String name) {
    Object value = attributes.get(name);
    if (value == null) return 0;
    return (Integer) value;
  }

  public Integer incIntAttribute(String name) {
    Integer inc = getIntAttribute(name) + 1;
    setAttribute(name, inc);
    return inc;
  }

  /**
   * Checks if an attribute is set.
   *
   * @param name The name of the attribute.
   * @return <code>true</code> if set, <code>false</code> if not.
   */
  public boolean isAttributeSet(String name) {
    return attributes.containsKey(name);
  }

  /**
   * Removes an attribute.
   *
   * @param name The name of the attribute.
   * @return The old value of the attribute, or <code>null</code> if an attribute with that name did
   * not exist.
   */
  public Object removeAttribute(String name) {
    return attributes.remove(name);
  }

  @Override
  public String getName() {
    return name;
  }

  public String getColoredName() {
    return getNameChar() + name;
  }

  public String getListName() {
    String playerHasFlag = hasFlag ? "&l[!] " : "";

    List<String> characteristics = new ArrayList<>();
    if (AFK) characteristics.add("AFK");
    if (muted) characteristics.add("Muted");
    if (watchingReplay) characteristics.add("Replaying");
    String playerSuffix = (!characteristics.isEmpty() ?
        "    &7(" + String.join(", ", characteristics) + ")" : "");

    String listName =
        playerHasFlag + getColoredName() + "    &f" + currentRoundPoints + playerSuffix;
    return listName.substring(0, Math.min(64, listName.length()));
  }

  /**
   * Gets the player's session.
   *
   * @return The session.
   */
  public MinecraftSession getSession() {
    return session;
  }

  /**
   * Gets this player's action sender.
   *
   * @return The action sender.
   */
  public ActionSender getActionSender() {
    if (session != null) {
      return session.getActionSender();
    } else {
      return actionSender;
    }
  }

  public void setActionSender(ActionSender actionSender) {
    this.actionSender = actionSender;
  }

  /**
   * Gets the attributes map.
   *
   * @return The attributes map.
   */
  public Map<String, Object> getAttributes() {
    return attributes;
  }

  public void step(int ticks) {
    if (World.getWorld().getPlayerList().size() >= GameSettings.getMaxPlayers() && !isBot()) {
      if (System.currentTimeMillis() - moveTime < 100 && AFK) {
        World.getWorld().broadcast("- " + parseName() + " is no longer AFK");
        AFK = false;
      }
      // TODO: Find a way to check if player is still AFK after changing levels
      if (System.currentTimeMillis() - moveTime > 60 * 60000 && AFK && moveTime != 0) {
        World.getWorld().broadcast("- " + parseName() + " was auto-kicked (AFK for 60 minutes)");
        getActionSender().sendLoginFailure("You were auto-kicked for being AFK for 60+ minutes.");
        getSession().close();
      }
    }

    if (System.currentTimeMillis() - moveTime > 3 * 60000 && !AFK && moveTime != 0) {
      World.getWorld().broadcast("- " + parseName() + " is auto-AFK (Not moved in 3 minutes)");
      AFK = true;
    }

    // Reset lag TNT checker
    if (lastTNTTime > 0 && System.currentTimeMillis() - lastTNTTime >= 5000) {
      lagTNTs = 0;
      lastTNTTime = 0;
    }

    World.getWorld().getGameMode().processPlayerMove(this);
    if (isFlamethrowerEnabled()) {
      int duration = GameSettings.getInt("FlameThrowerDuration");
      // ticks a second
      float rate = (float) Constants.FLAME_THROWER_FUEL / duration;
      long time = System.currentTimeMillis();
      long dt = time - flamethrowerTime;
      // Rate in seconds, dt in milliseconds
      flamethrowerFuel -= rate * dt / 1000;
      flamethrowerTime = time;
      if (flamethrowerFuel <= 0) { // Out of fuel
        disableFlameThrower();
        flamethrowerFuel = 0;
      }
      // Was flame thrower disabled because they ran out of fuel?
      if (isFlamethrowerEnabled()) {
        if (!getPosition().equals(linePosition)
            || !getRotation().equals(lineRotation)) {
          if (linePosition != null) {
            World.getWorld().getLevel().clearFire(this, linePosition, lineRotation);
          }
          World.getWorld().getLevel().drawFire(this, getPosition(), getRotation());
          linePosition = getPosition();
          lineRotation = getRotation();
        }
        ((CTFGameMode) World.getWorld()
            .getGameMode())
            .processFlamethrower(this, linePosition, lineRotation);
      }
    } else {
      if (flamethrowerFuel != (float) Constants.FLAME_THROWER_FUEL) {
        if (GameSettings.getBoolean("AutoRechargeFlamethrower")) {
          int chargeTime = GameSettings.getInt("FlameThrowerRechargeTime");
          float rechargeRate = (float) Constants.FLAME_THROWER_FUEL / chargeTime;
          long time = System.currentTimeMillis();
          long dt = time - flamethrowerTime;
          // Recharge rate in seconds, dt in milliseconds
          flamethrowerFuel += rechargeRate * dt / 1000;
          flamethrowerTime = time;

          if (flamethrowerFuel >= Constants.FLAME_THROWER_FUEL) {
            flamethrowerFuel = Constants.FLAME_THROWER_FUEL;
            getActionSender().sendChatMessage("- &eFlame thrower charged.");
          }
        }
      }
    }
    ui.setFlamethrower(Math.round(flamethrowerFuel));

      /* if(hasFlag) {
          headBlockType = team == 0 ? 28 : 21;
      }
      else */
    if (duelPlayer != null) {
      headBlockType = 41;
    } else {
      headBlockType = 0;
    }
    if (headBlockType != 0) {
      Position blockPos = getPosition().toBlockPos();
      Position newPosition = new Position(blockPos.getX(), blockPos.getY(), blockPos.getZ() + 3);
      if (!newPosition.equals(headBlockPosition)) {
        if (headBlockPosition != null) {
          World.getWorld().getLevel().setBlock(headBlockPosition, 0);
        }
        if (World.getWorld().getLevel().getBlock(newPosition) == 0) {
          headBlockPosition = newPosition;
          World.getWorld().getLevel().setBlock(headBlockPosition, headBlockType);
        } else {
          headBlockPosition = null;
        }
      }
    } else if (headBlockPosition != null) {
      World.getWorld().getLevel().setBlock(headBlockPosition, 0);
    }
    ui.step(ticks);
  }

  public boolean canKill(Player p, boolean sendMessage) {
    if (duelPlayer != null && p != duelPlayer) {
      if (sendMessage) {
        getActionSender()
            .sendChatMessage(
                "- &eYou cannot kill "
                    + p.parseName()
                    + " since you are"
                    + " dueling "
                    + duelPlayer.parseName()
                    + ". Only they can hurt you right now.");
      }
      return false;
    } else if (duelPlayer == null && p.duelPlayer != null) {
      if (sendMessage) {
        getActionSender()
            .sendChatMessage(
                "- &eYou cannot kill "
                    + p.parseName()
                    + " since they "
                    + "are dueling "
                    + p.duelPlayer.parseName()
                    + ". They cannot capture your flag or kill "
                    + "anyone else right now.");
      }
      return false;
    } else {
      // no point in sending a message anymore as specs are invisible
      return p.team != -1;
    }
  }

  public void markSafe() {
    safeTime = System.currentTimeMillis();
  }

  public boolean isSafe() {
    long curTime = System.currentTimeMillis();

    return curTime - safeTime < Constants.SAFE_TIME
      || (
        GameSettings.getBoolean("CreeperShield")
          && (curTime - creeperTime < (long)(1000 * GameSettings.getFloat("CreeperTime")))
      );
  }

  public boolean isBot() {
    return (getSession() instanceof FakeMinecraftSession);
  }

  public synchronized void stopWatchingReplay() {
    if (!watchingReplay) {
      sendMessage("- &eYou are not currently watching any replay");

      return;
    }
    requestedToLeaveReplay = true;

    notifyAll();
  }

  public PlayerUI getUI() {
    return ui;
  }
}
