package me.cxiy.cxvisuals.mc.menu;

import java.util.Base64;
import java.util.IdentityHashMap;
import java.util.Map;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.mc.mixin.ListWidgetAccessor;
import me.cxiy.cxvisuals.menu.model.Item;
import me.cxiy.cxvisuals.menu.model.ItemList;
import net.minecraft.client.gui.screen.multiplayer.LanScanWidget;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import net.minecraft.client.gui.widget.LanServerEntry;
import net.minecraft.client.gui.widget.ServerEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.resource.language.I18n;

/** The saved and LAN servers of the vanilla server list; vanilla pings them while it draws. */
final class ServerItems implements ItemList {
  private static final long PINGING = -2L;
  private static final int GAME_PROTOCOL = 47;
  private static final long[] REACH = {150L, 300L, 600L, 1000L};

  private final MultiplayerScreen screen;
  private final MultiplayerServerListWidget list;
  private final Map<Object, Item> items = new IdentityHashMap<>();

  ServerItems(MultiplayerScreen screen, MultiplayerServerListWidget list) {
    this.screen = screen;
    this.list = list;
  }

  @Override
  public int size() {
    return ((ListWidgetAccessor) list).cxvisuals$entryCount();
  }

  @Override
  public Item get(int index) {
    EntryListWidget.Entry entry = list.getEntry(index);
    Item item = items.computeIfAbsent(entry, key -> new Item());
    if (entry instanceof ServerEntry server) {
      fill(item, server.getServer());
    } else if (entry instanceof LanServerEntry lan) {
      item.title = I18n.translate("lanServer.title");
      item.first = StyledText.of(lan.getServer().getMotd());
      item.second = StyledText.of(lan.getServer().getAddressPort());
    } else if (entry instanceof LanScanWidget) {
      item.header = true;
      item.title = StyledText.strip(I18n.translate("lanServer.scanning"));
    }
    return item;
  }

  private static void fill(Item item, ServerInfo server) {
    item.title = server.name == null ? "" : server.name;
    item.signal = !server.online || server.ping == PINGING ? Item.BUSY : bars(server.ping);
    item.flagged = server.online && server.protocolVersion != GAME_PROTOCOL;
    item.trailing =
        item.flagged ? StyledText.strip(server.version) : StyledText.strip(server.playerCountLabel);
    if (item.stamp != server.label) {
      item.stamp = server.label;
      String[] lines = server.label == null ? new String[0] : server.label.split("\n", 2);
      item.first = lines.length > 0 ? StyledText.of(lines[0].strip()) : StyledText.EMPTY;
      item.second = lines.length > 1 ? StyledText.of(lines[1].strip()) : StyledText.EMPTY;
    }
    if (item.icon == null && server.getIcon() != null) {
      item.icon = decode(server.getIcon());
    }
  }

  /** Decodes the base64 icon the server list stores (no data URI prefix); null if absent or bad. */
  static byte[] decode(String icon) {
    if (icon == null) {
      return null;
    }
    try {
      return Base64.getMimeDecoder().decode(icon);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** Signal bars for a ping in milliseconds; zero for a negative ping. */
  static int bars(long ping) {
    if (ping < 0L) {
      return 0;
    }
    for (int i = 0; i < REACH.length; i++) {
      if (ping < REACH[i]) {
        return Item.BARS - i;
      }
    }
    return 1;
  }

  @Override
  public int selected() {
    int selected = list.getSelected();
    return selected < 0 || selected >= size() ? NONE : selected;
  }

  @Override
  public void select(int index) {
    screen.selectEntry(index);
  }

  @Override
  public void open(int index) {
    screen.selectEntry(index);
    screen.connect();
  }

  @Override
  public String empty() {
    return Lang.tr("No servers saved yet. Add one, or connect directly.");
  }
}
