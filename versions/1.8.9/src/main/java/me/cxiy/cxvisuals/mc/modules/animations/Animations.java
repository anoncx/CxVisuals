package me.cxiy.cxvisuals.mc.modules.animations;

import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.core.math.Easing;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.animations.AnimationsModule;
import me.cxiy.cxvisuals.modules.animations.AnimationsModule.HotbarStyle;
import me.cxiy.cxvisuals.modules.animations.AnimationsModule.OpenStyle;
import me.cxiy.cxvisuals.modules.animations.Pop;
import me.cxiy.cxvisuals.modules.animations.SlotGlide;
import me.cxiy.cxvisuals.modules.animations.Teleports;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/** Hotbar selector glide, slot bounces, screen open motion and teleport glides. */
public final class Animations {
  private static final float MAX_FRAME_SECONDS = 0.1F;
  private static final int HOTBAR = 9;
  private static final float SLOT_PITCH = 20.0F;
  private static final float BOUNCE_SECONDS = 0.22F;
  private static final float BOUNCE_AMOUNT = 0.18F;
  private static final float ITEM_HALF = 8.0F;
  private static final float OPEN_SECONDS = 0.22F;
  private static final float OPEN_FROM = 0.9F;
  private static final float OPEN_RISE = 14.0F;
  private static final float VEIL_MIN = 0.003F;

  private static final SlotGlide SELECTOR = new SlotGlide();
  private static final Pop[] BOUNCE = new Pop[HOTBAR];
  private static final int[] COUNTS = new int[HOTBAR];
  private static final Teleports TELEPORT = new Teleports();

  private static AnimationsModule module;
  private static long lastNanos;
  private static float dt;
  private static boolean primed;
  private static double beforeX;
  private static double beforeY;
  private static double beforeZ;
  private static Screen openFor;
  private static float openPhase = 1.0F;
  private static boolean openPushed;

  static {
    for (int i = 0; i < HOTBAR; i++) {
      BOUNCE[i] = new Pop();
    }
  }

  private Animations() {}

  public static AnimationsModule create(McKeyBinder keys) {
    module = new AnimationsModule(keys);
    return module;
  }

  public static AnimationsModule module() {
    return module;
  }

  public static boolean on() {
    return module != null && module.enabled.get();
  }

  /** Advances every animation by the time since the last rendered frame. */
  public static void frame() {
    long now = System.nanoTime();
    dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, MAX_FRAME_SECONDS);
    lastNanos = now;
    ClientPlayerEntity player = MinecraftClient.getInstance().player;
    if (!on() || player == null) {
      primed = false;
      TELEPORT.clear();
      return;
    }
    TELEPORT.update(dt, module.seconds(module.teleportTime.get().floatValue()));
    if (MinecraftClient.getInstance().currentScreen == null) {
      openFor = null;
    }
    int selected = player.inventory.selectedSlot;
    SELECTOR.update(dt, selected, module.selector.get() == HotbarStyle.GLIDE);
    if (SELECTOR.changed() && module.selectBounce.get()) {
      BOUNCE[selected].trigger();
    }
    float bounce = module.seconds(BOUNCE_SECONDS);
    boolean pickup = primed && module.pickup.get();
    for (int i = 0; i < HOTBAR; i++) {
      ItemStack stack = player.inventory.getInvStack(i);
      int count = stack == null ? 0 : stack.count;
      if (pickup && count > COUNTS[i]) {
        BOUNCE[i].trigger();
      }
      COUNTS[i] = count;
      BOUNCE[i].update(dt, bounce);
    }
    primed = true;
  }

  /** Horizontal offset of the selector frame from its resting slot, in GUI pixels. */
  public static float selectorShift() {
    ClientPlayerEntity player = MinecraftClient.getInstance().player;
    return on() && player != null
        ? (SELECTOR.position() - player.inventory.selectedSlot) * SLOT_PITCH
        : 0.0F;
  }

  /** Pushes a scale about the slot's item centre while it bounces; pair with {@link #slotEnd}. */
  public static boolean slotBegin(int slot, int x, int y) {
    float scale = on() && slot >= 0 && slot < HOTBAR ? BOUNCE[slot].scale(BOUNCE_AMOUNT) : 1.0F;
    if (scale == 1.0F) {
      return false;
    }
    GlStateManager.pushMatrix();
    GlStateManager.translate(x + ITEM_HALF, y + ITEM_HALF, 0.0F);
    GlStateManager.scale(scale, scale, 1.0F);
    GlStateManager.translate(-(x + ITEM_HALF), -(y + ITEM_HALF), 0.0F);
    return true;
  }

  public static void slotEnd() {
    GlStateManager.popMatrix();
  }

  public static Teleports teleport() {
    return TELEPORT;
  }

  /** ARGB of the black veil a fading teleport draws over the screen, or 0 when none. */
  public static int veil() {
    float veil = TELEPORT.veil();
    return veil > VEIL_MIN ? Math.round(veil * 255.0F) << 24 : 0;
  }

  public static void beforeTeleport(PlayerEntity player) {
    beforeX = player.x + TELEPORT.offsetX();
    beforeY = player.y + TELEPORT.offsetY();
    beforeZ = player.z + TELEPORT.offsetZ();
  }

  public static void afterTeleport(PlayerEntity player) {
    if (!on()) {
      TELEPORT.clear();
      return;
    }
    double dx = beforeX - player.x;
    double dy = beforeY - player.y;
    double dz = beforeZ - player.z;
    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
    Teleports.Kind kind =
        Teleports.classify(
            distance,
            module.teleportMin.get(),
            module.teleportMax.get(),
            module.teleport.get(),
            false);
    TELEPORT.start(kind, dx, dy, dz, 0.0F, 0.0F);
  }

  public static void dimensionChanged() {
    primed = false;
    if (on()) {
      TELEPORT.start(
          Teleports.classify(0.0, 0.0, 0.0, module.teleport.get(), true),
          0.0,
          0.0,
          0.0,
          0.0F,
          0.0F);
    } else {
      TELEPORT.clear();
    }
  }

  /** Starts the open motion for a screen about to render; pair with {@link #screenEnd}. */
  public static void screenBegin(Screen screen) {
    if (openPushed) {
      return;
    }
    if (screen != openFor) {
      openFor = screen;
      openPhase = 0.0F;
    }
    if (!on() || module.screenOpen.get() == OpenStyle.OFF || screen instanceof ChatScreen) {
      openPhase = 1.0F;
      return;
    }
    if (openPhase >= 1.0F) {
      return;
    }
    openPhase = Math.min(1.0F, openPhase + dt / module.seconds(OPEN_SECONDS));
    float eased = (float) Easing.spring(openPhase);
    GlStateManager.pushMatrix();
    if (module.screenOpen.get() == OpenStyle.POP) {
      float scale = OPEN_FROM + (1.0F - OPEN_FROM) * eased;
      float cx = screen.width * 0.5F;
      float cy = screen.height * 0.5F;
      GlStateManager.translate(cx, cy, 0.0F);
      GlStateManager.scale(scale, scale, 1.0F);
      GlStateManager.translate(-cx, -cy, 0.0F);
    } else {
      GlStateManager.translate(0.0F, (1.0F - eased) * OPEN_RISE, 0.0F);
    }
    openPushed = true;
  }

  public static void screenEnd() {
    if (openPushed) {
      openPushed = false;
      GlStateManager.popMatrix();
    }
  }
}
