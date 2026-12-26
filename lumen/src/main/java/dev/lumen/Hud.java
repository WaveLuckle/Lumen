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
    private static int shownTarget = -1;
    private static List<Feature> moduleList = List.of();
    private static long moduleListUpdated;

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
            int top = py + row, bottom = py + ph - 1 - row;
            g.fill(px + full, top, px + pw - full, top + 1, color);
            g.fill(px + full, bottom, px + pw - full, bottom + 1, color);
            if (full > 0) {
                g.fill(px + full - 1, top, px + full, top + 1, edge);
                g.fill(px + pw - full, top, px + pw - full + 1, top + 1, edge);
                g.fill(px + full - 1, bottom, px + full, bottom + 1, edge);
                g.fill(px + pw - full, bottom, px + pw - full + 1, bottom + 1, edge);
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
    private record HudInfo(Feature feature, String text) {}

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

    private static void moduleChip(GuiGraphicsExtractor g, String s, float x, float y, Feature feature) {
        var font = Minecraft.getInstance().font;
        Component c = text(s);
        float scale = feature.scale;
        float padding = 6 * scale;
        float chipWidth = font.width(c) + padding * 2;
        int availableRows = Math.max(1, (g.guiHeight() - 18) / 17);
        int rowIndex = Math.max(0, Math.round((y - 6) / 17));
        int column = rowIndex / availableRows;
        if (column > 1) return;
        y = 6 + rowIndex % availableRows * 17;
        x += column * (g.guiWidth() / 2);
        if (x + chipWidth > g.guiWidth() - 4) x = g.guiWidth() - chipWidth - 4;
        moduleChipAt(g, c, x, y, chipWidth, feature);
    }

    private static void moduleChipAt(GuiGraphicsExtractor g, String s, float x, float y, Feature feature) {
        moduleChipAt(g, text(s), x, y, Minecraft.getInstance().font.width(text(s)) + 12 * feature.scale, feature);
    }

    private static void moduleChipAt(GuiGraphicsExtractor g, Component c, float x, float y, float chipWidth, Feature feature) {
        var font = Minecraft.getInstance().font;
        float scale = feature.scale;
        float padding = 6 * scale;
        float pulse = 0.85f + 0.15f * (float) Math.sin(System.nanoTime() / 1.0e9 * feature.speed);
        int alpha = (int) (176 * feature.opacity * pulse);
        panel(g, x, y, chipWidth, 15 * scale, 5 * scale,
                alpha << 24 | 0x00101018);
        g.text(font, c, (int) (x + padding), (int) (y + 4 * scale),
                (int) (255 * feature.opacity) << 24 | 0xFFFFFF);
    }

    private static void key(GuiGraphicsExtractor g, String s, int x, int y, int w, boolean down, Feature feature) {
        float scale = feature.scale;
        int alpha = (int) (176 * feature.opacity);
        panel(g, x, y, w * scale, 18 * scale, 5 * scale,
                down ? Config.color(0, 0.9f * feature.opacity) : alpha << 24 | 0x00101018);
        g.centeredText(Minecraft.getInstance().font, text(s), (int) (x + w * scale / 2),
                (int) (y + 5 * scale), (int) (255 * feature.opacity) << 24 | 0xFFFFFF);
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.level == null) return;
        int width = g.guiWidth(), height = g.guiHeight(), cx = width / 2, cy = height / 2;

        if (Feature.VIGNETTE.on && p.getHealth() < p.getMaxHealth() * 0.3f) {
            int red = (int) ((70 + 50 * Math.sin(System.nanoTime() / 1.5e8 * Feature.VIGNETTE.speed))
                    * Feature.VIGNETTE.opacity) << 24 | 0xFF2030;
            int band = Math.min(height / 2, Math.round(height * 0.25f * Feature.VIGNETTE.scale));
            g.fillGradient(0, 0, width, band, red, 0x00FF2030);
            g.fillGradient(0, height - band, width, height, 0x00FF2030, red);
        }

        float y = 6;
        if (Feature.WATERMARK.on) {
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
            moduleChip(g, "Lumen  ·  " + mc.getFps() + " fps  ·  " + (info == null ? 0 : info.getLatency()) + " ms",
                    6, y, Feature.WATERMARK);
            panel(g, 6, y + 4, 2, 7, 1, Config.color(0, Feature.WATERMARK.opacity));
            y += 19;
        }

        boolean attack = mc.options.keyAttack.isDown();
        long now = System.currentTimeMillis();
        if (attack && !attackWasDown) clicks.add(now);
        attackWasDown = attack;
        while (!clicks.isEmpty() && now - clicks.peek() > 1000) clicks.poll();

        List<HudInfo> info = new ArrayList<>();
        int x = p.getBlockX(), z = p.getBlockZ();
        if (Feature.COORDS.on) info.add(new HudInfo(Feature.COORDS, "XYZ  " + x + "  " + p.getBlockY() + "  " + z));
        if (Feature.NETHER.on) {
            boolean nether = mc.level.dimension() == Level.NETHER;
            info.add(new HudInfo(Feature.NETHER, (nether ? "Верхний мир  " : "Незер  ")
                    + (nether ? x * 8 : x / 8) + "  " + (nether ? z * 8 : z / 8)));
        }
        if (Feature.DIRECTION.on) {
            String[] dirs = {"Юг +Z", "Юго-запад", "Запад -X", "Северо-запад", "Север -Z", "Северо-восток", "Восток +X", "Юго-восток"};
            info.add(new HudInfo(Feature.DIRECTION, dirs[Math.floorMod(Math.round(p.getYRot() / 45f), 8)]));
        }
        if (Feature.SPEED.on) info.add(new HudInfo(Feature.SPEED,
                String.format("%.1f бл/с", Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20)));
        if (Feature.CPS.on) info.add(new HudInfo(Feature.CPS, "CPS  " + clicks.size()));
        if (Feature.COMBO.on) info.add(new HudInfo(Feature.COMBO, "Комбо  " + WorldFx.combo));
        if (Feature.REACH.on) info.add(new HudInfo(Feature.REACH, String.format("Дистанция  %.2f", WorldFx.reach)));
        if (Feature.KILLS.on) info.add(new HudInfo(Feature.KILLS, "Убийств  " + WorldFx.kills));
        if (Feature.TOTEMS.on) info.add(new HudInfo(Feature.TOTEMS, "Тотемы  " + totems));
        if (Feature.ARROWS.on) info.add(new HudInfo(Feature.ARROWS, "Стрелы  " + arrows));
        if (Feature.CLOCK.on) info.add(new HudInfo(Feature.CLOCK, String.format("%tR", LocalTime.now())));
        if (Feature.SESSION.on) info.add(new HudInfo(Feature.SESSION,
                String.format("Сессия  %d:%02d", (now - START) / 60000, (now - START) / 1000 % 60)));
        if (Feature.MEMORY.on) {
            Runtime r = Runtime.getRuntime();
            info.add(new HudInfo(Feature.MEMORY, "RAM  " + (r.totalMemory() - r.freeMemory()) / 1048576 + " MB"));
        }
        if (Feature.BIOME.on) {
            info.add(new HudInfo(Feature.BIOME,
                    mc.level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse("?")));
        }
        for (HudInfo line : info) {
            moduleChip(g, line.text, 6, y, line.feature);
            y += 17;
        }
        if (Feature.FPS.on) {
            moduleChip(g, "FPS  " + mc.getFps(), 6, y, Feature.FPS);
            y += 17;
        }
        if (Feature.PING.on) {
            var playerInfo = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
            moduleChip(g, "Пинг  " + (playerInfo == null ? "—" : playerInfo.getLatency() + " ms"), 6, y, Feature.PING);
            y += 17;
        }
        if (Feature.HEALTH.on) {
            moduleChip(g, String.format("Здоровье  %.1f / %.1f", p.getHealth(), p.getMaxHealth()), 6, y, Feature.HEALTH);
            y += 17;
        }
        if (Feature.HUNGER.on) {
            moduleChip(g, "Голод  " + p.getFoodData().getFoodLevel(), 6, y, Feature.HUNGER);
            y += 17;
        }
        if (Feature.EXPERIENCE.on) {
            moduleChip(g, String.format("Опыт  %.0f%%", p.experienceProgress * 100), 6, y, Feature.EXPERIENCE);
            y += 17;
        }
        if (Feature.LEVEL.on) {
            moduleChip(g, "Уровень  " + p.experienceLevel, 6, y, Feature.LEVEL);
            y += 17;
        }
        if (Feature.HELD_ITEM.on) {
            moduleChip(g, p.getMainHandItem().isEmpty() ? "Рука  —" : p.getMainHandItem().getHoverName().getString(), 6, y, Feature.HELD_ITEM);
            y += 17;
        }
        if (Feature.ITEM_DURABILITY.on) {
            ItemStack held = p.getMainHandItem();
            String durability = held.isEmpty() || !held.isDamageableItem() ? "—"
                    : Integer.toString(held.getMaxDamage() - held.getDamageValue());
            moduleChip(g, "Прочность  " + durability, 6, y, Feature.ITEM_DURABILITY);
            y += 17;
        }
        if (Feature.ARMOR_STATUS.on) {
            int remaining = 0, maximum = 0;
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = p.getItemBySlot(slot);
                if (stack.isDamageableItem()) {
                    maximum += stack.getMaxDamage();
                    remaining += stack.getMaxDamage() - stack.getDamageValue();
                }
            }
            moduleChip(g, "Броня  " + (maximum == 0 ? "—" : remaining + " / " + maximum), 6, y, Feature.ARMOR_STATUS);
            y += 17;
        }
        if (Feature.EFFECT_COUNT.on) {
            moduleChip(g, "Эффекты  " + p.getActiveEffects().size(), 6, y, Feature.EFFECT_COUNT);
            y += 17;
        }
        if (Feature.DIMENSION.on) {
            moduleChip(g, "Мир  " + mc.level.dimension().identifier().getPath(), 6, y, Feature.DIMENSION);
            y += 17;
        }
        if (Feature.WORLD_TIME.on) {
            long dayTime = Math.floorMod(mc.level.getLevelData().getDayTime(), 24000);
            moduleChip(g, String.format("Время мира  %02d:%02d", (dayTime / 1000 + 6) % 24, dayTime % 1000 * 60 / 1000), 6, y, Feature.WORLD_TIME);
            y += 17;
        }
        if (Feature.WEATHER.on) {
            moduleChip(g, mc.level.isRaining() ? "Погода  дождь" : "Погода  ясно", 6, y, Feature.WEATHER);
            y += 17;
        }
        if (Feature.LIGHT_LEVEL.on) {
            moduleChip(g, "Свет  " + mc.level.getMaxLocalRawBrightness(p.blockPosition()), 6, y, Feature.LIGHT_LEVEL);
            y += 17;
        }
        if (Feature.ROTATION.on) {
            moduleChip(g, String.format("Поворот  %.1f° / %.1f°", p.getYRot(), p.getXRot()), 6, y, Feature.ROTATION);
            y += 17;
        }
        if (Feature.CHUNK_POS.on) {
            moduleChip(g, "Чанк  " + (p.getBlockX() >> 4) + " " + (p.getBlockZ() >> 4), 6, y, Feature.CHUNK_POS);
            y += 17;
        }
        if (Feature.SATURATION.on) {
            moduleChip(g, String.format("Насыщение  %.1f", p.getFoodData().getSaturationLevel()), 6, y, Feature.SATURATION);
            y += 17;
        }
        if (Feature.MOVEMENT.on) {
            String state = p.isSwimming() ? "плавание" : p.isSprinting() ? "бег" : p.onGround() ? "земля" : "воздух";
            moduleChip(g, "Движение  " + state, 6, y, Feature.MOVEMENT);
            y += 17;
        }
        if (Feature.MUSIC_HUD.on) {
            int volume = Math.round(mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) * 100);
            moduleChip(g, "♫ Музыка Minecraft  " + volume + "%", 6, y, Feature.MUSIC_HUD);
            y += 17;
        }
        if (Feature.TARGET_ITEM.on && WorldFx.target != null) {
            ItemStack targetItem = WorldFx.target.getMainHandItem();
            moduleChip(g, targetItem.isEmpty() ? "Предмет цели  —" : "Предмет цели  " + targetItem.getHoverName().getString(),
                    6, y, Feature.TARGET_ITEM);
            y += 17;
        }
        if (Feature.VERTICAL_SPEED.on) {
            moduleChip(g, String.format("Вертикальная скорость  %.2f", p.getDeltaMovement().y * 20),
                    6, y, Feature.VERTICAL_SPEED);
            y += 17;
        }
        if (Feature.HIT_COUNT.on) {
            moduleChip(g, "Попадания  " + WorldFx.hits, 6, y, Feature.HIT_COUNT);
            y += 17;
        }
        if (Feature.KILL_BADGE.on) {
            moduleChip(g, "Убийства  " + WorldFx.kills, 6, y, Feature.KILL_BADGE);
            y += 17;
        }
        if (Feature.LAST_HIT_TIME.on && WorldFx.lastHit != 0) {
            moduleChip(g, String.format("После удара  %.1f c", WorldFx.age(WorldFx.lastHit)), 6, y, Feature.LAST_HIT_TIME);
            y += 17;
        }
        if (Feature.TARGET_HEALTH_BAR.on && WorldFx.target != null) {
            float targetHealth = Math.clamp(WorldFx.target.getHealth() / WorldFx.target.getMaxHealth(), 0f, 1f);
            float barWidth = 90 * Feature.TARGET_HEALTH_BAR.scale;
            panel(g, cx - barWidth / 2, cy + 28, barWidth, 5 * Feature.TARGET_HEALTH_BAR.scale, 2.5f,
                    (int) (128 * Feature.TARGET_HEALTH_BAR.opacity) << 24);
            panel(g, cx - barWidth / 2, cy + 28, barWidth * targetHealth, 5 * Feature.TARGET_HEALTH_BAR.scale,
                    2.5f, Config.color(WorldFx.age(WorldFx.lastHit) * Feature.TARGET_HEALTH_BAR.speed,
                            Feature.TARGET_HEALTH_BAR.opacity));
        }
        if (Feature.HIT_FLASH.on
                && WorldFx.age(WorldFx.lastHit) * Math.max(0.1f, Feature.HIT_FLASH.speed) < 0.15) {
            float fade = (float) (1 - WorldFx.age(WorldFx.lastHit) * Feature.HIT_FLASH.speed / 0.15);
            int alpha = (int) (70 * fade * Feature.HIT_FLASH.opacity);
            int band = Math.round(height * 0.5f * Feature.HIT_FLASH.scale);
            g.fillGradient(0, 0, width, band, alpha << 24 | 0xFF4050, 0x004050);
            g.fillGradient(0, height - band, width, height, 0x004050, alpha << 24 | 0xFF4050);
        }
        if (Feature.CRIT_TEXT.on && WorldFx.lastCrit && WorldFx.age(WorldFx.lastHit) < 0.7) {
            g.pose().pushMatrix();
            g.pose().translate(cx, cy - 28);
            g.pose().scale(Feature.CRIT_TEXT.scale);
            g.centeredText(mc.font, text("КРИТ!"), 0, 0,
                    Config.color(WorldFx.age(WorldFx.lastHit) * Feature.CRIT_TEXT.speed, Feature.CRIT_TEXT.opacity));
            g.pose().popMatrix();
        }
        if (Feature.HEAL_TEXT.on && WorldFx.age(WorldFx.healBorn) * Math.max(0.1f, Feature.HEAL_TEXT.speed) < 1.2
                && WorldFx.healedAmount > 0) {
            float t = (float) (WorldFx.age(WorldFx.healBorn) * Math.max(0.1f, Feature.HEAL_TEXT.speed));
            g.text(mc.font, text(String.format("+%.1f HP", WorldFx.healedAmount)), 6,
                    (int) (height - 64 - t * 20 * Feature.HEAL_TEXT.scale),
                    Config.color(0.35, Feature.HEAL_TEXT.opacity));
        }
        if (Feature.ABSORB_TEXT.on && WorldFx.age(WorldFx.absorbBorn) * Math.max(0.1f, Feature.ABSORB_TEXT.speed) < 1.2
                && WorldFx.absorbedAmount > 0) {
            float t = (float) (WorldFx.age(WorldFx.absorbBorn) * Math.max(0.1f, Feature.ABSORB_TEXT.speed));
            g.text(mc.font, text(String.format("+%.1f Absorption", WorldFx.absorbedAmount)), 6,
                    (int) (height - 48 - t * 20 * Feature.ABSORB_TEXT.scale),
                    Config.color(0.6, Feature.ABSORB_TEXT.opacity));
        }
        if (Feature.COMBO_POPUP.on && WorldFx.combo > 1
                && WorldFx.age(WorldFx.lastHit) < 0.45 / Math.max(0.1f, Feature.COMBO_POPUP.speed)) {
            g.pose().pushMatrix();
            g.pose().translate(cx, cy - 42);
            g.pose().scale(Feature.COMBO_POPUP.scale);
            g.centeredText(mc.font, text("КОМБО ×" + WorldFx.combo), 0, 0,
                    Config.color(0, Feature.COMBO_POPUP.opacity));
            g.pose().popMatrix();
        }
        if (Feature.COMBO_METER.on && WorldFx.combo > 0) {
            float meter = Math.min(WorldFx.combo / 10f, 1f);
            float meterWidth = 100 * Feature.COMBO_METER.scale;
            panel(g, cx - meterWidth / 2, cy + 38, meterWidth, 5 * Feature.COMBO_METER.scale, 2.5f,
                    (int) (112 * Feature.COMBO_METER.opacity) << 24);
            panel(g, cx - meterWidth / 2, cy + 38, meterWidth * meter, 5 * Feature.COMBO_METER.scale, 2.5f,
                    Config.color(0, Feature.COMBO_METER.opacity));
        }

        if (Feature.MODULES.on) {
            float my = 6;
            if (now - moduleListUpdated > 250) {
                moduleList = java.util.Arrays.stream(Feature.values()).filter(f -> f.on)
                        .sorted(Comparator.comparingInt((Feature f) -> -mc.font.width(text(f.title)))).toList();
                moduleListUpdated = now;
            }
            for (Feature f : moduleList) {
                if (my > height - 90) break;
                int w = mc.font.width(text(f.title)) + 10;
                float rowHeight = 11 * Feature.MODULES.scale;
                int alpha = (int) (144 * Feature.MODULES.opacity);
                g.fill(width - w - 6, (int) my, width - 6, (int) (my + rowHeight), alpha << 24 | 0x00101018);
                g.fill(width - 6, (int) my, width - 4, (int) (my + rowHeight),
                        Config.color(my / 200.0 * Feature.MODULES.speed, Feature.MODULES.opacity));
                g.text(mc.font, text(f.title), width - w - 1, (int) (my + 2),
                        Config.color(my / 200.0 * Feature.MODULES.speed, Feature.MODULES.opacity));
                my += rowHeight;
            }
        }

        if (Feature.KEYS.on) {
            int kx = 6, ky = height - 92;
            key(g, "W", kx + 20, ky, 18, mc.options.keyUp.isDown(), Feature.KEYS);
            key(g, "A", kx, ky + 20, 18, mc.options.keyLeft.isDown(), Feature.KEYS);
            key(g, "S", kx + 20, ky + 20, 18, mc.options.keyDown.isDown(), Feature.KEYS);
            key(g, "D", kx + 40, ky + 20, 18, mc.options.keyRight.isDown(), Feature.KEYS);
            key(g, "ЛКМ", kx, ky + 40, 28, attack, Feature.KEYS);
            key(g, "ПКМ", kx + 30, ky + 40, 28, mc.options.keyUse.isDown(), Feature.KEYS);
            key(g, "—", kx, ky + 60, 58, mc.options.keyJump.isDown(), Feature.KEYS);
        }

        if (Feature.ARMOR.on) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int ax = cx + 98;
            float armorScale = Feature.ARMOR.scale;
            for (EquipmentSlot slot : slots) {
                ItemStack stack = p.getItemBySlot(slot);
                if (stack.isEmpty()) continue;
                panel(g, ax, height - 22 * armorScale, 20 * armorScale, 20 * armorScale, 5 * armorScale,
                        (int) (176 * Feature.ARMOR.opacity) << 24 | 0x00101018);
                g.item(stack, (int) (ax + 2 * armorScale), (int) (height - 20 * armorScale));
                g.itemDecorations(mc.font, stack, (int) (ax + 2 * armorScale), (int) (height - 20 * armorScale));
                ax += 22 * armorScale;
            }
        }

        float by = height - 45;
        if (Feature.POTIONS.on) {
            for (var effect : p.getActiveEffects()) {
                int seconds = effect.getDuration() / 20;
                String time = effect.isInfiniteDuration() ? "∞" : String.format("%d:%02d", seconds / 60, seconds % 60);
                String s = effect.getEffect().value().getDisplayName().getString() + " "
                        + (effect.getAmplifier() + 1) + "  " + time;
                moduleChipAt(g, s, width - mc.font.width(text(s)) - 18, by, Feature.POTIONS);
                by -= 17 * Feature.POTIONS.scale;
            }
        }
        if (Feature.NOTIFY.on) {
            for (Toast t : toasts) {
                float slide = (float) Math.max(0, 1 - WorldFx.age(t.born) * 6) * 60;
                moduleChipAt(g, t.text, width - mc.font.width(text(t.text)) - 18 + slide, by, Feature.NOTIFY);
                by -= 17 * Feature.NOTIFY.scale;
            }
        }

        if (Feature.CROSSHAIR.on) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 4.0e8 * Feature.CROSSHAIR.speed);
            float gap = (attack ? 9 : 7) * Feature.CROSSHAIR.scale;
            for (int i = 0; i < 16; i++) {
                double a = Math.PI * 2 * i / 16 + pulse * 0.15;
                float dot = (1.0f + pulse * 0.4f) * Feature.CROSSHAIR.scale;
                panel(g, (float) (cx + Math.cos(a) * gap) - dot / 2,
                        (float) (cy + Math.sin(a) * gap) - dot / 2,
                        dot, dot, dot / 2, Config.color(i / 16.0, Feature.CROSSHAIR.opacity));
            }
        }
        if (Feature.HITMARKER.on && WorldFx.age(WorldFx.lastHit) < 0.25 / Math.max(0.1f, Feature.HITMARKER.speed)) {
            float markerSize = Feature.HITMARKER.scale;
            int markerAlpha = (int) (255 * Feature.HITMARKER.opacity);
            for (int i = 4; i < 9; i++) {
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sy = -1; sy <= 1; sy += 2) {
                        panel(g, cx + sx * i * markerSize - 0.5f, cy + sy * i * markerSize - 0.5f,
                                1.3f * markerSize, 1.3f * markerSize, 0.6f * markerSize, markerAlpha << 24 | 0xFFFFFF);
                    }
                }
            }
        }
        if (Feature.DAMAGE.on) {
            for (WorldFx.Damage d : WorldFx.damage) {
                float t = (float) (WorldFx.age(d.born()) * Math.max(0.1f, d.feature().speed));
                int alpha = Math.max(8, (int) (255 * (1 - t) * d.feature().opacity));
                g.centeredText(mc.font, text(String.format("-%.1f", d.amount())),
                        cx + 30, (int) (cy - 8 - t * 30 * d.feature().scale), alpha << 24 | 0xFF5060);
            }
        }

        LivingEntity t = WorldFx.target;
        if ((!Feature.TARGET_HUD.on && !Feature.TARGET_ITEM.on) || t == null) return;
        float health = Math.clamp(t.getHealth() / t.getMaxHealth(), 0f, 1f);
        if (shownTarget != t.getId()) {
            shownTarget = t.getId();
            shownHealth = health;
        }
        float hudSpeed = Feature.TARGET_HUD.on ? Feature.TARGET_HUD.speed : Feature.TARGET_ITEM.speed;
        shownHealth += (health - shownHealth) * Math.min(0.5f, 0.04f + hudSpeed * 0.08f);
        float hudScale = Feature.TARGET_HUD.on ? Feature.TARGET_HUD.scale : Feature.TARGET_ITEM.scale;
        float tx = cx + 16, ty = cy + 16;
        Component name = text(t.getName().getString());
        Component hp = text(String.format("%.1f HP  ·  броня %d", t.getHealth(), t.getArmorValue()));
        float w = Math.max(130, Math.max(mc.font.width(name), mc.font.width(hp)) + 20);
        g.pose().pushMatrix();
        g.pose().translate(tx, ty);
        g.pose().scale(hudScale);
        if (Feature.TARGET_HUD.on) {
            panel(g, 0, 0, w, 58, 9, (int) (208 * Feature.TARGET_HUD.opacity) << 24 | 0x00101018);
            int textAlpha = (int) (255 * Feature.TARGET_HUD.opacity);
            g.text(mc.font, name, 10, 7, textAlpha << 24 | 0xFFFFFF);
            g.text(mc.font, hp, 10, 20, (int) (184 * Feature.TARGET_HUD.opacity) << 24 | 0x00B8BCD0);
            panel(g, 10, 34, w - 20, 5, 2.5f, (int) (80 * Feature.TARGET_HUD.opacity) << 24 | 0x00FFFFFF);
            panel(g, 10, 34, Math.max(5, (w - 20) * shownHealth), 5, 2.5f,
                    Config.color(0, Feature.TARGET_HUD.opacity));
        }
        if (Feature.TARGET_ITEM.on) {
            ItemStack targetItem = t.getMainHandItem();
            g.text(mc.font, text(targetItem.isEmpty() ? "Рука  —" : targetItem.getHoverName().getString()),
                    10, 42, (int) (184 * Feature.TARGET_ITEM.opacity) << 24 | 0x00B8BCD0);
        }
        g.pose().popMatrix();
    }
}
