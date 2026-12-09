package me.cxiy.cxvisuals.mc.modules.chat;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.gui.UiSounds;
import me.cxiy.cxvisuals.modules.chat.ChatModule;
import me.cxiy.cxvisuals.modules.chat.Echoes;
import me.cxiy.cxvisuals.modules.chat.Speakers;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

public final class Chat {
  private static final int NAME_MIN = 3;
  private static final int NAME_MAX = 16;
  private static final float PING_PITCH = 1.5F;

  private static final long ROSTER_NANOS = 2_000_000_000L;
  private static final Map<String, UUID> ROSTER = new HashMap<>();
  private static final Echoes ECHOES = new Echoes();

  private static ChatModule module;
  private static ClientPlayNetworkHandler rosterOwner;
  private static long rosterAt;
  private static int rosterSize = -1;
  private static UUID sender;

  private Chat() {}

  public static ChatModule create(McKeyBinder keys) {
    module = new ChatModule(keys);
    return module;
  }

  public static ChatModule module() {
    return module;
  }

  public static void sender(UUID id) {
    sender = id;
  }

  public static void sent(String text, boolean command) {
    if (command) {
      ECHOES.command(text, System.nanoTime());
    } else {
      ECHOES.chat(text, System.nanoTime());
    }
  }

  public static boolean hides(Text message, boolean fromPlayer) {
    if (module == null || !module.live()) {
      return false;
    }
    MinecraftClient minecraft = MinecraftClient.getInstance();
    PlayerEntity self = minecraft.player;
    ClientPlayNetworkHandler connection = minecraft.getNetworkHandler();
    if (self == null || connection == null) {
      return false;
    }
    String text = Speakers.plain(message.asUnformattedString());
    String name = self.getGameProfile().getName();
    long now = System.nanoTime();
    UUID from = sender;
    String speaker = null;
    if (from == null) {
      speaker = Speakers.speaker(text);
      if (speaker != null) {
        from = roster(connection).get(speaker.toLowerCase(Locale.ROOT));
      }
      if (from == null) {
        from = scan(connection, text);
      }
    }
    int origin = ChatModule.SERVER;
    double distance = Double.POSITIVE_INFINITY;
    if (from != null) {
      if (from.equals(self.getUuid())) {
        origin = ChatModule.OWN;
      } else {
        origin = ChatModule.PLAYER;
        PlayerEntity other = minecraft.world == null ? null : minecraft.world.getPlayerByUuid(from);
        if (other != null) {
          distance = self.distanceTo(other);
        }
      }
    } else if (speaker != null || fromPlayer) {
      origin = ChatModule.PLAYER;
    }
    if (origin != ChatModule.OWN
        && (Speakers.isSelf(speaker, name)
            || ECHOES.echoes(text, now)
            || origin == ChatModule.SERVER && ECHOES.feedback(now))) {
      origin = ChatModule.OWN;
    }
    ChatModule.Verdict verdict =
        module.judge(
            text, name, origin, distance, System.currentTimeMillis());
    if (verdict == ChatModule.Verdict.MATCH && module.ping.get()) {
      UiSounds.vanilla("note.pling", PING_PITCH);
    }
    return verdict == ChatModule.Verdict.HIDE;
  }

  private static UUID scan(ClientPlayNetworkHandler connection, String text) {
    int length = text.length();
    int start = -1;
    for (int i = 0; i <= length; i++) {
      boolean word =
          i < length
              && (Character.isLetterOrDigit(text.charAt(i)) && text.charAt(i) < 128
                  || text.charAt(i) == '_');
      if (word) {
        if (start < 0) {
          start = i;
        }
        continue;
      }
      if (start >= 0) {
        int size = i - start;
        if (size >= NAME_MIN && size <= NAME_MAX) {
          UUID found = roster(connection).get(text.substring(start, i).toLowerCase(Locale.ROOT));
          if (found != null) {
            return found;
          }
        }
        start = -1;
      }
    }
    return null;
  }

  private static Map<String, UUID> roster(ClientPlayNetworkHandler connection) {
    long now = System.nanoTime();
    int size = connection.getPlayerList().size();
    if (connection != rosterOwner || size != rosterSize || now - rosterAt > ROSTER_NANOS) {
      rosterOwner = connection;
      rosterSize = size;
      rosterAt = now;
      ROSTER.clear();
      for (PlayerListEntry info : connection.getPlayerList()) {
        UUID id = info.getProfile().getId();
        String name = info.getProfile().getName().toLowerCase(Locale.ROOT);
        ROSTER.put(name, id);
        if (name.startsWith(".")) {
          ROSTER.putIfAbsent(name.substring(1), id);
        }
        Text display = info.getDisplayName();
        if (display != null) {
          for (String word : display.asUnformattedString().split("[^A-Za-z0-9_]+")) {
            if (word.length() >= NAME_MIN) {
              ROSTER.putIfAbsent(word.toLowerCase(Locale.ROOT), id);
            }
          }
        }
      }
    }
    return ROSTER;
  }
}
