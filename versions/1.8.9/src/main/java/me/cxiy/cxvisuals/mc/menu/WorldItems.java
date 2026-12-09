package me.cxiy.cxvisuals.mc.menu;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.mc.mixin.ListWidgetAccessor;
import me.cxiy.cxvisuals.mc.mixin.SelectWorldScreenAccessor;
import me.cxiy.cxvisuals.menu.model.Item;
import me.cxiy.cxvisuals.menu.model.ItemList;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.world.level.storage.LevelSummary;

/** The saved worlds of the vanilla world list; picks go through the vanilla list. */
final class WorldItems implements ItemList {
  private static final String SEPARATOR = "  ·  ";

  private final SelectWorldScreen screen;
  private final ListWidgetAccessor list;
  private final DateFormat dates = new SimpleDateFormat();
  private final Map<LevelSummary, Item> items = new IdentityHashMap<>();

  WorldItems(SelectWorldScreen screen, Object list) {
    this.screen = screen;
    this.list = (ListWidgetAccessor) list;
  }

  private List<LevelSummary> worlds() {
    return ((SelectWorldScreenAccessor) screen).cxvisuals$worlds();
  }

  @Override
  public int size() {
    return Math.min(list.cxvisuals$entryCount(), worlds().size());
  }

  @Override
  public Item get(int index) {
    return items.computeIfAbsent(worlds().get(index), this::describe);
  }

  private Item describe(LevelSummary world) {
    Item item = new Item();
    item.title = world.getDisplayName();
    String played =
        world.getLastPlayed() > 0L ? dates.format(new Date(world.getLastPlayed())) : "";
    item.first =
        StyledText.of(
            played.isEmpty() ? world.getFileName() : world.getFileName() + SEPARATOR + played);
    String mode =
        world.isHardcore()
            ? I18n.translate("gameMode.hardcore")
            : I18n.translate("gameMode." + world.getGameMode().getName());
    String cheats = world.cheatsEnabled() ? SEPARATOR + I18n.translate("selectWorld.cheats") : "";
    item.second = StyledText.of(mode + cheats);
    item.flagged = world.requiresConversion();
    item.icon = QuickPlayBridge.worldIcon(MinecraftClient.getInstance(), world);
    return item;
  }

  @Override
  public int selected() {
    for (int i = 0; i < size(); i++) {
      if (list.cxvisuals$selected(i)) {
        return i;
      }
    }
    return NONE;
  }

  @Override
  public void select(int index) {
    list.cxvisuals$select(index, false, 0, 0);
  }

  @Override
  public void open(int index) {
    list.cxvisuals$select(index, true, 0, 0);
  }

  @Override
  public String empty() {
    return Lang.tr("No worlds yet. Create one to start playing.");
  }
}
