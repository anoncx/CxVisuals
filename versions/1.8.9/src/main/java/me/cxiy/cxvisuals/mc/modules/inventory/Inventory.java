package me.cxiy.cxvisuals.mc.modules.inventory;

import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.core.module.ClientSettings;
import me.cxiy.cxvisuals.gui.ExplorerPanel;
import me.cxiy.cxvisuals.gui.RecipePanel;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.gui.Themes;
import me.cxiy.cxvisuals.gui.spatial.Spring;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.compat.Keys;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.modules.inventory.Catalog;
import me.cxiy.cxvisuals.modules.inventory.Favorites;
import me.cxiy.cxvisuals.modules.inventory.Handles;
import me.cxiy.cxvisuals.modules.inventory.InventoryHost;
import me.cxiy.cxvisuals.modules.inventory.InventoryModule;
import me.cxiy.cxvisuals.modules.inventory.Recipe;
import me.cxiy.cxvisuals.modules.inventory.RecipeBook;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CraftingTableScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.SurvivalInventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.inventory.slot.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Formatting;
import org.lwjgl.input.Keyboard;

/**
 * The item list and recipe browser drawn beside inventory and container screens. Container
 * previews, map previews and SkyBlock data of the modern version do not exist on 1.8.9.
 */
public final class Inventory implements InventoryHost {
  private static final float MARGIN = 20.0F;
  private static final int MIN_COLUMNS = 2;
  private static final float GUTTER = 14.0F;
  private static final float OPEN_AT = 0.3F;
  private static final float CELL_GUI = 18.0F;
  private static final float MAX_FRAME_SECONDS = 0.1F;
  private static final int TIPS_PER_TICK = 96;
  private static final int DIM = 0x8C000000;
  private static final float HOT_ZONE = 48.0F;
  private static final float PEEK = 18.0F;
  private static final float LIVE_AT = 0.75F;
  private static final float GRACE_SECONDS = 1.6F;

  private static Inventory self;
  private static InventoryModule module;

  private final KeyBinding recipeKey;
  private final KeyBinding usageKey;
  private final KeyBinding favoriteKey;
  private final KeyBinding hideKey;
  private final KeyBinding searchKey;
  private final Handles handles = Stacks.handles();
  private final Catalog catalog = new Catalog(handles);
  private final Favorites favorites;
  private final ExplorerPanel explorer;
  private final RecipePanel recipes;
  private final McCanvas canvas = new McCanvas();
  private final Themes themes;
  private final Spring peek = Spring.critical(170.0F);

  private RecipeBook book = RecipeBook.EMPTY;
  private boolean built;
  private boolean placed;
  private boolean live;
  private float lastX = -1.0F;
  private float lastY = -1.0F;
  private float grace;
  private int tipCursor;
  private long lastNanos;
  private float pointer = 1.0F;
  private float cellSize = 36.0F;
  private HandledScreen shown;
  private boolean recipeOpen;
  private int tooltipHandle = Handles.NONE;
  private List<String> pendingTooltip;

  private Inventory(McKeyBinder keys, InventoryModule owner, ClientSettings client) {
    recipeKey = keys.mapping(InventoryModule.RECIPE_KEY);
    usageKey = keys.mapping(InventoryModule.USAGE_KEY);
    favoriteKey = keys.mapping(InventoryModule.FAVORITE_KEY);
    hideKey = keys.mapping(InventoryModule.HIDE_KEY);
    searchKey = keys.mapping(InventoryModule.SEARCH_KEY);
    favorites = new Favorites(owner.favorites, handles);
    explorer = new ExplorerPanel(owner, handles, catalog, favorites, this, client.motion::get);
    recipes = new RecipePanel(handles, this, client.motion::get);
    themes = new Themes(client);
  }

  /** Builds the module and its screen overlay; call once while the mod initialises. */
  public static InventoryModule create(McKeyBinder keys, ClientSettings client) {
    module = new InventoryModule(keys);
    self = new Inventory(keys, module, client);
    return module;
  }

  /** Builds the item data once the first world is up and fills in search text over time. */
  public static void tick(MinecraftClient mc) {
    if (self != null && module.live() && mc.world != null) {
      self.update(mc);
    }
  }

  /** Resets the overlay for a freshly opened container screen. */
  public static void opened(HandledScreen screen) {
    if (self != null) {
      self.shown = screen;
      self.recipeOpen = false;
      self.recipes.reset();
      self.explorer.open(module.side.get() == InventoryModule.Side.RIGHT);
      self.peek.snap(1.0F);
      self.grace = GRACE_SECONDS;
    }
  }

  /** Forgets the container screen that was showing the overlay. */
  public static void closed() {
    if (self != null) {
      self.shown = null;
      self.recipeOpen = false;
    }
  }

  private static boolean active(HandledScreen screen) {
    return self != null && module.live() && self.built && self.eligible(screen);
  }

  /** Draws the overlay over a container screen; call after its slots, before its tooltip. */
  public static void render(
      HandledScreen screen,
      int mouseX,
      int mouseY,
      int left,
      int top,
      int width,
      int height,
      Slot hovered) {
    if (active(screen)) {
      self.draw(mouseX, mouseY, left, top, width, height, hovered);
    }
  }

  /** Takes the item tooltip the overlay wants drawn this frame, or null. */
  public static List<String> takeTooltip() {
    if (self == null) {
      return null;
    }
    List<String> lines = self.pendingTooltip;
    self.pendingTooltip = null;
    return lines;
  }

  /** Whether the vanilla slot tooltip should stay hidden because the overlay is under the mouse. */
  public static boolean hidesTooltip(HandledScreen screen) {
    return active(screen) && self.covering();
  }

  /** Returns true when the overlay used the click. */
  public static boolean mouseClicked(HandledScreen screen, int x, int y, int button) {
    return active(screen) && self.click(x, y, button);
  }

  /** Returns true when the overlay used the release. */
  public static boolean mouseReleased(HandledScreen screen, int x, int y) {
    return active(screen) && self.release(x, y);
  }

  /** Returns true when the overlay used the drag. */
  public static boolean mouseDragged(HandledScreen screen, int x) {
    return active(screen) && self.drag(x);
  }

  /** Returns true when the overlay used the wheel; x and y are in game GUI units. */
  public static boolean mouseScrolled(HandledScreen screen, float x, float y, float amount) {
    return active(screen) && self.scroll(x, y, amount);
  }

  /** Returns true when the overlay used the key and vanilla must not see it. */
  public static boolean keyPressed(HandledScreen screen, char character, int code, Slot hovered) {
    return active(screen) && self.key(character, code, hovered);
  }

  /** Whether the pointer is over the overlay, so vanilla must not show its slot tooltip. */
  private boolean covering() {
    return recipeOpen || (placed && live && explorer.contains(lastX, lastY));
  }

  private boolean eligible(HandledScreen screen) {
    if (screen instanceof CreativeInventoryScreen || MinecraftClient.getInstance().world == null) {
      return false;
    }
    return module.storage.get()
        || screen instanceof SurvivalInventoryScreen
        || screen instanceof CraftingTableScreen;
  }

  /** Builds the item data on first use and keeps filling search text. */
  private void update(MinecraftClient mc) {
    if (!built) {
      build();
    }
    fillTips(mc);
  }

  /** Fills the catalog and recipe book; a failure is logged and the overlay stays empty. */
  private void build() {
    built = true;
    try {
      catalog.replace(VanillaData.items());
      book = new RecipeBook(VanillaData.recipes());
      recipes.book(book);
      favorites.refresh();
    } catch (RuntimeException e) {
      CxVisualsClient.LOG.error("Inventory data failed to build", e);
    }
  }

  /** Adds the tooltip text of a few more items to the search index each tick. */
  private void fillTips(MinecraftClient mc) {
    int size = handles.size();
    if (tipCursor >= size || mc.player == null) {
      return;
    }
    int end = Math.min(size, tipCursor + TIPS_PER_TICK);
    for (; tipCursor < end; tipCursor++) {
      ItemStack stack = Stacks.get(tipCursor);
      if (stack == null) {
        continue;
      }
      StringBuilder text = new StringBuilder();
      List<String> lines = stack.getTooltip(mc.player, false);
      for (int i = 1; i < lines.size(); i++) {
        text.append(Formatting.strip(lines.get(i))).append(' ');
      }
      handles.describe(tipCursor, text.toString());
    }
  }

  /** Lays out and draws the item list and recipe overlay for this frame. */
  private void draw(
      int mouseX, int mouseY, int left, int top, int width, int height, Slot hovered) {
    Gfx gfx = Gfx.INSTANCE;
    int guiScale = Math.max(1, gfx.guiScale());
    float scale = McCanvas.interfaceScale(gfx.frameHeight());
    pointer = guiScale / scale;
    cellSize = CELL_GUI * pointer;
    long now = System.nanoTime();
    float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, MAX_FRAME_SECONDS);
    lastNanos = now;
    tooltipHandle = Handles.NONE;
    grace = Math.max(0.0F, grace - dt);

    float screenWidth = gfx.frameWidth() / scale;
    float screenHeight = gfx.frameHeight() / scale;
    boolean listed = module.listing() && module.visible.get();
    placed = false;
    float mx = mouseX * pointer;
    float my = mouseY * pointer;
    lastX = mx;
    lastY = my;
    boolean overlay = recipeOpen || !recipes.gone();
    if (!listed && !overlay) {
      return;
    }

    gfx.begin();
    canvas.begin(gfx, scale, guiScale);
    Theme theme = themes.get();
    if (listed) {
      drawExplorer(theme, mx, my, dt, screenWidth, screenHeight, left, top, width, height);
    }
    if (overlay) {
      canvas.roundRect(
          0.0F, 0.0F, screenWidth, screenHeight, 0.0F, Theme.withAlpha(DIM, recipes.phase()));
      recipes.layout(screenWidth, screenHeight, cellSize);
      recipes.draw(canvas, theme, recipeOpen ? mx : -1.0F, recipeOpen ? my : -1.0F, dt);
      if (recipes.closed()) {
        recipeOpen = false;
      }
    }
    canvas.end();
    gfx.end();
    if (tooltipHandle != Handles.NONE) {
      pendingTooltip = tooltipLines(tooltipHandle);
    }
  }

  /** Places the item list beside the container, slides it in and out, and draws it. */
  private void drawExplorer(
      Theme theme,
      float mx,
      float my,
      float dt,
      float screenWidth,
      float screenHeight,
      int left,
      int top,
      int width,
      int height) {
    boolean right = module.side.get() == InventoryModule.Side.RIGHT;
    float pad = ExplorerPanel.padding();
    float edge = right ? (left + width) * pointer : left * pointer;
    float room = (right ? screenWidth - edge : edge) - GUTTER - MARGIN;
    int fitting = (int) Math.floor((room - pad * 2.0F) / cellSize);
    boolean cramped = fitting < MIN_COLUMNS;
    int columns = Math.max(MIN_COLUMNS, Math.min(module.columns.get().intValue(), fitting));
    float panelWidth = Math.min(screenWidth - MARGIN * 2.0F, columns * cellSize + pad * 2.0F);
    float panelHeight =
        Math.min(
            screenHeight - MARGIN * 2.0F,
            module.rows.get().intValue() * cellSize + ExplorerPanel.chrome());
    float beside = right ? edge + GUTTER : edge - GUTTER - panelWidth;
    float x = cramped ? (right ? screenWidth - MARGIN - panelWidth : MARGIN) : beside;
    float middle = (top + height * 0.5F) * pointer;
    float y =
        Math.max(
            MARGIN, Math.min(screenHeight - MARGIN - panelHeight, middle - panelHeight * 0.5F));
    boolean inBand = my >= y - HOT_ZONE && my <= y + panelHeight + HOT_ZONE;
    boolean overEdge =
        inBand && (right ? mx >= screenWidth - PEEK - HOT_ZONE : mx <= PEEK + HOT_ZONE);
    boolean overPanel = inBand && mx >= x - HOT_ZONE && mx <= x + panelWidth + HOT_ZONE;
    boolean near = overEdge || (peek.value() > OPEN_AT && overPanel);
    boolean wanted =
        (!module.autoHide.get() && !cramped)
            || near
            || grace > 0.0F
            || explorer.typing()
            || recipeOpen;
    peek.step(dt, wanted ? 1.0F : 0.0F);
    float visible = Math.max(0.0F, Math.min(1.0F, peek.value()));
    float reach = right ? screenWidth - x - PEEK : x + panelWidth - PEEK;
    float hidden = reach * (1.0F - visible) * (right ? 1.0F : -1.0F);
    explorer.layout(x + hidden, y, panelWidth, panelHeight, cellSize);
    placed = true;
    live = visible > LIVE_AT;
    boolean covered = recipeOpen || !live;
    explorer.draw(canvas, theme, covered ? -1.0F : mx, covered ? -1.0F : my, dt);
  }

  /** Returns the item's tooltip lines plus the key hints, or null when it cannot be built. */
  private List<String> tooltipLines(int handle) {
    MinecraftClient mc = MinecraftClient.getInstance();
    ItemStack stack = Stacks.get(handle);
    if (stack == null || mc.player == null) {
      return null;
    }
    List<String> lines = new ArrayList<>(stack.getTooltip(mc.player, false));
    if (module.hints.get() && book.has(handle)) {
      lines.add(
          Formatting.DARK_GRAY
              + keyName(recipeKey)
              + " recipes   "
              + keyName(usageKey)
              + " uses   "
              + keyName(favoriteKey)
              + " favourite");
    }
    return lines;
  }

  private static String keyName(KeyBinding binding) {
    return Keyboard.getKeyName(binding.getCode());
  }

  @Override
  public void hover(int handle) {
    tooltipHandle = handle;
  }

  @Override
  public void recipes(int handle) {
    open(handle, false);
  }

  @Override
  public void uses(int handle) {
    open(handle, true);
  }

  private void open(int handle, boolean uses) {
    if (handle == Handles.NONE) {
      return;
    }
    recipeOpen = true;
    recipes.show(handle, uses);
  }

  @Override
  public boolean canGive() {
    return module.cheat.get() && MinecraftClient.getInstance().player != null;
  }

  @Override
  public void give(int handle, boolean full) {
    MinecraftClient mc = MinecraftClient.getInstance();
    ItemStack stack = Stacks.get(handle);
    if (mc.player == null || stack == null) {
      return;
    }
    mc.player.sendChatMessage(
        "/give @p "
            + Item.REGISTRY.getIdentifier(stack.getItem())
            + " "
            + (full ? stack.getMaxCount() : 1)
            + " "
            + stack.getData());
  }

  @Override
  public boolean canFill(Recipe recipe) {
    return module.fill.get() && shown != null && Filler.supports(shown.screenHandler, recipe);
  }

  @Override
  public void fill(Recipe recipe) {
    if (shown != null) {
      Filler.fill(MinecraftClient.getInstance(), shown.screenHandler, recipe);
    }
  }

  private boolean click(int x, int y, int button) {
    float mx = x * pointer;
    float my = y * pointer;
    if (recipeOpen) {
      recipes.mouseDown(mx, my, button);
      return true;
    }
    if (!placed || !live) {
      return false;
    }
    return explorer.mouseDown(
        mx, my, button, Screen.hasShiftDown(), Screen.hasControlDown());
  }

  private boolean release(int x, int y) {
    float mx = x * pointer;
    float my = y * pointer;
    if (recipeOpen) {
      recipes.mouseUp(mx, my);
      return true;
    }
    if (!placed || !live) {
      return false;
    }
    explorer.mouseUp(mx, my);
    return explorer.contains(mx, my);
  }

  private boolean drag(int x) {
    if (recipeOpen) {
      return true;
    }
    if (!placed || !explorer.typing()) {
      return false;
    }
    explorer.mouseDrag(x * pointer);
    return true;
  }

  private boolean scroll(float x, float y, float amount) {
    if (recipeOpen) {
      return recipes.scroll(amount);
    }
    return placed && live && explorer.scroll(x * pointer, y * pointer, amount);
  }

  private boolean key(char character, int code, Slot hovered) {
    if (recipeOpen) {
      return recipeKey(code);
    }
    if (placed && explorer.typing()) {
      return typing(character, code);
    }
    if (!module.listing()) {
      return false;
    }
    if (code == hideKey.getCode()) {
      module.visible.set(!module.visible.get());
      return true;
    }
    if (!placed) {
      return false;
    }
    if (code == searchKey.getCode() && Screen.hasControlDown()) {
      explorer.focusSearch();
      return true;
    }
    int handle = explorer.hovered();
    if (handle == Handles.NONE && hovered != null && hovered.hasStack()) {
      handle = Stacks.ofKind(hovered.getStack());
    }
    return handle != Handles.NONE && lookup(handle, code);
  }

  private boolean recipeKey(int code) {
    if (code == recipeKey.getCode() || code == usageKey.getCode()) {
      int handle = recipes.hovered();
      if (handle != Handles.NONE) {
        open(handle, code == usageKey.getCode());
      }
      return true;
    }
    recipes.keyDown(Keys.lib(code));
    return true;
  }

  private boolean typing(char character, int code) {
    boolean control = Screen.hasControlDown();
    explorer.keyDown(Keys.lib(code), control, Screen.hasShiftDown());
    if (!control && character >= ' ' && character != 127 && explorer.typing()) {
      explorer.charTyped(character);
    }
    return true;
  }

  private boolean lookup(int handle, int code) {
    if (code == recipeKey.getCode()) {
      open(handle, false);
    } else if (code == usageKey.getCode()) {
      open(handle, true);
    } else if (code == favoriteKey.getCode()) {
      explorer.toggleFavorite(handle);
    } else {
      return false;
    }
    return true;
  }
}
