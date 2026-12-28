package com.example.stalker;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.*;
import java.util.Random;

/** 0 glitch, 1 vanishing hotbar, 2 take a photograph. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID, value = Dist.CLIENT)
public class ScreenFx {
    private static final Random RANDOM = new Random();
    private static int glitch, hotbar, shot;
    // taking the picture
    private static String pending;
    private static int waiting, frames;
    private static CameraType camera;
    private static boolean hadGui;
    // looking at one
    private static ResourceLocation photo;
    private static int photoW, photoH;

    static void start(int type, String file) {
        if (type == 0) glitch = 14;
        else if (type == 1) hotbar = 50;
        else if (safe(file) && pending == null) {
            pending = file;
            waiting = 8; // give the figure behind you time to appear
            frames = 0;
        }
    }

    // only our own file names, so a doctored item can't point anywhere else
    private static boolean safe(String file) { return file.matches("hushwraith_\\d+\\.png"); }

    private static File path(String file) {
        return new File(new File(Minecraft.getInstance().gameDirectory, "screenshots"), file);
    }

    /** Swings the camera round to the front, waits for a clean frame, saves it and swings back. */
    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || pending == null || waiting > 0) return;
        if (mc.level == null || mc.player == null) {
            restore(mc);
            return;
        }
        if (frames == 0) {
            if (mc.screen != null) return; // not while a menu is open
            camera = mc.options.getCameraType();
            hadGui = mc.options.hideGui;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
        }
        if (++frames < 4) return;
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            File out = path(pending);
            out.getParentFile().mkdirs();
            image.writeToFile(out);
        } catch (IOException ex) {
            LogUtils.getLogger().warn("Could not save the photograph", ex);
        }
        restore(mc);
        glitch = 8;
    }

    private static void restore(Minecraft mc) {
        if (frames > 0) {
            mc.options.setCameraType(camera);
            mc.options.hideGui = hadGui;
        }
        pending = null;
        frames = 0;
    }

    static void view(String file) {
        Minecraft mc = Minecraft.getInstance();
        photo = null;
        shot = 100;
        if (!safe(file) || !path(file).isFile()) return; // taken on someone else's computer
        try (InputStream in = new FileInputStream(path(file))) {
            NativeImage image = NativeImage.read(in);
            photoW = image.getWidth();
            photoH = image.getHeight();
            photo = mc.getTextureManager().register("stalker_photo", new DynamicTexture(image));
        } catch (IOException ex) {
            LogUtils.getLogger().warn("Could not open the photograph", ex);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
        if (waiting > 0) waiting--;
        if (glitch > 0) glitch--;
        if (hotbar > 0) hotbar--;
        if (shot > 0) shot--;
    }

    @SubscribeEvent
    public static void hide(RenderGuiOverlayEvent.Pre e) {
        if (hotbar > 0 && e.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void draw(RenderGuiEvent.Post e) {
        GuiGraphics g = e.getGuiGraphics();
        int w = e.getWindow().getGuiScaledWidth(), h = e.getWindow().getGuiScaledHeight();
        if (glitch > 0) { // torn, coloured scan lines
            int[] colours = {0x66FF0033, 0x6600FFEE, 0x88000000, 0x44FFFFFF};
            for (int i = 0; i < 40; i++) {
                int y = RANDOM.nextInt(h), x = RANDOM.nextInt(w) - w / 4;
                g.fill(x, y, x + RANDOM.nextInt(w), y + 1 + RANDOM.nextInt(6), colours[RANDOM.nextInt(4)]);
            }
        }
        if (shot > 0) {
            int pw = w * 3 / 4, ph = photo == null ? pw * 9 / 16 : pw * photoH / photoW;
            if (ph > h - 40) {
                pw = pw * (h - 40) / ph;
                ph = h - 40;
            }
            int x = (w - pw) / 2, y = (h - ph) / 2;
            g.fill(x - 6, y - 6, x + pw + 6, y + ph + 20, 0xFFE8E2D4);
            if (photo != null) g.blit(photo, x, y, pw, ph, 0, 0, photoW, photoH, photoW, photoH);
            else g.fill(x, y, x + pw, y + ph, 0xFF15110F); // faded: not your picture
            g.drawString(Minecraft.getInstance().font, "don't look behind you", x, y + ph + 7, 0xFF301010, false);
        }
    }
}
