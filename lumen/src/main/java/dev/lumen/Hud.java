package dev.lumen;

import dev.lumen.Config.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Hud {
    private static final Style FONT = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("lumen", "ui")));
    private static float shownHealth = 1f;

    static Component text(String s) { return Component.literal(s).setStyle(FONT); }

    /**
     * Скруглённый прямоугольник в настоящих пикселях экрана со сглаженными краями,
     * поэтому углы не «лесенкой» при любом GUI Scale.
     */
    static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        int px = Math.round(x * scale), py = Math.round(y * scale);
        int pw = Math.round(w * scale), ph = Math.round(h * scale);
        int r = Math.min(Math.round(radius * scale), Math.min(pw, ph) / 2);
        if (pw <= 0 || ph <= 0) return;

        g.pose().pushMatrix();
        g.pose().scale(1f / scale);
        g.fill(px, py + r, px + pw, py + ph - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            double inset = r - Math.sqrt(r * r - dy * dy);
            int full = (int) Math.ceil(inset);
            int alpha = (int) ((color >>> 24) * (full - inset));
            int edge = (color & 0xFFFFFF) | alpha << 24;
            for (int yy : new int[] {py + row, py + ph - 1 - row}) {
                g.fill(px + full, yy, px + pw - full, yy + 1, color);
                if (full > 0) {
                    g.fill(px + full - 1, yy, px + full, yy + 1, edge);
                    g.fill(px + pw - full, yy, px + pw - full + 1, yy + 1, edge);
                }
            }
        }
        g.pose().popMatrix();
    }

    private record Toast(String text, long born) {}
    private static final List<Toast> toasts = new ArrayList<>();
    private static final ArrayDeque<Long> clicks = new ArrayDeque<>();
    private static final long START = System.currentTimeMillis();
    private static boolean attackWasDown;
    private static int totems, arrows;

    static void message(String message) { toasts.add(new Toast(message, System.nanoTime())); }

    static void tick(Minecraft mc) {
        toasts.removeIf(t -> WorldFx.age(t.born) > 2.5);
        if (mc.player == null) return;
        totems = 0;
        arrows = 0;
        var inventory = mc.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Items.TOTEM_OF_UNDYING)) totems += stack.getCount();
            if (stack.is(Items.ARROW) || stack.is(Items.SPECTRAL_ARROW) || stack.is(Items.TIPPED_ARROW)) {
                arrows += stack.getCount();
            }
        }
    }

    private static void chip(GuiGraphicsExtractor g, String s, float x, float y) {
        var font = Minecraft.getInstance().font;
        Component c = text(s);
        panel(g, x, y, font.width(c) + 12, 15, 5, 0xB0101018);
        g.text(font, c, (int) x + 6, (int) y + 4, 0xFFFFFFFF);
    }

    private static void key(GuiGraphicsExtractor g, String s, int x, int y, int w, boolean down) {
        panel(g, x, y, w, 18, 5, down ? Config.color(0, 0.9f) : 0xB0101018);
        g.centeredText(Minecraft.getInstance().font, text(s), x + w / 2, y + 5, 0xFFFFFFFF);
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.level == null) return;
        int width = g.guiWidth(), height = g.guiHeight(), cx = width / 2, cy = height / 2;

        if (Feature.VIGNETTE.on && p.getHealth() < p.getMaxHealth() * 0.3f) {
            int red = (int) (70 + 50 * Math.sin(System.nanoTime() / 1.5e8)) << 24 | 0xFF2030;
            g.fillGradient(0, 0, width, height / 4, red, 0x00FF2030);
            g.fillGradient(0, height * 3 / 4, width, height, 0x00FF2030, red);
        }

        float y = 6;
        if (Feature.WATERMARK.on) {
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
            chip(g, "Lumen  ·  " + mc.getFps() + " fps  ·  " + (info == null ? 0 : info.getLatency()) + " ms", 6, y);
            panel(g, 6, y + 4, 2, 7, 1, Config.color(0, 1f));
            y += 19;
        }

        boolean attack = mc.options.keyAttack.isDown();
        long now = System.currentTimeMillis();
        if (attack && !attackWasDown) clicks.add(now);
        attackWasDown = attack;
        while (!clicks.isEmpty() && now - clicks.peek() > 1000) clicks.poll();

        List<String> info = new ArrayList<>();
        int x = p.getBlockX(), z = p.getBlockZ();
        if (Feature.COORDS.on) info.add("XYZ  " + x + "  " + p.getBlockY() + "  " + z);
        if (Feature.NETHER.on) {
            boolean nether = mc.level.dimension() == Level.NETHER;
            info.add((nether ? "Верхний мир  " : "Незер  ") + (nether ? x * 8 : x / 8) + "  " + (nether ? z * 8 : z / 8));
        }
        if (Feature.DIRECTION.on) {
            String[] dirs = {"Юг +Z", "Юго-запад", "Запад -X", "Северо-запад", "Север -Z", "Северо-восток", "Восток +X", "Юго-восток"};
            info.add(dirs[Math.floorMod(Math.round(p.getYRot() / 45f), 8)]);
        }
        if (Feature.SPEED.on) info.add(String.format("%.1f бл/с", Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20));
        if (Feature.CPS.on) info.add("CPS  " + clicks.size());
        if (Feature.COMBO.on) info.add("Комбо  " + WorldFx.combo);
        if (Feature.REACH.on) info.add(String.format("Дистанция  %.2f", WorldFx.reach));
        if (Feature.KILLS.on) info.add("Убийств  " + WorldFx.kills);
        if (Feature.TOTEMS.on) info.add("Тотемы  " + totems);
        if (Feature.ARROWS.on) info.add("Стрелы  " + arrows);
        if (Feature.CLOCK.on) info.add(String.format("%tR", LocalTime.now()));
        if (Feature.SESSION.on) info.add(String.format("Сессия  %d:%02d", (now - START) / 60000, (now - START) / 1000 % 60));
        if (Feature.MEMORY.on) {
            Runtime r = Runtime.getRuntime();
            info.add("RAM  " + (r.totalMemory() - r.freeMemory()) / 1048576 + " MB");
        }
        if (Feature.BIOME.on) {
            info.add(mc.level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse("?"));
        }
        for (String line : info) {
            chip(g, line, 6, y);
            y += 17;
        }

        if (Feature.MODULES.on) {
            float my = 6;
            var names = java.util.Arrays.stream(Feature.values()).filter(f -> f.on)
                    .sorted(Comparator.comparingInt((Feature f) -> -mc.font.width(text(f.title)))).toList();
            for (Feature f : names) {
                if (my > height - 90) break;
                int w = mc.font.width(text(f.title)) + 10;
                g.fill(width - w - 6, (int) my, width - 6, (int) my + 11, 0x90101018);
                g.fill(width - 6, (int) my, width - 4, (int) my + 11, Config.color(my / 200.0, 1f));
                g.text(mc.font, text(f.title), width - w - 1, (int) my + 2, Config.color(my / 200.0, 1f));
                my += 11;
            }
        }

        if (Feature.KEYS.on) {
            int kx = 6, ky = height - 92;
            key(g, "W", kx + 20, ky, 18, mc.options.keyUp.isDown());
            key(g, "A", kx, ky + 20, 18, mc.options.keyLeft.isDown());
            key(g, "S", kx + 20, ky + 20, 18, mc.options.keyDown.isDown());
            key(g, "D", kx + 40, ky + 20, 18, mc.options.keyRight.isDown());
            key(g, "ЛКМ", kx, ky + 40, 28, attack);
            key(g, "ПКМ", kx + 30, ky + 40, 28, mc.options.keyUse.isDown());
            key(g, "—", kx, ky + 60, 58, mc.options.keyJump.isDown());
        }

        if (Feature.ARMOR.on) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int ax = cx + 98;
            for (EquipmentSlot slot : slots) {
                ItemStack stack = p.getItemBySlot(slot);
                if (stack.isEmpty()) continue;
                panel(g, ax, height - 22, 20, 20, 5, 0xB0101018);
                g.item(stack, ax + 2, height - 20);
                g.itemDecorations(mc.font, stack, ax + 2, height - 20);
                ax += 22;
            }
        }

        float by = height - 45;
        if (Feature.POTIONS.on) {
            for (var effect : p.getActiveEffects()) {
                int seconds = effect.getDuration() / 20;
                String time = effect.isInfiniteDuration() ? "∞" : String.format("%d:%02d", seconds / 60, seconds % 60);
                String s = effect.getEffect().value().getDisplayName().getString() + " "
                        + (effect.getAmplifier() + 1) + "  " + time;
                chip(g, s, width - mc.font.width(text(s)) - 18, by);
                by -= 17;
            }
        }
        if (Feature.NOTIFY.on) {
            for (Toast t : toasts) {
                float slide = (float) Math.max(0, 1 - WorldFx.age(t.born) * 6) * 60;
                chip(g, t.text, width - mc.font.width(text(t.text)) - 18 + slide, by);
                by -= 17;
            }
        }

        if (Feature.CROSSHAIR.on) {
            float gap = attack ? 9 : 7;
            for (int i = 0; i < 16; i++) {
                double a = Math.PI * 2 * i / 16;
                panel(g, (float) (cx + Math.cos(a) * gap) - 0.5f, (float) (cy + Math.sin(a) * gap) - 0.5f,
                        1.2f, 1.2f, 0.6f, Config.color(i / 16.0, 1f));
            }
        }
        if (Feature.HITMARKER.on && WorldFx.age(WorldFx.lastHit) < 0.25) {
            for (int i = 4; i < 9; i++) {
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sy = -1; sy <= 1; sy += 2) {
                        panel(g, cx + sx * i - 0.5f, cy + sy * i - 0.5f, 1.3f, 1.3f, 0.6f, 0xFFFFFFFF);
                    }
                }
            }
        }
        if (Feature.DAMAGE.on) {
            for (WorldFx.Damage d : WorldFx.damage) {
                float t = (float) WorldFx.age(d.born());
                int alpha = Math.max(8, (int) (255 * (1 - t)));
                g.centeredText(mc.font, text(String.format("-%.1f", d.amount())),
                        cx + 30, (int) (cy - 8 - t * 30), alpha << 24 | 0xFF5060);
            }
        }

        LivingEntity t = WorldFx.target;
        if (!Feature.TARGET_HUD.on || t == null) return;
        float health = Math.clamp(t.getHealth() / t.getMaxHealth(), 0f, 1f);
        shownHealth += (health - shownHealth) * 0.12f;
        float tx = cx + 16, ty = cy + 16;
        Component name = text(t.getName().getString());
        Component hp = text(String.format("%.1f HP  ·  броня %d", t.getHealth(), t.getArmorValue()));
        float w = Math.max(130, Math.max(mc.font.width(name), mc.font.width(hp)) + 20);
        panel(g, tx, ty, w, 46, 9, 0xD0101018);
        g.text(mc.font, name, (int) tx + 10, (int) ty + 7, 0xFFFFFFFF);
        g.text(mc.font, hp, (int) tx + 10, (int) ty + 20, 0xFFB8BCD0);
        panel(g, tx + 10, ty + 34, w - 20, 5, 2.5f, 0x50FFFFFF);
        panel(g, tx + 10, ty + 34, Math.max(5, (w - 20) * shownHealth), 5, 2.5f, Config.color(0, 1f));
    }
}
