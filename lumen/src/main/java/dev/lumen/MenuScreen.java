package dev.lumen;

import dev.lumen.Config.Cat;
import dev.lumen.Config.Feature;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

public class MenuScreen extends Screen {
    private static final int FEATURES_PER_PAGE = 12;
    private static Cat tab = Cat.HUD;
    private static Feature selected = Feature.TARGET_HUD;
    private int page;

    public MenuScreen() { super(Component.literal("Lumen Visuals")); }

    @Override
    protected void init() {
        clearWidgets();
        int left = width / 2 - 230, top = height / 2 - 118;
        int catIndex = 0;
        for (Cat cat : Cat.values()) {
            add(left + 12 + catIndex++ * 146, top + 25, 140,
                    (cat == tab ? "▸ " : "") + cat.title, () -> {
                        tab = cat;
                        page = 0;
                        selected = features().stream().findFirst().orElse(selected);
                        rebuildWidgets();
                    });
        }

        List<Feature> features = features();
        if (features.stream().noneMatch(feature -> feature == selected)) {
            selected = features.stream().findFirst().orElse(Feature.WATERMARK);
        }
        int pageCount = Math.max(1, (features.size() + FEATURES_PER_PAGE - 1) / FEATURES_PER_PAGE);
        page = Math.clamp(page, 0, pageCount - 1);
        int start = page * FEATURES_PER_PAGE;
        for (int i = start; i < Math.min(start + FEATURES_PER_PAGE, features.size()); i++) {
            Feature feature = features.get(i);
            int column = (i - start) / 6;
            int row = (i - start) % 6;
            int featureX = left + 12 + column * 126;
            int featureY = top + 54 + row * 20;
            add(featureX, featureY, 94, feature.title, () -> {
                        selected = feature;
                        rebuildWidgets();
                    });
            add(featureX + 97, featureY, 25, feature.on ? "●" : "○", () -> {
                selected = feature;
                feature.on = !feature.on;
                rebuildWidgets();
            });
        }

        int settingsX = left + 274;
        add(settingsX, top + 57, 44, "−", () -> adjust(selected, 0, -0.1f));
        add(settingsX + 142, top + 57, 44, "+", () -> adjust(selected, 0, 0.1f));
        add(settingsX, top + 105, 44, "−", () -> adjust(selected, 1, -0.1f));
        add(settingsX + 142, top + 105, 44, "+", () -> adjust(selected, 1, 0.1f));
        add(settingsX, top + 153, 44, "−", () -> adjust(selected, 2, -0.1f));
        add(settingsX + 142, top + 153, 44, "+", () -> adjust(selected, 2, 0.1f));

        add(left + 12, top + 196, 60, "◀", () -> {
            page = Math.max(0, page - 1);
            rebuildWidgets();
        });
        add(left + 78, top + 196, 60, "▶", () -> {
            page = Math.min(pageCount - 1, page + 1);
            rebuildWidgets();
        });
        add(left + 156, top + 196, 120, "Тема: " + Config.themeName(), Config::nextTheme);
        add(left + 282, top + 196, 74, "Моды", () -> {
            openModrinth("https://modrinth.com/mods");
        });
        add(left + 364, top + 196, 84, "Ресурспаки", () -> {
            openModrinth("https://modrinth.com/resourcepacks");
        });
    }

    private static void openModrinth(String url) {
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                throw new IOException("Desktop browser integration is unavailable");
            }
            Desktop.getDesktop().browse(URI.create(url));
        } catch (IOException | UnsupportedOperationException e) {
            System.err.println("[Lumen] Could not open Modrinth: " + e);
            Hud.message("Не удалось открыть Modrinth");
        }
    }

    private static List<Feature> features() {
        return Arrays.stream(Feature.values()).filter(feature -> feature.cat == tab).toList();
    }

    private void add(int x, int y, int w, String label, Runnable action) {
        float scale = layoutScale();
        int baseLeft = width / 2 - 230, baseTop = height / 2 - 118;
        int left = (width - Math.round(460 * scale)) / 2;
        int top = (height - Math.round(236 * scale)) / 2;
        int boundsX = left + Math.round((x - baseLeft) * scale);
        int boundsY = top + Math.round((y - baseTop) * scale);
        addRenderableWidget(Button.builder(Hud.text(label), b -> {
            action.run();
            rebuildWidgets();
        }).bounds(boundsX, boundsY, Math.max(14, Math.round(w * scale)), Math.max(14, Math.round(17 * scale))).build());
    }

    private float layoutScale() {
        return Math.max(0.2f, Math.min(1f, Math.min((width - 16f) / 460f, (height - 16f) / 236f)));
    }

    private static void adjust(Feature feature, int setting, float delta) {
        switch (setting) {
            case 0 -> feature.scale = Math.clamp(feature.scale + delta, 0.25f, 2f);
            case 1 -> feature.speed = Math.clamp(feature.speed + delta, 0f, 3f);
            case 2 -> feature.opacity = Math.clamp(feature.opacity + delta, 0.1f, 1f);
            default -> throw new IllegalArgumentException("Unknown setting: " + setting);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        float scale = layoutScale();
        int left = (width - Math.round(460 * scale)) / 2, top = (height - Math.round(236 * scale)) / 2;
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale);
        Hud.panel(g, 0, 0, 460, 236, 12, 0xE0101018);
        g.centeredText(font, Hud.text("LUMEN VISUALS"), 230, 8, Config.color(0, 1f));
        g.text(font, Hud.text("Модули"), 12, 43, 0xFFB8BCD0);

        int pageCount = Math.max(1, (features().size() + FEATURES_PER_PAGE - 1) / FEATURES_PER_PAGE);
        g.text(font, Hud.text((page + 1) + " / " + pageCount), 12, 183, 0xFFB8BCD0);
        g.text(font, Hud.text("Настройки модуля"), 274, 44, 0xFFB8BCD0);
        g.text(font, Hud.text(selected.title), 274, 59, Config.color(0, 1f));
        settingRow(g, 274, 79, "Размер", selected.scale);
        settingRow(g, 274, 127, "Скорость", selected.speed);
        settingRow(g, 274, 175, "Прозрачность", selected.opacity);
        g.pose().popMatrix();
        super.extractRenderState(g);
    }

    private void settingRow(GuiGraphicsExtractor g, int x, int y, String label, float value) {
        g.text(font, Hud.text(label), x, y, 0xFFFFFFFF);
        g.centeredText(font, Hud.text(String.format("%.1f", value)), x + 93, y + 27, 0xFFFFFFFF);
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean isPauseScreen() { return false; }
}
