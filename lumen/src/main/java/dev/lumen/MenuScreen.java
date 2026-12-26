package dev.lumen;

import dev.lumen.Config.Cat;
import dev.lumen.Config.Feature;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private static Cat tab = Cat.WORLD;

    public MenuScreen() { super(Component.literal("Lumen Visuals")); }

    @Override
    protected void init() {
        int left = width / 2 - 174, top = height / 2 - 100;
        int i = 0;
        for (Cat cat : Cat.values()) {
            add(left + i++ * 117, top + 22, (cat == tab ? "▸ " : "") + cat.title, () -> tab = cat);
        }
        i = 0;
        for (Feature f : Feature.values()) {
            if (f.cat != tab) continue;
            add(left + i % 3 * 117, top + 46 + i / 3 * 18, (f.on ? "● " : "○ ") + f.title, () -> f.on = !f.on);
            i++;
        }
        add(width / 2 - 57, top + 194, "Тема: " + Config.themeName(), Config::nextTheme);
    }

    private void add(int x, int y, String label, Runnable action) {
        addRenderableWidget(Button.builder(Hud.text(label), b -> {
            action.run();
            rebuildWidgets();
        }).bounds(x, y, 114, 16).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int top = height / 2 - 100;
        Hud.panel(g, width / 2 - 182, top, 364, 218, 12, 0xE0101018);
        g.centeredText(font, Hud.text("LUMEN VISUALS"), width / 2, top + 8, Config.color(0, 1f));
        super.extractRenderState(g);
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean isPauseScreen() { return false; }
}
