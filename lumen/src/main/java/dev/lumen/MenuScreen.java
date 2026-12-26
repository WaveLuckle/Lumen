package dev.lumen;

import dev.lumen.Config.Cat;
import dev.lumen.Config.Feature;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private static final int DESIGN_WIDTH = 540;
    private static final int DESIGN_HEIGHT = 282;
    private static final int FEATURES_PER_PAGE = 9;
    private static Cat tab = Cat.HUD;
    private static Feature selected = Feature.TARGET_HUD;
    private int page;

    public MenuScreen() { super(Component.literal("Lumen Visuals")); }

    @Override
    protected void init() {
        clearWidgets();
        float scale = layoutScale();
        int left = (width - Math.round(DESIGN_WIDTH * scale)) / 2;
        int top = (height - Math.round(DESIGN_HEIGHT * scale)) / 2;

        int row = 0;
        for (Cat cat : Cat.values()) {
            String label = switch (cat) {
                case WORLD -> "Мир";
                case COMBAT -> "Бой";
                case HUD -> "HUD";
            };
            add(left, top, 12, 54 + row++ * 25, 102, 21,
                    (tab == cat ? "◆  " : "   ") + label, () -> {
                        tab = cat;
                        page = 0;
                        selected = features().stream().findFirst().orElse(Feature.WATERMARK);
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
            int y = 53 + (i - start) * 19;
            add(left, top, 132, y, 118, 17, feature.title, () -> {
                selected = feature;
                rebuildWidgets();
            });
            add(left, top, 253, y, 34, 17, feature.on ? "●" : "○", () -> {
                selected = feature;
                feature.on = !feature.on;
                rebuildWidgets();
            });
        }

        add(left, top, 319, 101, 30, 20, "−", () -> adjust(selected, 0, -0.1f));
        add(left, top, 489, 101, 30, 20, "+", () -> adjust(selected, 0, 0.1f));
        add(left, top, 319, 151, 30, 20, "−", () -> adjust(selected, 1, -0.1f));
        add(left, top, 489, 151, 30, 20, "+", () -> adjust(selected, 1, 0.1f));
        add(left, top, 319, 201, 30, 20, "−", () -> adjust(selected, 2, -0.1f));
        add(left, top, 489, 201, 30, 20, "+", () -> adjust(selected, 2, 0.1f));

        add(left, top, 16, 181, 94, 20, "Тема: " + Config.themeName(), Config::nextTheme);
        add(left, top, 16, 208, 94, 20, "Цвет: " + (Config.animatedTheme() ? "градиент" : "статичный"),
                Config::toggleAnimatedTheme);
        add(left, top, 16, 236, 94, 20, "Modrinth", () -> openModrinth("https://modrinth.com/mods"));

        add(left, top, 137, 249, 58, 20, "◀", () -> {
            page = Math.max(0, page - 1);
            rebuildWidgets();
        });
        add(left, top, 202, 249, 58, 20, "▶", () -> {
            page = Math.min(pageCount - 1, page + 1);
            rebuildWidgets();
        });
        add(left, top, 270, 249, 78, 20, "Ресурспаки", () -> openModrinth("https://modrinth.com/resourcepacks"));
    }

    private void add(int left, int top, int x, int y, int w, int h, String label, Runnable action) {
        float scale = layoutScale();
        addRenderableWidget(Button.builder(Hud.text(label), button -> {
            action.run();
            rebuildWidgets();
        }).bounds(left + Math.round(x * scale), top + Math.round(y * scale),
                Math.max(14, Math.round(w * scale)), Math.max(14, Math.round(h * scale))).build());
    }

    private float layoutScale() {
        return Math.max(0.2f, Math.min(1f, Math.min((width - 16f) / DESIGN_WIDTH, (height - 16f) / DESIGN_HEIGHT)));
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
        int left = (width - Math.round(DESIGN_WIDTH * scale)) / 2;
        int top = (height - Math.round(DESIGN_HEIGHT * scale)) / 2;
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale);

        Hud.panel(g, 0, 0, DESIGN_WIDTH, DESIGN_HEIGHT, 10, 0xE9090D12);
        Hud.panel(g, 8, 34, 110, 232, 7, 0xE00D1118);
        Hud.panel(g, 123, 34, 171, 232, 7, 0xE00D1118);
        Hud.panel(g, 299, 34, 233, 232, 7, 0xE00D1118);
        Hud.panel(g, 12, 7, 3, 18, 1, Config.color(0, 1f));

        g.text(font, Hud.text("LUMEN"), 21, 8, 0xFFFFFFFF);
        g.text(font, Hud.text("VISUALS  /  CLIENT SETTINGS"), 66, 10, 0xFF7B8797);
        g.text(font, Hud.text("МЕНЮ  ›  " + tab.title.toUpperCase()), 15, 40, 0xFF7FCFFF);
        g.text(font, Hud.text("МОДУЛИ"), 132, 40, 0xFF7FCFFF);
        g.text(font, Hud.text("НАСТРОЙКИ МОДУЛЯ"), 309, 40, 0xFF7FCFFF);

        List<Feature> features = features();
        int pageCount = Math.max(1, (features.size() + FEATURES_PER_PAGE - 1) / FEATURES_PER_PAGE);
        int start = page * FEATURES_PER_PAGE;
        for (int i = start; i < Math.min(start + FEATURES_PER_PAGE, features.size()); i++) {
            Feature feature = features.get(i);
            if (feature == selected) {
                Hud.panel(g, 128, 51 + (i - start) * 19, 163, 19, 3, 0xA51B3548);
                Hud.panel(g, 128, 51 + (i - start) * 19, 2, 19, 1, Config.color(0, 1f));
            }
        }
        g.text(font, Hud.text((page + 1) + " / " + pageCount), 132, 235, 0xFF7B8797);

        Hud.panel(g, 310, 58, 211, 26, 5, 0xA4161D27);
        g.text(font, Hud.text(selected.title), 318, 67, Config.color(0, 1f));
        settingRow(g, 318, 89, "Размер", selected.scale);
        settingRow(g, 318, 139, "Скорость", selected.speed);
        settingRow(g, 318, 189, "Прозрачность", selected.opacity);

        int swatch = Config.color(0, 1f);
        Hud.panel(g, 310, 232, 11, 11, 3, swatch);
        g.text(font, Hud.text(Config.themeName() + "  ·  " + (Config.animatedTheme() ? "градиент" : "статичный")),
                327, 234, 0xFF9AA8B8);
        g.text(font, Hud.text("Настройки применяются сразу"), 310, 255, 0xFF697687);

        g.text(font, Hud.text("Lumen  •  Правый Shift — закрыть"), 15, 273, 0xFF697687);
        g.pose().popMatrix();
        super.extractRenderState(g);
    }

    private void settingRow(GuiGraphicsExtractor g, int x, int y, String label, float value) {
        g.text(font, Hud.text(label), x, y, 0xFFE3E8EF);
        int barWidth = 116;
        float maximum = switch (label) {
            case "Скорость" -> 3f;
            case "Прозрачность" -> 1f;
            default -> 2f;
        };
        int fill = Math.round(barWidth * (value / maximum));
        Hud.panel(g, x + 63, y + 3, barWidth, 4, 2, 0xFF26313E);
        Hud.panel(g, x + 63, y + 3, Math.clamp(fill, 1, barWidth), 4, 2, Config.color(0, 1f));
        g.text(font, Hud.text(String.format("%.1f", value)), x + 183, y, 0xFFB8C5D3);
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean isPauseScreen() { return false; }
}
