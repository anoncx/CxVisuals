package me.cxiy.cxvisuals.mc.modules.map;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.gui.map.ExploreHost;
import me.cxiy.cxvisuals.gui.map.MapHost;
import me.cxiy.cxvisuals.gui.map.MapPlayer;
import me.cxiy.cxvisuals.gui.map.MapScreenView;
import me.cxiy.cxvisuals.mc.modules.download.Downloads;
import me.cxiy.cxvisuals.gui.map.ShareHost;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.gui.GlassPipeline;
import me.cxiy.cxvisuals.mc.gui.LegacyScreen;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.gui.ShapePipeline;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.social.ExploreLink;
import me.cxiy.cxvisuals.mc.modules.social.FriendsLink;
import me.cxiy.cxvisuals.mc.modules.social.RoomShare;
import me.cxiy.cxvisuals.mc.modules.waypoints.Markers;
import me.cxiy.cxvisuals.modules.hud.HudData;
import me.cxiy.cxvisuals.modules.map.BlockSearch;
import me.cxiy.cxvisuals.modules.map.MapSource;
import me.cxiy.cxvisuals.modules.waypoints.Waypoints;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ServerInfo;

/** The full-screen map: pan, zoom, search, waypoints and sharing, drawn by the shared view. */
public final class MapScreen extends LegacyScreen {
  private static final MapHost HOST =
      new MapHost() {
        @Override
        public MapSource source() {
          return Maps.source();
        }

        @Override
        public HudData data() {
          return Hud.module().data;
        }

        @Override
        public Waypoints waypoints() {
          return Markers.module().waypoints;
        }

        @Override
        public String title() {
          MinecraftClient mc = MinecraftClient.getInstance();
          if (mc.getServer() != null) {
            return mc.getServer().getLevelName();
          }
          ServerInfo server = mc.getCurrentServerEntry();
          if (server == null) {
            return Lang.tr("Map");
          }
          return server.name == null || server.name.isBlank() ? server.address : server.name;
        }

        @Override
        public String dimension() {
          return Markers.dimension(MinecraftClient.getInstance());
        }

        @Override
        public int height(int x, int z) {
          return Maps.height(x, z);
        }

        @Override
        public List<Waypoints.Target> friends() {
          return FriendsLink.targets();
        }

        @Override
        public void shareArea(
            int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, Waypoints.Target to) {
          Maps.shareArea(minChunkX, minChunkZ, maxChunkX, maxChunkZ, to);
        }

        @Override
        public boolean downloadArea(int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ) {
          return Downloads.area(minChunkX, minChunkZ, maxChunkX, maxChunkZ);
        }

        @Override
        public void findBlocks(
            String query, double nearX, double nearZ, Consumer<BlockSearch.Result> done) {
          Maps.world().search(query, nearX, nearZ, done);
        }

        @Override
        public MapPlayer player(int entityId) {
          return Maps.player(entityId);
        }

        @Override
        public String notice() {
          return Maps.notice();
        }

        @Override
        public boolean regionsAvailable() {
          return false;
        }

        @Override
        public boolean forecasting() {
          return false;
        }

        @Override
        public boolean regionsOn() {
          return false;
        }

        @Override
        public void regionsOn(boolean on) {}

        @Override
        public int regionAt(double x, double z) {
          return -1;
        }

        @Override
        public ShareHost share() {
          return RoomShare.INSTANCE;
        }

        @Override
        public ExploreHost explore(Supplier<int[]> selection) {
          return new ExploreLink(selection);
        }
      };
  private static MapScreenView view;

  private final Screen parent;
  private final Supplier<Theme> theme;
  private final McCanvas canvas = new McCanvas();
  private float pointerScale = 1.0F;

  private MapScreen(Screen parent, Supplier<Theme> theme) {
    ShapePipeline.recheck();
    GlassPipeline.recheck();
    this.parent = parent;
    this.theme = theme;
    if (view == null) {
      view = new MapScreenView(HOST);
    }
    view.open();
  }

  static void open(Screen parent, Supplier<Theme> theme) {
    MinecraftClient.getInstance().setScreen(new MapScreen(parent, theme));
  }

  public static MapScreenView view() {
    return view;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    int guiScale = gfx.guiScale();
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / interfaceScale;
    view.resize(gfx.frameWidth() / interfaceScale, gfx.frameHeight() / interfaceScale);
    canvas.begin(gfx, interfaceScale, guiScale);
    view.draw(canvas, theme.get(), mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
    String copied = view.takeCopy();
    if (copied != null) {
      Screen.setClipboard(copied);
    }
    if (view.closed() || !Maps.live()) {
      client.setScreen(parent);
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0) {
      view.mouseDown(x * pointerScale, y * pointerScale, hasShiftDown());
    } else if (button == 1) {
      view.secondaryDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      view.mouseUp(x * pointerScale, y * pointerScale);
    } else if (button == 1) {
      view.secondaryUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerDrag(float x, float y, int button) {
    if (button == 0) {
      view.mouseDrag(x * pointerScale, y * pointerScale);
    } else if (button == 1) {
      view.secondaryDrag(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerScroll(float x, float y, float amount) {
    view.scroll(x * pointerScale, y * pointerScale, amount);
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    if (!view.typing() && Maps.closes(scan)) {
      view.close();
      return true;
    }
    return view.keyDown(key, control, shift);
  }

  @Override
  protected void typed(int codePoint) {
    view.charTyped(codePoint);
  }

  @Override
  protected void escape() {
    view.close();
  }
}
